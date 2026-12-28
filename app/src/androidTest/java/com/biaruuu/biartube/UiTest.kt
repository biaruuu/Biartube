package com.biaruuu.biartube

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.biaruuu.biartube.core.Tweak
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import rikka.shizuku.Shizuku

/** Taps through the real UI and checks the device state independently of the app. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val app = instrumentation.targetContext.packageName
    private val dummy = "$app.dummy"
    private val extra = "$app.extra"

    private fun log(line: String) = android.util.Log.i("BiartubeE2E", line)
    private fun sh(command: String) = device.executeShellCommand(command).trim()

    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            Thread.sleep(200)
        }
        sh("screencap -p /sdcard/fail-${System.currentTimeMillis()}.png")
        throw AssertionError("Timed out waiting for $what")
    }

    private fun swipe(from: Int, to: Int) {
        val x = device.displayWidth / 2
        device.swipe(x, device.displayHeight * from / 10, x, device.displayHeight * to / 10, 100)
        device.waitForIdle(1000)
        // A tap during a fling only stops the scroll, so let it finish.
        Thread.sleep(700)
    }

    /** Finds a control, scrolling the page to it if needed. */
    private fun find(selector: BySelector): UiObject2 {
        device.wait(Until.findObject(selector), 1500)?.let { return it }
        repeat(8) { swipe(3, 8) }
        repeat(25) {
            device.wait(Until.findObject(selector), 500)?.let { return it }
            swipe(7, 4)
        }
        sh("screencap -p /sdcard/fail-${System.currentTimeMillis()}.png")
        throw AssertionError("Not on screen: $selector")
    }

    /** A message at the bottom can cover a control, so wait for it to leave before tapping. */
    private fun press(selector: BySelector) {
        find(selector)
        device.wait(Until.gone(By.res("snackbar")), 15_000)
        var target = find(selector)
        // A control peeking in at the bottom edge is easy to miss, so bring it further up.
        if (target.visibleCenter.y > device.displayHeight * 8 / 10) {
            swipe(7, 6)
            target = find(selector)
        }
        target.click()
    }

    /**
     * Each action ends with a message that slides up a moment after the device state changes.
     * Wait for it to show, so the next press can wait for it to leave.
     */
    private fun settle() {
        device.wait(Until.hasObject(By.res("snackbar")), 8_000)
    }

    private fun tap(tag: String) = press(By.res(tag).enabled(true))
    private fun tapText(text: String) = press(By.text(text))
    private fun expect(text: String) =
        assertNotNull(text, device.wait(Until.findObject(By.text(text)), 15_000))

    private fun open() {
        sh("am start -W -n $app/.MainActivity")
        if (!Shizuku.pingBinder()) waitFor("Shizuku binder") { Shizuku.pingBinder() }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            tapText("Grant permission")
            val allow = device.wait(Until.findObject(By.textContains("Allow all")), 20_000)
            assertNotNull("Shizuku permission dialog", allow)
            allow.click()
        }
        assertNotNull("Ready", device.wait(Until.findObject(By.text("● Ready")), 30_000))
    }

    private fun suspended(pkg: String = dummy) = sh("dumpsys package $pkg").contains("suspended=true")

    private fun values(tweak: Tweak) =
        tweak.settings.map { sh("settings get ${it.namespace} ${it.key}") }

    private fun walkthrough() {
        open()

        // Changes made behind the app's back, as after uninstalling it with apps frozen.
        sh("input keyevent HOME")
        sh("pm suspend --user 0 $dummy")
        sh("pm disable-user --user 0 $extra")
        sh("wm size 900x2000")
        open()
        tapText("Home")
        tap("unfreezeall")
        waitFor("detected apps restored") {
            !suspended(dummy) && !sh("pm list packages -d").lines().contains("package:$extra")
        }
        settle()
        tap("resetdisplay")
        waitFor("display reset") { !sh("wm size").contains("Override") }
        settle()
        log("ui detect leftovers: ok")

        tap("boost")
        expect("Background apps closed")
        log("ui boost: ok")

        tapText("System")
        for (tweak in Tweak.all(60)) {
            val tag = "tweak:${tweak.id}"
            if (tweak.on == null) {
                val before = values(tweak)
                tap(tag)
                waitFor("${tweak.id} on") { values(tweak) == tweak.settings.map { it.value } }
                settle()
                tap(tag)
                waitFor("${tweak.id} off") { values(tweak) == before }
                settle()
            } else {
                tap(tag)
                if (tweak.warning != null) tapText("Continue")
                expect("${tweak.title} on")
                if (tweak.id == "thermal") {
                    waitFor("thermal override") { sh("dumpsys thermalservice").contains("IsStatusOverride: true") }
                }
                tap(tag)
                expect("${tweak.title} off")
                if (tweak.id == "thermal") {
                    waitFor("thermal reset") { sh("dumpsys thermalservice").contains("IsStatusOverride: false") }
                }
            }
            log("ui ${tweak.id}: on and off")
        }
        tap("tool:Clear")
        expect("App caches cleared")
        tap("tool:Stop")
        expect("Background optimizing cancelled")
        tap("tool:Restart")
        tapText("Cancel")
        log("ui tools: ok")

        tapText("Games")
        tap("res:75")
        waitFor("resolution 75%") { sh("wm size").contains("Override size") }
        tap("res:100")
        waitFor("native resolution") { !sh("wm size").contains("Override") && !sh("wm density").contains("Override") }
        log("ui resolution: ok")

        // Single app.
        tap("freeze:$dummy")
        waitFor("freeze") { suspended() }
        settle()
        tap("freeze:$dummy")
        waitFor("unfreeze") { !suspended() }
        settle()

        // Select all, untick the test harness so it is not stopped, freeze, restore.
        tap("selectall")
        tap("select:$app.test")
        tap("freezeselected")
        waitFor("freeze selected") { suspended(dummy) && suspended(extra) }
        settle()
        tap("restoreall")
        waitFor("restore all") { !suspended(dummy) && !suspended(extra) }
        settle()
        log("ui select all, freeze, restore: ok")

        // A game is never frozen, even by Select all.
        tap("add:$dummy")
        tap("selectall")
        tap("select:$app.test")
        val popups = sh("settings get global heads_up_notifications_enabled")
        tap("boostplay:$dummy")
        assertNotNull("game opened", device.wait(Until.hasObject(By.pkg(dummy)), 20_000))
        waitFor("boost") {
            suspended(extra) && sh("settings get global heads_up_notifications_enabled") == "0"
        }
        assertTrue("game not frozen", !suspended(dummy))
        sh("am force-stop $dummy")
        open()
        tapText("Games")
        tap("restore")
        waitFor("restore after play") {
            !suspended(extra) && sh("settings get global heads_up_notifications_enabled") == popups
        }
        settle()
        log("ui boost and play, restore: ok")

        tap("mode:$dummy")
        val reply = device.wait(Until.findObject(By.textStartsWith("Game mode")), 10_000)?.text
        log("ui game mode reply: $reply")
        settle()
        tap("launch:$dummy")
        assertNotNull("game launched", device.wait(Until.hasObject(By.pkg(dummy)), 20_000))
        sh("am force-stop $dummy")
        open()
        tapText("Games")
        tap("remove:$dummy")
        find(By.res("add:$dummy"))
        tap("clearsel")
        log("ui games and apps: ok")

        // Leave changes behind, then undo them all at once.
        val animation = sh("settings get global window_animation_scale")
        tap("freeze:$dummy")
        waitFor("freeze before reset") { suspended() }
        settle()
        tapText("System")
        tap("tweak:anim")
        waitFor("anim before reset") { sh("settings get global window_animation_scale") == "0.5" }
        settle()
        tap("reset")
        expect("Everything restored")
        waitFor("reset") {
            !suspended() && sh("settings get global window_animation_scale") == animation
        }
        log("ui reset: ok")

        tapText("About")
        tapText("Light")
        tapText("Dark")
        tapText("Auto")
        tap("reconnect")
        assertNotNull(device.wait(Until.findObject(By.text("● Ready")), 30_000))
        log("ui about: ok, ${ShizukuShell.detail.value}")
    }

    @Test
    fun aWithUserService() {
        ShizukuShell.skipService = false
        walkthrough()
    }

    @Test
    fun bWithCompatibilityMode() {
        ShizukuShell.skipService = true
        try {
            open()
            tapText("About")
            tap("reconnect")
            waitFor("compatibility mode") {
                ShizukuShell.detail.value.contains("compatibility") && ShizukuShell.link.value == Link.READY
            }
            walkthrough()
        } finally {
            ShizukuShell.skipService = false
        }
    }
}
