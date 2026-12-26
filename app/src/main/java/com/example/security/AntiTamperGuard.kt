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

    @Volatile
    private var cachedApkArtifactResult: Pair<String, Boolean>? = null

    private val SUSPICIOUS_MAP_TOKENS = arrayOf(
        "frida-gadget",
        "frida-agent",
        "libfrida",
        "gum-js-loop",
        "linjector.so",
        "libxposed",
        "xposedbridge",
        "liblsposed",
        "libedxposed",
        "libsubstrate",
        "libsandhook",
        "libwhale",
        "libpine",
        "libepic",
        "libmtmanager",
        "mt_hook",
        "npmanager",
        "apksignaturekiller",
        "libsignaturekiller"
    )

    private val HOOK_CLASS_INDICATORS = arrayOf(
        "bin.mt",
        "binmt",
        "np.manager",
        "npmanager",
        "xposed",
        "lsposed",
        "edxposed",
        "sandhook",
        "signaturekiller",
        "pmshook",
        "luckypatch",
        "chelpus"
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
        val certSha = runCatching { readSigningCertSha256(context) }.getOrDefault("")
        val injectedClass = runCatching { hasInjectedHookClasses() }.getOrDefault(false)
        val hookAppClass = runCatching { hasHookApplicationClass(context) }.getOrDefault(false)
        val pmHooked = runCatching { isPackageManagerHooked(context) }.getOrDefault(false)
        val sigKillerArtifact = runCatching { hasSignatureKillerApkArtifact(context) }.getOrDefault(false)
        val hookInjected = injectedClass || hookAppClass || pmHooked || sigKillerArtifact
        val mapInjection = runCatching { hasSuspiciousProcMaps() }.getOrDefault(false)
        val fridaListening = runCatching { isFridaPortOpen() }.getOrDefault(false)
        val procAnomaly = mapInjection || fridaListening
        val debugger = runCatching {
            Debug.isDebuggerConnected() || Debug.waitingForDebugger() || isTracedByPtrace()
        }.getOrDefault(false)
        val moddingEnvDetected = runCatching { hasInstalledModdingTools(context) }.getOrDefault(false)

        if (context.packageName != BuildConfig.APPLICATION_ID) {
            return IntegrityReport(
                isCompromised = true,
                reason = "PKG_CLONE_DETECTED",
                certSha256 = certSha,
                moddingDetected = moddingEnvDetected,
                hookDetected = hookInjected,
                procMapAnomaly = procAnomaly,
                debuggerAttached = debugger
            )
        }

        if (injectedClass || hookAppClass) {
            return IntegrityReport(
                true,
                "HOOK_CLASS_INJECTED",
                certSha,
                moddingDetected = moddingEnvDetected,
                hookDetected = true,
                procMapAnomaly = procAnomaly,
                debuggerAttached = debugger
            )
        }

        if (sigKillerArtifact) {
            return IntegrityReport(
                true,
                "SIGNATURE_KILLER_ARTIFACT",
                certSha,
                moddingDetected = moddingEnvDetected,
                hookDetected = true,
                procMapAnomaly = procAnomaly,
                debuggerAttached = debugger
            )
        }

        if (pmHooked) {
            return IntegrityReport(
                true,
                "PMS_PROXY_HOOKED",
                certSha,
                moddingDetected = moddingEnvDetected,
                hookDetected = true,
                procMapAnomaly = procAnomaly,
                debuggerAttached = debugger
            )
        }

        if (mapInjection) {
            return IntegrityReport(
                true,
                "PROC_MAP_INJECTION",
                certSha,
                moddingDetected = moddingEnvDetected,
                hookDetected = hookInjected,
                procMapAnomaly = true,
                debuggerAttached = debugger
            )
        }

        if (fridaListening) {
            return IntegrityReport(
                true,
                "FRIDA_PORT_DETECTED",
                certSha,
                moddingDetected = moddingEnvDetected,
                hookDetected = hookInjected,
                procMapAnomaly = true,
                debuggerAttached = debugger
            )
        }

        val enforceHardChecks = !BuildConfig.DEBUG || strictMode
        if (enforceHardChecks) {
            val isDebuggableFlag =
                (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (!BuildConfig.DEBUG && isDebuggableFlag) {
                return IntegrityReport(true, "RELEASE_DEBUGGABLE_TAMPER", certSha, moddingDetected = moddingEnvDetected, debuggerAttached = true)
            }

            if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
                return IntegrityReport(true, "DEBUGGER_ATTACHED", certSha, moddingDetected = moddingEnvDetected, debuggerAttached = true)
            }

            if (strictMode && isTracedByPtrace()) {
                return IntegrityReport(true, "PTRACE_TRACER_DETECTED", certSha, moddingDetected = moddingEnvDetected, debuggerAttached = true)
            }

            val pinned = expectedCertSha256?.trim()?.lowercase().orEmpty()
            if (pinned.length == 64) {
                if (certSha.isBlank()) {
                    return IntegrityReport(true, "MISSING_APK_SIGNATURE", certSha, moddingDetected = moddingEnvDetected)
                }
                if (certSha.lowercase() != pinned) {
                    return IntegrityReport(true, "SIGNATURE_MISMATCH", certSha, moddingDetected = moddingEnvDetected)
                }
            }

            // Only hard-stop for merely having utility/analysis apps installed when Admin explicitly enables strictMode.
            // On regular devices, record moddingDetected for telemetry so clean phones never get silently closed.
            if (strictMode && moddingEnvDetected) {
                return IntegrityReport(true, "MODDING_TOOL_ENVIRONMENT", certSha, moddingDetected = true)
            }
        }

        return IntegrityReport(
            isCompromised = false,
            reason = null,
            certSha256 = certSha,
            moddingDetected = moddingEnvDetected,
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
        val appContext = activity.applicationContext ?: return
        Thread {
            val report = runCatching {
                inspect(appContext, strictMode = strictMode, expectedCertSha256 = expectedCertSha256)
            }.getOrNull() ?: return@Thread
            if (report.isCompromised && (!BuildConfig.DEBUG || strictMode)) {
                activity.runOnUiThread {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        terminateTamperedProcess(activity, report.reason ?: "INTEGRITY_VIOLATION")
                    }
                }
            }
        }.start()
    }

    /**
     * Sends non-blocking integrity telemetry to the backend verification endpoint
     * (`/api/yt?action=integrity_verify`). Runs inspection off the UI thread so cold
     * startup never stalls or triggers ANR on budget phones.
     */
    fun verifyIntegrityWithBackendAsync(
        activity: Activity,
        apiBaseUrl: String,
        strictMode: Boolean = false,
        expectedCertSha256: String? = null
    ) {
        val cleanBase = apiBaseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://")) return
        val appContext = activity.applicationContext ?: return
        Thread {
            runCatching {
                val report = inspect(appContext, strictMode = strictMode, expectedCertSha256 = expectedCertSha256)
                if (report.isCompromised && (!BuildConfig.DEBUG || strictMode)) {
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            terminateTamperedProcess(activity, report.reason ?: "INTEGRITY_VIOLATION")
                        }
                    }
                    return@runCatching
                }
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
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                terminateTamperedProcess(activity, reason)
                            }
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
                cls.startsWith("de.robv.android.xposed.") ||
                cls.startsWith("org.lsposed.") ||
                cls.startsWith("com.saurik.substrate.") ||
                cls.startsWith("cc.binmt.") ||
                cls.startsWith("bin.mt.") ||
                cls.startsWith("np.manager.") ||
                cls.startsWith("com.swift.sandhook.")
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
            val cacheKey = "$apkPath|${file.length()}|${file.lastModified()}"
            cachedApkArtifactResult?.let { (key, value) ->
                if (key == cacheKey) return value
            }
            val found = ZipFile(file).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (SIGNATURE_KILLER_ENTRIES.any { marker -> name.contains(marker, ignoreCase = true) }) {
                        return@use true
                    }
                }
                false
            }
            cachedApkArtifactResult = cacheKey to found
            found
        }.getOrDefault(false)
    }

    private fun isPackageManagerHooked(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            val pmClassName = pm.javaClass.name.lowercase()
            // Avoid false-positives on OEM ROM / Dual-App / Work-Profile wrappers whose class name merely includes "Proxy".
            if (HOOK_CLASS_INDICATORS.any { token -> pmClassName.contains(token) }) {
                return true
            }
            if (Proxy.isProxyClass(pm.javaClass)) {
                val handler = runCatching { Proxy.getInvocationHandler(pm) }.getOrNull()
                val handlerName = handler?.javaClass?.name.orEmpty().lowercase()
                if (HOOK_CLASS_INDICATORS.any { token -> handlerName.contains(token) }) {
                    return true
                }
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                val mPmField = runCatching { pm.javaClass.getDeclaredField("mPM") }.getOrNull()
                if (mPmField != null) {
                    mPmField.isAccessible = true
                    val mPm = mPmField.get(pm)
                    if (mPm != null) {
                        val innerName = mPm.javaClass.name.lowercase()
                        if (HOOK_CLASS_INDICATORS.any { token -> innerName.contains(token) }) {
                            return true
                        }
                        if (Proxy.isProxyClass(mPm.javaClass)) {
                            val handler = runCatching { Proxy.getInvocationHandler(mPm) }.getOrNull()
                            val handlerName = handler?.javaClass?.name.orEmpty().lowercase()
                            if (HOOK_CLASS_INDICATORS.any { token -> handlerName.contains(token) }) {
                                return true
                            }
                        }
                    }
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
                    val pathPart = rawLine.trim().substringAfterLast(' ', "").lowercase()
                    if (pathPart.isEmpty() || !pathPart.contains('/')) return@any false
                    val fileName = pathPart.substringAfterLast('/')
                    SUSPICIOUS_MAP_TOKENS.any { token -> fileName.contains(token) }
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
                    lines.drop(1).any { line ->
                        val parts = line.trim().split(Regex("\\s+"))
                        if (parts.size < 4) return@any false
                        val localAddr = parts[1].uppercase()
                        val state = parts[3].uppercase()
                        // Check only LISTENING (0A) sockets bound to Frida default ports
                        state == "0A" && FRIDA_DEFAULT_HEX_PORTS.any { portHex -> localAddr.endsWith(portHex) }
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

    private fun terminateTamperedProcess(activity: Activity, reason: String) {
        val appContext = activity.applicationContext
        Thread {
            runCatching {
                com.example.firebase.ActivationRepository.reportTamperAlertSync(
                    context = appContext,
                    reason = reason,
                    detail = "AntiTamperGuard halted compromised execution on ${Build.MODEL.orEmpty()}",
                    maxWaitMs = 900L
                )
            }
        }.start()
        runCatching { wipeSensitiveRuntimeState(appContext) }
        runCatching { activity.finishAffinity() }
        runCatching { Process.killProcess(Process.myPid()) }
        runCatching { Runtime.getRuntime().halt(1) }
    }
}

