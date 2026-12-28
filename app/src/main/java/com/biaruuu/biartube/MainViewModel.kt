package com.biaruuu.biartube

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.util.Log
import android.telecom.TelecomManager
import android.view.Display
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.biaruuu.biartube.core.Engine
import com.biaruuu.biartube.core.Games
import com.biaruuu.biartube.core.Store
import com.biaruuu.biartube.core.Tweak
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class PrefsStore(context: Context) : Store {
    private val prefs = context.getSharedPreferences("originals", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).commit()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).commit()
    }

    override fun keys(): Set<String> = prefs.all.keys.toSet()
}

data class Stats(
    val ramUsedMb: Long = 0, val ramTotalMb: Long = 0,
    val swapUsedMb: Long = 0, val swapTotalMb: Long = 0,
    val batteryPercent: Int = 0, val batteryTemp: Float = 0f, val charging: Boolean = false,
    /** -1 when unknown (needs Shizuku). */
    val cpuPercent: Float = -1f,
)

data class Proc(val pid: String, val cpu: String, val memory: String, val name: String)

data class AppItem(
    val packageName: String, val label: String, val isGame: Boolean,
    val suspended: Boolean = false, val disabled: Boolean = false, val boosted: Boolean = false,
) {
    val frozen get() = suspended || disabled
}

data class UiState(
    val stats: Stats = Stats(),
    val processes: List<Proc> = emptyList(),
    val apps: List<AppItem> = emptyList(),
    val tweaksOn: Set<String> = emptySet(),
    val busy: Boolean = false,
    val resolution: Int = 100,
    /** Apps ticked for freezing. Never contains a game. */
    val selected: Set<String> = emptySet(),
    val inSession: Boolean = false,
    /** Apps the phone reports as frozen or user-disabled, whoever did it. */
    val stuck: List<AppItem> = emptyList(),
    val disabledSystem: List<AppItem> = emptyList(),
    val foreignDisplay: Boolean = false,
    val theme: String = "system",
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val engine = Engine(ShizukuShell, PrefsStore(app))

    val tweaks: List<Tweak> = Tweak.all(maxRefreshRate())

    /** Low-risk tweaks that Boost & Play switches on. Heat-related ones are left alone. */
    private val playTweaks = tweaks.filter { it.id in setOf("blur", "anim", "refresh", "headsup", "ping") }

    private val _state = MutableStateFlow(UiState(theme = prefs.getString("theme", "system")!!))
    val state = _state.asStateFlow()

    private val _messages = MutableStateFlow<String?>(null)
    val messages = _messages.asStateFlow()

    fun messageShown() {
        _messages.value = null
    }

    private fun maxRefreshRate(): Int {
        val display = getApplication<Application>()
            .getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        return display?.supportedModes?.maxOf { it.refreshRate }?.roundToInt() ?: 60
    }

    fun setTheme(theme: String) {
        prefs.edit().putString("theme", theme).apply()
        _state.update { it.copy(theme = theme) }
    }

    /** Polls while the screen is visible; cancelled by the caller. */
    suspend fun poll(includeProcesses: Boolean) {
        while (true) {
            withContext(Dispatchers.IO) { sample(includeProcesses) }
            delay(3000)
        }
    }

    private fun sample(includeProcesses: Boolean) {
        val app = getApplication<Application>()
        val memory = runCatching { Native.meminfo(File("/proc/meminfo").readText()) }
            .getOrDefault(LongArray(4))
        val battery = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        var cpu = -1f
        var processes = emptyList<Proc>()
        if (ShizukuShell.link.value == Link.READY) {
            val before = ShizukuShell.run("cat", "/proc/stat")
            Thread.sleep(400)
            val after = ShizukuShell.run("cat", "/proc/stat")
            cpu = Native.cpuLoad(before.out, after.out)
            if (includeProcesses) {
                val top = ShizukuShell.run("top", "-b", "-n", "1", "-q", "-s", "2", "-m", "15", "-o", "PID,%CPU,RES,NAME")
                processes = Native.processes(top.out).lines().mapNotNull {
                    val p = it.split('\t')
                    if (p.size == 4) Proc(p[0], p[1], p[2], p[3]) else null
                }
            }
        }
        _state.update {
            it.copy(
                stats = Stats(
                    ramUsedMb = (memory[0] - memory[1]) / 1024, ramTotalMb = memory[0] / 1024,
                    swapUsedMb = (memory[2] - memory[3]) / 1024, swapTotalMb = memory[2] / 1024,
                    batteryPercent = level * 100 / scale.coerceAtLeast(1),
                    batteryTemp = (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
                    charging = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
                    cpuPercent = cpu,
                ),
                processes = if (includeProcesses) processes else it.processes,
            )
        }
    }

    /** Re-reads installed apps and tweak states. */
    fun reload() {
        viewModelScope.launch(Dispatchers.IO) { load() }
    }

    private fun load() {
        clearStaleFlags()
        val app = getApplication<Application>()
        val pm = app.packageManager
        val added = prefs.getStringSet("games", emptySet())!!
        val hidden = protectedPackages()
        // Read the real state of every app, so freezes survive reinstalling Biartube.
        val all = pm.getInstalledApplications(0).filter { it.packageName != app.packageName }.map {
            @Suppress("DEPRECATION")
            val systemSaysGame = it.category == ApplicationInfo.CATEGORY_GAME ||
                it.flags and ApplicationInfo.FLAG_IS_GAME != 0
            val system = it.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val item = AppItem(
                it.packageName,
                pm.getApplicationLabel(it).toString(),
                Games.isGame(it.packageName, systemSaysGame, added),
                suspended = it.flags and ApplicationInfo.FLAG_SUSPENDED != 0,
                disabled = runCatching { pm.getApplicationEnabledSetting(it.packageName) }.getOrNull() ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
                boosted = engine.isBoostedGame(it.packageName),
            )
            item to system
        }.sortedBy { it.first.label.lowercase() }
        val apps = all.filter { (item, system) -> !system && item.packageName !in hidden }.map { it.first }
        val stuck = all.filter { (item, system) -> item.suspended || (item.disabled && !system) }.map { it.first }
        val disabledSystem = all.filter { (item, system) -> system && item.disabled && !item.suspended }.map { it.first }
        val on = if (ShizukuShell.link.value == Link.READY) {
            tweaks.filter { engine.isOn(it) }.map { it.id }.toSet()
        } else emptySet()
        val freezable = apps.filter { !it.isGame }.map { it.packageName }.toSet()
        _state.update {
            it.copy(
                apps = apps, tweaksOn = on, resolution = engine.resolutionPercent(),
                selected = selection() intersect freezable, inSession = engine.inSession(),
                stuck = stuck, disabledSystem = disabledSystem,
                foreignDisplay = ShizukuShell.link.value == Link.READY && engine.hasForeignDisplayOverride(),
            )
        }
    }

    /** Apps whose freezing could lock the user out or break calls, texts or typing. */
    private fun protectedPackages(): Set<String> {
        val app = getApplication<Application>()
        return buildSet {
            add(app.packageName)
            add("moe.shizuku.privileged.api")
            app.packageManager
                .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                ?.activityInfo?.packageName?.let(::add)
            // Newer Android only exposes enabled keyboards and accessibility apps via their managers.
            app.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.forEach { add(it.packageName) }
            app.getSystemService(AccessibilityManager::class.java)
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.forEach { add(it.resolveInfo.serviceInfo.packageName) }
            app.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add)
            Telephony.Sms.getDefaultSmsPackage(app)?.let(::add)
        }
    }

    private fun selection(): Set<String> = prefs.getStringSet("selected", emptySet())!!.toSet()

    private fun saveSelection(selected: Set<String>) {
        prefs.edit().putStringSet("selected", selected).apply()
        _state.update { it.copy(selected = selected) }
    }

    fun toggleSelected(pkg: String) {
        val now = _state.value.selected
        saveSelection(if (pkg in now) now - pkg else now + pkg)
    }

    fun selectAll() = saveSelection(_state.value.apps.filter { !it.isGame }.map { it.packageName }.toSet())

    fun clearSelection() = saveSelection(emptySet())

    fun freezeSelected(): Unit {
        val targets = _state.value.selected
        action("Frozen: ${targets.size}") { engine.freezeAll(targets) }
    }

    private fun thaw(item: AppItem) = engine.thaw(item.packageName, item.suspended, item.disabled)

    private fun thawAll(items: List<AppItem>): String? {
        val failed = items.filter { thaw(it) != null }.map { it.label }
        return if (failed.isEmpty()) null else "Could not unfreeze: " + failed.joinToString()
    }

    fun unfreezeDetected() {
        val targets = _state.value.stuck
        action("Unfrozen: ${targets.size}") { thawAll(targets) }
    }

    fun resetDisplay() = action("Native resolution restored") { engine.resetDisplay() }

    fun restoreAll() {
        val targets = _state.value.stuck
        action("Phone restored") {
            // Detected apps first, so the session cleanup has no records left to repeat.
            listOfNotNull(thawAll(targets), engine.endSession(playTweaks)).joinToString("\n").ifEmpty { null }
        }
    }

    /** Freezes the ticked apps, closes background apps, applies play tweaks, opens the game. */
    fun boostAndPlay(game: AppItem) {
        val targets = _state.value.selected - game.packageName
        action("Boosted. Come back and tap Restore when you finish.") {
            val problems = mutableListOf<String>()
            if (game.frozen) thaw(game)?.let(problems::add)
            engine.freezeAll(targets)?.let(problems::add)
            shell("am", "kill-all")?.let(problems::add)
            engine.startSession(playTweaks)?.let(problems::add)
            // Many games do not support Game Mode, which is not worth reporting.
            if (Build.VERSION.SDK_INT >= 31) engine.gameMode(game.packageName, true)
            launchGame(game.packageName)
            problems.joinToString("\n").ifEmpty { null }
        }
    }

    /** Command tweaks and game modes do not all survive a reboot, so forget command flags. */
    private fun clearStaleFlags() {
        val app = getApplication<Application>()
        val boot = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, 0)
        if (prefs.getInt("boot", boot) != boot) {
            val store = PrefsStore(app)
            store.keys().filter { it.startsWith("cmd|") }.forEach(store::remove)
        }
        prefs.edit().putInt("boot", boot).apply()
    }

    private fun action(success: String, block: () -> String?) {
        if (_state.value.busy) return
        if (ShizukuShell.link.value != Link.READY) {
            _messages.value = "Connect Shizuku first"
            return
        }
        _state.update { it.copy(busy = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val message = block() ?: success
                Log.i("BiartubeShizuku", "result: $message")
                _messages.value = message
                load()
            } catch (e: Exception) {
                _messages.value = e.message ?: "Something went wrong"
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun shell(vararg argv: String): String? {
        val r = ShizukuShell.run(*argv)
        return if (r.ok()) null else r.out.ifEmpty { "Command failed" }
    }

    fun setTweak(tweak: Tweak, on: Boolean) =
        action(tweak.title + if (on) " on" else " off") {
            if (on) engine.enable(tweak) else engine.disable(tweak)
        }

    fun boost() = action("Background apps closed") { shell("am", "kill-all") }

    fun stopApp(pkg: String) = action("Stopped $pkg") {
        if (Engine.validPackage(pkg)) shell("am", "force-stop", pkg) else "Not an app"
    }

    fun setFrozen(item: AppItem, frozen: Boolean) =
        action(item.label + if (frozen) " frozen" else " unfrozen") {
            if (frozen) engine.freeze(item.packageName) else thaw(item)
        }

    fun setGameBoost(item: AppItem, on: Boolean) =
        action("Game mode " + if (on) "set to performance" else "set to standard") {
            if (Build.VERSION.SDK_INT < 31) "Game Mode needs Android 12 or newer"
            else engine.gameMode(item.packageName, on)
        }

    fun setResolution(percent: Int) =
        action(if (percent == 100) "Native resolution restored" else "Resolution set to $percent%") {
            engine.setResolution(percent)
        }

    fun setGame(pkg: String, isGame: Boolean) {
        val games = prefs.getStringSet("games", emptySet())!!.toMutableSet()
        if (isGame) games.add(pkg) else games.remove(pkg)
        prefs.edit().putStringSet("games", games).apply()
        if (isGame) {
            saveSelection(_state.value.selected - pkg)
            // A game must not stay frozen.
            _state.value.stuck.firstOrNull { it.packageName == pkg }
                ?.let { item -> action("Unfrozen") { thaw(item) } }
        }
        reload()
    }

    fun launchGame(pkg: String) {
        val app = getApplication<Application>()
        val intent = app.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            _messages.value = "This app cannot be opened"
        } else {
            app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun clearCaches() = action("App caches cleared") { shell("pm", "trim-caches", "999999999999") }

    fun stopCompiler() = action("Background optimizing cancelled") {
        shell("cmd", "package", "bg-dexopt-job", "--cancel")
    }

    fun reboot() = action("Restarting") { shell("svc", "power", "reboot") }

    fun resetAll() {
        val targets = _state.value.stuck
        action("Everything restored") {
            listOfNotNull(thawAll(targets), engine.resetAll()).joinToString("\n").ifEmpty { null }
        }
    }
}
