package com.example.security

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.os.Process
import com.example.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Proxy
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * Multi-layered Anti-Tamper, Anti-Reverse-Engineering, and Anti-Modding shield
 * for TRICK A4IF TUBE.
 *
 * Includes local runtime checks (MT Manager, NP Manager, APK Editor, Lucky Patcher,
 * Xposed/LSPosed, Frida memory maps & ports, SignatureKiller APK artifacts, PMS hooks,
 * debugger/ptrace detection) plus optional asynchronous backend AI-assisted integrity
 * verification (`/api/yt?action=integrity_verify`).
 */
object AntiTamperGuard {

    data class IntegrityReport(
        val isCompromised: Boolean,
        val reason: String? = null,
        val certSha256: String = "",
        val moddingDetected: Boolean = false,
        val hookDetected: Boolean = false,
        val debuggerAttached: Boolean = false,
        val procMapAnomaly: Boolean = false
    )

    private val verifyHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .build()
    }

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
        "libfrida",
        "gum-js-loop",
        "linjector",
        "xposed",
        "lsposed",
        "edxposed",
        "libxposed",
        "libsubstrate",
        "libsandhook",
        "libwhale",
        "libpine",
        "libepic",
        "riru",
        "zygisk",
        "libmtmanager",
        "mt_hook",
        "npmanager",
        "apksignaturekiller"
    )

    private val FRIDA_DEFAULT_HEX_PORTS = arrayOf(":69A2", ":69A3") // 27042, 27043

    private val SIGNATURE_KILLER_ENTRIES = arrayOf(
        "assets/SignatureKiller",
        "libSignatureKiller.so",
        "assets/mt_",
        "res/raw/mt_"
    )

    private val KNOWN_MODDING_PACKAGES = arrayOf(
        "bin.mt.plus",
        "bin.mt.plus.canary",
        "bin.mt.termex",
        "com.gmail.heagoo.apkeditor",
        "com.gmail.heagoo.apkeditor.pro",
        "com.gmail.heagoo.apkeditor.parser",
        "ru.maximoff.apktool",
        "com.chelpus.lackypatch",
        "com.dimonvideo.luckypatcher",
        "com.forpda.lp",
        "ru.aaaaaxcb.installer",
        "catch_.me_.if_.you_.can_",
        "org.lsposed.manager",
        "io.github.lsposed.manager",
        "de.robv.android.xposed.installer",
        "me.weishu.exp",
        "com.np.manager",
        "player.normal.np",
        "com.reqable.android",
        "com.guoshi.httpcanary",
        "com.guoshi.httpcanary.premium",
        "app.greyshirts.sslcapture"
    )

    fun inspect(
        context: Context,
        strictMode: Boolean = false,
        expectedCertSha256: String? = null
    ): IntegrityReport {
        val certSha = readSigningCertSha256(context)
        val hookInjected = hasInjectedHookClasses() ||
            hasHookApplicationClass(context) ||
            isPackageManagerHooked(context) ||
            hasSignatureKillerApkArtifact(context)
        val procAnomaly = hasSuspiciousProcMaps() || isFridaPortOpen()
        val debugger = Debug.isDebuggerConnected() || Debug.waitingForDebugger() || isTracedByPtrace()

        if (context.packageName != BuildConfig.APPLICATION_ID) {
            return IntegrityReport(
                isCompromised = true,
                reason = "PKG_CLONE_DETECTED",
                certSha256 = certSha,
                hookDetected = hookInjected,
                procMapAnomaly = procAnomaly,
                debuggerAttached = debugger
            )
        }

        if (hasInjectedHookClasses() || hasHookApplicationClass(context)) {
            return IntegrityReport(true, "HOOK_CLASS_INJECTED", certSha, hookDetected = true, procMapAnomaly = procAnomaly, debuggerAttached = debugger)
        }

        if (hasSignatureKillerApkArtifact(context)) {
            return IntegrityReport(true, "SIGNATURE_KILLER_ARTIFACT", certSha, hookDetected = true, procMapAnomaly = procAnomaly, debuggerAttached = debugger)
        }

        if (isPackageManagerHooked(context)) {
            return IntegrityReport(true, "PMS_PROXY_HOOKED", certSha, hookDetected = true, procMapAnomaly = procAnomaly, debuggerAttached = debugger)
        }

        if (hasSuspiciousProcMaps()) {
            return IntegrityReport(true, "PROC_MAP_INJECTION", certSha, hookDetected = hookInjected, procMapAnomaly = true, debuggerAttached = debugger)
        }

        if (isFridaPortOpen()) {
            return IntegrityReport(true, "FRIDA_PORT_DETECTED", certSha, hookDetected = hookInjected, procMapAnomaly = true, debuggerAttached = debugger)
        }

        val enforceHardChecks = !BuildConfig.DEBUG || strictMode
        if (enforceHardChecks) {
            val isDebuggableFlag =
                (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (!BuildConfig.DEBUG && isDebuggableFlag) {
                return IntegrityReport(true, "RELEASE_DEBUGGABLE_TAMPER", certSha, debuggerAttached = true)
            }

            if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
                return IntegrityReport(true, "DEBUGGER_ATTACHED", certSha, debuggerAttached = true)
            }

            if (isTracedByPtrace()) {
                return IntegrityReport(true, "PTRACE_TRACER_DETECTED", certSha, debuggerAttached = true)
            }

            if (certSha.isBlank()) {
                return IntegrityReport(true, "MISSING_APK_SIGNATURE", certSha)
            }

            val pinned = expectedCertSha256?.trim()?.lowercase().orEmpty()
            if (pinned.length == 64 && certSha.lowercase() != pinned) {
                return IntegrityReport(true, "SIGNATURE_MISMATCH", certSha)
            }

            if (hasInstalledModdingTools(context)) {
                return IntegrityReport(true, "MODDING_TOOL_ENVIRONMENT", certSha, moddingDetected = true)
            }
        }

        return IntegrityReport(
            isCompromised = false,
            reason = null,
            certSha256 = certSha,
            moddingDetected = false,
            hookDetected = false,
            debuggerAttached = debugger,
            procMapAnomaly = false
        )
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

    /**
     * Sends non-blocking integrity telemetry to the backend AI-assisted verification endpoint
     * (`/api/yt?action=integrity_verify`). Never blocks UI startup; if the backend returns
     * `action == "CRASH_LOCK"` (only enforced for release or strict mode), terminates the session.
     */
    fun verifyIntegrityWithBackendAsync(
        activity: Activity,
        apiBaseUrl: String,
        strictMode: Boolean = false,
        expectedCertSha256: String? = null
    ) {
        val cleanBase = apiBaseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://")) return
        val appContext = activity.applicationContext
        val report = inspect(appContext, strictMode = strictMode, expectedCertSha256 = expectedCertSha256)
        if (report.isCompromised && (!BuildConfig.DEBUG || strictMode)) {
            terminateTamperedProcess(activity, report.reason ?: "INTEGRITY_VIOLATION")
        }
        Thread {
            runCatching {
                val payload = JSONObject().apply {
                    put("pkg", appContext.packageName)
                    put("certSha256", report.certSha256)
                    put("reason", report.reason ?: "")
                    put("moddingDetected", report.moddingDetected)
                    put("hookDetected", report.hookDetected)
                    put("debuggerAttached", report.debuggerAttached && (!BuildConfig.DEBUG || strictMode))
                    put("procMapAnomaly", report.procMapAnomaly)
                    put("platform", "android")
                    put("appVersion", BuildConfig.VERSION_NAME)
                    put("debugBuild", BuildConfig.DEBUG)
                    put("useAiRiskCheck", report.isCompromised || report.hookDetected || report.moddingDetected || report.procMapAnomaly)
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url("$cleanBase/api/yt?action=integrity_verify")
                    .post(body)
                    .build()
                verifyHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val text = resp.body?.string().orEmpty()
                    if (text.isBlank()) return@use
                    val json = JSONObject(text)
                    val action = json.optString("action", "ALLOW").uppercase()
                    if (action == "CRASH_LOCK" && (!BuildConfig.DEBUG || strictMode)) {
                        val reason = json.optString("verdict", "BACKEND_INTEGRITY_BLOCK")
                        activity.runOnUiThread {
                            terminateTamperedProcess(activity, reason)
                        }
                    }
                }
            }
        }.start()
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
                cls.contains("bin.mt") ||
                cls.contains("np.manager") ||
                cls.contains("sandhook")
            ) {
                return true
            }
        }
        return false
    }

    private fun hasHookApplicationClass(context: Context): Boolean {
        val appClass = context.applicationInfo.className.orEmpty().lowercase()
        if (appClass.isBlank()) return false
        return appClass.contains("hookapplication") ||
            appClass.contains("killerapplication") ||
            appClass.contains("pmshook") ||
            appClass.contains("signaturekiller") ||
            appClass.contains("binmt") ||
            appClass.contains("np.manager")
    }

    private fun hasSignatureKillerApkArtifact(context: Context): Boolean {
        return runCatching {
            val apkPath = context.applicationInfo.sourceDir ?: return false
            val file = File(apkPath)
            if (!file.exists() || !file.canRead()) return false
            ZipFile(file).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (SIGNATURE_KILLER_ENTRIES.any { marker -> name.contains(marker, ignoreCase = true) }) {
                        return@use true
                    }
                }
                false
            }
        }.getOrDefault(false)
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

    private fun isFridaPortOpen(): Boolean {
        val procFiles = arrayOf("/proc/net/tcp", "/proc/net/tcp6")
        for (path in procFiles) {
            val hit = runCatching {
                val f = File(path)
                if (!f.canRead()) return@runCatching false
                f.useLines { lines ->
                    lines.any { line ->
                        val upper = line.uppercase()
                        FRIDA_DEFAULT_HEX_PORTS.any { portHex -> upper.contains(portHex) }
                    }
                }
            }.getOrDefault(false)
            if (hit) return true
        }
        return false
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

    private fun wipeSensitiveRuntimeState(context: Context) {
        runCatching {
            val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
            if (prefsDir.isDirectory) {
                prefsDir.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".xml")) {
                        val name = file.name.removeSuffix(".xml")
                        runCatching { context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
                    }
                }
            }
        }
    }

    private fun terminateTamperedProcess(activity: Activity, reason: String): Nothing {
        runCatching {
            com.example.firebase.ActivationRepository.reportTamperAlertSync(
                context = activity.applicationContext,
                reason = reason,
                detail = "AntiTamperGuard halted compromised execution on ${Build.MODEL.orEmpty()}",
                maxWaitMs = 1500L
            )
        }
        runCatching { wipeSensitiveRuntimeState(activity.applicationContext) }
        runCatching { activity.finishAffinity() }
        runCatching { Process.killProcess(Process.myPid()) }
        runCatching { Runtime.getRuntime().halt(1) }
        throw SecurityException("Integrity guard terminated session: $reason")
    }
}

