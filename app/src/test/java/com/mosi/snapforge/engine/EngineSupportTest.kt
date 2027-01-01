package com.mosi.snapforge.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineSupportTest {

    @Test
    fun comparesDatedReleaseTags() {
        assertTrue(EngineSupport.isNewerVersion("2026.12.12", "2026.12.11"))
        assertTrue(EngineSupport.isNewerVersion("2027.01.01", "2026.12.12"))
        assertTrue(EngineSupport.isNewerVersion("2026.12.12.1", "2026.12.12"))
        assertFalse(EngineSupport.isNewerVersion("2026.12.12", "2026.12.12"))
        assertFalse(EngineSupport.isNewerVersion("2025.11.12", "2026.12.12"))
        assertFalse(EngineSupport.isNewerVersion("2026.12.9", "2026.12.12"))
    }

    @Test
    fun ignoresMissingOrNonNumericTags() {
        assertFalse(EngineSupport.isNewerVersion(null, "2026.12.12"))
        assertFalse(EngineSupport.isNewerVersion("", "2026.12.12"))
        assertFalse(EngineSupport.isNewerVersion("nightly", "2026.12.12"))
        assertFalse(EngineSupport.isNewerVersion("2026.12.x", "2026.12.12"))
    }
}
