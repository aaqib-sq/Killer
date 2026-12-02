package dev.killer.engine

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

/**
 * Slice 12 — Shizuku fast close, app side.
 *
 * The engine talks only to [ShizukuForceStopper], never to the Shizuku API
 * directly, so the decision logic (fast path first, verify, fall back) is
 * unit-testable with a fake. The real implementation binds
 * [ShizukuKillerService] as a Shizuku user service: one bind per close run,
 * one AIDL call per app, unbind at the end of the run.
 *
 * Fail-closed by construction (rules R1, R7): every Shizuku call is guarded
 * by `pingBinder()` + permission + try/catch, and any failure returns false
 * so the engine falls back to the Settings path instead of stalling or
 * crashing. `Shizuku.newProcess()` is deliberately NOT used: it is
 * deprecated and its text-over-binder transport is unreliable (Shizuku-API
 * 13.1.1 changelog); UserService is the supported replacement.
 */
interface ShizukuForceStopper {
    /** True only when Shizuku is running and this app is granted. Never throws. */
    val isAvailable: Boolean

    /** Bind the privileged user service. False = fast path unavailable; the engine falls back. Never throws. */
    suspend fun bind(): Boolean

    /** Force-stop one package via the bound service. False = call failed; the engine falls back. Never throws. */
    fun forceStop(packageName: String): Boolean

    /** Unbind and kill the remote service process. Never throws. */
    fun unbind()
}

/** What the Permissions screen shows for the Shizuku card. No "installed" state: `pingBinder()` alone decides whether Shizuku is usable, so no package name is ever guessed. */
enum class ShizukuStatus { NotRunning, NeedsPermission, Ready }

/** Shizuku's own package, only used to open the Shizuku app from the Permissions card. Null-safe: when it is absent the card falls back to a toast. */
const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

/** Request code for [Shizuku.requestPermission]; the result arrives via `OnRequestPermissionResultListener`. */
const val SHIZUKU_REQUEST_CODE = 1001

/** Current Shizuku state for the UI. Never throws. */
fun shizukuStatus(): ShizukuStatus {
    return try {
        if (Shizuku.isPreV11() || !Shizuku.pingBinder()) return ShizukuStatus.NotRunning
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            ShizukuStatus.NeedsPermission
        } else {
            ShizukuStatus.Ready
        }
    } catch (_: Exception) {
        ShizukuStatus.NotRunning
    }
}

class ShizukuForceStopperImpl(context: Context) : ShizukuForceStopper {

    private val args = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, ShizukuKillerService::class.java.name),
    )
        // Default is daemon(true): the service would outlive the app. A close
        // run is short-lived — bind, close, unbind, done.
        .daemon(false)
        // MANDATORY: `forAdd()` throws NPE without a process name suffix.
        .processNameSuffix("killer")
        .version(ShizukuKillerService.CONTRACT_VERSION)
        .tag("killer-shizuku")

    @Volatile
    private var service: IShizukuKillerService? = null

    private var connection: ServiceConnection? = null

    override val isAvailable: Boolean
        get() = shizukuStatus() == ShizukuStatus.Ready

    override suspend fun bind(): Boolean {
        if (!isAvailable) return false
        if (service != null) return true
        return withTimeoutOrNull(BIND_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        val svc = binder?.let { IShizukuKillerService.Stub.asInterface(it) }
                        if (svc == null) {
                            if (cont.isActive) cont.resume(false)
                            return
                        }
                        // Late connect after the bind timed out: refuse the
                        // service instead of leaking a bound connection.
                        if (!cont.isActive) {
                            try {
                                Shizuku.unbindUserService(args, this, true)
                            } catch (_: Exception) {
                            }
                            return
                        }
                        try {
                            if (svc.contractVersion != ShizukuKillerService.CONTRACT_VERSION) {
                                Log.d("Killer", "Shizuku: stale user service version, refusing")
                                try {
                                    Shizuku.unbindUserService(args, this, true)
                                } catch (_: Exception) {
                                }
                                if (cont.isActive) cont.resume(false)
                                return
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(false)
                            return
                        }
                        service = svc
                        connection = this
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        // Binder died mid-run (R7): the engine sees the next
                        // forceStop() return false and falls back to Settings.
                        service = null
                        if (cont.isActive) cont.resume(false)
                    }
                }
                try {
                    Shizuku.bindUserService(args, conn)
                } catch (e: Exception) {
                    Log.d("Killer", "Shizuku: bind failed: $e")
                    if (cont.isActive) cont.resume(false)
                }
                cont.invokeOnCancellation {
                    try {
                        Shizuku.unbindUserService(args, conn, true)
                    } catch (_: Exception) {
                    }
                }
            }
        } ?: false
    }

    override fun forceStop(packageName: String): Boolean {
        val svc = service ?: return false
        return try {
            svc.forceStopPackage(packageName)
        } catch (_: Exception) {
            // Binder died between calls: fail closed, the engine falls back.
            service = null
            false
        }
    }

    override fun unbind() {
        val conn = connection ?: return
        connection = null
        service = null
        try {
            Shizuku.unbindUserService(args, conn, true)
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val BIND_TIMEOUT_MS = 3000L
    }
}
