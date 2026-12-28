package com.biaruuu.biartube

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.biaruuu.biartube.core.Engine
import com.biaruuu.biartube.core.Tweak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import rikka.shizuku.Shizuku

/** End to end on a device with a running Shizuku server. */
@RunWith(AndroidJUnit4::class)
class ShizukuTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(150) {
            if (condition()) return
            Thread.sleep(200)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun log(line: String) = android.util.Log.i("BiartubeE2E", line)

    private fun get(s: Tweak.Setting) = ShizukuShell.run("settings", "get", s.namespace, s.key).out

    @Test
    fun appWorksThroughShizuku() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Shizuku binder") { Shizuku.pingBinder() }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                ShizukuShell.requestPermission()
                val allow = UiDevice.getInstance(instrumentation)
                    .wait(Until.findObject(By.textContains("Allow all")), 20_000)
                assertNotNull("Shizuku permission dialog", allow)
                allow.click()
            }
            waitFor("shell service") {
                ShizukuShell.refresh()
                Thread.sleep(500)
                ShizukuShell.link.value == Link.READY
            }
            assertEquals("2000", ShizukuShell.run("id", "-u").out)

            val engine = Engine(ShizukuShell, PrefsStore(context))
            for (tweak in Tweak.all(120)) {
                if (tweak.on != null) {
                    // Hardware support varies; record the answer and make sure it can be undone.
                    val error = engine.enable(tweak)
                    log("${tweak.id}: enable=${error ?: "ok"}")
                    if (error == null) assertNull(tweak.id, engine.disable(tweak))
                    continue
                }
                val before = tweak.settings.map(::get)
                assertNull(tweak.id, engine.enable(tweak))
                assertTrue(tweak.id, engine.isOn(tweak))
                assertNull(tweak.id, engine.disable(tweak))
                assertEquals(tweak.id, before, tweak.settings.map(::get))
                log("${tweak.id}: applied and restored")
            }

            val victim = "com.android.deskclock"
            fun suspended() = context.packageManager.getApplicationInfo(victim, 0)
                .flags and ApplicationInfo.FLAG_SUSPENDED != 0
            assertNull(engine.freeze(victim))
            assertTrue("frozen", suspended())
            assertNull(engine.resetAll())
            assertTrue("unfrozen", !suspended())
            log("freeze: ok")

            val top = ShizukuShell.run("top", "-b", "-n", "1", "-q", "-s", "2", "-m", "15", "-o", "PID,%CPU,RES,NAME")
            val rows = Native.processes(top.out).lines()
            val usage = rows.map { it.split('\t')[1].toFloat() }
            assertEquals("sorted by CPU: ${top.out}", usage.sortedDescending(), usage)
            log("busiest: ${rows.take(3)}")
            val first = ShizukuShell.run("cat", "/proc/stat").out
            Thread.sleep(500)
            assertTrue(Native.cpuLoad(first, ShizukuShell.run("cat", "/proc/stat").out) >= 0f)
            log("native parsers: ok")

            for (argv in listOf(
                arrayOf("am", "kill-all"),
                arrayOf("pm", "trim-caches", "999999999999"),
                arrayOf("cmd", "package", "bg-dexopt-job", "--cancel"),
            )) {
                val r = ShizukuShell.run(*argv)
                log("${argv.joinToString(" ")}: ${r.code} ${r.out}")
                assertEquals(argv.joinToString(" "), 0, r.code)
            }
        }
    }
}
