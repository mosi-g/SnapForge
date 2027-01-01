package com.mosi.snapforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PersistentEngineTest {

    @Test
    fun pythonEnvMatchesLibraryPackagesLayout() {
        // youtubedl-android 0.18.1 unpacks Python to
        // <base>/packages/python/usr, not <base>/python/usr.
        val base = File("/data/user/0/com.mosi.snapforge/no_backup/youtubedl-android")
        val env = PersistentEngine.pythonEnv(base)
        assertEquals(
            File(base, "packages/python/usr").absolutePath,
            env.home,
        )
        assertEquals(
            File(base, "packages/python/usr/etc/tls/cert.pem").absolutePath,
            env.sslCertFile,
        )
        val libs = env.ldLibraryPath.split(":")
        assertEquals(3, libs.size)
        assertEquals(File(base, "packages/python/usr/lib").absolutePath, libs[0])
        assertEquals(File(base, "packages/ffmpeg/usr/lib").absolutePath, libs[1])
        assertEquals(File(base, "packages/aria2c/usr/lib").absolutePath, libs[2])
    }

    @Test
    fun descendantsFindsFfmpegGrandchildren() {
        // python(10) -> ffmpeg(11) -> helper(12); unrelated 99.
        val ppid = mapOf(10 to 1, 11 to 10, 12 to 11, 99 to 1)
        assertEquals(listOf(11, 12), PersistentEngine.descendants(10, ppid))
        assertTrue(PersistentEngine.descendants(99, ppid).isEmpty())
    }

    @Test
    fun cacheOnByDefaultUnlessCallerDecided() {
        // v13: no cache option in request -> cache-dir is added.
        assertEquals(
            listOf("--cache-dir", "/cache/yt-dlp"),
            PersistentEngine.cacheOptions(false, false, "/cache/yt-dlp"),
        )
        // Caller set either option -> never override/duplicate.
        assertTrue(PersistentEngine.cacheOptions(true, false, "/c").isEmpty())
        assertTrue(PersistentEngine.cacheOptions(false, true, "/c").isEmpty())
    }

    @Test
    fun timeoutsBoundWorstCaseWait() {
        // Broken warm spawn must not eat 30 s before cold fallback.
        assertTrue(PersistentEngine.HANDSHAKE_TIMEOUT_MS <= 15_000L)
        // Worker survives a few minutes away from the app.
        assertTrue(PersistentEngine.IDLE_TIMEOUT_MS >= 10 * 60 * 1000L)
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
