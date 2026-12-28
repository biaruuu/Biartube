package com.biaruuu.biartube

import android.graphics.Color
import android.os.Bundle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.biaruuu.biartube.ui.Badge
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.biaruuu.biartube.ui.AboutScreen
import com.biaruuu.biartube.ui.BiartubeTheme
import com.biaruuu.biartube.ui.GamesScreen
import com.biaruuu.biartube.ui.HomeScreen
import com.biaruuu.biartube.ui.SystemScreen
import com.biaruuu.biartube.ui.isDark

private val tabs = listOf(
    "Home" to Icons.Outlined.Home,
    "Games" to Icons.Outlined.PlayArrow,
    "System" to Icons.Outlined.Settings,
    "About" to Icons.Outlined.Info,
)

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShizukuShell.start()
        val first = intent.getIntExtra("tab", 0).coerceIn(tabs.indices)
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val link by ShizukuShell.link.collectAsStateWithLifecycle()
            val message by vm.messages.collectAsStateWithLifecycle()
            var tab by rememberSaveable { mutableStateOf(first) }
            val snackbar = remember { SnackbarHostState() }
            val owner = LocalLifecycleOwner.current
            val dark = isDark(state.theme)

            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            LaunchedEffect(link, owner) {
                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.reload() }
            }
            LaunchedEffect(link, tab, owner) {
                if (tab == 0) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.poll(true) }
            }
            LaunchedEffect(message) {
                message?.let {
                    vm.messageShown()
                    // Shown from a separate scope so clearing the message does not cancel it.
                    snackbarText = it
                }
            }
            LaunchedEffect(snackbarText) {
                snackbarText?.let {
                    snackbar.showSnackbar(it)
                    snackbarText = null
                }
            }

            BiartubeTheme(dark) {
                val c = MaterialTheme.colorScheme
                // Test tags double as view ids so device tests can find controls.
                BoxWithConstraints(Modifier.semantics { testTagsAsResourceId = true }) {
                    val wide = maxWidth >= 600.dp
                    Scaffold(
                        containerColor = c.background,
                        snackbarHost = {
                            SnackbarHost(snackbar) { data ->
                                Surface(
                                    Modifier.padding(16.dp).fillMaxWidth().widthIn(max = 420.dp).testTag("snackbar"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, c.outline),
                                    shadowElevation = 6.dp,
                                ) {
                                    Text(data.visuals.message, Modifier.padding(16.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        },
                        topBar = {
                            Column(Modifier.statusBarsPadding()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Biartube", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Badge(if (link == Link.READY) "● Ready" else "○ Not connected")
                                }
                                HorizontalDivider(color = c.outline)
                            }
                        },
                        bottomBar = {
                            if (!wide) Column(Modifier.navigationBarsPadding()) {
                                HorizontalDivider(color = c.outline)
                                Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(4.dp)) {
                                    tabs.forEachIndexed { i, (label, icon) ->
                                        NavItem(label, icon, tab == i, false, Modifier.weight(1f)) { tab = i }
                                    }
                                }
                            }
                        },
                    ) { padding ->
                        Row(Modifier.fillMaxSize().padding(padding)) {
                            if (wide) {
                                Column(Modifier.width(200.dp).fillMaxHeight().padding(12.dp), Arrangement.spacedBy(4.dp)) {
                                    tabs.forEachIndexed { i, (label, icon) ->
                                        NavItem(label, icon, tab == i, true, Modifier.fillMaxWidth()) { tab = i }
                                    }
                                }
                                VerticalDivider(color = c.outline)
                            }
                            Box(Modifier.weight(1f).fillMaxSize(), Alignment.TopCenter) {
                                Box(Modifier.widthIn(max = 1100.dp)) {
                                    when (tab) {
                                        0 -> HomeScreen(vm, state, link)
                                        1 -> GamesScreen(vm, state, link)
                                        2 -> SystemScreen(vm, state, link)
                                        else -> AboutScreen(vm, state)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private var snackbarText by mutableStateOf<String?>(null)

    override fun onResume() {
        super.onResume()
        ShizukuShell.refresh()
    }
}

@Composable
private fun NavItem(
    label: String, icon: ImageVector, selected: Boolean, horizontal: Boolean,
    modifier: Modifier, onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val tint = if (selected) c.onBackground else c.onSurfaceVariant
    val base = modifier
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) c.secondaryContainer else c.background)
        .selectable(selected, role = Role.Tab, onClick = onClick)
    val text = @Composable {
        Text(label, color = tint, fontSize = if (horizontal) 14.sp else 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
    if (horizontal) {
        Row(base.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint)
            text()
        }
    } else {
        Column(base.padding(vertical = 6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(20.dp), tint)
            text()
        }
    }
}
