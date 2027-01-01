package com.tmplayer.data

/** Only a standalone hashtag selects exact mode. Mixed queries keep normal search. */
internal class CaptionTag private constructor(private val name: String) {
    fun matches(caption: String): Boolean {
        var start = 0
        while (start < caption.length) {
            val i = caption.indexOf('#', start)
            if (i < 0) return false
            start = i + 1
            val end = start + name.length
            if ((i == 0 || !part(caption[i - 1])) &&
                caption.startsWith(name, start, ignoreCase = true) &&
                (end == caption.length || !part(caption[end]))
            ) return true
        }
        return false
    }

    companion object {
        private fun part(c: Char) = c == '_' || c.isLetterOrDigit() ||
            c.category == CharCategory.NON_SPACING_MARK || c.category == CharCategory.COMBINING_SPACING_MARK

        fun parse(text: String): CaptionTag? {
            if (!text.startsWith('#') || text.length < 2) return null
            val name = text.substring(1)
            return if (name.all(::part)) CaptionTag(name) else null
        }
    }
}
