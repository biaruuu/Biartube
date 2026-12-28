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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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

/** Scrolling grid: one column on phones, more on wide screens. */
@Composable
private fun Page(content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** An item spanning the whole row. */
private fun LazyGridScope.wide(key: String? = null, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.setupCard(link: Link) {
    if (link != Link.READY) wide { SetupCard(link) }
}

@Composable
private fun SetupCard(link: Link) {
    val context = LocalContext.current
    Card {
        when (link) {
            Link.NOT_RUNNING -> {
                CardHeader("Start Shizuku", "Install Shizuku, start it with Wireless debugging (Android 11+) or a computer, then come back. No root needed.")
                Button("Open Shizuku", Modifier.fillMaxWidth()) { openShizuku(context) }
                Button("Check again", Modifier.fillMaxWidth(), Variant.Outline) { ShizukuShell.refresh() }
            }
            Link.NEEDS_PERMISSION -> {
                CardHeader("Allow Biartube in Shizuku", "Biartube uses Shizuku to change system settings on your behalf.")
                Button("Grant permission", Modifier.fillMaxWidth()) { ShizukuShell.requestPermission() }
            }
            Link.FAILED -> {
                CardHeader("Could not connect", ShizukuShell.detail.value + "\nOpen Shizuku, stop it, start it again, then retry.")
                Button("Retry", Modifier.fillMaxWidth()) { ShizukuShell.reconnect() }
                Button("Open Shizuku", Modifier.fillMaxWidth(), Variant.Outline) { openShizuku(context) }
            }
            else -> {
                CardHeader("Connecting to Shizuku", "This takes up to 10 seconds.")
                Button("Retry", variant = Variant.Outline) { ShizukuShell.reconnect() }
            }
        }
    }
}

private fun openShizuku(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
    runCatching { context.startActivity(intent) }
}

/** Warns about things left changed on the phone, even by an earlier install. */
private fun LazyGridScope.leftovers(vm: MainViewModel, state: UiState, ready: Boolean) {
    if (state.stuck.isNotEmpty()) wide("stuck") {
        val names = state.stuck.take(6).joinToString { it.label }
        val more = state.stuck.size - 6
        Alert(
            if (state.stuck.size == 1) "1 app is frozen" else "${state.stuck.size} apps are frozen",
            names + if (more > 0) " and $more more" else "",
        ) {
            Button("Unfreeze all", Modifier.fillMaxWidth().testTag("unfreezeall"), enabled = ready) { vm.unfreezeDetected() }
        }
    }
    if (state.foreignDisplay) wide("display") {
        Alert("Screen resolution is changed", "Biartube has no record of changing it, so it may be left over from an earlier install or another app.") {
            Button("Reset resolution", Modifier.fillMaxWidth().testTag("resetdisplay"), Variant.Outline, ready) { vm.resetDisplay() }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, detail: String, fraction: Float, modifier: Modifier, alert: Boolean = false) {
    Card(modifier) {
        Muted(label)
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, maxLines = 1)
        Progress(fraction, alert)
        Muted(detail)
    }
}

private fun ratio(used: Long, total: Long) = if (total > 0) used.toFloat() / total else 0f

@Composable
fun HomeScreen(vm: MainViewModel, state: UiState, link: Link) {
    val s = state.stats
    val installed = state.apps.map { it.packageName }.toSet()
    val ready = link == Link.READY && !state.busy
    Page {
        wide { PageHeader("Overview", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}") }
        setupCard(link)
        leftovers(vm, state, ready)
        wide {
            Card {
                CardHeader("Quick boost", "Closes apps running in the background.")
                Button("Boost now", Modifier.fillMaxWidth().testTag("boost"), enabled = ready) { vm.boost() }
            }
        }
        wide {
            val cpu = if (s.cpuPercent < 0) "--" else "${s.cpuPercent.toInt()}%"
            val cards: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Metric("RAM", "${(ratio(s.ramUsedMb, s.ramTotalMb) * 100).toInt()}%", "${s.ramUsedMb} / ${s.ramTotalMb} MB", ratio(s.ramUsedMb, s.ramTotalMb), m) },
                { m -> Metric("CPU", cpu, if (s.cpuPercent < 0) "Needs Shizuku" else "All cores", s.cpuPercent / 100f, m) },
                { m -> Metric("Temperature", String.format(Locale.US, "%.1f°", s.batteryTemp), if (s.batteryTemp >= 39) "Hot" else "Battery sensor", s.batteryTemp / 50f, m, s.batteryTemp >= 39) },
                { m -> Metric("Battery", "${s.batteryPercent}%", if (s.charging) "Charging" else "On battery", s.batteryPercent / 100f, m, s.batteryPercent <= 15) },
            )
            BoxWithConstraints {
                val columns = when {
                    maxWidth >= 640.dp -> 4
                    maxWidth >= 300.dp -> 2
                    else -> 1
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    cards.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { it(Modifier.weight(1f)) }
                        }
                    }
                    Metric("Swap", "${(ratio(s.swapUsedMb, s.swapTotalMb) * 100).toInt()}%", "${s.swapUsedMb} / ${s.swapTotalMb} MB", ratio(s.swapUsedMb, s.swapTotalMb), Modifier.fillMaxWidth())
                }
            }
        }
        if (state.processes.isNotEmpty()) {
            wide { SectionLabel("Busiest processes") }
            items(state.processes, key = { it.pid }) { p ->
                val pkg = p.name.substringBefore(':')
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Muted("CPU ${p.cpu}%  ·  ${p.memory}")
                        }
                        // Only offer to stop apps the user installed.
                        if (pkg in installed) Button("Stop", variant = Variant.Outline, enabled = !state.busy) { vm.stopApp(pkg) }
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
    val restorable = state.inSession || state.stuck.isNotEmpty()
    Page {
        wide { PageHeader("Your library", "Games are never frozen.") }
        setupCard(link)
        leftovers(vm, state, ready)
        if (state.inSession) wide("session") {
            Card {
                CardHeader("Boost is active", "Unfreezes your apps and puts back what Boost & Play changed.")
                Button("Restore phone", Modifier.fillMaxWidth().testTag("restore"), enabled = ready) { vm.restoreAll() }
            }
        }
        if (games.isEmpty()) wide { Card { Muted("No games detected. Use \"Add as game\" on an app below.") } }
        items(games, key = { "game:" + it.packageName }) { app -> GameCard(vm, app, state.selected.size, ready) }
        wide {
            Card {
                CardHeader("Render resolution", "Lower resolution means less GPU work, in every app. Restart an open game to apply.")
                Tabs(
                    listOf("100" to "Native", "85" to "85%", "75" to "75%"), state.resolution.toString(),
                    { Modifier.testTag("res:$it") }, ready,
                ) { vm.setResolution(it.toInt()) }
            }
        }
        wide {
            Card {
                CardHeader("Freeze apps", "Frozen apps cannot run, so they send no messages or alarms until restored. Untick any you still need.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Badge("${state.selected.size} of ${others.size} selected")
                    Badge("$frozen frozen")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button("Select all", Modifier.testTag("selectall"), Variant.Secondary) { vm.selectAll() }
                    Button("Clear", Modifier.testTag("clearsel"), Variant.Outline, state.selected.isNotEmpty()) { vm.clearSelection() }
                    Button("Freeze selected", Modifier.testTag("freezeselected"), enabled = ready && state.selected.isNotEmpty()) { vm.freezeSelected() }
                    Button("Restore all", Modifier.testTag("restoreall"), Variant.Outline, ready && restorable) { vm.restoreAll() }
                }
                Input(query, "Search apps", Modifier.testTag("search")) { query = it }
            }
        }
        items(shown, key = { it.packageName }) { app ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CheckBox(app.packageName in state.selected, Modifier.testTag("select:" + app.packageName)) { vm.toggleSelected(app.packageName) }
                    AppName(app, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(if (app.frozen) "Unfreeze" else "Freeze", Modifier.weight(1f).testTag("freeze:" + app.packageName), if (app.frozen) Variant.Default else Variant.Outline, ready) { vm.setFrozen(app, !app.frozen) }
                    Button("Add as game", Modifier.weight(1f).testTag("add:" + app.packageName), Variant.Secondary) { vm.setGame(app.packageName, true) }
                }
            }
        }
        if (state.disabledSystem.isNotEmpty()) {
            wide {
                Column {
                    SectionLabel("Disabled system apps")
                    Muted("Turned off on this phone, possibly by a debloat tool. Enable only the ones you miss.")
                }
            }
            items(state.disabledSystem, key = { "system:" + it.packageName }) { app ->
                Card {
                    AppName(app, Modifier.fillMaxWidth())
                    Button("Enable", Modifier.fillMaxWidth().testTag("enable:" + app.packageName), Variant.Outline, ready) { vm.setFrozen(app, false) }
                }
            }
        }
    }
}

@Composable
private fun AppName(app: AppItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        icon?.let {
            Image(it, null, Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(app.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.packageName, fontSize = 12.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (app.frozen) {
            Spacer(Modifier.width(8.dp))
            Badge(if (app.suspended) "Frozen" else "Disabled", destructive = true)
        }
    }
}

@Composable
private fun GameCard(vm: MainViewModel, app: AppItem, selected: Int, ready: Boolean) {
    Card {
        AppName(app, Modifier.fillMaxWidth())
        Muted("Boost & Play freezes your $selected ticked apps, closes background apps, hides pop-ups, steadies the network, lightens animations, then opens the game.")
        Button("Boost & Play", Modifier.fillMaxWidth().testTag("boostplay:" + app.packageName), enabled = ready) { vm.boostAndPlay(app) }
        if (Build.VERSION.SDK_INT >= 31) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Performance game mode", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Muted("Needs support from both the game and the phone.")
                }
                Spacer(Modifier.width(8.dp))
                Toggle(app.boosted, ready, Modifier.testTag("mode:" + app.packageName)) { vm.setGameBoost(app, it) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Just launch", Modifier.weight(1f).testTag("launch:" + app.packageName), Variant.Secondary, !app.frozen) { vm.launchGame(app.packageName) }
            Button("Remove", Modifier.weight(1f).testTag("remove:" + app.packageName), Variant.Outline) { vm.setGame(app.packageName, false) }
        }
    }
}

private class Confirm(val title: String, val text: String, val action: () -> Unit)

@Composable
fun SystemScreen(vm: MainViewModel, state: UiState, link: Link) {
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val ready = link == Link.READY && !state.busy
    Page {
        wide { PageHeader("Tweaks", "Each switch can be turned back off.") }
        setupCard(link)
        vm.tweaks.groupBy { it.section }.forEach { (section, tweaks) ->
            wide { SectionLabel(section) }
            items(tweaks, key = { it.id }) { tweak ->
                Card(danger = tweak.warning != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { CardHeader(tweak.title, tweak.description) }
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
        wide { SectionLabel("Tools") }
        item { Tool("Clear app caches", "Frees temporary files of installed apps.", "Clear", ready) { vm.clearCaches() } }
        item { Tool("Stop background optimizing", "Cancels Android's app compile job if it is causing lag.", "Stop", ready) { vm.stopCompiler() } }
        item {
            Tool("Restart phone", "Unsaved work in other apps may be lost.", "Restart", ready) {
                confirm = Confirm("Restart phone?", "Your phone will reboot now.") { vm.reboot() }
            }
        }
        wide {
            Card(danger = true) {
                CardHeader("Reset everything", "Restores the settings Biartube changed, unfreezes apps and resets game modes. Do this before uninstalling.")
                Button("Reset", Modifier.testTag("reset"), Variant.Destructive, ready) { vm.resetAll() }
            }
        }
    }
    confirm?.let { c ->
        ConfirmDialog(c.title, c.text, { confirm = null }) { confirm = null; c.action() }
    }
}

@Composable
private fun Tool(title: String, description: String, button: String, enabled: Boolean, onClick: () -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { CardHeader(title, description) }
            Spacer(Modifier.width(12.dp))
            Button(button, Modifier.testTag("tool:$button"), Variant.Outline, enabled, onClick)
        }
    }
}

@Composable
fun AboutScreen(vm: MainViewModel, state: UiState) {
    Page {
        wide { PageHeader("Settings", "Biartube ${BuildConfig.VERSION_NAME}") }
        item {
            Card {
                CardHeader("Theme", "Auto follows your phone.")
                Tabs(listOf("system" to "Auto", "light" to "Light", "dark" to "Dark"), state.theme) { vm.setTheme(it) }
            }
        }
        item {
            Card {
                CardHeader("Connection", ShizukuShell.detail.collectAsState().value)
                Button("Reconnect", Modifier.testTag("reconnect"), Variant.Outline) { ShizukuShell.reconnect() }
            }
        }
        item {
            Card {
                CardHeader("About", "Free, no ads, no tracking. Uses Shizuku, no root. Tweaks can reduce background load and stutter, but cannot make the hardware faster.")
            }
        }
    }
}
