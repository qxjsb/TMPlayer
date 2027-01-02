package com.tmplayer.data

import kotlin.test.*

class BotRulesTest {
    @Test fun recipientsAndCommands() {
        assertEquals("FindBot", BotRules.username(" @FindBot "))
        for (bad in listOf("@@", "t.me/FindBot", "a b", "@@FindBot", "bot\nsecond")) assertNull(BotRules.username(bad))
        assertTrue(BotRules.searchable("日本語 纪录片"))
        for (bad in listOf(" ", " /start", "abc\ndef", "a".repeat(201), "a\u202eb")) assertFalse(BotRules.searchable(bad))
    }

    @Test fun multipleLinksAndButtons() {
        val post = "https://t.me/abcdef/123"
        val privatePost = "https://t.me/c/123/45"
        assertEquals(listOf(post, privatePost), BotRules.links("观看 $post。 $privatePost", listOf(post, "javascript:alert(1)")))
        assertTrue(BotRules.isPost(post))
        assertTrue(BotRules.isPost(privatePost))
        assertFalse(BotRules.isPost("https://t.me/+invite"))
        assertFalse(BotRules.isPost("https://t.me.evil.org/abcdef/1"))
        assertEquals(emptyList(), BotRules.links("https://x.org@evil.org https://127.0.0.1", emptyList()))
    }

    @Test fun onlyFreshIncomingBotMessages() {
        assertTrue(BotRules.accepts(12, 10, false, 4, 4))
        assertFalse(BotRules.accepts(10, 10, false, 4, 4))
        assertFalse(BotRules.accepts(12, 10, true, 4, 4))
        assertFalse(BotRules.accepts(12, 10, false, 3, 4))
        assertFalse(BotRules.accepts(12, 10, false, null, 4))
    }

    @Test fun richerCopyDoesNotMove() {
        val first = listOf("a" to 0, "b" to 1)
        val more = listOf("a" to 2, "c" to 1, "b" to 0)
        assertEquals(listOf("a" to 2, "b" to 1, "c" to 1), BotRules.merge(first, more, { it.first }, { it.second }))
        assertEquals(200, BotRules.merge(emptyList(), (1..500).toList(), { it.toString() }, { 1 }).size)
    }

    @Test fun blocksAndSessionHistory() {
        assertTrue(BotRules.blocked("广告合作", "spam， 广告"))
        assertTrue(BotRules.blocked("SPAM", "spam,广告"))
        assertFalse(BotRules.blocked("映画", ",，"))
        assertEquals(listOf("日语", "风景"), RecentSearches.add(listOf("风景", "日语"), "日语"))
    }
}
