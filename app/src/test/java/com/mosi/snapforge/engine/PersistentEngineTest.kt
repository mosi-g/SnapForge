package com.mosi.snapforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistentEngineTest {

    @Test
    fun descendantsFindsFfmpegGrandchildren() {
        // python(10) -> ffmpeg(11) -> helper(12); unrelated 99.
        val ppid = mapOf(10 to 1, 11 to 10, 12 to 11, 99 to 1)
        assertEquals(listOf(11, 12), PersistentEngine.descendants(10, ppid))
        assertTrue(PersistentEngine.descendants(99, ppid).isEmpty())
    }

    @Test
    fun strayFfmpegMatchesOnlyOwnFfmpegExecutable() {
        // Real ffmpeg child: argv[0] is this app's libffmpeg.so.
        assertTrue(
            PersistentEngine.isOwnFfmpegExe(
                "/data/app/com.mosi.snapforge-1/lib/arm64/libffmpeg.so"
            )
        )
        // Healthy cold-path Python: ffmpeg only appears in its
        // --ffmpeg-location argument, never as argv[0].
        assertFalse(
            PersistentEngine.isOwnFfmpegExe(
                "/data/app/com.mosi.snapforge-1/lib/arm64/libpython.so"
            )
        )
        // Another app's ffmpeg is not ours to kill.
        assertFalse(
            PersistentEngine.isOwnFfmpegExe(
                "/data/app/com.example.other-1/lib/arm64/libffmpeg.so"
            )
        )
        assertFalse(PersistentEngine.isOwnFfmpegExe(""))
    }
}
