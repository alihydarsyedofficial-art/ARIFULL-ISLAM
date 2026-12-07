package com.example.security

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.os.Process
import com.example.BuildConfig
import java.io.File
import java.lang.reflect.Proxy
import java.security.MessageDigest

/**
 * Multi-layered Anti-Tamper, Anti-Reverse-Engineering, and Anti-Modding shield
 * for TRICK A4IF TUBE.
 */
object AntiTamperGuard {

    data class IntegrityReport(
        val isCompromised: Boolean,
        val reason: String? = null,
        val certSha256: String = ""
    )

    private val KNOWN_HOOK_CLASSES = arrayOf(
        "bin.mt.apksignaturekillerplus.HookApplication",
        "cc.binmt.signature.PmsHookApplication",
        "cc.binmt.signature.PmsHookBinderInvocationHandler",
        "bin.mt.signature.KillerApplication",
        "np.manager.SignatureKiller",
        "com.swift.sandhook.SandHook",
        "de.robv.android.xposed.XposedBridge",
        "de.robv.android.xposed.XposedHelpers",
        "org.lsposed.lspd.core.Main",
        "com.elderdrivers.riru.edxp.core.Main"
    )

    private val SUSPICIOUS_MAP_TOKENS = arrayOf(
        "frida",
        "frida-gadget",
        "frida-agent",
        "xposed",
        "lsposed",
        "edxposed",
        "libsubstrate",
        "riru",
        "zygisk",
        "libmtmanager",
        "apksignaturekiller"
    )

    private val KNOWN_MODDING_PACKAGES = arrayOf(
        "bin.mt.plus",
        "bin.mt.plus.canary",
        "com.gmail.heagoo.apkeditor",
        "com.gmail.heagoo.apkeditor.pro",
        "com.gmail.heagoo.apkeditor.parser",
        "ru.maximoff.apktool",
        "com.chelpus.lackypatch",
        "com.dimonvideo.luckypatcher",
        "com.forpda.lp",
        "catch_.me_.if_.you_.can_",
        "org.lsposed.manager",
        "de.robv.android.xposed.installer",
        "com.np.manager"
    )

    fun inspect(
        context: Context,
        strictMode: Boolean = false,
        expectedCertSha256: String? = null
    ): IntegrityReport {
        val certSha = readSigningCertSha256(context)

        if (context.packageName != BuildConfig.APPLICATION_ID) {
            return IntegrityReport(true, "PKG_CLONE_DETECTED", certSha)
        }

        if (hasInjectedHookClasses()) {
            return IntegrityReport(true, "HOOK_CLASS_INJECTED", certSha)
        }

        if (isPackageManagerHooked(context)) {
            return IntegrityReport(true, "PMS_PROXY_HOOKED", certSha)
        }

        if (hasSuspiciousProcMaps()) {
            return IntegrityReport(true, "PROC_MAP_INJECTION", certSha)
        }

        val enforceHardChecks = !BuildConfig.DEBUG || strictMode
        if (enforceHardChecks) {
            val isDebuggableFlag =
                (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (!BuildConfig.DEBUG && isDebuggableFlag) {
                return IntegrityReport(true, "RELEASE_DEBUGGABLE_TAMPER", certSha)
            }

            if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
                return IntegrityReport(true, "DEBUGGER_ATTACHED", certSha)
            }

            if (isTracedByPtrace()) {
                return IntegrityReport(true, "PTRACE_TRACER_DETECTED", certSha)
            }

            if (certSha.isBlank()) {
                return IntegrityReport(true, "MISSING_APK_SIGNATURE", certSha)
            }

            val pinned = expectedCertSha256?.trim()?.lowercase().orEmpty()
            if (pinned.length == 64 && certSha.lowercase() != pinned) {
                return IntegrityReport(true, "SIGNATURE_MISMATCH", certSha)
            }

            if (hasInstalledModdingTools(context)) {
                return IntegrityReport(true, "MODDING_TOOL_ENVIRONMENT", certSha)
            }
        }

        return IntegrityReport(false, null, certSha)
    }

    fun enforceIntegrity(
        activity: Activity,
        strictMode: Boolean = false,
        expectedCertSha256: String? = null
    ) {
        val report =
            inspect(activity, strictMode = strictMode, expectedCertSha256 = expectedCertSha256)
        if (report.isCompromised) {
            terminateTamperedProcess(activity, report.reason ?: "INTEGRITY_VIOLATION")
        }
    }

    fun readSigningCertSha256(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info =
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: return ""
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                ).signatures
            } ?: return ""

            val firstSig = signatures.firstOrNull()?.toByteArray() ?: return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(firstSig)
            digest.joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    private fun hasInjectedHookClasses(): Boolean {
        val loader = AntiTamperGuard::class.java.classLoader
        for (className in KNOWN_HOOK_CLASSES) {
            val found = runCatching {
                Class.forName(className, false, loader)
                true
            }.getOrDefault(false)
            if (found) return true
        }
        val stack = Thread.currentThread().stackTrace
        for (frame in stack) {
            val cls = frame.className.lowercase()
            if (
                cls.contains("xposed") ||
                cls.contains("lsposed") ||
                cls.contains("substrate") ||
                cls.contains("binmt") ||
                cls.contains("bin.mt")
            ) {
                return true
            }
        }
        return false
    }

    private fun isPackageManagerHooked(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Proxy.isProxyClass(pm.javaClass)) return true
            val pmClassName = pm.javaClass.name
            if (
                pmClassName.contains("Hook", ignoreCase = true) ||
                pmClassName.contains("Proxy", ignoreCase = true)
            ) {
                return true
            }
            val mPmField = runCatching { pm.javaClass.getDeclaredField("mPM") }.getOrNull()
            if (mPmField != null) {
                mPmField.isAccessible = true
                val mPm = mPmField.get(pm)
                if (mPm != null && Proxy.isProxyClass(mPm.javaClass)) {
                    return true
                }
            }
            false
        }.getOrDefault(false)
    }

    private fun hasSuspiciousProcMaps(): Boolean {
        return runCatching {
            val mapsFile = File("/proc/self/maps")
            if (!mapsFile.canRead()) return false
            mapsFile.useLines { lines ->
                lines.any { rawLine ->
                    val lower = rawLine.lowercase()
                    SUSPICIOUS_MAP_TOKENS.any { token -> lower.contains(token) }
                }
            }
        }.getOrDefault(false)
    }

    private fun isTracedByPtrace(): Boolean {
        return runCatching {
            val statusFile = File("/proc/self/status")
            if (!statusFile.canRead()) return false
            statusFile.useLines { lines ->
                val tracerLine = lines.firstOrNull { it.startsWith("TracerPid:") }
                    ?: return@useLines false
                val pid = tracerLine.substringAfter(":").trim().toIntOrNull() ?: 0
                pid > 0
            }
        }.getOrDefault(false)
    }

    private fun hasInstalledModdingTools(context: Context): Boolean {
        val pm = context.packageManager
        for (pkg in KNOWN_MODDING_PACKAGES) {
            val installed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            }.getOrDefault(false)
            if (installed) return true
        }
        return false
    }

    private fun terminateTamperedProcess(activity: Activity, reason: String): Nothing {
        runCatching { activity.finishAffinity() }
        runCatching { Process.killProcess(Process.myPid()) }
        runCatching { Runtime.getRuntime().halt(1) }
        throw SecurityException("Integrity guard terminated session: $reason")
    }
}
