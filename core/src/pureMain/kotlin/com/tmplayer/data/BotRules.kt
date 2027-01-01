package com.tmplayer.data

object BotRules {
    private val handle = Regex("[a-zA-Z][a-zA-Z0-9_]{3,31}")
    private val link = Regex("""https://[^\s<>"，。！？）】]+""")
    private val post = Regex("""https://t\.me/(?:c/[0-9]+|[A-Za-z][A-Za-z0-9_]{3,31})/[1-9][0-9]*""")
    private val host = Regex("""(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,24}""")

    fun username(raw: String) = raw.trim().removePrefix("@").takeIf { handle.matches(it) }
    fun searchable(q: String) = q.isNotBlank() && q.length <= 200 && !q.trimStart().startsWith('/') &&
        q.none { it < ' ' || it.category == CharCategory.FORMAT }

    fun links(text: String, extra: List<String>): List<String> =
        (extra + link.findAll(text).map { it.value.trimEnd('.', ',', ')') }).asSequence().filter { url ->
            url.startsWith("https://") && url.length <= 2048 &&
                url.none { it.isWhitespace() || it == '\\' || it < ' ' || it.category == CharCategory.FORMAT } &&
                host.matches(DiscoveryRules.domain(url))
        }.distinct().take(20).toList()

    fun isPost(url: String) = post.matches(url)
    fun blocked(text: String, words: String): Boolean =
        words.split(',', '，', '\n').any { it.isNotBlank() && text.contains(it.trim(), ignoreCase = true) }

    fun accepts(id: Long, after: Long, outgoing: Boolean, sender: Long?, bot: Long) =
        id > after && !outgoing && sender == bot

    /** Preserve the first position and prefer a playable result or a better cover. */
    fun <T> merge(old: List<T>, page: List<T>, key: (T) -> String, quality: (T) -> Int): List<T> {
        val rows = linkedMapOf<String, T>()
        for (hit in old + page) {
            val id = key(hit)
            val prior = rows[id]
            if (prior == null && rows.size < 200 || prior != null && quality(hit) > quality(prior)) rows[id] = hit
        }
        return rows.values.toList()
    }
}
