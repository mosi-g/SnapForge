package com.mosi.snapforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSupportTest {

    @Test
    fun browserInputNormalizesUrlsHostsAndSearchQueries() {
        assertEquals(
            "https://example.com/watch?v=1",
            BrowserSupport.normalizeBrowserInput("https://example.com/watch?v=1"),
        )
        assertEquals(
            "http://example.com/",
            BrowserSupport.normalizeBrowserInput("http://example.com/"),
        )
        assertEquals(
            "https://youtube.com/watch?v=abc",
            BrowserSupport.normalizeBrowserInput("youtube.com/watch?v=abc"),
        )
        assertEquals(
            "https://m.youtube.com/results?search_query=persian%20music",
            BrowserSupport.normalizeBrowserInput("persian music"),
        )
        assertEquals(BrowserSupport.HOME_URL, BrowserSupport.normalizeBrowserInput("   "))
    }

    @Test
    fun cookieDomainsCollapseSharedSitesAndKeepIpHosts() {
        assertEquals(".youtube.com" to true, BrowserSupport.cookieDomain("m.youtube.com"))
        assertEquals(".youtube.com" to true, BrowserSupport.cookieDomain("www.youtube.com"))
        assertEquals(".google.com" to true, BrowserSupport.cookieDomain("accounts.google.com"))
        assertEquals(".soundcloud.com" to true, BrowserSupport.cookieDomain("m.soundcloud.com"))
        assertEquals(".example.com" to true, BrowserSupport.cookieDomain("www.example.com"))
        assertEquals("localhost" to false, BrowserSupport.cookieDomain("localhost"))
        assertEquals("127.0.0.1" to false, BrowserSupport.cookieDomain("127.0.0.1"))
    }

    @Test
    fun cookieHeaderParsingHandlesEqualsAndMalformedEntries() {
        val parsed = BrowserSupport.parseCookieHeader("SID=abc; token=x=y; broken; =skip; empty=")
        assertEquals(
            listOf("SID" to "abc", "token" to "x=y", "empty" to ""),
            parsed,
        )
        assertTrue(BrowserSupport.parseCookieHeader(null).isEmpty())
        assertTrue(BrowserSupport.parseCookieHeader("   ").isEmpty())
    }

    @Test
    fun youtubeLoginDetectionRequiresAuthCookie() {
        assertFalse(BrowserSupport.hasYouTubeLoginCookie("VISITOR_INFO1_LIVE=abc; PREF=xyz"))
        assertFalse(BrowserSupport.hasYouTubeLoginCookie(null))
        assertTrue(BrowserSupport.hasYouTubeLoginCookie("VISITOR_INFO1_LIVE=abc; SAPISID=secret"))
        assertTrue(BrowserSupport.hasYouTubeLoginCookie("__Secure-3PSID=secret"))
    }

    @Test
    fun netscapeFileSkipsDuplicatesAndUsesTabSeparatedFields() {
        val snapshots = listOf(
            CookieSnapshot(
                "https://www.youtube.com/",
                "SID=first; token=a=b; empty=",
            ),
            CookieSnapshot(
                "https://m.youtube.com/",
                "SID=duplicate; PREF=f6=8",
            ),
            CookieSnapshot("not a url", "IGNORED=1"),
        )
        val file = BrowserSupport.buildNetscapeCookieFile(snapshots, nowSeconds = 1_800_000_000L)
        val lines = file.trim().lines()
        assertTrue(lines[0].startsWith("# Netscape HTTP Cookie File"))
        val cookieLines = lines.filterNot { it.startsWith("#") }
        assertEquals(3, cookieLines.size)
        assertTrue(cookieLines[0].startsWith(".youtube.com\tTRUE\t/\tTRUE\t"))
        assertTrue(cookieLines[0].endsWith("\tSID\tfirst"))
        assertTrue(cookieLines.any { it.endsWith("\ttoken\ta=b") })
        assertTrue(cookieLines.any { it.endsWith("\tPREF\tf6=8") })
        assertFalse(cookieLines.any { it.contains("\tSID\tduplicate") })
        assertTrue(cookieLines[0].contains("\t1815552000\t"))
        assertEquals("", BrowserSupport.buildNetscapeCookieFile(emptyList(), 1L))
    }
}
