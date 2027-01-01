package com.mosi.snapforge.engine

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
    fun unknownErrorsPassThroughLastLine() {
        assertTrue(ErrorSupport.friendly("line one\nHTTP Error 403").contains("403"))
    }
}
