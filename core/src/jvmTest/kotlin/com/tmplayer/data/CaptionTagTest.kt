package com.tmplayer.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptionTagTest {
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
