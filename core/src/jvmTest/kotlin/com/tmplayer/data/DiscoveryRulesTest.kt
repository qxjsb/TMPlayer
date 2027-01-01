package com.tmplayer.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscoveryRulesTest {
    private val url = "https://example.org/watch?id=9"

    @Test fun reachIsRelativeToCommunity() {
        assertTrue(Audience(900, 0, 0).score(1000) > Audience(1000, 0, 0).score(1_000_000))
        assertEquals(0.0, Audience(500, 0, 0).score(null))
        assertEquals(1.0, Audience(500, 0, 0).score(10))
    }

    @Test fun conversationCanOutrankRawViews() {
        assertTrue(Audience(300, 20, 10).score(1000) > Audience(900, 0, 0).score(1000))
        assertEquals(0.0, Audience(-1, -1, -1).score(0))
        assertTrue(Audience(0, Int.MAX_VALUE, Int.MAX_VALUE).score(null).isFinite())
    }

    @Test fun linksNeedContext() {
        assertEquals(url, DiscoveryRules.external("观看正片 $url。"))
        assertEquals(url, DiscoveryRules.external("#映画", listOf(url)))
        assertNull(DiscoveryRules.external(url))
        assertNull(DiscoveryRules.external("点击赚钱 #电影 $url"))
        assertNull(DiscoveryRules.external("随手拍"))
        assertNull(DiscoveryRules.external("观看 $url https://other.org"))
    }

    @Test fun rejectsAmbiguousTargets() {
        for (link in listOf("http://example.org", "https://t.me/join", "javascript:foo",
            "https://example.org@evil.org", "https://127.0.0.1", "https://a.local", "https://a.org\\@b.org")) {
            assertNull(DiscoveryRules.external("视频", listOf(link)), link)
        }
    }

    @Test fun sectionCountsAndExactFilterAgree() {
        val sample = listOf("#动画 #动画", "#动画片", "#动画")
        val counts = DiscoveryRules.sections(sample.asSequence())
        assertEquals("#动画" to 2, counts.first())
        assertEquals(2, sample.count { DiscoveryRules.matches(it, "#动画") })
    }
}
