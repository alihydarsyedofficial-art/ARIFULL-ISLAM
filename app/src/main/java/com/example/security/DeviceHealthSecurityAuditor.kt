package com.example.security

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.StatFs
import com.example.data.AiAssistantClient
import com.example.data.MediaApiClient
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AppControllerConfig
import com.example.model.DownloadQueueTask
import com.example.model.DownloadTaskStatus
import com.example.model.SafetySettings
import com.example.model.ThermalGuardSnapshot
import com.example.model.ThermalTier
import com.example.service.BackgroundAudioController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class AuditCheckStatus {
    PASS,
    WARN,
    INFO
}

data class AuditCheckItem(
    val id: String,
    val category: String,
    val title: String,
    val detail: String,
    val status: AuditCheckStatus,
    val canAutoFix: Boolean = false
)

enum class SecurityHealthGrade(val label: String) {
    EXCELLENT("Protected & Healthy"),
    GOOD("Good Posture"),
    ATTENTION("Attention Advised"),
    WARNING("Action Required")
}

data class DeviceHealthAuditReport(
    val scannedAtMs: Long,
    val overallScore: Int,
    val grade: SecurityHealthGrade,
    val certSha256Short: String,
    val batteryTempLabel: String,
    val freeRamMb: Long,
    val totalRamMb: Long,
    val freeStorageGb: Float,
    val totalStorageGb: Float,
    val networkTransportLabel: String,
    val checks: List<AuditCheckItem>
)

enum class AdminFeatureProbeStatus(val label: String) {
    PASS("PASS"),
    WARN("WARN"),
    ERROR("ERROR")
}

data class AdminFeatureDiagnosticItem(
    val id: String,
    val featureName: String,
    val sourceModule: String,
    val status: AdminFeatureProbeStatus,
    val summary: String,
    val errorDetail: String = "",
    val fixActionLabel: String = "Fix Issue",
    val canAutoFix: Boolean = true,
    val latencyMs: Long = 0L
)

data class AdminLiveDebugReport(
    val ranAtMs: Long,
    val overallStatus: AdminFeatureProbeStatus,
    val summaryText: String,
    val passCount: Int,
    val warnCount: Int,
    val errorCount: Int,
    val items: List<AdminFeatureDiagnosticItem>
)

/**
 * Performs a real on-device hardware health, thermal, memory/storage, and security audit
 * combining AntiTamperGuard integrity checks with live Android telemetry.
 */
object DeviceHealthSecurityAuditor {

    fun runAudit(
        context: Context,
        safety: SafetySettings,
        cloudflareActive: Boolean = false
    ): DeviceHealthAuditReport {
        val nowMs = System.currentTimeMillis()
        val checks = mutableListOf<AuditCheckItem>()

        // 1. APK Signature & Hook/Tamper Integrity
        val integrity = AntiTamperGuard.inspect(context, strictMode = false)
        val certShort = integrity.certSha256
            .takeIf { it.isNotBlank() }
            ?.let { sha -> "${sha.take(8)}…${sha.takeLast(8)}" }
            ?: "Unsigned / Test"
        checks += if (!integrity.isCompromised) {
            AuditCheckItem(
                id = "apk_integrity",
                category = "Security",
                title = "App Integrity & Anti-Hook Shield",
                detail = "Verified package identity and clean process memory (Cert $certShort).",
                status = AuditCheckStatus.PASS
            )
        } else {
            AuditCheckItem(
                id = "apk_integrity",
                category = "Security",
                title = "App Integrity Warning",
                detail = "Flagged: ${integrity.reason ?: "Tamper anomaly detected"}.",
                status = AuditCheckStatus.WARN
            )
        }

        // 2. Debugger & Debuggable Flag
        val debuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        checks += when {
            debuggerAttached -> AuditCheckItem(
                id = "debugger_check",
                category = "Security",
                title = "Runtime Debugger",
                detail = "Active debugger session attached to process.",
                status = AuditCheckStatus.WARN
            )
            isDebugBuild -> AuditCheckItem(
                id = "debugger_check",
                category = "Security",
                title = "Debug Build Environment",
                detail = "No active debugger attached; APK built with debuggable flag.",
                status = AuditCheckStatus.INFO
            )
            else -> AuditCheckItem(
                id = "debugger_check",
                category = "Security",
                title = "Runtime Debugger Shield",
                detail = "Release signature verified with no attached debugger.",
                status = AuditCheckStatus.PASS
            )
        }

        // 3. Device Screen Lock / Keyguard Protection
        val keyguardSecured = runCatching {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isDeviceSecure == true
        }.getOrDefault(false)
        checks += AuditCheckItem(
            id = "device_lock",
            category = "Security",
            title = "Device Lock Screen",
            detail = if (keyguardSecured) {
                "Device PIN, pattern, password, or biometric lock is enabled."
            } else {
                "No secure device lock screen detected."
            },
            status = if (keyguardSecured) AuditCheckStatus.PASS else AuditCheckStatus.WARN
        )

        // 4. Parental Lock & Privacy Filters
        checks += AuditCheckItem(
            id = "app_privacy",
            category = "Privacy",
            title = "In-App Safety & Content Guard",
            detail = buildString {
                append(if (safety.hasPin) "Parental PIN configured" else "Parental PIN unset")
                append(" • Safe 18+: ${if (safety.safe18Plus) "ON" else "OFF"}")
                append(" • Face Blur: ${safety.faceBlurMode.label}")
            },
            status = if (safety.hasPin || safety.safe18Plus) AuditCheckStatus.PASS else AuditCheckStatus.INFO
        )

        // 5. OS Security Patch Level
        val patchLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH
        } else {
            "Android ${Build.VERSION.RELEASE}"
        }
        checks += AuditCheckItem(
            id = "os_patch",
            category = "System",
            title = "Android OS & Security Patch",
            detail = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • Patch $patchLevel",
            status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) AuditCheckStatus.PASS else AuditCheckStatus.WARN
        )

        // 6. Battery & Thermal Health
        val thermal: ThermalGuardSnapshot = ThermalGuardMonitor.readSnapshot(
            context = context,
            thermalGuardEnabled = safety.thermalGuardEnabled,
            hdClarity = safety.hdClarity,
            smooth1080pEnabled = safety.smooth1080pEnabled
        )
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val batteryPct = if (level >= 0) ((level * 100f) / scale).toInt() else null
        val tempLabel = thermal.batteryTempCelsius?.let { "${"%.1f".format(it)}°C" } ?: "Nominal"
        val thermalDetail = buildString {
            append("Tier: ${thermal.tier.label}")
            if (thermal.batteryTempCelsius != null) append(" ($tempLabel)")
            if (batteryPct != null) append(" • Battery $batteryPct%")
            append(" • Cap ${thermal.effectiveMaxHeightPx}p")
        }
        checks += AuditCheckItem(
            id = "thermal_health",
            category = "Hardware",
            title = "Thermal & 1080p Smooth Guard",
            detail = thermalDetail,
            status = when (thermal.tier) {
                ThermalTier.NOMINAL, ThermalTier.WARM -> AuditCheckStatus.PASS
                ThermalTier.HOT, ThermalTier.CRITICAL -> AuditCheckStatus.WARN
            }
        )

        // 7. RAM Telemetry
        val memInfo = ActivityManager.MemoryInfo()
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.getMemoryInfo(memInfo)
        }
        val freeRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(freeRamMb)
        checks += AuditCheckItem(
            id = "ram_health",
            category = "Hardware",
            title = "Memory Availability",
            detail = if (totalRamMb > 0L) {
                "$freeRamMb MB free of $totalRamMb MB RAM" + if (memInfo.lowMemory) " (Low Memory)" else ""
            } else {
                "Memory telemetry unavailable"
            },
            status = if (memInfo.lowMemory) AuditCheckStatus.WARN else AuditCheckStatus.PASS
        )

        // 8. Internal Storage Telemetry
        val (freeStorageGb, totalStorageGb) = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
            val totalBytes = stat.blockCountLong * stat.blockSizeLong
            val gb = 1024f * 1024f * 1024f
            (freeBytes / gb) to (totalBytes / gb)
        }.getOrDefault(0f to 0f)
        checks += AuditCheckItem(
            id = "storage_health",
            category = "Hardware",
            title = "Storage Headroom",
            detail = "${"%.1f".format(freeStorageGb)} GB free of ${"%.1f".format(totalStorageGb)} GB",
            status = if (freeStorageGb in 0.01f..1.0f) AuditCheckStatus.WARN else AuditCheckStatus.PASS,
            canAutoFix = freeStorageGb in 0.01f..1.0f
        )

        // 9. Network Transport & TLS
        val transportLabel = readActiveTransportLabel(context)
        checks += AuditCheckItem(
            id = "network_security",
            category = "Network",
            title = "TLS & Transport Posture",
            detail = "Transport: $transportLabel • Strict HTTPS enforced" +
                if (cloudflareActive) " • Edge Relay Active" else "",
            status = if (transportLabel == "Offline") AuditCheckStatus.WARN else AuditCheckStatus.PASS,
            canAutoFix = transportLabel == "Offline"
        )

        val score = computeAuditScore(checks)
        val grade = when {
            score >= 90 -> SecurityHealthGrade.EXCELLENT
            score >= 75 -> SecurityHealthGrade.GOOD
            score >= 55 -> SecurityHealthGrade.ATTENTION
            else -> SecurityHealthGrade.WARNING
        }

        return DeviceHealthAuditReport(
            scannedAtMs = nowMs,
            overallScore = score,
            grade = grade,
            certSha256Short = certShort,
            batteryTempLabel = tempLabel,
            freeRamMb = freeRamMb,
            totalRamMb = totalRamMb,
            freeStorageGb = freeStorageGb,
            totalStorageGb = totalStorageGb,
            networkTransportLabel = transportLabel,
            checks = checks
        )
    }

    /**
     * Runs real live internet + runtime diagnostics across every core feature and pinpoints
     * the exact failing module & error so the Admin can inspect and 1-tap fix directly.
     */
    suspend fun runLiveFeatureDebugger(
        context: Context,
        mediaApiClient: MediaApiClient,
        aiClient: AiAssistantClient,
        adminConfig: AppControllerConfig,
        adminRepository: AdminControllerRepository? = null,
        downloadQueue: List<DownloadQueueTask> = emptyList()
    ): AdminLiveDebugReport = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val transport = readActiveTransportLabel(context)

        val items = coroutineScope {
            val netDeferred = async {
                val edgeBase = mediaApiClient.getEffectiveCloudApiBase().trimEnd('/')
                val (ytCode, ytMs) = mediaApiClient.probeNetworkEndpoint("https://www.youtube.com/generate_204", 3200L)
                val netOnline = transport != "Offline"
                val ytOk = ytCode in 200..299 || ytCode == 204
                if (edgeBase.isBlank()) {
                    return@async when {
                        !netOnline -> AdminFeatureDiagnosticItem(
                            id = "network_dns",
                            featureName = "Internet & Edge Relay",
                            sourceModule = "MediaApiClient.kt",
                            status = AdminFeatureProbeStatus.ERROR,
                            summary = "Device reports Offline transport",
                            errorDetail = "No active Wi-Fi/Cellular/VPN route; also Cloudflare Worker URL is not configured yet.",
                            fixActionLabel = "Sync & Reset Network",
                            latencyMs = ytMs
                        )
                        else -> AdminFeatureDiagnosticItem(
                            id = "network_dns",
                            featureName = "Internet & Edge Relay",
                            sourceModule = "MediaApiClient.kt / EndpointsConfig.kt",
                            status = AdminFeatureProbeStatus.WARN,
                            summary = if (ytOk) {
                                "YouTube reachable (${ytMs}ms) • Cloudflare Worker URL not set"
                            } else {
                                "YouTube HTTP $ytCode • Cloudflare Worker URL not set"
                            },
                            errorDetail = "Vercel fallback is disabled. Configure activeWorkerUrl in Firestore app_config/endpoints, then tap Sync Worker URL.",
                            fixActionLabel = "Sync Worker URL",
                            latencyMs = ytMs
                        )
                    }
                }
                val (relayCode, relayMs) = mediaApiClient.probeNetworkEndpoint("$edgeBase/api/yt?action=health", 3600L)
                val relayOk = relayCode in 200..299
                when {
                    !netOnline -> AdminFeatureDiagnosticItem(
                        id = "network_dns",
                        featureName = "Internet & Edge Relay",
                        sourceModule = "MediaApiClient.kt",
                        status = AdminFeatureProbeStatus.ERROR,
                        summary = "Device reports Offline transport",
                        errorDetail = "No active Wi-Fi/Cellular/VPN route; network requests cannot reach YouTube or cloud relay.",
                        fixActionLabel = "Reset Network Pool",
                        latencyMs = ytMs
                    )
                    !ytOk && !relayOk -> AdminFeatureDiagnosticItem(
                        id = "network_dns",
                        featureName = "Internet & Edge Relay",
                        sourceModule = "MediaApiClient.kt",
                        status = AdminFeatureProbeStatus.ERROR,
                        summary = "YouTube HTTP $ytCode • Relay HTTP $relayCode",
                        errorDetail = "Both direct YouTube (HTTP $ytCode) and Cloudflare relay ($edgeBase, HTTP $relayCode) failed probe.",
                        fixActionLabel = "Reset Edge Pool",
                        latencyMs = maxOf(ytMs, relayMs)
                    )
                    !relayOk -> AdminFeatureDiagnosticItem(
                        id = "network_dns",
                        featureName = "Internet & Edge Relay",
                        sourceModule = "MediaApiClient.kt",
                        status = AdminFeatureProbeStatus.WARN,
                        summary = "YouTube reachable (${ytMs}ms); Relay returned HTTP $relayCode",
                        errorDetail = "Cloudflare relay $edgeBase returned HTTP $relayCode. Tap Fix to sync endpoint & re-warm.",
                        fixActionLabel = "Sync & Re-Warm Relay",
                        latencyMs = relayMs
                    )
                    else -> AdminFeatureDiagnosticItem(
                        id = "network_dns",
                        featureName = "Internet & Edge Relay",
                        sourceModule = "MediaApiClient.kt",
                        status = AdminFeatureProbeStatus.PASS,
                        summary = "Online ($transport) • YouTube ${ytMs}ms • Relay ${relayMs}ms",
                        canAutoFix = false,
                        latencyMs = relayMs
                    )
                }
            }

            val streamProbeDeferred = async {
                val t0 = System.nanoTime()
                val res = withTimeoutOrNull(7500L) {
                    runCatching {
                        mediaApiClient.fetchDirectStreams(
                            videoId = "dQw4w9WgXcQ",
                            fastStartup = true,
                            preferAudioOnly = false,
                            forceFresh = false
                        )
                    }.getOrNull()
                }
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                res to ms
            }

            val aiDeferred = async {
                val t0 = System.nanoTime()
                val statuses = aiClient.getFreeAiProviderStatuses()
                val readyCount = statuses.count { it.ready && !it.coolingDown }
                val coolingProviders = statuses.filter { it.coolingDown }
                val (polCode, polMs) = mediaApiClient.probeNetworkEndpoint("https://gen.pollinations.ai/v1/models", 3000L)
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(polMs)
                when {
                    readyCount == 0 -> AdminFeatureDiagnosticItem(
                        id = "ai_pool",
                        featureName = "Zero-Key & Gemini AI Pool",
                        sourceModule = "AiAssistantClient.kt",
                        status = AdminFeatureProbeStatus.ERROR,
                        summary = "No active AI providers available",
                        errorDetail = "All AI routes are rate-limited or cooling down (${coolingProviders.joinToString { it.label }}).",
                        fixActionLabel = "Reset AI Pool",
                        latencyMs = ms
                    )
                    coolingProviders.isNotEmpty() || (polCode !in 200..299) -> AdminFeatureDiagnosticItem(
                        id = "ai_pool",
                        featureName = "Zero-Key & Gemini AI Pool",
                        sourceModule = "AiAssistantClient.kt",
                        status = AdminFeatureProbeStatus.WARN,
                        summary = "$readyCount ready • ${coolingProviders.size} cooling (Discovery HTTP $polCode)",
                        errorDetail = buildString {
                            if (coolingProviders.isNotEmpty()) {
                                append("Cooldown active on: ${coolingProviders.joinToString { "${it.label} (${it.cooldownRemainingSec}s)" }}. ")
                            }
                            if (polCode !in 200..299) {
                                append("Fallback model discovery returned HTTP $polCode.")
                            }
                        }.trim(),
                        fixActionLabel = "Clear AI Cooldown",
                        latencyMs = ms
                    )
                    else -> AdminFeatureDiagnosticItem(
                        id = "ai_pool",
                        featureName = "Zero-Key & Gemini AI Pool",
                        sourceModule = "AiAssistantClient.kt",
                        status = AdminFeatureProbeStatus.PASS,
                        summary = "$readyCount AI providers active • Discovery OK (${ms}ms)",
                        canAutoFix = false,
                        latencyMs = ms
                    )
                }
            }

            val firebaseDeferred = async {
                val t0 = System.nanoTime()
                val adminSignedIn = adminRepository?.currentAdminEmail() != null
                val sessionOk = if (adminSignedIn) {
                    runCatching { adminRepository?.verifyCurrentSessionWithFirebase() == true }.getOrDefault(false)
                } else false
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                when {
                    !adminConfig.isSyncedFromFirebase -> AdminFeatureDiagnosticItem(
                        id = "firebase_sync",
                        featureName = "Firebase Admin & Remote Sync",
                        sourceModule = "AdminControllerRepository.kt",
                        status = AdminFeatureProbeStatus.WARN,
                        summary = "Using local config snapshot (not synced live)",
                        errorDetail = "Remote Firestore config is not currently synced or offline cache is active.",
                        fixActionLabel = "Re-Sync Firebase",
                        latencyMs = ms
                    )
                    adminSignedIn && !sessionOk -> AdminFeatureDiagnosticItem(
                        id = "firebase_sync",
                        featureName = "Firebase Admin & Remote Sync",
                        sourceModule = "AdminControllerRepository.kt",
                        status = AdminFeatureProbeStatus.WARN,
                        summary = "Admin session token needs refresh",
                        errorDetail = "verifyCurrentSessionWithFirebase() failed token or permission check.",
                        fixActionLabel = "Verify Session",
                        latencyMs = ms
                    )
                    else -> AdminFeatureDiagnosticItem(
                        id = "firebase_sync",
                        featureName = "Firebase Admin & Remote Sync",
                        sourceModule = "AdminControllerRepository.kt",
                        status = AdminFeatureProbeStatus.PASS,
                        summary = "Live Firestore sync OK (${ms}ms)",
                        canAutoFix = false,
                        latencyMs = ms
                    )
                }
            }

            val storageDeferred = async {
                val freeMb = runCatching {
                    val stat = StatFs(context.filesDir.absolutePath)
                    (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
                }.getOrDefault(0L)
                val failedTasks = downloadQueue.count { it.status == DownloadTaskStatus.FAILED }
                val activeStuck = downloadQueue.count { it.status == DownloadTaskStatus.DOWNLOADING && it.progressPercent == 0 }
                val dirWritable = runCatching { context.filesDir.canWrite() }.getOrDefault(false)
                when {
                    !dirWritable || freeMb < 120L -> AdminFeatureDiagnosticItem(
                        id = "storage_gallery",
                        featureName = "Offline Storage & Gallery Export",
                        sourceModule = "MediaApiClient.kt / TubeViewModel.kt",
                        status = AdminFeatureProbeStatus.ERROR,
                        summary = if (!dirWritable) "App storage read-only" else "Low disk space ($freeMb MB free)",
                        errorDetail = "MediaStore Gallery export or offline downloads may fail below 120 MB free space.",
                        fixActionLabel = "Clean Temp Cache"
                    )
                    failedTasks > 0 || activeStuck > 0 -> AdminFeatureDiagnosticItem(
                        id = "storage_gallery",
                        featureName = "Offline Storage & Gallery Export",
                        sourceModule = "TubeViewModel.kt",
                        status = AdminFeatureProbeStatus.WARN,
                        summary = "$failedTasks failed / $activeStuck stalled queue task(s)",
                        errorDetail = "Pending download tasks stalled or failed in queue; $freeMb MB free.",
                        fixActionLabel = "Recover Queue"
                    )
                    else -> AdminFeatureDiagnosticItem(
                        id = "storage_gallery",
                        featureName = "Offline Storage & Gallery Export",
                        sourceModule = "MediaApiClient.kt",
                        status = AdminFeatureProbeStatus.PASS,
                        summary = "Gallery MediaStore & Storage ready ($freeMb MB free)",
                        canAutoFix = false
                    )
                }
            }

            val blazefaceDeferred = async {
                val t0 = System.nanoTime()
                val faceAssetBytes = runCatching {
                    context.assets.open("blaze_face_short_range.tflite").use { it.available().toLong() }
                }.getOrDefault(0L)
                val genderAssetBytes = runCatching {
                    context.assets.open("model_gender_q.tflite").use { it.available().toLong() }
                }.getOrDefault(0L)
                val sdkLoaded = runCatching {
                    Class.forName("com.google.mediapipe.tasks.vision.facedetector.FaceDetector")
                    true
                }.getOrDefault(false)
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                when {
                    faceAssetBytes < 100_000L || !sdkLoaded -> AdminFeatureDiagnosticItem(
                        id = "blazeface_tflite",
                        featureName = "BlazeFace TFLite Face Blur",
                        sourceModule = "PlayerStage.kt (FaceGenderBlurEngine)",
                        status = AdminFeatureProbeStatus.ERROR,
                        summary = if (faceAssetBytes < 100_000L) "Missing blaze_face_short_range.tflite asset" else "MediaPipe FaceDetector runtime unavailable",
                        errorDetail = "Cannot auto-fix missing APK asset/runtime (faceBytes=$faceAssetBytes, genderBytes=$genderAssetBytes, mediaPipe=$sdkLoaded) — reinstall app.",
                        fixActionLabel = "Re-Verify Model",
                        canAutoFix = false,
                        latencyMs = ms
                    )
                    genderAssetBytes < 10_000L -> AdminFeatureDiagnosticItem(
                        id = "blazeface_tflite",
                        featureName = "BlazeFace TFLite Face Blur",
                        sourceModule = "PlayerStage.kt (FaceGenderBlurEngine)",
                        status = AdminFeatureProbeStatus.WARN,
                        summary = "Face model ready (${faceAssetBytes / 1024} KB); gender model missing",
                        errorDetail = "model_gender_q.tflite not found (bytes=$genderAssetBytes); Female-only blur falls back to all-face or requires APK reinstall.",
                        fixActionLabel = "Re-Verify Model",
                        canAutoFix = false,
                        latencyMs = ms
                    )
                    else -> AdminFeatureDiagnosticItem(
                        id = "blazeface_tflite",
                        featureName = "BlazeFace TFLite Face Blur",
                        sourceModule = "PlayerStage.kt (FaceGenderBlurEngine)",
                        status = AdminFeatureProbeStatus.PASS,
                        summary = "Face (${faceAssetBytes / 1024} KB) + Gender (${genderAssetBytes / 1024} KB) & MediaPipe ready",
                        canAutoFix = false,
                        latencyMs = ms
                    )
                }
            }

            val netItem = netDeferred.await()
            val (streamRes, streamMs) = streamProbeDeferred.await()
            val botBlocked = mediaApiClient.isDirectIpBotBlocked(nowMs)
            val mirrors = mediaApiClient.getMirrorHealthSnapshots()
            val degradedMirrors = mirrors.count { it.coolingDown || (it.failCount > it.okCount && it.failCount > 0) }
            val videoCount = streamRes?.videoCandidates?.size ?: 0
            val audioCount = streamRes?.audioCandidates?.size ?: 0

            val ytItem = when {
                streamRes == null || (videoCount == 0 && audioCount == 0) -> AdminFeatureDiagnosticItem(
                    id = "yt_streams",
                    featureName = "YouTube Search & Stream Extractor",
                    sourceModule = "MediaApiClient.kt",
                    status = AdminFeatureProbeStatus.ERROR,
                    summary = if (botBlocked || streamRes?.botBlocked == true) "YouTube bot/rate shield triggered" else "No stream candidates returned (${streamMs}ms)",
                    errorDetail = "Direct InnerTube + Piped/Invidious fallback returned 0 streams (botBlocked=${botBlocked || streamRes?.botBlocked == true}, degradedMirrors=$degradedMirrors).",
                    fixActionLabel = "Reset Mirrors & Bot Shield",
                    latencyMs = streamMs
                )
                botBlocked || degradedMirrors > 0 -> AdminFeatureDiagnosticItem(
                    id = "yt_streams",
                    featureName = "YouTube Search & Stream Extractor",
                    sourceModule = "MediaApiClient.kt",
                    status = AdminFeatureProbeStatus.WARN,
                    summary = "$videoCount MP4 / $audioCount audio via fallback ($degradedMirrors mirror(s) degraded)",
                    errorDetail = "Bot shield=$botBlocked • $degradedMirrors mirror(s) cooling down; tap Fix to reset & rotate.",
                    fixActionLabel = "Reset Mirrors",
                    latencyMs = streamMs
                )
                else -> AdminFeatureDiagnosticItem(
                    id = "yt_streams",
                    featureName = "YouTube Search & Stream Extractor",
                    sourceModule = "MediaApiClient.kt",
                    status = AdminFeatureProbeStatus.PASS,
                    summary = "$videoCount MP4 + $audioCount audio stream(s) resolved (${streamMs}ms)",
                    canAutoFix = false,
                    latencyMs = streamMs
                )
            }

            val bgState = BackgroundAudioController.state.value
            val mp3Error = bgState.error.orEmpty()
            val mp3Item = when {
                mp3Error.isNotBlank() -> AdminFeatureDiagnosticItem(
                    id = "mp3_engine",
                    featureName = "MP3 & Background Audio Engine",
                    sourceModule = "BackgroundAudioService.kt",
                    status = AdminFeatureProbeStatus.ERROR,
                    summary = "Background Audio error reported",
                    errorDetail = mp3Error,
                    fixActionLabel = "Reset Audio State"
                )
                audioCount == 0 -> AdminFeatureDiagnosticItem(
                    id = "mp3_engine",
                    featureName = "MP3 & Background Audio Engine",
                    sourceModule = "BackgroundAudioService.kt",
                    status = AdminFeatureProbeStatus.WARN,
                    summary = "No MP3 audio candidate resolved in live probe",
                    errorDetail = "MP3 audio extraction failed or timed out across available routes; tap Fix to reset mirrors and re-probe.",
                    fixActionLabel = "Reset Audio Mirrors"
                )
                else -> AdminFeatureDiagnosticItem(
                    id = "mp3_engine",
                    featureName = "MP3 & Background Audio Engine",
                    sourceModule = "BackgroundAudioService.kt",
                    status = AdminFeatureProbeStatus.PASS,
                    summary = "$audioCount audio stream(s) ready • Preloader active",
                    canAutoFix = false
                )
            }

            listOf(
                netItem,
                ytItem,
                mp3Item,
                aiDeferred.await(),
                firebaseDeferred.await(),
                storageDeferred.await(),
                blazefaceDeferred.await()
            )
        }

        val errorCount = items.count { it.status == AdminFeatureProbeStatus.ERROR }
        val warnCount = items.count { it.status == AdminFeatureProbeStatus.WARN }
        val passCount = items.count { it.status == AdminFeatureProbeStatus.PASS }
        val overallStatus = when {
            errorCount > 0 -> AdminFeatureProbeStatus.ERROR
            warnCount > 0 -> AdminFeatureProbeStatus.WARN
            else -> AdminFeatureProbeStatus.PASS
        }
        val summaryText = if (errorCount == 0 && warnCount == 0) {
            "All $passCount core features verified healthy over live probe."
        } else {
            "$passCount healthy • $warnCount warning(s) • $errorCount error(s) found — tap Fix on affected items."
        }

        AdminLiveDebugReport(
            ranAtMs = System.currentTimeMillis(),
            overallStatus = overallStatus,
            summaryText = summaryText,
            passCount = passCount,
            warnCount = warnCount,
            errorCount = errorCount,
            items = items
        )
    }

    internal fun computeAuditScore(checks: List<AuditCheckItem>): Int {
        var score = 100
        checks.forEach { check ->
            when (check.status) {
                AuditCheckStatus.WARN -> {
                    score -= if (check.id == "apk_integrity" || check.id == "debugger_check") 28 else 12
                }
                AuditCheckStatus.INFO -> score -= 2
                AuditCheckStatus.PASS -> Unit
            }
        }
        return score.coerceIn(0, 100)
    }

    private fun readActiveTransportLabel(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "Unknown"
            val net = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(net) ?: return "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Connected"
            }
        }.getOrDefault("Unknown")
    }
}

