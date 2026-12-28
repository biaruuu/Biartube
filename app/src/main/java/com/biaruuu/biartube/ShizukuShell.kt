package com.biaruuu.biartube

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.biaruuu.biartube.core.Runner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class Link { NOT_RUNNING, NEEDS_PERMISSION, CONNECTING, READY }

object ShizukuShell : Runner {
    private const val REQUEST = 7

    private val _link = MutableStateFlow(Link.NOT_RUNNING)
    val link = _link.asStateFlow()

    @Volatile
    private var shell: IShell? = null
    private var started = false

    private val args = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
    ).daemon(false).processNameSuffix("shell").version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                shell = IShell.Stub.asInterface(binder)
                _link.value = Link.READY
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shell = null
            refresh()
        }
    }

    @Synchronized
    fun start() {
        if (started) return
        started = true
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener {
            shell = null
            _link.value = Link.NOT_RUNNING
        }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
    }

    fun refresh() {
        if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
            _link.value = Link.NOT_RUNNING
            return
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            _link.value = Link.NEEDS_PERMISSION
            return
        }
        if (shell == null) {
            _link.value = Link.CONNECTING
            runCatching { Shizuku.bindUserService(args, connection) }
                .onFailure { _link.value = Link.NOT_RUNNING }
        } else {
            _link.value = Link.READY
        }
    }

    fun requestPermission() {
        if (Shizuku.pingBinder()) Shizuku.requestPermission(REQUEST)
    }

    /** Blocking; call from a background thread. */
    override fun run(vararg argv: String): Runner.Result {
        val service = shell ?: return Runner.Result(-1, "Shizuku is not connected")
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
