package com.stopscrolling

import com.stopscrolling.core.BlockRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockRulesTest {

    @Test
    fun `tiktok hosts and subdomains are blocked`() {
        assertTrue(BlockRules.isTikTokHost("tiktok.com"))
        assertTrue(BlockRules.isTikTokHost("www.tiktok.com"))
        assertTrue(BlockRules.isTikTokHost("m.tiktok.com."))
        assertTrue(BlockRules.isTikTokHost("vt.tiktok.com"))
        assertTrue(BlockRules.isTikTokHost("api16-normal-c-useast1a.tiktokv.com"))
        assertTrue(BlockRules.isTikTokHost("v16-webapp.tiktokcdn.com"))
        assertTrue(BlockRules.isTikTokHost("ttlivecdn.com"))
    }

    @Test
    fun `lookalike and unrelated hosts are not blocked`() {
        assertFalse(BlockRules.isTikTokHost("nottiktok.com"))
        assertFalse(BlockRules.isTikTokHost("tiktok.com.evil.example"))
        assertFalse(BlockRules.isTikTokHost("youtube.com"))
        assertFalse(BlockRules.isTikTokHost(null))
        assertFalse(BlockRules.isTikTokHost(""))
    }

    @Test
    fun `tiktok urls are recognized in address bar text`() {
        assertTrue(BlockRules.containsTikTokUrl("https://www.tiktok.com/@user/video/123"))
        assertTrue(BlockRules.containsTikTokUrl("https://vt.tiktok.com/ZSabc/"))
        assertTrue(BlockRules.containsTikTokUrl("m.tiktok.com"))
        assertTrue(BlockRules.containsTikTokUrl("www.tiktok.com"))
        assertTrue(BlockRules.containsTikTokUrl("https://www.tiktok.com"))
        assertFalse(BlockRules.containsTikTokUrl("https://www.google.com/search?q=tiktok.com"))
        assertFalse(BlockRules.containsTikTokUrl("https://youtube.com/watch?v=abc"))
        assertFalse(BlockRules.containsTikTokUrl("https://tiktok.com.evil.example"))
        assertFalse(BlockRules.containsTikTokUrl("https://not-tiktok.com"))
    }

    @Test
    fun `full optimizer youtube host matching does not match search queries`() {
        assertTrue(BlockRules.containsYouTubeUrl("https://www.youtube.com/watch?v=abc"))
        assertTrue(BlockRules.containsYouTubeUrl("m.youtube.com"))
        assertTrue(BlockRules.containsYouTubeUrl("https://youtu.be/abc"))
        assertFalse(BlockRules.containsYouTubeUrl("https://www.google.com/search?q=youtube.com"))
        assertFalse(BlockRules.containsYouTubeUrl("https://notyoutube.com/watch"))
        assertFalse(BlockRules.containsYouTubeUrl("https://youtube.com.evil.example"))
    }

    @Test
    fun `youtube shorts urls are recognized`() {
        assertTrue(BlockRules.containsShortsUrl("https://www.youtube.com/shorts/0D1tzsmf7-o"))
        assertTrue(BlockRules.containsShortsUrl("https://m.youtube.com/shorts/abc?feature=share"))
        assertTrue(BlockRules.containsShortsUrl("youtube.com/shorts"))
        assertTrue(BlockRules.containsShortsUrl("https://youtube.com/shorts/"))
        assertTrue(BlockRules.containsShortsUrl("https://youtu.be/shorts/abc"))
    }

    @Test
    fun `regular youtube is never mistaken for shorts`() {
        assertFalse(BlockRules.containsShortsUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(BlockRules.containsShortsUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(BlockRules.containsShortsUrl("https://youtube.com/results?search_query=shorts"))
        assertFalse(BlockRules.containsShortsUrl("https://youtube.com/@channel/shorts"))
        assertFalse(BlockRules.containsShortsUrl("https://youtube.com/shortshelf"))
        assertFalse(BlockRules.containsShortsUrl("https://example.com/shorts/abc"))
        assertFalse(BlockRules.containsShortsUrl("Shorts"))
    }

    @Test
    fun `dns suffix matching is strict`() {
        assertTrue(BlockRules.shouldBlockDnsName("www.tiktok.com"))
        assertTrue(BlockRules.shouldBlockDnsName("api.tiktokv.com."))
        assertFalse(BlockRules.shouldBlockDnsName("tiktok.com.example.org"))
        assertFalse(BlockRules.shouldBlockDnsName("example.com"))
    }
}
