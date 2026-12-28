package com.biaruuu.biartube

import android.graphics.Color
import android.os.Bundle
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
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
    "Home" to Icons.Filled.Home,
    "Games" to Icons.Filled.PlayArrow,
    "System" to Icons.Filled.Settings,
    "About" to Icons.Filled.Info,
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
                // Test tags double as view ids so device tests can find controls.
                BoxWithConstraints(Modifier.semantics { testTagsAsResourceId = true }) {
                    val wide = maxWidth >= 600.dp
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, Modifier.testTag("snackbar")) } },
                        topBar = {
                            Column(Modifier.statusBarsPadding()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Biartube", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (link == Link.READY) "● Ready" else "○ Not connected",
                                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                HorizontalDivider()
                            }
                        },
                        bottomBar = {
                            if (!wide) NavigationBar {
                                tabs.forEachIndexed { i, (label, icon) ->
                                    NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label) })
                                }
                            }
                        },
                    ) { padding ->
                        Row(Modifier.fillMaxSize().padding(padding)) {
                            if (wide) NavigationRail {
                                tabs.forEachIndexed { i, (label, icon) ->
                                    NavigationRailItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label) })
                                }
                            }
                            Box(Modifier.weight(1f).fillMaxSize(), Alignment.TopCenter) {
                                Box(Modifier.widthIn(max = 840.dp)) {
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
