package com.tmplayer.data

/** Local excerpts only. Never store a partial hashtag as a shorter, different tag. */
internal object CaptionIndex {
    const val LIMIT = 384

    fun excerpt(text: String): String {
        var end = minOf(text.length, LIMIT)
        if (end < text.length && CaptionTag.part(text[end])) {
            var i = end
            while (i > 0 && CaptionTag.part(text[i - 1])) i--
            if (i > 0 && text[i - 1] == '#') end = i - 1
        }
        if (end > 0 && text[end - 1].isHighSurrogate()) end--
        return buildString(end) {
            for (i in 0 until end) append(if (text[i] < ' ') ' ' else text[i])
        }
    }

    fun tags(text: String): Set<String> {
        val seen = linkedSetOf<String>()
        var pos = 0
        while (pos < text.length) {
            val start = text.indexOf('#', pos)
            if (start < 0) break
            pos = start + 1
            if (start > 0 && CaptionTag.part(text[start - 1])) continue
            while (pos < text.length && CaptionTag.part(text[pos])) pos++
            if (pos - start in 2..80) seen.add(text.substring(start, pos).lowercase())
        }
        return seen
    }

    fun popular(captions: Sequence<String>): List<Pair<String, Int>> {
        val counts = mutableMapOf<String, Int>()
        for (caption in captions) {
            if ('#' !in caption) continue
            for (tag in tags(caption)) {
                if (counts.size < 4096 || tag in counts) counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(16).map { it.key to it.value }
    }
}
