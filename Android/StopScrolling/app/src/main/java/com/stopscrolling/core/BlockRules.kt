package com.stopscrolling.core

import java.net.URI

/**
 * Pure domain rules. Keeping them free of Android types makes them testable
 * on the JVM and keeps the accessibility service fast.
 */
object BlockRules {

    /**
     * TikTok's primary domains plus the CDN/API domains its clients use to load
     * feeds and media. Suffix matching also covers every subdomain.
     *
     * We intentionally do not block generic ByteDance infrastructure such as
     * bytedance.com because that would affect unrelated apps (for example CapCut).
     */
    val tiktokDomains: List<String> = listOf(
        "tiktok.com",
        "tiktokv.com",
        "tiktokv.us",
        "tiktokv.eu",
        "tiktokcdn.com",
        "tiktokcdn-us.com",
        "tiktokcdn-eu.com",
        "tiktokcdn-in.com",
        "tiktokcdn.co",
        "tiktokrow-cdn.com",
        "tiktokglobal.com",
        "tiktokd.org",
        "ttlivecdn.com",
        "ttwstatic.com",
        "musical.ly",
        "muscdn.com",
        "byteoversea.com",
        "ibytedtos.com",
        "ibyteimg.com",
        "snssdk.com",
        "amemv.com",
        "douyin.com",
        "douyinpic.com",
        "douyinvod.com",
    )

    private val tiktokDomainAlternation: String = tiktokDomains
        .sortedByDescending { it.length }
        .joinToString("|") { Regex.escape(it) }

    /**
     * Fallback for strings that are not a parseable URL but still contain a
     * TikTok address (for example a page title followed by a link).
     */
    private val tiktokUrlRegex = Regex(
        "(?i)(?:https?://)?(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)*(?:$tiktokDomainAlternation)(?::\\d+)?(?:[/?#\\s\"'<>]|$)",
    )

    private val shortsUrlRegex = Regex(
        "(?i)(?:https?://)?(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)*(?:youtube\\.com|youtu\\.be)/shorts(?:[/?#\\s\"'<>]|$)",
    )

    fun isTikTokHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return false
        return tiktokDomains.any { domain ->
            normalized == domain || normalized.endsWith(".$domain")
        }
    }

    fun isYouTubeHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val normalized = normalizeHost(host)
        return normalized == "youtube.com" ||
            normalized.endsWith(".youtube.com") ||
            normalized == "youtu.be"
    }

    /** Used by the DNS proxy for both A and AAAA questions. */
    fun shouldBlockDnsName(qname: String?): Boolean = isTikTokHost(qname)

    /** Used for the browser URL bar and accessibility event text. */
    fun containsTikTokUrl(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val normalized = normalizeText(text)
        val uri = parseUri(normalized)
        if (uri?.host != null) return isTikTokHost(uri.host)
        // A bare host such as "tiktok.com" from an address bar.
        val hostCandidate = normalized
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .trim()
        if (isTikTokHost(hostCandidate)) return true
        // Last resort for text that is not a parseable URL.
        return tiktokUrlRegex.containsMatchIn(normalized)
    }

    /** Used by FULL OPTIMIZER to block the whole YouTube website, not only Shorts. */
    fun containsYouTubeUrl(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val normalized = normalizeText(text)
        val uri = parseUri(normalized)
        if (uri?.host != null) return isYouTubeHost(uri.host)
        val hostCandidate = normalized
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .trim()
        return isYouTubeHost(hostCandidate)
    }

    /** Used for the browser URL bar and accessibility event text. */
    fun containsShortsUrl(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val normalized = normalizeText(text)
        val uri = parseUri(normalized)
        if (uri?.host != null) {
            if (!isYouTubeHost(uri.host)) return false
            val path = uri.path.orEmpty()
            return path == "/shorts" || path.startsWith("/shorts/")
        }
        return shortsUrlRegex.containsMatchIn(normalized)
    }

    fun normalizeHost(host: String): String =
        host.trim().trimEnd('.').lowercase()

    private fun normalizeText(text: String): String =
        text.trim()
            .trim('"', '\'', '«', '»')
            .replace('\u200B', ' ')
            .replace('\u200C', ' ')
            .replace('\u200D', ' ')
            .replace('\uFEFF', ' ')

    private fun parseUri(text: String): URI? {
        if (text.contains('\n') || text.contains('\r')) return null
        val withScheme = when {
            text.startsWith("http://", ignoreCase = true) -> text
            text.startsWith("https://", ignoreCase = true) -> text
            else -> "https://$text"
        }
        return runCatching { URI(withScheme) }.getOrNull()
    }
}
