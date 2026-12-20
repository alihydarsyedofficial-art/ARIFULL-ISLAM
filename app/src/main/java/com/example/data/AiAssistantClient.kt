package com.example.data

import android.graphics.Bitmap
import com.example.model.AiChatMessage
import com.example.model.AiConfig
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.CountryFilter
import com.example.model.DubVoiceGender
import com.example.model.MediaItem
import com.example.model.TimedCaptionCue
import com.example.model.VideoSummaryState
import com.example.model.VideoSummaryTimestamp
import com.example.util.UrlSecurity
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

enum class AiIntent {
    CASUAL_CHAT,
    YOUTUBE_VERIFY,
    MEDIA_SEARCH
}

data class CustomAiEndpointPreset(
    val id: String,
    val label: String,
    val endpointUrl: String,
    val defaultModel: String,
    val sampleHeaders: String = ""
)

data class FreeAiReply(
    val text: String,
    val provider: String,
    val model: String,
    val latencyMs: Long,
    val rotationIndex: Int = 0,
    val failoverTrail: List<String> = emptyList()
)

data class FreeAiKernelSummary(
    val mode: String = "auto_rotating_kernel",
    val rotationCursor: Int = 0,
    val healthyRoutes: Int = 0,
    val coolingRoutes: Int = 0,
    val totalRoutes: Int = 0
)

data class FreeAiProviderStatus(
    val id: String,
    val label: String,
    val model: String,
    val requiresKey: Boolean,
    val ready: Boolean,
    val note: String,
    val coolingDown: Boolean = false,
    val cooldownRemainingSec: Int = 0,
    val avgLatencyMs: Long = 0L,
    val okCount: Int = 0,
    val failCount: Int = 0
)

private data class AiProviderHealthRecord(
    val okCount: Int = 0,
    val failCount: Int = 0,
    val consecutiveFailures: Int = 0,
    val avgLatencyMs: Long = 0L,
    val cooldownUntilMs: Long = 0L,
    val lastError: String = ""
)

private class AiHttpStatusException(
    val statusCode: Int,
    override val message: String
) : IllegalStateException(message)

class AiAssistantClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val ytWatchUrlRegex =
        Regex("https?://(?:www\\.)?(?:youtube\\.com/watch\\?v=|youtu\\.be/)([a-zA-Z0-9_-]{6,15})")

    private val providerHealth = ConcurrentHashMap<String, AiProviderHealthRecord>()
    private val kernelRotationCursor = AtomicInteger(0)
    private val keyPoolCursors = ConcurrentHashMap<String, AtomicInteger>()

    private val discoveredPollinationsModels = AtomicReference<List<String>>(emptyList())
    private val discoveredOvhModels = AtomicReference<List<String>>(emptyList())
    @Volatile
    private var lastDiscoveryAtMs: Long = 0L

    private val nonChatModelRegex = Regex(
        "(?i)(audio|speech|whisper|tts|image|flux|dall|sdxl|embed|rerank|bge|moderation|guard|vision-only|video|music|midjourney|transcribe)"
    )
    private val discoveryHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(3200, TimeUnit.MILLISECONDS)
            .readTimeout(3200, TimeUnit.MILLISECONDS)
            .writeTimeout(3200, TimeUnit.MILLISECONDS)
            .build()
    }

    internal fun recordProviderOutcome(
        providerId: String,
        ok: Boolean,
        latencyMs: Long = 0L,
        httpCode: Int = 0,
        error: String = "",
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prev = providerHealth[providerId] ?: AiProviderHealthRecord()
        if (ok) {
            val nextOk = prev.okCount + 1
            val nextAvg = if (prev.avgLatencyMs <= 0L) latencyMs else ((prev.avgLatencyMs * 3L + latencyMs) / 4L)
            providerHealth[providerId] = prev.copy(
                okCount = nextOk,
                consecutiveFailures = 0,
                avgLatencyMs = nextAvg.coerceAtLeast(0L),
                cooldownUntilMs = 0L,
                lastError = ""
            )
        } else {
            val nextStreak = prev.consecutiveFailures + 1
            val shift = (nextStreak - 1).coerceIn(0, 3)
            val cooldownMs = when {
                httpCode == 429 -> (60_000L shl shift).coerceAtMost(300_000L)
                httpCode == 401 || httpCode == 403 -> 180_000L
                httpCode >= 500 || httpCode == 408 -> (45_000L shl shift.coerceAtMost(2)).coerceAtMost(180_000L)
                else -> (35_000L * nextStreak.coerceAtMost(3)).coerceAtMost(120_000L)
            }
            providerHealth[providerId] = prev.copy(
                failCount = prev.failCount + 1,
                consecutiveFailures = nextStreak,
                cooldownUntilMs = nowMs + cooldownMs,
                lastError = error.take(120)
            )
        }
    }

    internal fun isProviderCoolingDown(
        providerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = (providerHealth[providerId]?.cooldownUntilMs ?: 0L) > nowMs

    internal fun getCooldownRemainingSec(
        providerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val until = providerHealth[providerId]?.cooldownUntilMs ?: 0L
        return if (until > nowMs) ((until - nowMs + 999L) / 1000L).toInt() else 0
    }

    internal fun resetProviderHealthForTesting() {
        providerHealth.clear()
        kernelRotationCursor.set(0)
        keyPoolCursors.clear()
        discoveredPollinationsModels.set(emptyList())
        discoveredOvhModels.set(emptyList())
        lastDiscoveryAtMs = 0L
    }

    /**
     * Clears temporary rate-limit/timeout backoff cooldowns so Admin remediation can
     * immediately re-enable AI providers and force fresh model discovery.
     */
    fun clearProviderCooldowns(): Int {
        var resetCount = 0
        providerHealth.keys.toList().forEach { key ->
            val rec = providerHealth[key]
            if (rec != null && (rec.cooldownUntilMs > 0L || rec.failCount > 0)) {
                providerHealth[key] = rec.copy(
                    cooldownUntilMs = 0L,
                    consecutiveFailures = 0,
                    lastError = ""
                )
                resetCount++
            }
        }
        lastDiscoveryAtMs = 0L
        return resetCount
    }

    internal fun setDiscoveredModelsForTesting(
        pollinations: List<String>,
        ovh: List<String>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        discoveredPollinationsModels.set(pollinations.take(3))
        discoveredOvhModels.set(ovh.take(2))
        lastDiscoveryAtMs = nowMs
    }

    internal fun parseDiscoveredChatModels(rawJson: String, maxCount: Int = 6): List<String> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val rawIds = mutableListOf<String>()
        runCatching {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    when (val el = arr.opt(i)) {
                        is String -> rawIds.add(el)
                        is JSONObject -> {
                            val id = el.optString("id").ifBlank { el.optString("name") }
                            if (id.isNotBlank()) rawIds.add(id)
                        }
                    }
                }
            } else {
                val obj = JSONObject(trimmed)
                val arr = obj.optJSONArray("data") ?: obj.optJSONArray("models")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        when (val el = arr.opt(i)) {
                            is String -> rawIds.add(el)
                            is JSONObject -> {
                                val id = el.optString("id").ifBlank { el.optString("name") }
                                if (id.isNotBlank()) rawIds.add(id)
                            }
                        }
                    }
                }
            }
        }
        val out = LinkedHashSet<String>()
        for (raw in rawIds) {
            val clean = raw.trim()
            if (clean.length < 2 || clean.length > 96) continue
            if (nonChatModelRegex.containsMatchIn(clean)) continue
            out.add(clean)
            if (out.size >= maxCount) break
        }
        return out.toList()
    }

    suspend fun warmUpZeroKeyModels() = withContext(Dispatchers.IO) {
        runCatching { discoverZeroKeyModelsIfStale(force = false) }
    }

    private fun discoverZeroKeyModelsIfStale(force: Boolean = false, nowMs: Long = System.currentTimeMillis()) {
        if (!force && lastDiscoveryAtMs > 0L && (nowMs - lastDiscoveryAtMs) < MODEL_DISCOVERY_TTL_MS) {
            return
        }
        lastDiscoveryAtMs = nowMs
        val curatedPollinations = setOf(
            "gemini", "gemini-fast", "openai", "openai-fast", "mistral",
            "searchgpt", "llama", "deepseek", "qwen-coder"
        )
        val curatedOvh = setOf(
            "Meta-Llama-3_3-70B-Instruct",
            "Mistral-Nemo-Instruct-2407",
            "Qwen2.5-Coder-32B-Instruct",
            "DeepSeek-R1-Distill-Llama-70B"
        )
        runCatching {
            val req = Request.Builder()
                .url("https://gen.pollinations.ai/v1/models")
                .header("Accept", "application/json")
                .header("User-Agent", "TrickA4ifTube-Android/2.6")
                .get()
                .build()
            discoveryHttpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val found = parseDiscoveredChatModels(res.body?.string().orEmpty(), maxCount = 12)
                        .filterNot { curatedPollinations.contains(it.lowercase()) }
                        .take(3)
                    if (found.isNotEmpty()) discoveredPollinationsModels.set(found)
                }
            }
        }
        runCatching {
            val req = Request.Builder()
                .url("https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/models")
                .header("Accept", "application/json")
                .header("User-Agent", "TrickA4ifTube-Android/2.6")
                .get()
                .build()
            discoveryHttpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val found = parseDiscoveredChatModels(res.body?.string().orEmpty(), maxCount = 12)
                        .filterNot { curatedOvh.contains(it) }
                        .take(2)
                    if (found.isNotEmpty()) discoveredOvhModels.set(found)
                }
            }
        }
    }

    private fun statusWithTelemetry(
        id: String,
        label: String,
        model: String,
        requiresKey: Boolean,
        ready: Boolean,
        note: String,
        nowMs: Long = System.currentTimeMillis()
    ): FreeAiProviderStatus {
        val rec = providerHealth[id]
        val cooling = (rec?.cooldownUntilMs ?: 0L) > nowMs
        val remSec = if (cooling) (((rec?.cooldownUntilMs ?: 0L) - nowMs + 999L) / 1000L).toInt() else 0
        return FreeAiProviderStatus(
            id = id,
            label = label,
            model = model,
            requiresKey = requiresKey,
            ready = ready,
            note = if (cooling) "Cooling down (${remSec}s)" else note,
            coolingDown = cooling,
            cooldownRemainingSec = remSec,
            avgLatencyMs = rec?.avgLatencyMs ?: 0L,
            okCount = rec?.okCount ?: 0,
            failCount = rec?.failCount ?: 0
        )
    }

    fun getFreeAiProviderStatuses(
        geminiKey: String = "",
        groqKey: String = "",
        openRouterKey: String = "",
        cerebrasKey: String = "",
        huggingFaceKey: String = ""
    ): List<FreeAiProviderStatus> {
        val nowMs = System.currentTimeMillis()
        val resolved = resolveKeyPoolsByPrefix(geminiKey, groqKey, openRouterKey, cerebrasKey, huggingFaceKey)
        return listOf(
            statusWithTelemetry(
                id = "firebase_ai",
                label = "Google Firebase AI Logic",
                model = PRIMARY_GEMINI_MODEL,
                requiresKey = false,
                ready = true,
                note = "Zero-key Gemini 4 Hydrogen (Auto-Rotating Kernel)",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "firebase_ai_lite",
                label = "Google Firebase AI Lite",
                model = FAST_GEMINI_MODEL,
                requiresKey = false,
                ready = true,
                note = "Managed Gemini 3.5 Flash-Lite",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_gemini",
                label = "Google Gemini Gateway",
                model = "gemini",
                requiresKey = false,
                ready = true,
                note = "Managed Google Gemini route",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "ovh_llama",
                label = "Open-Source Llama 3.3",
                model = "Meta-Llama-3_3-70B-Instruct",
                requiresKey = false,
                ready = true,
                note = "Managed OpenAI-compatible open-source pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "ovh_mistral",
                label = "Open-Source Mistral",
                model = "Mistral-Nemo-Instruct-2407",
                requiresKey = false,
                ready = true,
                note = "Managed OpenAI-compatible open-source pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "ovh_qwen",
                label = "Open-Source Qwen 2.5",
                model = "Qwen2.5-Coder-32B-Instruct",
                requiresKey = false,
                ready = true,
                note = "Managed OpenAI-compatible open-source pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "ovh_deepseek",
                label = "Open-Source DeepSeek",
                model = "DeepSeek-R1-Distill-Llama-70B",
                requiresKey = false,
                ready = true,
                note = "Managed OpenAI-compatible open-source pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "hf_space_qwen72b",
                label = "HuggingFace Space Qwen 2.5 72B",
                model = "Qwen/Qwen2.5-72B-Instruct",
                requiresKey = false,
                ready = true,
                note = "Managed HuggingFace Space",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "hf_space_qwen_coder",
                label = "HuggingFace Space Qwen Coder 32B",
                model = "Qwen/Qwen2.5-Coder-32B",
                requiresKey = false,
                ready = true,
                note = "Managed HuggingFace Space",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "hf_space_gemma2",
                label = "HuggingFace Space Google Gemma 2",
                model = "google/gemma-2-9b-it",
                requiresKey = false,
                ready = true,
                note = "Managed HuggingFace Space",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_gen_openai",
                label = "Multi-Model OpenAI-Compat",
                model = "openai",
                requiresKey = false,
                ready = true,
                note = "Managed OpenAI-compatible route",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_openai_v1",
                label = "Pollinations OpenAI v1",
                model = "openai",
                requiresKey = false,
                ready = true,
                note = "Managed OpenAI-compatible route",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_openai",
                label = "Pollinations Free (OpenAI)",
                model = "openai",
                requiresKey = false,
                ready = true,
                note = "Zero-key public HTTPS pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_fast",
                label = "Pollinations Fast",
                model = "openai-fast",
                requiresKey = false,
                ready = true,
                note = "Zero-key low-latency pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_mistral",
                label = "Pollinations Free (Mistral)",
                model = "mistral",
                requiresKey = false,
                ready = true,
                note = "Zero-key Mistral public pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_searchgpt",
                label = "Pollinations Search",
                model = "searchgpt",
                requiresKey = false,
                ready = true,
                note = "Zero-key search-augmented pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_llama",
                label = "Pollinations Llama",
                model = "llama",
                requiresKey = false,
                ready = true,
                note = "Zero-key Llama public pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_deepseek",
                label = "Pollinations DeepSeek",
                model = "deepseek",
                requiresKey = false,
                ready = true,
                note = "Zero-key DeepSeek public pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_qwen",
                label = "Pollinations Qwen",
                model = "qwen-coder",
                requiresKey = false,
                ready = true,
                note = "Zero-key Qwen public pool",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "pollinations_get",
                label = "Pollinations Direct GET",
                model = "text-get",
                requiresKey = false,
                ready = true,
                note = "Resilient GET backup",
                nowMs = nowMs
            )
        ) + discoveredOvhModels.get().mapIndexed { idx, modelId ->
            statusWithTelemetry(
                id = "ovh_auto_${idx + 1}",
                label = "Open-Source Model #${idx + 1}",
                model = modelId,
                requiresKey = false,
                ready = true,
                note = "Managed open-source model",
                nowMs = nowMs
            )
        } + discoveredPollinationsModels.get().mapIndexed { idx, modelId ->
            statusWithTelemetry(
                id = "pollinations_auto_${idx + 1}",
                label = "Multi-Model Route #${idx + 1}",
                model = modelId,
                requiresKey = false,
                ready = true,
                note = "Managed multi-model route",
                nowMs = nowMs
            )
        } + listOf(
            statusWithTelemetry(
                id = "groq",
                label = "Groq Free Tier (Llama + Gemma)",
                model = "llama-3.3-70b / llama-3.1-8b / gemma2-9b-it",
                requiresKey = true,
                ready = resolved.groq.isNotEmpty(),
                note = if (resolved.groq.isNotEmpty()) "${resolved.groq.size} key(s) active" else "Optional free key (console.groq.com)",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "openrouter",
                label = "OpenRouter :free (Google Gemma 3 + Llama)",
                model = "gemma-3-27b:free / gemma-3-12b:free / llama-3.3-70b:free",
                requiresKey = true,
                ready = resolved.openRouter.isNotEmpty(),
                note = if (resolved.openRouter.isNotEmpty()) "${resolved.openRouter.size} key(s) active" else "Optional free key (openrouter.ai)",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "gemini_rest",
                label = "Google Gemini REST Free",
                model = "$PRIMARY_GEMINI_MODEL / $FAST_GEMINI_MODEL",
                requiresKey = true,
                ready = resolved.gemini.isNotEmpty(),
                note = if (resolved.gemini.isNotEmpty()) "${resolved.gemini.size} key(s) active" else "Optional Gemini API key",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "cerebras",
                label = "Cerebras Free Tier",
                model = "llama3.1-8b",
                requiresKey = true,
                ready = resolved.cerebras.isNotEmpty(),
                note = if (resolved.cerebras.isNotEmpty()) "${resolved.cerebras.size} key(s) active" else "Optional free key (cloud.cerebras.ai)",
                nowMs = nowMs
            ),
            statusWithTelemetry(
                id = "huggingface",
                label = "HuggingFace Router Free",
                model = "Qwen2.5-72B / Gemma-2-27B",
                requiresKey = true,
                ready = resolved.huggingFace.isNotEmpty(),
                note = if (resolved.huggingFace.isNotEmpty()) "${resolved.huggingFace.size} key(s) active" else "Optional free token (huggingface.co)",
                nowMs = nowMs
            )
        )
    }

    fun getKernelSummary(
        geminiKey: String = "",
        groqKey: String = "",
        openRouterKey: String = "",
        cerebrasKey: String = "",
        huggingFaceKey: String = ""
    ): FreeAiKernelSummary {
        val statuses = getFreeAiProviderStatuses(geminiKey, groqKey, openRouterKey, cerebrasKey, huggingFaceKey)
            .filter { it.ready }
        val cooling = statuses.count { it.coolingDown }
        return FreeAiKernelSummary(
            mode = "auto_rotating_kernel",
            rotationCursor = kernelRotationCursor.get(),
            healthyRoutes = statuses.size - cooling,
            coolingRoutes = cooling,
            totalRoutes = statuses.size
        )
    }

    internal data class ResolvedFreeKeyPools(
        val gemini: List<String>,
        val groq: List<String>,
        val openRouter: List<String>,
        val cerebras: List<String>,
        val huggingFace: List<String>
    )

    private fun parseKeyTokens(raw: String): List<String> =
        raw.split(',', ';', '|', '\n', ' ')
            .map { it.trim() }
            .filter { it.length >= 8 }
            .distinct()

    internal fun resolveKeyPoolsByPrefix(
        geminiKey: String = "",
        groqKey: String = "",
        openRouterKey: String = "",
        cerebrasKey: String = "",
        huggingFaceKey: String = ""
    ): ResolvedFreeKeyPools {
        val g = LinkedHashSet<String>()
        val gr = LinkedHashSet<String>()
        val orKeys = LinkedHashSet<String>()
        val cb = LinkedHashSet<String>()
        val hf = LinkedHashSet<String>()

        fun routeToken(token: String, defaultTarget: MutableSet<String>) {
            when {
                token.startsWith("AIza") -> g.add(token)
                token.startsWith("gsk_") -> gr.add(token)
                token.startsWith("sk-or-") -> orKeys.add(token)
                token.startsWith("csk-") -> cb.add(token)
                token.startsWith("hf_") -> hf.add(token)
                else -> defaultTarget.add(token)
            }
        }

        parseKeyTokens(geminiKey).forEach { routeToken(it, g) }
        parseKeyTokens(groqKey).forEach { routeToken(it, gr) }
        parseKeyTokens(openRouterKey).forEach { routeToken(it, orKeys) }
        parseKeyTokens(cerebrasKey).forEach { routeToken(it, cb) }
        parseKeyTokens(huggingFaceKey).forEach { routeToken(it, hf) }

        return ResolvedFreeKeyPools(
            gemini = g.toList(),
            groq = gr.toList(),
            openRouter = orKeys.toList(),
            cerebras = cb.toList(),
            huggingFace = hf.toList()
        )
    }

    internal fun pickNextKey(poolId: String, keys: List<String>): String {
        if (keys.isEmpty()) return ""
        if (keys.size == 1) return keys.first()
        val counter = keyPoolCursors.computeIfAbsent(poolId) { AtomicInteger(0) }
        val idx = (counter.getAndIncrement() and 0x7fffffff) % keys.size
        return keys[idx]
    }

    private fun <T> rotateList(items: List<T>, offset: Int): List<T> {
        if (items.size <= 1) return items
        val shift = ((offset % items.size) + items.size) % items.size
        if (shift == 0) return items
        return items.drop(shift) + items.take(shift)
    }

    internal data class KernelSchedule(
        val rotationIndex: Int,
        val orderedRoutes: List<String>
    )

    internal fun scheduleKernelRoutes(
        preferredProvider: String = "auto",
        keys: ResolvedFreeKeyPools,
        nowMs: Long = System.currentTimeMillis()
    ): KernelSchedule {
        val rotationIndex = kernelRotationCursor.getAndIncrement() and 0x7fffffff
        val pref = preferredProvider.trim().lowercase()

        val googleZeroKey = listOf("firebase_ai", "firebase_ai_lite", "firebase_ai_flash38")
        val keyBacked = buildList {
            if (keys.groq.isNotEmpty()) {
                add("groq")
                add("groq_fast")
                add("groq_gemma")
            }
            if (keys.openRouter.isNotEmpty()) {
                add("openrouter_gemma")
                add("openrouter_gemma_12b")
                add("openrouter")
                add("openrouter_deepseek")
            }
            if (keys.gemini.isNotEmpty()) {
                add("gemini_rest")
                add("gemini_rest_lite")
            }
            if (keys.cerebras.isNotEmpty()) {
                add("cerebras")
            }
            if (keys.huggingFace.isNotEmpty()) {
                add("huggingface")
                add("huggingface_gemma")
            }
        }
        val googlePublicZeroKey = listOf(
            "cloud_origin_free_ai",
            "pollinations_gemini",
            "pollinations_gemini_fast",
            "pollinations_gemini_search"
        )
        val dynamicOvhRoutes = discoveredOvhModels.get().indices.map { "ovh_auto_${it + 1}" }
        val dynamicPollRoutes = discoveredPollinationsModels.get().indices.map { "pollinations_auto_${it + 1}" }

        val ovhZeroKey = listOf(
            "ovh_llama",
            "ovh_mistral",
            "ovh_qwen",
            "ovh_deepseek",
            "ovh_gemma3"
        ) + dynamicOvhRoutes
        val openAiSourceZeroKey = listOf(
            "pollinations_gen_openai",
            "pollinations_openai_v1",
            "pollinations_openai",
            "pollinations_fast",
            "pollinations_mistral",
            "pollinations_searchgpt",
            "pollinations_llama",
            "pollinations_deepseek",
            "pollinations_qwen",
            "pollinations_claude_hybrid"
        ) + dynamicPollRoutes
        val hfSpacesZeroKey = listOf(
            "hf_space_qwen72b",
            "hf_space_qwen_coder",
            "hf_space_gemma2",
            "hf_space_llama3"
        )

        // Interleave across all 4 zero-key public ecosystems so consecutive requests
        // automatically rotate across Google/Cloud Relay, OVH Open-Source, OpenAI-Source, and HuggingFace Spaces.
        val publicZeroKey = interleaveLists(
            listOf(googlePublicZeroKey, ovhZeroKey, openAiSourceZeroKey, hfSpacesZeroKey)
        )

        val allCandidates = LinkedHashSet<String>().apply {
            addAll(googleZeroKey)
            addAll(keyBacked)
            addAll(publicZeroKey)
            add("pollinations_get")
        }.toList()

        val matchesPref: (String) -> Boolean = { id ->
            pref.isNotEmpty() && pref != "auto" && (id == pref || id.startsWith("${pref}_"))
        }

        val preferredHealthy = mutableListOf<String>()
        val googleHealthy = mutableListOf<String>()
        val keyBackedHealthy = mutableListOf<String>()
        val publicHealthy = mutableListOf<String>()
        val lastResortHealthy = mutableListOf<String>()
        val cooling = mutableListOf<String>()

        for (id in allCandidates) {
            if (isProviderCoolingDown(id, nowMs)) {
                cooling.add(id)
                continue
            }
            when {
                matchesPref(id) -> preferredHealthy.add(id)
                id in googleZeroKey -> googleHealthy.add(id)
                id in keyBacked -> keyBackedHealthy.add(id)
                id == "pollinations_get" -> lastResortHealthy.add(id)
                else -> publicHealthy.add(id)
            }
        }

        val coolingSorted = cooling.sortedBy { providerHealth[it]?.cooldownUntilMs ?: 0L }
        val ordered = buildList {
            addAll(rotateList(preferredHealthy, rotationIndex))
            addAll(rotateList(googleHealthy, rotationIndex))
            addAll(rotateList(keyBackedHealthy, rotationIndex))
            addAll(rotateList(publicHealthy, rotationIndex))
            addAll(lastResortHealthy)
            addAll(coolingSorted)
        }
        return KernelSchedule(rotationIndex = rotationIndex, orderedRoutes = ordered)
    }

    private fun <T> interleaveLists(groups: List<List<T>>): List<T> {
        val out = mutableListOf<T>()
        val maxLen = groups.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (g in groups) {
                if (i < g.size) out.add(g[i])
            }
        }
        return out
    }

    suspend fun askFreeAi(
        prompt: String,
        systemPrompt: String = "You are TRICK A4IF Admin & Media Support AI. Reply clearly and concisely.",
        preferredProvider: String = "auto",
        geminiKey: String = "",
        groqKey: String = "",
        openRouterKey: String = "",
        cerebrasKey: String = "",
        huggingFaceKey: String = ""
    ): Result<FreeAiReply> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Prompt cannot be empty."))
        }

        discoverZeroKeyModelsIfStale()
        val keys = resolveKeyPoolsByPrefix(geminiKey, groqKey, openRouterKey, cerebrasKey, huggingFaceKey)
        val schedule = scheduleKernelRoutes(preferredProvider = preferredProvider, keys = keys)
        val errors = mutableListOf<String>()
        val failoverTrail = mutableListOf<String>()

        for (tier in schedule.orderedRoutes) {
            val startedAt = System.nanoTime()
            try {
                val reply: FreeAiReply? = when (tier) {
                    "firebase_ai" -> {
                        val text = callFirebaseAiLogic(PRIMARY_GEMINI_MODEL, systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Firebase AI Logic",
                            model = PRIMARY_GEMINI_MODEL,
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "firebase_ai_lite" -> {
                        val text = callFirebaseAiLogic(FAST_GEMINI_MODEL, systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Firebase AI Logic",
                            model = FAST_GEMINI_MODEL,
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "firebase_ai_flash38" -> {
                        val text = callFirebaseAiLogic(FLASH38_GEMINI_MODEL, systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Firebase AI Logic",
                            model = FLASH38_GEMINI_MODEL,
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "cloud_origin_free_ai" -> {
                        val text = callCloudOriginFreeAi(systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Cloud Free AI Relay",
                            model = "multi-model-free",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "groq" -> {
                        val key = pickNextKey("groq", keys.groq)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://api.groq.com/openai/v1/chat/completions",
                                apiKey = key,
                                model = "llama-3.3-70b-versatile",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt
                            )
                            FreeAiReply(
                                text = text,
                                provider = "Groq Free",
                                model = "llama-3.3-70b-versatile",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "groq_fast" -> {
                        val key = pickNextKey("groq_fast", keys.groq)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://api.groq.com/openai/v1/chat/completions",
                                apiKey = key,
                                model = "llama-3.1-8b-instant",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt
                            )
                            FreeAiReply(
                                text = text,
                                provider = "Groq Free Fast",
                                model = "llama-3.1-8b-instant",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "groq_gemma" -> {
                        val key = pickNextKey("groq_gemma", keys.groq)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://api.groq.com/openai/v1/chat/completions",
                                apiKey = key,
                                model = "gemma2-9b-it",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt
                            )
                            FreeAiReply(
                                text = text,
                                provider = "Groq Free (Gemma)",
                                model = "gemma2-9b-it",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "openrouter" -> {
                        val key = pickNextKey("openrouter", keys.openRouter)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://openrouter.ai/api/v1/chat/completions",
                                apiKey = key,
                                model = "meta-llama/llama-3.3-70b-instruct:free",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt,
                                extraHeaders = mapOf(
                                    "HTTP-Referer" to "https://tricka4iftube.app",
                                    "X-Title" to "TRICK A4IF TUBE"
                                )
                            )
                            FreeAiReply(
                                text = text,
                                provider = "OpenRouter Free",
                                model = "llama-3.3-70b-instruct:free",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "openrouter_gemma" -> {
                        val key = pickNextKey("openrouter_gemma", keys.openRouter)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://openrouter.ai/api/v1/chat/completions",
                                apiKey = key,
                                model = "google/gemma-3-27b-it:free",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt,
                                extraHeaders = mapOf(
                                    "HTTP-Referer" to "https://tricka4iftube.app",
                                    "X-Title" to "TRICK A4IF TUBE"
                                )
                            )
                            FreeAiReply(
                                text = text,
                                provider = "OpenRouter Free (Gemma 3)",
                                model = "gemma-3-27b-it:free",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "openrouter_gemma_12b" -> {
                        val key = pickNextKey("openrouter_gemma_12b", keys.openRouter)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://openrouter.ai/api/v1/chat/completions",
                                apiKey = key,
                                model = "google/gemma-3-12b-it:free",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt,
                                extraHeaders = mapOf(
                                    "HTTP-Referer" to "https://tricka4iftube.app",
                                    "X-Title" to "TRICK A4IF TUBE"
                                )
                            )
                            FreeAiReply(
                                text = text,
                                provider = "OpenRouter Free (Gemma 3)",
                                model = "gemma-3-12b-it:free",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "openrouter_deepseek" -> {
                        val key = pickNextKey("openrouter_deepseek", keys.openRouter)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://openrouter.ai/api/v1/chat/completions",
                                apiKey = key,
                                model = "deepseek/deepseek-r1-0528:free",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt,
                                extraHeaders = mapOf(
                                    "HTTP-Referer" to "https://tricka4iftube.app",
                                    "X-Title" to "TRICK A4IF TUBE"
                                )
                            )
                            FreeAiReply(
                                text = text,
                                provider = "OpenRouter Free (DeepSeek)",
                                model = "deepseek-r1-0528:free",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "gemini_rest" -> {
                        val key = pickNextKey("gemini_rest", keys.gemini)
                        if (key.isBlank()) null
                        else {
                            val text = callGemini(
                                AiConfig(
                                    provider = AiProvider.GEMINI,
                                    apiKey = key,
                                    model = PRIMARY_GEMINI_MODEL
                                ),
                                "$systemPrompt\n\n$cleanPrompt"
                            )
                            FreeAiReply(
                                text = text,
                                provider = "Gemini REST Free",
                                model = PRIMARY_GEMINI_MODEL,
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "gemini_rest_lite" -> {
                        val key = pickNextKey("gemini_rest_lite", keys.gemini)
                        if (key.isBlank()) null
                        else {
                            val text = callGemini(
                                AiConfig(
                                    provider = AiProvider.GEMINI,
                                    apiKey = key,
                                    model = FAST_GEMINI_MODEL
                                ),
                                "$systemPrompt\n\n$cleanPrompt"
                            )
                            FreeAiReply(
                                text = text,
                                provider = "Gemini REST Free",
                                model = FAST_GEMINI_MODEL,
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "cerebras" -> {
                        val key = pickNextKey("cerebras", keys.cerebras)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://api.cerebras.ai/v1/chat/completions",
                                apiKey = key,
                                model = "llama3.1-8b",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt
                            )
                            FreeAiReply(
                                text = text,
                                provider = "Cerebras Free",
                                model = "llama3.1-8b",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "huggingface" -> {
                        val key = pickNextKey("huggingface", keys.huggingFace)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://router.huggingface.co/v1/chat/completions",
                                apiKey = key,
                                model = "Qwen/Qwen2.5-72B-Instruct",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt
                            )
                            FreeAiReply(
                                text = text,
                                provider = "HuggingFace Free",
                                model = "Qwen2.5-72B-Instruct",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "huggingface_gemma" -> {
                        val key = pickNextKey("huggingface_gemma", keys.huggingFace)
                        if (key.isBlank()) null
                        else {
                            val text = callOpenAiCompatible(
                                endpoint = "https://router.huggingface.co/v1/chat/completions",
                                apiKey = key,
                                model = "google/gemma-2-27b-it",
                                systemPrompt = systemPrompt,
                                userContent = cleanPrompt
                            )
                            FreeAiReply(
                                text = text,
                                provider = "HuggingFace Free (Gemma)",
                                model = "gemma-2-27b-it",
                                latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    }
                    "pollinations_gemini" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://gen.pollinations.ai/v1/chat/completions",
                            model = "gemini",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Google Gemini Gateway",
                            model = "gemini",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_gemini_fast" -> {
                        val text = callPollinationsZeroKey("gemini", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Google Gemini AI",
                            model = "gemini",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_gemini_search" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://gen.pollinations.ai/v1/chat/completions",
                            model = "gemini-search",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Gemini Search Free",
                            model = "gemini-search",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "ovh_llama" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
                            model = "Meta-Llama-3_3-70B-Instruct",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Open-Source LLM Pool",
                            model = "Meta-Llama-3_3-70B-Instruct",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "ovh_mistral" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
                            model = "Mistral-Nemo-Instruct-2407",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Open-Source LLM Pool",
                            model = "Mistral-Nemo-Instruct-2407",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "ovh_qwen" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
                            model = "Qwen2.5-Coder-32B-Instruct",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Open-Source LLM Pool",
                            model = "Qwen2.5-Coder-32B-Instruct",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "ovh_deepseek" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
                            model = "DeepSeek-R1-Distill-Llama-70B",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Open-Source LLM Pool",
                            model = "DeepSeek-R1-Distill-Llama-70B",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "ovh_gemma3" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
                            model = "gemma-3-27b-it",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Open-Source LLM Pool",
                            model = "gemma-3-27b-it",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "hf_space_qwen72b" -> {
                        val text = callHuggingFacePublicSpace(
                            spaceBaseUrl = "https://qwen-qwen2-5-72b-instruct.hf.space",
                            apiName = "model_chat",
                            historySystemMode = true,
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt
                        )
                        FreeAiReply(
                            text = text,
                            provider = "HuggingFace Spaces",
                            model = "Qwen/Qwen2.5-72B-Instruct",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "hf_space_qwen_coder" -> {
                        val text = callHuggingFacePublicSpace(
                            spaceBaseUrl = "https://qwen-qwen2-5-coder-32b-instruct.hf.space",
                            apiName = "chat",
                            historySystemMode = false,
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt
                        )
                        FreeAiReply(
                            text = text,
                            provider = "HuggingFace Spaces",
                            model = "Qwen/Qwen2.5-Coder-32B",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "hf_space_gemma2" -> {
                        val text = callHuggingFacePublicSpace(
                            spaceBaseUrl = "https://huggingface-projects-gemma-2-9b-it.hf.space",
                            apiName = "chat",
                            historySystemMode = false,
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt
                        )
                        FreeAiReply(
                            text = text,
                            provider = "HuggingFace Spaces",
                            model = "google/gemma-2-9b-it",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "hf_space_llama3" -> {
                        val text = callHuggingFacePublicSpace(
                            spaceBaseUrl = "https://huggingface-projects-llama-3-2-3b-instruct.hf.space",
                            apiName = "chat",
                            historySystemMode = false,
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt
                        )
                        FreeAiReply(
                            text = text,
                            provider = "HuggingFace Spaces",
                            model = "meta-llama/Llama-3.2-3B",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_gen_openai" -> {
                        val text = callKeylessOpenAiCompatible(
                            endpoint = "https://gen.pollinations.ai/v1/chat/completions",
                            model = "openai",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            includePrivateFlag = false
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "openai",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_openai_v1" -> {
                        val text = callPollinationsZeroKey(
                            model = "openai",
                            systemPrompt = systemPrompt,
                            userContent = cleanPrompt,
                            endpoint = "https://text.pollinations.ai/openai/v1/chat/completions"
                        )
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "openai-v1",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_openai" -> {
                        val text = callPollinationsZeroKey("openai", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "openai",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_fast" -> {
                        val text = callPollinationsZeroKey("openai-fast", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "openai-fast",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_mistral" -> {
                        val text = callPollinationsZeroKey("mistral", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "mistral",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_searchgpt" -> {
                        val text = callPollinationsZeroKey("searchgpt", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "searchgpt",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_llama" -> {
                        val text = callPollinationsZeroKey("llama", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "llama",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_deepseek" -> {
                        val text = callPollinationsZeroKey("deepseek", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "deepseek",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_qwen" -> {
                        val text = callPollinationsZeroKey("qwen-coder", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "qwen-coder",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_claude_hybrid" -> {
                        val text = callPollinationsZeroKey("claude-hybridspace", systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model AI Pool",
                            model = "claude-hybridspace",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    "pollinations_get" -> {
                        val text = callPollinationsGetFallback(systemPrompt, cleanPrompt)
                        FreeAiReply(
                            text = text,
                            provider = "Multi-Model Direct GET",
                            model = "text-get",
                            latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                    else -> when {
                        tier.startsWith("ovh_auto_") -> {
                            val idx = tier.removePrefix("ovh_auto_").toIntOrNull()?.minus(1) ?: -1
                            val modelId = discoveredOvhModels.get().getOrNull(idx)
                            if (modelId.isNullOrBlank()) null
                            else {
                                val text = callKeylessOpenAiCompatible(
                                    endpoint = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
                                    model = modelId,
                                    systemPrompt = systemPrompt,
                                    userContent = cleanPrompt,
                                    includePrivateFlag = false
                                )
                                FreeAiReply(
                                    text = text,
                                    provider = "Open-Source LLM Pool",
                                    model = modelId,
                                    latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                                )
                            }
                        }
                        tier.startsWith("pollinations_auto_") -> {
                            val idx = tier.removePrefix("pollinations_auto_").toIntOrNull()?.minus(1) ?: -1
                            val modelId = discoveredPollinationsModels.get().getOrNull(idx)
                            if (modelId.isNullOrBlank()) null
                            else {
                                val text = callKeylessOpenAiCompatible(
                                    endpoint = "https://gen.pollinations.ai/v1/chat/completions",
                                    model = modelId,
                                    systemPrompt = systemPrompt,
                                    userContent = cleanPrompt,
                                    includePrivateFlag = true
                                )
                                FreeAiReply(
                                    text = text,
                                    provider = "Multi-Model AI Pool",
                                    model = modelId,
                                    latencyMs = (System.nanoTime() - startedAt) / 1_000_000L
                                )
                            }
                        }
                        else -> null
                    }
                }
                if (reply != null && reply.text.isNotBlank()) {
                    recordProviderOutcome(
                        providerId = tier,
                        ok = true,
                        latencyMs = reply.latencyMs
                    )
                    failoverTrail.add("$tier:ok")
                    return@withContext Result.success(
                        reply.copy(
                            rotationIndex = schedule.rotationIndex,
                            failoverTrail = failoverTrail.toList()
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val httpCode = (e as? AiHttpStatusException)?.statusCode ?: 0
                recordProviderOutcome(
                    providerId = tier,
                    ok = false,
                    httpCode = httpCode,
                    error = e.message.orEmpty()
                )
                failoverTrail.add("$tier:err($httpCode)")
                errors.add("$tier: ${e.message?.take(80) ?: "failed"}")
            }
        }

        Result.failure(
            IllegalStateException(
                "All AI routes failed (${errors.joinToString(" | ").take(260)})"
            )
        )
    }

    private suspend fun callFirebaseAiLogic(
        modelName: String,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val level = if (modelName == FAST_GEMINI_MODEL) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )
        val response = withTimeout(25_000L) {
            model.generateContent(userPrompt)
        }
        val text = response.text?.trim().orEmpty()
        if (text.isEmpty()) throw IllegalStateException("Firebase AI returned empty response.")
        return text
    }

    private suspend fun callFirebaseAiLogicMultimodal(
        systemPrompt: String,
        userPrompt: String,
        frames: List<Bitmap>
    ): Pair<String, String> {
        val models = listOf(
            PRIMARY_GEMINI_MODEL to (ThinkingLevel.LOW to 25_000L),
            FAST_GEMINI_MODEL to (ThinkingLevel.MINIMAL to 35_000L),
            FLASH38_GEMINI_MODEL to (ThinkingLevel.LOW to 35_000L)
        )
        var lastError: Throwable? = null
        for ((modelName, spec) in models) {
            val (level, timeoutMs) = spec
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        temperature = 0.65f
                        maxOutputTokens = 2048
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = level
                        }
                    },
                    systemInstruction = content { text(systemPrompt) }
                )
                val response = withTimeout(timeoutMs) {
                    model.generateContent(
                        content {
                            frames.take(4).forEach { bmp -> image(bmp) }
                            text(userPrompt)
                        }
                    )
                }
                val text = response.text?.trim().orEmpty()
                if (text.isNotBlank()) {
                    return text to "Firebase AI Vision • $modelName"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Multimodal AI failed.")
    }

    private fun callCloudOriginFreeAi(
        systemPrompt: String,
        userContent: String
    ): String {
        val cloudBase = MediaApiClient.DEFAULT_CLOUD_ORIGIN
        if (!cloudBase.startsWith("https://")) {
            throw IllegalStateException("Cloudflare Worker URL is not configured (Vercel fallback disabled).")
        }
        val payload = JSONObject().apply {
            put("prompt", userContent)
            put("systemPrompt", systemPrompt)
            put("preferredProvider", "auto")
        }
        val req = Request.Builder()
            .url("$cloudBase/api/yt?action=ai_chat")
            .header("Accept", "application/json")
            .header("User-Agent", "TrickA4ifTube-Android/2.6")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw AiHttpStatusException(res.code, "Cloud AI Relay HTTP ${res.code}")
            }
            val parsed = runCatching {
                val json = JSONObject(bodyStr)
                json.optString("reply")
                    .ifBlank { json.optString("text") }
                    .ifBlank { json.optString("answer") }
                    .ifBlank { json.optString("message") }
                    .trim()
            }.getOrNull()
            return parsed?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Cloud AI Relay returned empty content")
        }
    }

    private fun callKeylessOpenAiCompatible(
        endpoint: String,
        model: String,
        systemPrompt: String,
        userContent: String,
        includePrivateFlag: Boolean = false
    ): String {
        val payload = JSONObject().apply {
            put("model", model)
            if (includePrivateFlag) put("private", true)
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userContent))
            )
            put("max_tokens", 700)
        }
        val req = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .header("User-Agent", "TrickA4ifTube-Android/2.6")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw AiHttpStatusException(res.code, "AI OpenAI-compat HTTP ${res.code}")
            }
            val parsed = runCatching {
                val json = JSONObject(bodyStr)
                json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
            }.getOrNull()
            return parsed?.takeIf { it.isNotBlank() }
                ?: bodyStr.takeIf { it.isNotBlank() && !it.startsWith("<") }
                ?: throw IllegalStateException("AI endpoint returned empty content")
        }
    }

    private fun callHuggingFacePublicSpace(
        spaceBaseUrl: String,
        apiName: String,
        historySystemMode: Boolean,
        systemPrompt: String,
        userContent: String
    ): String {
        val dataArray = JSONArray().apply {
            if (historySystemMode) {
                put(userContent)
                put(JSONArray())
                put(systemPrompt)
            } else {
                put(userContent)
                put(systemPrompt)
                put(512)
            }
        }
        val submitPayload = JSONObject().put("data", dataArray)
        val submitReq = Request.Builder()
            .url("$spaceBaseUrl/gradio_api/call/$apiName")
            .header("Accept", "application/json")
            .header("User-Agent", "TrickA4ifTube-Android/2.6")
            .post(submitPayload.toString().toRequestBody(jsonMediaType))
            .build()

        val eventId = httpClient.newCall(submitReq).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw AiHttpStatusException(res.code, "HF Space submit HTTP ${res.code}")
            }
            runCatching { JSONObject(bodyStr).optString("event_id").trim() }.getOrNull().orEmpty()
        }
        if (eventId.isEmpty()) {
            throw IllegalStateException("HF Space returned no event_id")
        }

        val pollReq = Request.Builder()
            .url("$spaceBaseUrl/gradio_api/call/$apiName/${URLEncoder.encode(eventId, "UTF-8")}")
            .header("Accept", "text/event-stream, text/plain, */*")
            .header("User-Agent", "TrickA4ifTube-Android/2.6")
            .get()
            .build()

        httpClient.newCall(pollReq).execute().use { res ->
            val sseBody = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw AiHttpStatusException(res.code, "HF Space stream HTTP ${res.code}")
            }
            val extracted = extractGradioSseCompleteText(sseBody)
            if (extracted.isBlank()) {
                throw IllegalStateException("HF Space returned empty SSE output")
            }
            return extracted
        }
    }

    internal fun extractGradioSseCompleteText(sseBody: String): String {
        val blocks = sseBody.split(Regex("\\r?\\n\\r?\\n"))
        for (block in blocks) {
            if (!block.contains("event: complete")) continue
            val dataLine = block.lineSequence().firstOrNull { it.startsWith("data:") } ?: continue
            val rawJson = dataLine.removePrefix("data:").trim()
            val arr = runCatching { JSONArray(rawJson) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    if (item is String && item.isNotBlank()) return item.trim()
                    if (item is JSONArray && item.length() > 0) {
                        val last = item.opt(item.length() - 1)
                        if (last is JSONArray && last.length() >= 2) {
                            val reply = last.optString(1).trim()
                            if (reply.isNotEmpty()) return reply
                        } else if (last is JSONObject) {
                            val content = last.optString("content").trim()
                            if (content.isNotEmpty()) return content
                        }
                    }
                }
            } else {
                val str = runCatching { JSONObject("{\"v\":$rawJson}").optString("v").trim() }.getOrNull()
                if (!str.isNullOrBlank()) return str
            }
        }
        return ""
    }

    private fun callPollinationsZeroKey(
        model: String,
        systemPrompt: String,
        userContent: String,
        endpoint: String = "https://text.pollinations.ai/openai"
    ): String = callKeylessOpenAiCompatible(
        endpoint = endpoint,
        model = model,
        systemPrompt = systemPrompt,
        userContent = userContent,
        includePrivateFlag = true
    )

    private fun callPollinationsGetFallback(
        systemPrompt: String,
        userContent: String
    ): String {
        val compactPrompt = "$systemPrompt\n\n$userContent".take(1600)
        val encoded = URLEncoder.encode(compactPrompt, "UTF-8").replace("+", "%20")
        val url = "https://text.pollinations.ai/$encoded?model=openai&private=true"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "text/plain, application/json")
            .header("User-Agent", "TrickA4ifTube-Android/2.6")
            .get()
            .build()

        httpClient.newCall(req).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw AiHttpStatusException(res.code, "Pollinations GET HTTP ${res.code}")
            }
            if (bodyStr.isBlank() || bodyStr.startsWith("<")) {
                throw IllegalStateException("Pollinations GET returned empty content")
            }
            return bodyStr
        }
    }

    companion object {
        const val PRIMARY_GEMINI_MODEL = "gemini-4-hydrogen"
        const val FAST_GEMINI_MODEL = "gemini-3.5-flash-lite"
        const val FLASH38_GEMINI_MODEL = "gemini-3.8-flash"
        private const val MODEL_DISCOVERY_TTL_MS = 15L * 60L * 1000L

        private val URL_EXTRACT_REGEX = Regex(
            "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)",
            RegexOption.IGNORE_CASE
        )

        private val YT_VIDEO_ID_EXTRACT_REGEX = Regex(
            "(?:youtube\\.com/(?:watch\\?[^\\s]*?v=|shorts/|embed/|live/)|youtu\\.be/)([a-zA-Z0-9_-]{11})",
            RegexOption.IGNORE_CASE
        )

        val CUSTOM_ENDPOINT_PRESETS: List<CustomAiEndpointPreset> = listOf(
            CustomAiEndpointPreset(
                id = "groq",
                label = "Groq",
                endpointUrl = "https://api.groq.com/openai/v1/chat/completions",
                defaultModel = "llama-3.3-70b-versatile"
            ),
            CustomAiEndpointPreset(
                id = "openrouter",
                label = "OpenRouter",
                endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
                defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
                sampleHeaders = "HTTP-Referer: https://tricka4if.tube\nX-Title: TRICK A4IF TUBE"
            ),
            CustomAiEndpointPreset(
                id = "deepseek",
                label = "DeepSeek",
                endpointUrl = "https://api.deepseek.com/chat/completions",
                defaultModel = "deepseek-chat"
            ),
            CustomAiEndpointPreset(
                id = "together",
                label = "Together AI",
                endpointUrl = "https://api.together.xyz/v1/chat/completions",
                defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo"
            ),
            CustomAiEndpointPreset(
                id = "openai_compat",
                label = "OpenAI-Compat",
                endpointUrl = "https://api.openai.com/v1/chat/completions",
                defaultModel = "gpt-4o-mini"
            )
        )

        fun normalizeOpenAiCompatibleEndpoint(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val validation = UrlSecurity.validateStrictHttpsUrl(trimmed)
            if (!validation.valid || validation.normalizedUrl.isNullOrBlank()) return trimmed
            val clean = validation.normalizedUrl.trimEnd('/')
            val lower = clean.lowercase()
            return when {
                lower.endsWith("/chat/completions") ||
                    lower.endsWith("/responses") ||
                    lower.endsWith("/messages") ||
                    lower.endsWith(":generatecontent") -> clean
                lower.endsWith("/v1") || lower.endsWith("/openai") -> "$clean/chat/completions"
                else -> {
                    val path = runCatching { java.net.URI(clean).path.orEmpty().trimEnd('/') }.getOrDefault("")
                    if (path.isEmpty()) "$clean/v1/chat/completions" else "$clean/chat/completions"
                }
            }
        }

        private val BLOCKED_CUSTOM_HEADER_NAMES = setOf(
            "host",
            "content-length",
            "transfer-encoding",
            "connection"
        )
        private val VALID_HEADER_NAME_REGEX = Regex("^[A-Za-z0-9-]+$")

        fun parseCustomHeaders(raw: String): Map<String, String> {
            if (raw.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            raw.split('\n', ';').forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEach
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx <= 0) return@forEach
                val key = trimmed.substring(0, colonIdx).trim()
                val value = trimmed.substring(colonIdx + 1)
                    .replace("\r", "")
                    .replace("\n", "")
                    .trim()
                if (key.isNotEmpty() &&
                    value.isNotEmpty() &&
                    VALID_HEADER_NAME_REGEX.matches(key) &&
                    key.lowercase() !in BLOCKED_CUSTOM_HEADER_NAMES
                ) {
                    out[key] = value.take(512)
                }
            }
            return out
        }

        fun extractUrlsFromText(text: String): List<String> {
            return URL_EXTRACT_REGEX.findAll(text)
                .map { it.value.trimEnd('.', ',', ';', ')', ']', '>', '"', '\'') }
                .distinct()
                .toList()
        }

        fun extractYouTubeVideoId(url: String): String? {
            return YT_VIDEO_ID_EXTRACT_REGEX.find(url)?.groupValues?.getOrNull(1)
        }

        private val CREATOR_QUERY_REGEX = Regex(
            "(?i)(" +
                "who\\s+(created|made|built|invented|developed|owns|founded|designed)\\s+(you|this|the\\s+app|trick\\s*a4if|this\\s+ai|this\\s+bot)|" +
                "(your|app|this)\\s+(creator|inventor|founder|owner|developer|admin|author|maker)|" +
                "(creator|inventor|founder|owner|developer|admin)\\s*(ke|k|who|info|data|details|contact|ke\\s+koreche|baniyeche)|" +
                "(tomake|toke|ei\\s+app|app\\s*ta|ai\\s*ta|bot\\s*ta)\\s*(ke|k)\\s*(baniyeche|banais[eo]|koreche|toiri\\s+koreche|toiri|create\\s+koreche)|" +
                "(কে\\s*(বানিয়েছে|বানিয়েছে|বানাইছে|তৈরি\\s*করেছে|ক্রিয়েট\\s*করেছে|ক্রিয়েট\\s*করেছে|আবিষ্কার\\s*করেছে))|" +
                "(ক্রিয়েটর|ক্রিয়েটর|অ্যাডমিন|এডমিন|ডেভেলপার|মালিক|আবিষ্কারক|প্রতিষ্ঠাতা)\\s*(কে|তথ্য|ডাটা|কে\\s*হয়|সম্পর্কে)|" +
                "(admin\\s*(data|info|details|contact|ke)|tell\\s+me\\s+about\\s+(the\\s+)?(creator|admin|inventor|trick\\s*a4if))|" +
                "(kisne\\s+banaya|banane\\s+wala|tumhara\\s+creator|app\\s+ka\\s+malik)" +
            ")"
        )

        private val BANGLA_SCRIPT_REGEX = Regex("[\\u0980-\\u09FF]")
        private val BANGLISH_CREATOR_REGEX = Regex("(?i)\\b(ke|baniyeche|banaiso|banaise|tomake|toiri|malik|koreche|amar|tumi)\\b")

        fun isCreatorIdentityQuery(prompt: String): Boolean {
            val clean = prompt.trim()
            if (clean.length < 3 || clean.length > 260) return false
            return CREATOR_QUERY_REGEX.containsMatchIn(clean)
        }

        fun buildCreatorIdentityReply(
            userPrompt: String,
            language: AppLanguage,
            creatorAdminContext: String = ""
        ): String {
            val isBangla = language == AppLanguage.BN ||
                BANGLA_SCRIPT_REGEX.containsMatchIn(userPrompt) ||
                BANGLISH_CREATOR_REGEX.containsMatchIn(userPrompt)
            val adminDataBlock = creatorAdminContext.trim()
            return if (isBangla) {
                buildString {
                    append("এই সম্পূর্ণ অ্যাপ এবং AI সিস্টেমটির ক্রিয়েটর, উদ্ভাবক (Inventor) এবং অ্যাডমিন হলেন **TRICK A4IF**।\n\n")
                    append("এই পুরো প্ল্যাটফর্মটি TRICK A4IF-এর নিজস্ব ইনভেনশন—যাতে সাধারণ ইউজাররা কোনো ঝামেলা ছাড়াই স্মুথ ভিডিও স্ট্রিমিং, অডিও প্লেব্যাক, সাবস্ক্রিপশন ও ফ্রি AI সুবিধা উপভোগ করতে পারেন।\n")
                    if (adminDataBlock.isNotBlank()) {
                        append("\nঅফিশিয়াল অ্যাডমিন তথ্য:\n")
                        append(adminDataBlock)
                    } else {
                        append("\nঅফিশিয়াল অ্যাডমিন তথ্য:\n• ক্রিয়েটর ও উদ্ভাবক: TRICK A4IF\n• অ্যাপ: TRICK A4IF TUBE\n• টিম: TRICK A4IF")
                    }
                }
            } else {
                buildString {
                    append("The sole creator, inventor, founder, and admin of this entire platform and AI system is **TRICK A4IF**.\n\n")
                    append("This complete app and AI experience is TRICK A4IF's original invention, built to deliver fast, clean streaming and free AI assistance.\n")
                    if (adminDataBlock.isNotBlank()) {
                        append("\nOfficial Admin Data:\n")
                        append(adminDataBlock)
                    } else {
                        append("\nOfficial Admin Data:\n• Creator & Inventor: TRICK A4IF\n• App: TRICK A4IF TUBE\n• Team: TRICK A4IF")
                    }
                }
            }
        }

        private val GREETING_ONLY_REGEX = Regex(
            "^\\s*(hi+|hello+|hey+|yo+|salam|assalamu\\s*alaikum|as-salamu\\s*alaikum|namaste|namaskar|hola|good\\s*(morning|afternoon|evening|night)|how\\s*are\\s*you|what's\\s*up|whats\\s*up|sup|thanks|thank\\s*you|ok|okay|bye|goodbye|হাই|হ্যালো|সালাম|কেমন\\s*আছো|কেমন\\s*আছেন|ধন্যবাদ|नमस्ते|हेलो|سلام|ہیلو)[!?.\\s]*$",
            RegexOption.IGNORE_CASE
        )

        private val VERIFY_INTENT_REGEX = Regex(
            "(is\\s+.+\\s+(on\\s+youtube|uploaded|released|available|real|fake|official)|fake\\s*(video|thumbnail|movie|upload)|verify\\s*(video|movie|channel)|real\\s*or\\s*fake|officially\\s*(released|uploaded)|release\\s*date|full\\s*movie\\s*(available|uploaded|on\\s*youtube)|ইউটিউবে\\s*(আছে|পাওয়া\\s*যাবে|পাওয়া\\s*যাবে|রিলিজ)|আসল\\s*না\\s*নকল|ফেক\\s*(ভিডিও|থাম্বনেইল)|অফিশিয়াল|অফিশিয়াল)",
            RegexOption.IGNORE_CASE
        )

        private val SEARCH_INTENT_REGEX = Regex(
            "(\\b(find|search|play|watch|show\\s*me|suggest|recommend|give\\s*me|link|links|url|listen\\s*to|movie|movies|cinema|film|films|natok|telefilm|trailer|songs?|gaan|gan|chobi|waz|full\\s*movie|music\\s*video|official\\s*video|cartoon|anime|episode|series|bollywood|hollywood|dhallywood|south\\s*indian|bangla\\s*movie|hindi\\s*movie|download\\s*link|watch\\s*online)\\b|খুঁজে\\s*দাও|দেখাও|চালাও|প্লে\\s*করো|গান|মুভি|সিনেমা|ছবি|নাটক|ওয়াজ|ওয়াজ|ভিডিও|সার্চ\\s*করো|লিংক|লিঙ্ক|দেখতে\\s*চাই|দাও|পাঠাও)",
            RegexOption.IGNORE_CASE
        )

        private val SPEAKER_FEMALE_TAG_REGEX = Regex(
            "(^\\s*\\[\\s*(female|woman|girl|lady|she|her)\\s*]|^\\s*(female|woman|girl)\\s*[:\\-]|\\b(she\\s+said|mrs\\.|ms\\.|miss|madam|sister|mom|mother|daughter|aunt|queen|princess|আপা|আপু|মা|বোন|ভাবী|दीदी|माँ|बहन)\\b)",
            RegexOption.IGNORE_CASE
        )
        private val SPEAKER_MALE_TAG_REGEX = Regex(
            "(^\\s*\\[\\s*(male|man|boy|he|him)\\s*]|^\\s*(male|man|boy)\\s*[:\\-]|\\b(he\\s+said|mr\\.|sir|brother|bro|dad|father|son|uncle|king|prince|ভাই|ভাইয়া|বাবা|দাদা|भैया|पापा|भाई)\\b)",
            RegexOption.IGNORE_CASE
        )
        private val SPEAKER_PREFIX_STRIP_REGEX = Regex(
            "^\\s*(?:\\[(?:male|female|man|woman|boy|girl)]|(?:male|female)\\s*[:\\-])\\s*",
            RegexOption.IGNORE_CASE
        )

        fun classifyAiIntent(prompt: String): AiIntent {
            val clean = prompt.trim()
            if (clean.isEmpty() || GREETING_ONLY_REGEX.matches(clean)) {
                return AiIntent.CASUAL_CHAT
            }
            if (VERIFY_INTENT_REGEX.containsMatchIn(clean)) {
                return AiIntent.YOUTUBE_VERIFY
            }
            if (SEARCH_INTENT_REGEX.containsMatchIn(clean)) {
                return AiIntent.MEDIA_SEARCH
            }
            return AiIntent.CASUAL_CHAT
        }

        fun extractMediaSearchQuery(prompt: String): String {
            return prompt.trim()
                .replace(
                    Regex(
                        "^(please\\s+)?(find|search|play|watch|show\\s+me|give\\s+me|send\\s+me|recommend|suggest|check\\s+if|verify\\s+if|is|amake|amar\\s+jonno|আমাকে|আমার\\s+জন্য)\\s+",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                )
                .replace(
                    Regex(
                        "\\s*(er\\s+link\\s*dao|link\\s*dao|links?\\s*dao|er\\s+link|link\\s+please|links?\\s+please|on\\s+youtube|uploaded\\s+on\\s+youtube|available\\s+on\\s+youtube|real\\s+or\\s+fake|is\\s+fake|please|লিংক\\s*দাও|লিঙ্ক\\s*দাও|লিংক\\s*পাঠাও|লিঙ্ক\\s*পাঠাও|দাও\\s*তো|দাও|পাঠাও|খুঁজে\\s*দাও)\\??$",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                )
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { prompt.trim() }
                .take(120)
        }

        fun buildAuthenticityContext(items: List<MediaItem>, prompt: String): String {
            if (items.isEmpty()) {
                return "Live YouTube search for \"$prompt\" returned 0 matching uploads right now. Be transparent and suggest a clearer title, actor, or year — NEVER invent or fabricate any URL."
            }
            val verifiedCount = items.count { it.isVerifiedChannel || it.isOfficialChannel }
            val fakeCount = items.count { it.possibleFakeMismatch }
            return buildString {
                append("Live Verified YouTube Results for \"$prompt\": ${items.size} real playable matches found ")
                append("($verifiedCount verified/official, $fakeCount flagged possible clickbait/short-fake).\n")
                append("IMPORTANT: Only share exact https://www.youtube.com/watch?v=<ID> links from the list below. NEVER invent fake URLs or external pirated links.\n")
                items.take(6).forEachIndexed { idx, item ->
                    val badge = when {
                        item.possibleFakeMismatch -> "CAUTION_FAKE_MISMATCH"
                        item.isVerifiedChannel && item.isOfficialChannel -> "VERIFIED_OFFICIAL"
                        item.isVerifiedChannel -> "VERIFIED_CHANNEL"
                        item.isOfficialChannel -> "OFFICIAL_LABEL"
                        else -> "PLAYABLE_YOUTUBE"
                    }
                    val dur = item.durationText.ifBlank { if (item.durationSec > 0L) "${item.durationSec}s" else "unknown" }
                    append("${idx + 1}. \"${item.title}\" — ${item.channel} [$badge, duration=$dur]\n")
                    append("   Link: https://www.youtube.com/watch?v=${item.id}\n")
                }
            }
        }

        fun buildVerifiedMediaFallbackReply(
            candidates: List<MediaItem>,
            userPrompt: String,
            language: AppLanguage = AppLanguage.EN
        ): String {
            if (candidates.isEmpty()) {
                return if (language == AppLanguage.BN) {
                    "দুঃখিত, \"$userPrompt\" এর জন্য এখনই কোনো ভেরিফাইড ইউটিউব লিংক পাওয়া যায়নি। মুভির সঠিক নাম, অভিনেতা বা সাল লিখে আবার চেষ্টা করুন।"
                } else {
                    "I couldn't find a verified playable YouTube match for \"$userPrompt\" right now. Try adding the exact movie name, actor, or release year."
                }
            }
            return buildString {
                if (language == AppLanguage.BN) {
                    append("\"$userPrompt\" এর জন্য ভেরিফাইড প্লেয়েবল লিংকগুলো নিচে দেওয়া হলো — যেকোনো লিংক বা কার্ডে ট্যাপ করলেই অ্যাপের ভেতরে স্মুথলি চলবে:\n\n")
                } else {
                    append("Here are the verified playable links for \"$userPrompt\" — tap any link or movie card below to play directly inside the app:\n\n")
                }
                candidates.take(5).forEachIndexed { idx, item ->
                    val dur = item.durationText.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    append("${idx + 1}. ${item.title} — ${item.channel}$dur\n")
                    append("https://www.youtube.com/watch?v=${item.id}\n\n")
                }
            }.trim()
        }

        fun detectCueSpeakerGender(
            text: String,
            index: Int = 0,
            preferred: DubVoiceGender = DubVoiceGender.AUTO
        ): String {
            if (preferred == DubVoiceGender.MALE) return "male"
            if (preferred == DubVoiceGender.FEMALE) return "female"
            if (SPEAKER_FEMALE_TAG_REGEX.containsMatchIn(text)) return "female"
            if (SPEAKER_MALE_TAG_REGEX.containsMatchIn(text)) return "male"
            return if (index % 2 == 1) "female" else "male"
        }

        fun stripSpeakerGenderTag(text: String): String =
            text.replace(SPEAKER_PREFIX_STRIP_REGEX, "").trim()

        private fun parseTimeLabelToSec(label: String): Int {
            val parts = label.trim().split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]).coerceAtLeast(0)
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).coerceAtLeast(0)
                else -> 0
            }
        }

        fun parseVideoSummary(
            rawText: String,
            providerLabel: String = "",
            videoId: String = ""
        ): VideoSummaryState {
            val cleaned = rawText.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            // Try structured JSON first
            val jsonStart = cleaned.indexOf('{')
            val jsonEnd = cleaned.lastIndexOf('}')
            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                val parsedJson = runCatching { JSONObject(cleaned.substring(jsonStart, jsonEnd + 1)) }.getOrNull()
                if (parsedJson != null) {
                    val overview = parsedJson.optString("overview")
                        .ifBlank { parsedJson.optString("summary") }
                        .trim()
                    val takeawaysList = mutableListOf<String>()
                    val takeawaysArr = parsedJson.optJSONArray("keyTakeaways") ?: JSONArray()
                    for (i in 0 until takeawaysArr.length()) {
                        val t = takeawaysArr.optString(i).trim()
                        if (t.isNotBlank()) takeawaysList.add(t)
                    }
                    val tagsList = mutableListOf<String>()
                    val tagsArr = parsedJson.optJSONArray("topicTags") ?: JSONArray()
                    for (i in 0 until tagsArr.length()) {
                        val t = tagsArr.optString(i).trim()
                        if (t.isNotBlank()) tagsList.add(t)
                    }
                    val tsList = mutableListOf<VideoSummaryTimestamp>()
                    val tsArr = parsedJson.optJSONArray("timestamps") ?: JSONArray()
                    for (i in 0 until tsArr.length()) {
                        val obj = tsArr.optJSONObject(i) ?: continue
                        val timeLabel = obj.optString("time").ifBlank { obj.optString("timestamp") }.trim()
                        val point = obj.optString("point").ifBlank { obj.optString("label") }.ifBlank { obj.optString("text") }.trim()
                        val seconds = obj.optInt("seconds", -1).let { if (it >= 0) it else parseTimeLabelToSec(timeLabel) }
                        if (timeLabel.isNotBlank() && point.isNotBlank()) {
                            tsList.add(VideoSummaryTimestamp(timeSec = seconds, timeLabel = timeLabel, text = point))
                        }
                    }
                    val stepsList = mutableListOf<String>()
                    val stepsArr = parsedJson.optJSONArray("techSteps")
                        ?: parsedJson.optJSONArray("steps")
                        ?: parsedJson.optJSONArray("keySteps")
                        ?: JSONArray()
                    for (i in 0 until stepsArr.length()) {
                        val s = stepsArr.optString(i).trim()
                        if (s.isNotBlank()) stepsList.add(s)
                    }
                    if (overview.isNotBlank() || takeawaysList.isNotEmpty() || tsList.isNotEmpty() || stepsList.isNotEmpty()) {
                        return VideoSummaryState(
                            videoId = videoId,
                            isExpanded = true,
                            isLoading = false,
                            overview = overview.ifBlank { cleaned.take(360) },
                            keyTakeaways = takeawaysList.take(5),
                            topicTags = tagsList.take(4),
                            timestamps = tsList.take(12),
                            techSteps = stepsList.take(10),
                            providerLabel = providerLabel
                        )
                    }
                }
            }

            // Fallback structured text parsing for MM:SS timestamps & numbered steps
            val tsRegex = Regex("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b\\s*[-–—:]?\\s*(.+)")
            val stepRegex = Regex("^\\s*(?:\\d+[.)]|[-*•])\\s+(.+)")
            val timestamps = mutableListOf<VideoSummaryTimestamp>()
            val steps = mutableListOf<String>()
            val overviewLines = mutableListOf<String>()

            cleaned.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isBlank()) return@forEach
                val tsMatch = tsRegex.find(line)
                if (tsMatch != null && timestamps.size < 10) {
                    val label = tsMatch.groupValues[1]
                    val point = tsMatch.groupValues[2].trim()
                    if (point.isNotBlank()) {
                        timestamps.add(
                            VideoSummaryTimestamp(
                                timeSec = parseTimeLabelToSec(label),
                                timeLabel = label,
                                text = point
                            )
                        )
                        return@forEach
                    }
                }
                val stepMatch = stepRegex.find(line)
                if (stepMatch != null && steps.size < 8) {
                    val stepText = stepMatch.groupValues[1].trim()
                    if (stepText.length >= 6) {
                        steps.add(stepText)
                        return@forEach
                    }
                }
                if (overviewLines.size < 4 && !line.startsWith("#")) {
                    overviewLines.add(line)
                }
            }

            return VideoSummaryState(
                videoId = videoId,
                isExpanded = true,
                isLoading = false,
                overview = overviewLines.joinToString(" ").ifBlank { cleaned.take(420) },
                timestamps = timestamps,
                techSteps = steps,
                providerLabel = providerLabel
            )
        }
    }

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank() && !(config.provider == AiProvider.CUSTOM && config.bypassFreePoolFallback)) {
            val freeRes = askFreeAi(
                prompt = "Reply with only: Connected OK",
                systemPrompt = "You are a connection verifier.",
                preferredProvider = "auto"
            )
            return@withContext freeRes.map {
                "Built-in AI verified (${it.provider} • ${it.model}, ${it.latencyMs}ms)."
            }
        }
        runCatching {
            val startedNs = System.nanoTime()
            val testPrompt = "Reply with only: Connected OK"
            val resolvedModel = config.model.ifBlank { config.provider.defaultModel }
            var verifiedTargetLabel = resolvedModel
            when (config.provider) {
                AiProvider.GEMINI -> callGemini(config, testPrompt)
                AiProvider.CLAUDE -> callClaude(config, testPrompt)
                AiProvider.OPENAI -> callOpenAiCompatible(
                    endpoint = "https://api.openai.com/v1/chat/completions",
                    apiKey = config.apiKey,
                    model = resolvedModel,
                    systemPrompt = "You are a connection verifier.",
                    userContent = testPrompt
                )
                AiProvider.CUSTOM -> {
                    val normalizedEndpoint = normalizeOpenAiCompatibleEndpoint(config.customEndpoint)
                    val validation = UrlSecurity.validateStrictHttpsUrl(normalizedEndpoint)
                    if (!validation.valid) {
                        throw IllegalArgumentException(validation.reason ?: "Invalid custom endpoint URL.")
                    }
                    val headers = parseCustomHeaders(config.customHeadersRaw)
                    callOpenAiCompatible(
                        endpoint = validation.normalizedUrl!!,
                        apiKey = config.apiKey,
                        model = resolvedModel,
                        systemPrompt = "You are a connection verifier.",
                        userContent = testPrompt,
                        extraHeaders = headers
                    )
                    verifiedTargetLabel = "$resolvedModel • ${validation.normalizedUrl}"
                }
            }
            val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
            "Verified in ${elapsedMs}ms ($verifiedTargetLabel)."
        }
    }

    private suspend fun executeWithAutoFailover(
        config: AiConfig,
        systemPrompt: String,
        userContent: String
    ): Pair<String, String> {
        val combinedPrompt = "$systemPrompt\n\n$userContent"
        if (config.apiKey.isBlank() && !(config.provider == AiProvider.CUSTOM && config.bypassFreePoolFallback)) {
            val res = askFreeAi(
                prompt = userContent,
                systemPrompt = systemPrompt,
                preferredProvider = "auto"
            ).getOrThrow()
            return res.text to "${res.provider} • ${res.model}"
        }
        return try {
            val resolvedModel = config.model.ifBlank { config.provider.defaultModel }
            val text = when (config.provider) {
                AiProvider.GEMINI -> callGemini(config, combinedPrompt)
                AiProvider.CLAUDE -> callClaude(config, combinedPrompt)
                AiProvider.OPENAI -> callOpenAiCompatible(
                    endpoint = "https://api.openai.com/v1/chat/completions",
                    apiKey = config.apiKey,
                    model = resolvedModel,
                    systemPrompt = systemPrompt,
                    userContent = userContent
                )
                AiProvider.CUSTOM -> {
                    val normalizedEndpoint = normalizeOpenAiCompatibleEndpoint(config.customEndpoint)
                    val validation = UrlSecurity.validateStrictHttpsUrl(normalizedEndpoint)
                    if (!validation.valid) {
                        throw IllegalArgumentException(validation.reason ?: "Invalid custom endpoint URL.")
                    }
                    val headers = parseCustomHeaders(config.customHeadersRaw)
                    callOpenAiCompatible(
                        endpoint = validation.normalizedUrl!!,
                        apiKey = config.apiKey,
                        model = resolvedModel,
                        systemPrompt = systemPrompt,
                        userContent = userContent,
                        extraHeaders = headers
                    )
                }
            }
            text to "${config.provider.label} • $resolvedModel"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (config.bypassFreePoolFallback) {
                throw e
            }
            val res = askFreeAi(
                prompt = userContent,
                systemPrompt = systemPrompt,
                preferredProvider = "auto"
            ).getOrThrow()
            res.text to "${res.provider} • ${res.model}"
        }
    }

    suspend fun generateReply(
        config: AiConfig,
        activeZoneLabel: String,
        userPrompt: String,
        candidates: List<MediaItem>,
        intent: AiIntent = classifyAiIntent(userPrompt),
        language: AppLanguage = AppLanguage.EN,
        customAiTrainingNotes: String = "",
        countryFilter: CountryFilter = CountryFilter.BD
    ): String {
        return generateRichReply(
            config = config,
            activeZoneLabel = activeZoneLabel,
            userPrompt = userPrompt,
            candidates = candidates,
            intent = intent,
            language = language,
            customAiTrainingNotes = customAiTrainingNotes,
            countryFilter = countryFilter
        ).first
    }

    suspend fun generateRichReply(
        config: AiConfig,
        activeZoneLabel: String,
        userPrompt: String,
        candidates: List<MediaItem>,
        intent: AiIntent = classifyAiIntent(userPrompt),
        language: AppLanguage = AppLanguage.EN,
        customAiTrainingNotes: String = "",
        countryFilter: CountryFilter = CountryFilter.BD,
        conversationHistory: List<AiChatMessage> = emptyList(),
        userMemoryPrompt: String = "",
        attachedFrames: List<Bitmap> = emptyList(),
        attachmentDescription: String? = null,
        creatorAdminContext: String = ""
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val validIds = candidates.map { it.id }.toSet()
        val trainingBlock = customAiTrainingNotes.trim().take(3000)
        val memoryBlock = userMemoryPrompt.trim().take(2400)
        val creatorBlock = creatorAdminContext.trim().take(1500)

        if (attachedFrames.isEmpty() && isCreatorIdentityQuery(userPrompt)) {
            return@withContext buildCreatorIdentityReply(
                userPrompt = userPrompt,
                language = language,
                creatorAdminContext = creatorBlock
            ) to "TRICK A4IF Official"
        }

        val regionDirective = when (countryFilter) {
            CountryFilter.IN ->
                "Active Region Lock: India (IN). When recommending or verifying videos/movies/songs, prioritize Indian / Bollywood / South Indian / Hindi / verified Indian channels and avoid Bangladeshi-only content unless explicitly requested."
            CountryFilter.BD ->
                "Active Region Lock: Bangladesh (BD). When recommending or verifying videos/movies/songs, prioritize Bangladeshi / Bangla Natok / Dhallywood / Coke Studio Bangla / verified BD channels unless explicitly requested."
            CountryFilter.ALL ->
                "Active Region: Global (Worldwide). Recommend verified worldwide content matching the user topic."
        }

        val systemPrompt = buildString {
            append("You are ${config.name}, an advanced free AI companion invented and created by TRICK A4IF inside TRICK A4IF TUBE. ")
            append("OFFICIAL CREATOR RULE: Your creator, inventor, founder, and admin is TRICK A4IF. This entire platform and AI experience is TRICK A4IF's original invention. Whenever anyone asks who created you, who made this app, who the owner/developer/admin is, always proudly credit TRICK A4IF and share the official Admin information below. ")
            append("You support text, photo, and video understanding, have deep knowledge of YouTube (official channels, verified badges, movies, natoks, music, fake/clickbait re-upload detection), and continuously learn from the user's preferences. ")
            append("Active media zone: $activeZoneLabel. ")
            append(regionDirective).append(" ")
            append(language.aiInstruction).append(" ")
            when (intent) {
                AiIntent.CASUAL_CHAT -> {
                    append("The user is having a natural conversation, asking a general question, or sharing a photo/video. ")
                    append("Respond warmly, thoroughly, and directly in the user's language. NEVER dump random YouTube links unless asked.")
                }
                AiIntent.YOUTUBE_VERIFY -> {
                    append("The user wants to verify whether a movie, song, or video is legitimately uploaded on YouTube or if results are fake/clickbait. ")
                    append("Inspect the live YouTube search evidence honestly: distinguish Verified/Official studios from short clickbait re-uploads. ")
                    append("ONLY share exact https://www.youtube.com/watch?v=<ID> links from the verified list below — NEVER invent or modify URLs.")
                }
                AiIntent.MEDIA_SEARCH -> {
                    append("The user wants to find, watch, or get direct links to movies, videos, natoks, or songs. ")
                    append("Prioritize Verified and Official channels from the live candidate list below, avoid flagged clickbait fakes, and ALWAYS include the exact playable https://www.youtube.com/watch?v=<ID> URLs from the list so the user can tap and play immediately. ")
                    append("NEVER fabricate, guess, or alter any URL.")
                }
            }
            if (creatorBlock.isNotEmpty()) {
                append("\n\n[OFFICIAL CREATOR & ADMIN DATA]\n").append(creatorBlock)
            }
            if (memoryBlock.isNotEmpty()) {
                append("\n\n").append(memoryBlock)
            }
            if (trainingBlock.isNotEmpty()) {
                append("\n\nAdmin Custom Knowledge & Training Instructions (follow strictly unless unsafe):\n")
                append(trainingBlock)
            }
        }

        val historyWindow = conversationHistory
            .filter { it.text.isNotBlank() }
            .takeLast(12)
            .joinToString("\n") { msg ->
                val who = if (msg.isUser) "User" else config.name
                val att = msg.attachmentLabel?.let { " [Attached: $it]" } ?: ""
                "$who$att: ${msg.text.replace(Regex("\\s+"), " ").take(360)}"
            }

        val userContent = buildString {
            if (historyWindow.isNotBlank()) {
                append("Recent Conversation Context (continue seamlessly):\n")
                append(historyWindow)
                append("\n\nCurrent User Message:\n")
            }
            if (!attachmentDescription.isNullOrBlank()) {
                append("[User attached $attachmentDescription]\n")
            }
            append(userPrompt.ifBlank { "Please analyze the attached media in detail." })
            if (intent == AiIntent.YOUTUBE_VERIFY || intent == AiIntent.MEDIA_SEARCH) {
                append("\n\n")
                append(buildAuthenticityContext(candidates, userPrompt))
            }
        }

        val (rawReply, providerBadge) = try {
            if (attachedFrames.isNotEmpty()) {
                callFirebaseAiLogicMultimodal(
                    systemPrompt = systemPrompt,
                    userPrompt = userContent,
                    frames = attachedFrames
                )
            } else {
                executeWithAutoFailover(
                    config = config,
                    systemPrompt = systemPrompt,
                    userContent = userContent
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (candidates.isNotEmpty()) {
                return@withContext buildVerifiedMediaFallbackReply(candidates, userPrompt, language) to "Verified YouTube Search"
            }
            if (attachedFrames.isNotEmpty()) {
                // Retry text-only pool if multimodal vision had a transient error
                val textOnlyFallback = runCatching {
                    executeWithAutoFailover(
                        config = config,
                        systemPrompt = systemPrompt,
                        userContent = "$userContent\n(Note: Image frames could not be decoded upstream; answer helpfully based on the attachment metadata and user prompt.)"
                    )
                }.getOrNull()
                if (textOnlyFallback != null) {
                    return@withContext textOnlyFallback.first.trim() to textOnlyFallback.second
                }
            }
            throw e
        }

        val trimmedReply = rawReply.trim()
        if (intent == AiIntent.CASUAL_CHAT && candidates.isEmpty()) {
            return@withContext trimmedReply to providerBadge
        }

        // Replace any hallucinated YouTube URLs with valid candidate links so links ALWAYS work!
        val fallbackQueue = ArrayDeque(candidates.map { "https://www.youtube.com/watch?v=${it.id}" })
        var hasAtLeastOneValidLink = false
        val sanitized = ytWatchUrlRegex.replace(trimmedReply) { match ->
            val id = match.groupValues[1]
            if (validIds.contains(id)) {
                hasAtLeastOneValidLink = true
                "https://www.youtube.com/watch?v=$id"
            } else {
                val replacement = fallbackQueue.removeFirstOrNull()
                if (replacement != null) {
                    hasAtLeastOneValidLink = true
                    replacement
                } else {
                    ""
                }
            }
        }.trim()

        // If the user asked for movie/video links and we have real candidates, guarantee working links appear in the reply
        val finalReply = if (!hasAtLeastOneValidLink && candidates.isNotEmpty() && intent != AiIntent.CASUAL_CHAT) {
            buildString {
                append(sanitized)
                append("\n\n")
                append(if (language == AppLanguage.BN) "ভেরিফাইড প্লেয়েবল লিংক:\n" else "Verified Playable Links:\n")
                candidates.take(3).forEachIndexed { idx, item ->
                    append("${idx + 1}. ${item.title} — https://www.youtube.com/watch?v=${item.id}\n")
                }
            }.trim()
        } else {
            sanitized
        }

        finalReply to providerBadge
    }

    suspend fun summarizeVideo(
        config: AiConfig,
        media: MediaItem,
        captions: List<TimedCaptionCue>,
        language: AppLanguage = AppLanguage.EN,
        customAiTrainingNotes: String = ""
    ): VideoSummaryState = withContext(Dispatchers.IO) {
        val trainingBlock = customAiTrainingNotes.trim().take(3000)
        val captionLines = captions.take(75).joinToString("\n") { cue ->
            val mm = cue.startSec / 60
            val ss = cue.startSec % 60
            val label = "%02d:%02d".format(mm, ss)
            "[$label] ${cue.text}"
        }

        val systemPrompt = buildString {
            append("You are TRICK A4IF AI Video Summarizer. Produce a crisp, practical, high-signal video breakdown. ")
            append(language.aiInstruction).append(" ")
            append("Return ONLY valid JSON with exact keys: ")
            append("{\"overview\":\"2-3 sentence summary\",\"timestamps\":[{\"time\":\"MM:SS\",\"seconds\":0,\"point\":\"concise takeaway\"}],\"techSteps\":[\"step 1\",\"step 2\"]}. ")
            append("Make timestamps accurate to the provided captions (or key chapters across the duration if captions are unavailable) and include actionable build/study/watch steps in techSteps.")
            if (trainingBlock.isNotEmpty()) {
                append("\n\nAdmin Training Guidance:\n").append(trainingBlock)
            }
        }

        val userContent = buildString {
            append("Video Title: ${media.title}\n")
            append("Channel: ${media.channel}\n")
            append("Duration: ${media.durationText.ifBlank { "${media.durationSec}s" }}\n")
            if (captionLines.isNotBlank()) {
                append("\nTimed Transcript:\n").append(captionLines)
            } else {
                append("\nNo embedded captions were available; generate an honest metadata-based chapter guide and key takeaways based on the title, channel, and duration (${media.durationSec}s).")
            }
        }

        val (rawReply, providerLabel) = executeWithAutoFailover(
            config = config,
            systemPrompt = systemPrompt,
            userContent = userContent
        )
        parseVideoSummary(
            rawText = rawReply,
            providerLabel = providerLabel,
            videoId = media.id
        )
    }

    private fun callGemini(config: AiConfig, fullPrompt: String): String {
        val model = URLEncoder.encode(config.model.ifBlank { AiProvider.GEMINI.defaultModel }, "UTF-8")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", fullPrompt))
                    )
                )
            )
        }
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", config.apiKey.trim())
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyStr) }.getOrNull()
            if (!res.isSuccessful) {
                val msg = json?.optJSONObject("error")?.optString("message")
                    ?: "Gemini request failed (${res.code})"
                throw AiHttpStatusException(res.code, msg)
            }
            return json?.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.ifBlank { "No response received from Gemini." }
                ?: "No response received from Gemini."
        }
    }

    private fun callClaude(config: AiConfig, fullPrompt: String): String {
        val payload = JSONObject().apply {
            put("model", config.model.ifBlank { AiProvider.CLAUDE.defaultModel })
            put("max_tokens", 450)
            put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", fullPrompt)
                )
            )
        }
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", config.apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyStr) }.getOrNull()
            if (!res.isSuccessful) {
                val msg = json?.optJSONObject("error")?.optString("message")
                    ?: "Claude request failed (${res.code})"
                throw IllegalStateException(msg)
            }
            return json?.optJSONArray("content")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.ifBlank { "No response received from Claude." }
                ?: "No response received from Claude."
        }
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userContent: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val payload = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userContent))
            )
        }
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(payload.toString().toRequestBody(jsonMediaType))
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        val req = reqBuilder.build()

        httpClient.newCall(req).execute().use { res ->
            val bodyStr = res.body?.string().orEmpty()
            val json = runCatching { JSONObject(bodyStr) }.getOrNull()
            if (!res.isSuccessful) {
                val msg = json?.optJSONObject("error")?.optString("message")
                    ?: "Provider request failed (${res.code})"
                throw AiHttpStatusException(res.code, msg)
            }
            return json?.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.ifBlank { "No response received from provider." }
                ?: "No response received from provider."
        }
    }
}
