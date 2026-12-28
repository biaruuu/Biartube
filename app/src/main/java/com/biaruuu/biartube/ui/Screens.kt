package com.biaruuu.biartube.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.biaruuu.biartube.AppItem
import com.biaruuu.biartube.BuildConfig
import com.biaruuu.biartube.Link
import com.biaruuu.biartube.MainViewModel
import com.biaruuu.biartube.ShizukuShell
import com.biaruuu.biartube.UiState
import java.util.Locale

/** Scrolling page with consistent spacing. */
@Composable
private fun Page(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = {
            item { Spacer(Modifier.height(0.dp)) }
            content()
            item { Spacer(Modifier.height(4.dp)) }
        },
    )
}

@Composable
private fun SetupCard(link: Link) {
    if (link == Link.READY) return
    val context = LocalContext.current
    Panel {
        when (link) {
            Link.NOT_RUNNING -> {
                Title("Start Shizuku")
                Muted("Install Shizuku, start it with Wireless debugging (Android 11+) or a computer, then come back. No root needed.")
                PrimaryButton("Open Shizuku") { openShizuku(context) }
                GhostButton("Check again") { ShizukuShell.refresh() }
            }
            Link.NEEDS_PERMISSION -> {
                Title("Allow Biartube in Shizuku")
                Muted("Biartube uses Shizuku to change system settings on your behalf.")
                PrimaryButton("Grant permission") { ShizukuShell.requestPermission() }
            }
            Link.FAILED -> {
                Title("Could not connect")
                Muted(ShizukuShell.detail.value)
                Muted("Open Shizuku, stop it, start it again, then retry.")
                PrimaryButton("Retry") { ShizukuShell.reconnect() }
                GhostButton("Open Shizuku") { openShizuku(context) }
            }
            else -> {
                Title("Connecting to Shizuku")
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Muted("This takes up to 10 seconds.")
                GhostButton("Retry") { ShizukuShell.reconnect() }
            }
        }
    }
}

private fun openShizuku(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
    runCatching { context.startActivity(intent) }
}

@Composable
private fun Metric(label: String, value: String, detail: String, fraction: Float, modifier: Modifier, alert: Boolean = false) {
    Panel(modifier) {
        Muted(label)
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Muted(detail)
    }
}

private fun ratio(used: Long, total: Long) = if (total > 0) used.toFloat() / total else 0f

@Composable
fun HomeScreen(vm: MainViewModel, state: UiState, link: Link) {
    val s = state.stats
    val installed = state.apps.map { it.packageName }.toSet()
    Page {
        item { SetupCard(link) }
        item {
            Panel {
                Title("${Build.MANUFACTURER} ${Build.MODEL}")
                Muted("Android ${Build.VERSION.RELEASE}")
                PrimaryButton("Boost now", Modifier.fillMaxWidth().testTag("boost"), link == Link.READY && !state.busy) { vm.boost() }
            }
        }
        item {
            val cpu = if (s.cpuPercent < 0) "--" else "${s.cpuPercent.toInt()}%"
            val cards: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Metric("RAM", "${(ratio(s.ramUsedMb, s.ramTotalMb) * 100).toInt()}%", "${s.ramUsedMb} / ${s.ramTotalMb} MB", ratio(s.ramUsedMb, s.ramTotalMb), m) },
                { m -> Metric("CPU", cpu, if (s.cpuPercent < 0) "Needs Shizuku" else "All cores", s.cpuPercent / 100f, m) },
                { m -> Metric("Temperature", String.format(Locale.US, "%.1f°", s.batteryTemp), if (s.batteryTemp >= 39) "Hot" else "Battery sensor", s.batteryTemp / 50f, m, s.batteryTemp >= 39) },
                { m -> Metric("Battery", "${s.batteryPercent}%", if (s.charging) "Charging" else "On battery", s.batteryPercent / 100f, m, s.batteryPercent <= 15) },
                { m -> Metric("Swap", "${(ratio(s.swapUsedMb, s.swapTotalMb) * 100).toInt()}%", "${s.swapUsedMb} / ${s.swapTotalMb} MB", ratio(s.swapUsedMb, s.swapTotalMb), m) },
            )
            BoxWithConstraints {
                val columns = when {
                    maxWidth >= 720.dp -> 3
                    maxWidth >= 300.dp -> 2
                    else -> 1
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    cards.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { it(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (state.processes.isNotEmpty()) {
            item { SectionLabel("Busiest processes") }
            items(state.processes, key = { it.pid }) { p ->
                val pkg = p.name.substringBefore(':')
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Muted("CPU ${p.cpu}%  ·  ${p.memory}")
                        }
                        // Only offer to stop apps the user installed.
                        if (pkg in installed) GhostButton("Stop", enabled = !state.busy) { vm.stopApp(pkg) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamesScreen(vm: MainViewModel, state: UiState, link: Link) {
    var query by rememberSaveable { mutableStateOf("") }
    val games = state.apps.filter { it.isGame }
    val others = state.apps.filter { !it.isGame }
    val shown = others.filter { it.label.contains(query, ignoreCase = true) }
    val frozen = others.count { it.frozen }
    val ready = link == Link.READY && !state.busy
    Page {
        item { SetupCard(link) }
        if (state.inSession) {
            item {
                Panel {
                    Title("Boost is active")
                    Muted("Unfreezes your apps and puts back what Boost & Play changed.")
                    PrimaryButton("Restore phone", Modifier.fillMaxWidth().testTag("restore"), ready) { vm.restoreAll() }
                }
            }
        }
        item { SectionLabel("Your games (never frozen)") }
        if (games.isEmpty()) {
            item { Panel { Muted("No games detected. Use \"Add as game\" on an app below.") } }
        }
        items(games, key = { "game:" + it.packageName }) { app -> GameCard(vm, app, state.selected.size, ready) }
        item {
            Panel {
                Title("Render resolution")
                Muted("Lower resolution means less GPU work, in every app. Restart an open game to apply.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100 to "Native", 85 to "85%", 75 to "75%").forEach { (percent, label) ->
                        val tag = Modifier.testTag("res:$percent")
                        if (state.resolution == percent) PrimaryButton(label, tag) {}
                        else GhostButton(label, tag, ready) { vm.setResolution(percent) }
                    }
                }
            }
        }
        item {
            SectionLabel("Freeze apps")
            Muted("Frozen apps cannot run, so they send no messages or alarms until restored. Untick any you still need.")
            Spacer(Modifier.height(8.dp))
            Panel {
                Text("${state.selected.size} of ${others.size} selected  ·  $frozen frozen", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Select all", Modifier.testTag("selectall")) { vm.selectAll() }
                    GhostButton("Clear", Modifier.testTag("clearsel"), state.selected.isNotEmpty()) { vm.clearSelection() }
                    PrimaryButton("Freeze selected", Modifier.testTag("freezeselected"), ready && state.selected.isNotEmpty()) { vm.freezeSelected() }
                    GhostButton("Restore all", Modifier.testTag("restoreall"), ready && state.inSession) { vm.restoreAll() }
                }
            }
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("search"),
                placeholder = { Text("Search apps") }, singleLine = true,
            )
        }
        items(shown, key = { it.packageName }) { app ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        app.packageName in state.selected, { vm.toggleSelected(app.packageName) },
                        Modifier.testTag("select:" + app.packageName),
                    )
                    Column(Modifier.weight(1f)) { AppName(app) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(if (app.frozen) "Unfreeze" else "Freeze", Modifier.testTag("freeze:" + app.packageName), ready) { vm.setFrozen(app, !app.frozen) }
                    GhostButton("Add as game", Modifier.testTag("add:" + app.packageName)) { vm.setGame(app.packageName, true) }
                }
            }
        }
    }
}

@Composable
private fun AppName(app: AppItem) {
    val context = LocalContext.current
    val icon = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        icon?.let {
            Image(it, null, Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(app.label + if (app.frozen) "  (frozen)" else "", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Muted(app.packageName)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameCard(vm: MainViewModel, app: AppItem, selected: Int, ready: Boolean) {
    Panel {
        AppName(app)
        Muted("Boost & Play freezes your $selected ticked apps, closes background apps, hides pop-ups, steadies the network, lightens animations, then opens the game.")
        PrimaryButton("Boost & Play", Modifier.fillMaxWidth().testTag("boostplay:" + app.packageName), ready) { vm.boostAndPlay(app) }
        if (Build.VERSION.SDK_INT >= 31) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Performance game mode", fontSize = 14.sp)
                    Muted("Works only if the game and phone support Android Game Mode.")
                }
                Spacer(Modifier.width(8.dp))
                Toggle(app.boosted, ready, Modifier.testTag("mode:" + app.packageName)) { vm.setGameBoost(app, it) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Just launch", Modifier.testTag("launch:" + app.packageName), !app.frozen) { vm.launchGame(app.packageName) }
            GhostButton("Remove", Modifier.testTag("remove:" + app.packageName)) { vm.setGame(app.packageName, false) }
        }
    }
}

private class Confirm(val title: String, val text: String, val action: () -> Unit)

@Composable
fun SystemScreen(vm: MainViewModel, state: UiState, link: Link) {
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val ready = link == Link.READY && !state.busy
    Page {
        item { SetupCard(link) }
        vm.tweaks.groupBy { it.section }.forEach { (section, tweaks) ->
            item { SectionLabel(section) }
            items(tweaks, key = { it.id }) { tweak ->
                Panel(danger = tweak.warning != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Title(tweak.title)
                            Muted(tweak.description)
                        }
                        Spacer(Modifier.width(12.dp))
                        Toggle(tweak.id in state.tweaksOn, ready, Modifier.testTag("tweak:" + tweak.id)) { on ->
                            val warning = tweak.warning
                            if (on && warning != null) confirm = Confirm(tweak.title, warning) { vm.setTweak(tweak, true) }
                            else vm.setTweak(tweak, on)
                        }
                    }
                }
            }
        }
        item { SectionLabel("Tools") }
        item { Tool("Clear app caches", "Frees temporary files of installed apps.", "Clear", ready) { vm.clearCaches() } }
        item { Tool("Stop background optimizing", "Cancels Android's app compile job if it is causing lag.", "Stop", ready) { vm.stopCompiler() } }
        item {
            Tool("Restart phone", "Unsaved work in other apps may be lost.", "Restart", ready) {
                confirm = Confirm("Restart phone?", "Your phone will reboot now.") { vm.reboot() }
            }
        }
        item {
            Panel(danger = true) {
                Title("Reset everything")
                Muted("Restores the original values of every setting Biartube changed, unfreezes apps and resets game modes. Do this before uninstalling.")
                PrimaryButton("Reset", Modifier.testTag("reset"), ready, destructive = true) { vm.resetAll() }
            }
        }
    }
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(c.title) },
            text = { Text(c.text) },
            confirmButton = { TextButton({ confirm = null; c.action() }) { Text("Continue") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Tool(title: String, description: String, button: String, enabled: Boolean, onClick: () -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title(title)
                Muted(description)
            }
            Spacer(Modifier.width(12.dp))
            GhostButton(button, Modifier.testTag("tool:$button"), enabled, onClick)
        }
    }
}

@Composable
fun AboutScreen(vm: MainViewModel, state: UiState) {
    Page {
        item {
            Panel {
                Title("Biartube ${BuildConfig.VERSION_NAME}")
                Muted("Free, no ads, no tracking. Uses Shizuku, no root.")
                Muted("Tweaks can reduce background load and stutter. They cannot make the hardware faster, and results differ between phones.")
            }
        }
        item {
            Panel {
                Title("Connection")
                Muted(ShizukuShell.detail.collectAsState().value)
                GhostButton("Reconnect", Modifier.testTag("reconnect")) { ShizukuShell.reconnect() }
            }
        }
        item {
            Panel {
                Title("Theme")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "Auto", "light" to "Light", "dark" to "Dark").forEach { (key, label) ->
                        if (state.theme == key) PrimaryButton(label) {} else GhostButton(label) { vm.setTheme(key) }
                    }
                }
            }
        }
    }
}
