package com.biaruuu.biartube

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.biaruuu.biartube.core.Runner
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class Link { NOT_RUNNING, NEEDS_PERMISSION, CONNECTING, READY, FAILED }

/**
 * Runs commands through Shizuku. The preferred path is a Shizuku "user service". Some phones
 * never start it, so after a short wait commands go through a Shizuku remote process instead.
 */
object ShizukuShell : Runner {
    private const val TAG = "BiartubeShizuku"
    private const val REQUEST = 7
    private const val SERVICE_WAIT_MS = 6_000L
    private const val MAX_OUTPUT = 100_000

    private val _link = MutableStateFlow(Link.NOT_RUNNING)
    val link = _link.asStateFlow()

    /** How commands currently run, or why they cannot. Shown on the About screen. */
    private val _detail = MutableStateFlow("Not connected")
    val detail = _detail.asStateFlow()

    @Volatile
    private var shell: IShell? = null

    @Volatile
    private var direct = false
    private var started = false

    /** Lets tests exercise the fallback path on a device where the service works. */
    @Volatile
    var skipService = false

    private val main = Handler(Looper.getMainLooper())
    private val fallback = Runnable { useRemoteProcess() }

    private val args = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
    ).daemon(false).processNameSuffix("shell").version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (!skipService && binder != null && binder.pingBinder()) {
                main.removeCallbacks(fallback)
                shell = IShell.Stub.asInterface(binder)
                direct = false
                ready("Shizuku user service")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shell = null
            main.post { refresh() }
        }
    }

    private fun ready(how: String) {
        Log.i(TAG, "connected: $how")
        _detail.value = how
        _link.value = Link.READY
    }

    private fun lost(state: Link, why: String) {
        main.removeCallbacks(fallback)
        shell = null
        direct = false
        _detail.value = why
        _link.value = state
    }

    @Synchronized
    fun start() {
        if (started) return
        started = true
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener { lost(Link.NOT_RUNNING, "Shizuku stopped") }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
    }

    /** Safe to call often; does nothing while connected or already connecting. */
    fun refresh() {
        try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                lost(Link.NOT_RUNNING, "Shizuku is not running")
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                lost(Link.NEEDS_PERMISSION, "Permission not granted")
                return
            }
        } catch (e: RuntimeException) {
            lost(Link.NOT_RUNNING, e.message ?: "Shizuku is not running")
            return
        }
        if (shell != null || direct) {
            _link.value = Link.READY
            return
        }
        if (_link.value == Link.CONNECTING) return
        _link.value = Link.CONNECTING
        if (skipService) {
            main.post(fallback)
            return
        }
        main.postDelayed(fallback, SERVICE_WAIT_MS)
        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Throwable) {
            Log.w(TAG, "user service failed", e)
            main.removeCallbacks(fallback)
            main.post(fallback)
        }
    }

    /** Drops the current connection and connects again. */
    fun reconnect() {
        runCatching { Shizuku.unbindUserService(args, connection, true) }
        lost(Link.NOT_RUNNING, "Reconnecting")
        refresh()
    }

    private fun useRemoteProcess() {
        if (shell != null) return
        thread(name = "shizuku-fallback") {
            val probe = remote(arrayOf("id", "-u"), 10)
            main.post {
                if (shell != null) return@post
                if (probe.ok()) {
                    direct = true
                    ready("Shizuku remote process (compatibility mode)")
                } else {
                    Log.w(TAG, "remote process failed: ${probe.out}")
                    lost(Link.FAILED, probe.out.ifEmpty { "Shizuku did not run a test command" })
                }
            }
        }
    }

    fun requestPermission() {
        if (Shizuku.pingBinder()) Shizuku.requestPermission(REQUEST)
    }

    /** Shizuku keeps this method private, hence reflection. The library version is pinned. */
    private val newProcess by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        ).apply { isAccessible = true }
    }

    private fun remote(argv: Array<String>, seconds: Long): Runner.Result = try {
        // "$@" passes the arguments through untouched while merging stderr into stdout.
        val command = arrayOf("sh", "-c", "exec \"$@\" 2>&1", "sh", *argv)
        val process = newProcess.invoke(null, command, null, null) as Process
        val output = ByteArrayOutputStream()
        val reader = thread {
            runCatching {
                val buffer = ByteArray(4096)
                process.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        if (output.size() < MAX_OUTPUT) output.write(buffer, 0, n)
                    }
                }
            }
        }
        reader.join(TimeUnit.SECONDS.toMillis(seconds))
        if (reader.isAlive) {
            process.destroy()
            Runner.Result(-1, "Command timed out")
        } else {
            val code = process.waitFor()
            process.destroy()
            Runner.Result(code, output.toString("UTF-8"))
        }
    } catch (e: Exception) {
        Runner.Result(-1, (e.cause ?: e).message ?: "Shizuku call failed")
    }

    /** Blocking; call from a background thread. */
    override fun run(vararg argv: String): Runner.Result {
        val service = shell
        if (service == null) {
            return if (direct) remote(arrayOf(*argv), 60)
            else Runner.Result(-1, "Shizuku is not connected")
        }
        return try {
            val reply = service.exec(arrayOf(*argv))
            Runner.Result(
                reply.substringBefore('\n').toIntOrNull() ?: -1,
                reply.substringAfter('\n', "")
            )
        } catch (e: Exception) {
            Runner.Result(-1, e.message ?: "Shizuku call failed")
        }
    }
}
