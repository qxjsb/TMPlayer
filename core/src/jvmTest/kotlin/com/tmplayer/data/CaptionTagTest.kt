package com.tmplayer.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptionTagTest {
    @Test fun excerptKeepsTheDiskFormatAndDropsPartialTags() {
        assertTrue(CaptionIndex.excerpt("a\tb\nc\rd") == "a b c d")
        val left = " ".repeat(CaptionIndex.LIMIT - 3)
        assertTrue(CaptionIndex.excerpt(left + "#电影节") == left)
        assertTrue(CaptionIndex.excerpt(left + "#电影 ") == left + "#电影")
        assertFalse(CaptionIndex.excerpt(left + "ab📺").last().isHighSurrogate())
    }

    @Test fun popularTagsCountVideosNotOccurrences() {
        val tags = CaptionIndex.popular(sequenceOf("#A #a #映画 #映画", "abc#b #a #电影"))
        assertTrue(tags.first() == ("#a" to 2))
        assertTrue(tags.toMap() == mapOf("#a" to 2, "#映画" to 1, "#电影" to 1))
        assertTrue(CaptionIndex.popular((1..80).asSequence().map { "#tag$it" }).size == 16)
    }

    @Test fun boundaries() {
        val tag = checkNotNull(CaptionTag.parse("#电影"))
        assertTrue(tag.matches("#电影节，#电影！"))
        assertFalse(tag.matches("电影 #电影节 #电影_1 abc#电影"))
        assertTrue(checkNotNull(CaptionTag.parse("#ドラマ_A1")).matches("📺 #ドラマ_a1"))
    }

    @Test fun ordinarySearchIsUnchanged() {
        for (q in listOf("", "#", "电影", "#电影 原声", "#A#B")) assertNull(CaptionTag.parse(q))
    }
}
