package com.mosi.snapforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkGuardTest {

    @Test
    fun navigationClassification() {
        assertEquals(LinkGuard.Navigation.LOAD_IN_WEBVIEW,
            LinkGuard.navigationFor("https://www.youtube.com/watch?v=1"))
        assertEquals(LinkGuard.Navigation.LOAD_IN_WEBVIEW,
            LinkGuard.navigationFor("about:blank"))
        // intent:// and deep links: confirm first, never launch raw.
        assertEquals(LinkGuard.Navigation.CONFIRM_EXTERNAL,
            LinkGuard.navigationFor("intent://scan/#Intent;scheme=zxing;package=com.example;end"))
        assertEquals(LinkGuard.Navigation.CONFIRM_EXTERNAL,
            LinkGuard.navigationFor("tel:+123"))
        assertEquals(LinkGuard.Navigation.CONFIRM_EXTERNAL,
            LinkGuard.navigationFor("market://details?id=com.example"))
        assertEquals(LinkGuard.Navigation.CONFIRM_EXTERNAL,
            LinkGuard.navigationFor("tg://resolve?domain=example"))
        // Dangerous schemes are blocked outright.
        for (url in listOf(
            "file:///etc/passwd", "content://com.example/1",
            "javascript:alert(1)", "data:text/html,hi", "blob:https://x/1",
            "view-source:https://example.com", "android-app://com.example/https/x",
            "chrome://settings", "snapforge://start", "about:config", "",
        )) {
            assertEquals(url, LinkGuard.Navigation.BLOCK, LinkGuard.navigationFor(url))
        }
    }

    @Test
    fun privateAndLocalUrlsRejected() {
        for (url in listOf(
            "http://localhost:8080/v", "http://foo.localhost/v",
            "http://nas.local/v", "http://printer.local./v",
            "http://127.0.0.1/v", "http://127.5.0.9/v",
            "http://10.0.0.5/v", "http://172.16.0.1/v", "http://172.31.255.1/v",
            "http://192.168.1.1/v", "http://169.254.1.1/v",
            "http://0.0.0.0/v", "http://[::1]/v", "http://[::]/v",
            "http://[fe80::1]/v", "http://[fd00::1]/v",
            "http://[::ffff:127.0.0.1]/v", "http://[::ffff:7f00:1]/v",
            "http://user:pass@192.168.0.2:9000/v",
            // inet_aton obfuscations of 127.0.0.1 / 192.168.1.1
            "http://2130706433/v", "http://0x7f000001/v",
            "http://0177.0.0.1/v", "http://127.1/v",
            "http://3232235777/v", "http://%31%32%37.0.0.1/v",
        )) {
            assertTrue(url, LinkGuard.isPrivateOrLocalUrl(url))
        }
    }

    @Test
    fun publicUrlsAllowed() {
        for (url in listOf(
            "https://www.youtube.com/watch?v=1",
            "https://172.32.0.1/v", // just outside 172.16/12
            "https://192.169.1.1/v",
            "https://8.8.8.8/v",
            "https://[2606:4700:4700::1111]/v",
            "https://example.local.com/v",
            "https://localhost.example.com/v",
        )) {
            assertFalse(url, LinkGuard.isPrivateOrLocalUrl(url))
        }
        assertFalse(LinkGuard.isPrivateOrLocalUrl("tg://resolve?domain=x"))
    }

    @Test
    fun pastedAddressInputWithoutScheme() {
        assertTrue(LinkGuard.looksLikePrivateAddressInput("192.168.1.5:8080/video"))
        assertTrue(LinkGuard.looksLikePrivateAddressInput("localhost:9000/v"))
        assertTrue(LinkGuard.looksLikePrivateAddressInput("nas.local/share"))
        assertTrue(LinkGuard.looksLikePrivateAddressInput("[::1]:8080/v"))
        assertFalse(LinkGuard.looksLikePrivateAddressInput("persian music"))
        assertFalse(LinkGuard.looksLikePrivateAddressInput("youtube.com/watch?v=1"))
        assertFalse(LinkGuard.looksLikePrivateAddressInput("localhost"))
    }
}
