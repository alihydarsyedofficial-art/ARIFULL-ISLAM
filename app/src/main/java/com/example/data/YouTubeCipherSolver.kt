package com.example.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Safe, zero-eval YouTube `signatureCipher` / `cipher` decipherer.
 * Parses the classic `sig` transform op sequence (reverse / splice / swap) from YouTube's
 * player `base.js` using pure string/regex matching — NO WebView JS execution, NO eval().
 * Caches extracted op sequences in memory for 1 hour so repeated lookups are instant.
 *
 * Honest scope note: this solves `signatureCipher` / `cipher` URL signatures only.
 * Full `n`-parameter (`nsig`) VM de-throttling requires a sandboxed JS interpreter.
 */
object YouTubeCipherSolver {

    sealed class SigOp {
        data object Reverse : SigOp()
        data class Splice(val index: Int) : SigOp()
        data class Swap(val index: Int) : SigOp()
    }

    data class CipherParams(
        val url: String,
        val signature: String,
        val sigParamName: String
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var cachedPlayerUrl: String = ""

    @Volatile
    private var cachedOps: List<SigOp> = emptyList()

    @Volatile
    private var cachedAtMs: Long = 0L

    private const val CACHE_TTL_MS = 60 * 60 * 1000L

    fun parseCipherQuery(rawCipher: String): CipherParams? {
        if (rawCipher.isBlank()) return null
        val map = LinkedHashMap<String, String>()
        for (pair in rawCipher.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
            val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
            if (k.isNotBlank()) map[k] = v
        }
        val url = map["url"].orEmpty().trim()
        val sig = map["s"].orEmpty().trim()
        if (!url.startsWith("https://") || sig.isBlank()) return null
        val sp = map["sp"].orEmpty().trim().ifBlank { "signature" }
        return CipherParams(url = url, signature = sig, sigParamName = sp)
    }

    fun applySigOps(signature: String, ops: List<SigOp>): String {
        if (signature.isEmpty() || ops.isEmpty()) return signature
        val chars = signature.toCharArray().toMutableList()
        for (op in ops) {
            when (op) {
                SigOp.Reverse -> chars.reverse()
                is SigOp.Splice -> {
                    val count = op.index.coerceIn(0, chars.size)
                    repeat(count) { if (chars.isNotEmpty()) chars.removeAt(0) }
                }
                is SigOp.Swap -> {
                    if (chars.isNotEmpty()) {
                        val pos = ((op.index % chars.size) + chars.size) % chars.size
                        val tmp = chars[0]
                        chars[0] = chars[pos]
                        chars[pos] = tmp
                    }
                }
            }
        }
        return chars.joinToString("")
    }

    fun extractSigOpsFromPlayerJs(js: String): List<SigOp> {
        if (js.isBlank()) return emptyList()
        // 1) Find decipher entry function: `function(a){a=a.split("");XY.ab(a,12);...return a.join("")}`
        val funcRegex = Regex(
            """(?:[a-zA-Z0-9$]+=function\(a\)|function\s+[a-zA-Z0-9$]+\(a\))\s*\{\s*a=a\.split\(""\);(.*?)return\s+a\.join\(""\)""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        val body = funcRegex.find(js)?.groupValues?.getOrNull(1) ?: return emptyList()
        val callRegex = Regex("""([a-zA-Z0-9$]+)(?:\.([a-zA-Z0-9$]+)|\[["']([a-zA-Z0-9$]+)["']\])\(a(?:,(\d+))?\)""")
        val calls = callRegex.findAll(body).toList()
        if (calls.isEmpty()) return emptyList()

        val helperName = calls.first().groupValues[1]
        val escapedHelper = Regex.escape(helperName)
        val helperRegex = Regex(
            """var\s+$escapedHelper\s*=\s*\{(.*?)\}\s*;""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        val helperBody = helperRegex.find(js)?.groupValues?.getOrNull(1) ?: return emptyList()

        // Classify helper methods safely
        val methodTypes = HashMap<String, String>()
        val methodRegex = Regex("""([a-zA-Z0-9$]+)\s*:\s*function\s*\([^)]*\)\s*\{([^}]*)\}""")
        for (m in methodRegex.findAll(helperBody)) {
            val mName = m.groupValues[1]
            val mBody = m.groupValues[2]
            when {
                mBody.contains("reverse(") -> methodTypes[mName] = "reverse"
                mBody.contains("splice(") -> methodTypes[mName] = "splice"
                mBody.contains("a[0]") && mBody.contains("length") -> methodTypes[mName] = "swap"
            }
        }
        if (methodTypes.isEmpty()) return emptyList()

        val ops = mutableListOf<SigOp>()
        for (c in calls) {
            if (c.groupValues[1] != helperName) continue
            val mName = c.groupValues[2].ifBlank { c.groupValues[3] }
            val arg = c.groupValues[4].toIntOrNull() ?: 0
            when (methodTypes[mName]) {
                "reverse" -> ops.add(SigOp.Reverse)
                "splice" -> ops.add(SigOp.Splice(arg))
                "swap" -> ops.add(SigOp.Swap(arg))
            }
        }
        return ops
    }

    fun appendSignatureToUrl(baseUrl: String, sigParamName: String, decipheredSig: String): String {
        val sep = if (baseUrl.contains('?')) '&' else '?'
        val encodedName = URLEncoder.encode(sigParamName.ifBlank { "signature" }, "UTF-8")
        val encodedVal = URLEncoder.encode(decipheredSig, "UTF-8")
        return "$baseUrl${sep}${encodedName}=${encodedVal}"
    }

    fun fetchActiveSigOps(videoId: String): List<SigOp> {
        val now = System.currentTimeMillis()
        if (cachedOps.isNotEmpty() && now - cachedAtMs < CACHE_TTL_MS) {
            return cachedOps
        }
        return runCatching {
            val watchReq = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                )
                .build()
            val html = httpClient.newCall(watchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                resp.body?.string().orEmpty()
            }
            val jsRel = Regex("""/s/player/[a-zA-Z0-9_-]+/player_ias\.vflset/[a-zA-Z_]+/base\.js""")
                .find(html)?.value
                ?: Regex(""""jsUrl"\s*:\s*"([^"]*base\.js)"""").find(html)?.groupValues?.getOrNull(1)
                    ?.replace("\\/", "/")
                ?: return@runCatching emptyList()
            val jsUrl = if (jsRel.startsWith("http")) jsRel else "https://www.youtube.com$jsRel"
            if (jsUrl == cachedPlayerUrl && cachedOps.isNotEmpty()) {
                cachedAtMs = now
                return@runCatching cachedOps
            }
            val jsReq = Request.Builder()
                .url(jsUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                )
                .build()
            val jsBody = httpClient.newCall(jsReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                resp.body?.string().orEmpty()
            }
            val ops = extractSigOpsFromPlayerJs(jsBody)
            if (ops.isNotEmpty()) {
                cachedPlayerUrl = jsUrl
                cachedOps = ops
                cachedAtMs = now
            }
            ops
        }.getOrDefault(emptyList())
    }

    fun decipherFormatUrl(rawCipher: String, ops: List<SigOp>): String? {
        if (ops.isEmpty()) return null
        val params = parseCipherQuery(rawCipher) ?: return null
        val solved = applySigOps(params.signature, ops)
        if (solved.isBlank()) return null
        return appendSignatureToUrl(params.url, params.sigParamName, solved)
    }
}
