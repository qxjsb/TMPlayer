package com.tmplayer.data

/** Missing audience sizes contribute no reach. Counts are snapshots, not unique viewers. */
data class Audience(val views: Int, val reactions: Int, val replies: Int) {
    fun score(members: Int?): Double {
        val seen = views.coerceAtLeast(0).toDouble()
        val reach = if (members != null && members > 0) (seen / members).coerceAtMost(1.0) else 0.0
        // Smooth tiny samples and cap unusually active threads.
        val engagement = (reactions.coerceAtLeast(0).toDouble() + 2.0 * replies.coerceAtLeast(0)) / (seen + 100)
        return reach + 8.0 * engagement.coerceAtMost(0.5)
    }
}

object DiscoveryRules {
    private val ads = listOf("加群推广", "广告合作", "点击赚钱", "博彩", "返利", "招代理", "限时优惠", "sponsored", "promo code")
    private val clues = listOf("视频", "观看", "正片", "播放", "电影", "動画", "視聴", "watch", "video", "▶")
    private val host = Regex("""(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,24}""")
    private val url = Regex("""https://[^\s<>"，。！？）】]+""")

    fun external(caption: String, hidden: List<String> = emptyList()): String? {
        if (caption.isBlank() || ads.any { caption.contains(it, true) }) return null
        val words = url.replace(caption, " ")
        if (CaptionIndex.tags(words).isEmpty() && clues.none { words.contains(it, true) }) return null
        val candidates = (hidden + url.findAll(caption).map { it.value.trimEnd('.', ',', ')') }).distinct()
        val link = candidates.singleOrNull() ?: return null
        if (!link.startsWith("https://") || link.length > 2048 || link.any {
                it.isWhitespace() || it == '\\' || it < ' ' || it.category == CharCategory.FORMAT
            }) return null
        val domain = domain(link)
        if (!host.matches(domain) || domain == "t.me" || domain.endsWith(".t.me") ||
            domain == "telegram.me" || domain.endsWith(".local") || domain.endsWith(".localhost")
        ) return null
        return link
    }

    fun domain(link: String) = link.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore('#').lowercase()

    fun sections(captions: Sequence<String>) = CaptionIndex.popular(captions)
    fun matches(caption: String, tag: String) = CaptionTag.parse(tag)?.matches(caption) == true
}
