package com.mosi.snapforge.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorSupportTest {

    @Test
    fun drmErrorsGetHonestMessage() {
        val msg = ErrorSupport.friendly("ERROR: This video is DRM protected")
        assertTrue(msg.contains("DRM"))
        assertTrue(ErrorSupport.isDrmError("Widevine license failed"))
    }

    @Test
    fun loginWallAndFormatErrorsAreMapped() {
        assertTrue(
            ErrorSupport.friendly("Sign in to confirm you're not a bot")
                .contains("ورود"),
        )
        assertTrue(
            ErrorSupport.friendly("Requested format is not available")
                .contains("فرمت"),
        )
        assertTrue(
            ErrorSupport.friendly("No video formats found").contains("DRM"),
        )
    }

    @Test
    fun networkAndLoginErrorsAreNoRetryClasses() {
        assertTrue(ErrorSupport.isLoginError("ERROR: Sign in to confirm you're not a bot"))
        assertTrue(ErrorSupport.isLoginError("This video is private"))
        assertTrue(ErrorSupport.isLoginError("HTTP Error 401: Unauthorized"))
        assertTrue(ErrorSupport.isNetworkError("Unable to download webpage: <urlopen error timed out>"))
        assertTrue(ErrorSupport.isNetworkError("Temporary failure in name resolution"))
        assertTrue(ErrorSupport.isNetworkError("Connection reset by peer"))
        assertTrue(ErrorSupport.isNoRetryError("Sign in to confirm your age"))
        assertTrue(ErrorSupport.isNoRetryError("Network is unreachable"))
        // A bare 403 on a media URL is an expired signed URL, not login.
        assertFalse(ErrorSupport.isLoginError("HTTP Error 403: Forbidden"))
        assertFalse(ErrorSupport.isNoRetryError("HTTP Error 403: Forbidden"))
    }

    @Test
    fun infoJsonFallbackOnlyForStaleInfo() {
        assertTrue(ErrorSupport.shouldFallbackFromInfoJson("HTTP Error 403: Forbidden"))
        assertTrue(ErrorSupport.shouldFallbackFromInfoJson("Requested format is not available"))
        assertTrue(ErrorSupport.shouldFallbackFromInfoJson("json.decoder.JSONDecodeError: Expecting value"))
        // Network/login/DRM never fall back (that would be a retry).
        assertFalse(ErrorSupport.shouldFallbackFromInfoJson("Unable to download webpage: timed out"))
        assertFalse(ErrorSupport.shouldFallbackFromInfoJson("Sign in to confirm you're not a bot"))
        assertFalse(ErrorSupport.shouldFallbackFromInfoJson("This video is DRM protected"))
        // yt-dlp already fell back internally; no third attempt.
        assertFalse(
            ErrorSupport.shouldFallbackFromInfoJson(
                "The info failed to download: HTTP Error 403; trying with URL https://example.com"
            )
        )
        assertFalse(ErrorSupport.shouldFallbackFromInfoJson("some unknown failure"))
    }

    @Test
    fun unplayableProbeOnlyForFormatErrors() {
        assertTrue(ErrorSupport.shouldProbeUnplayable("Requested format is not available"))
        assertTrue(ErrorSupport.shouldProbeUnplayable("No video formats found"))
        // Network/login/DRM must not trigger a second probe.
        assertFalse(ErrorSupport.shouldProbeUnplayable("Unable to download webpage: timed out"))
        assertFalse(ErrorSupport.shouldProbeUnplayable("Sign in to confirm you're not a bot"))
        assertFalse(ErrorSupport.shouldProbeUnplayable("This video is DRM protected"))
        assertFalse(ErrorSupport.shouldProbeUnplayable("some unknown failure"))
    }

    @Test
    fun unknownErrorsPassThroughLastLine() {
        assertTrue(ErrorSupport.friendly("line one\nHTTP Error 403").contains("403"))
    }
}
