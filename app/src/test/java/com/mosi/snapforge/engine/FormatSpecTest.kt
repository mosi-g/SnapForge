package com.mosi.snapforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatSpecTest {

    private val template = "/storage/emulated/0/Download/SnapForge/%(title)s [%(id)s].%(ext)s"

    private fun optionValue(list: List<FormatOption>, name: String): String? =
        list.firstOrNull { it.name == name }?.value

    private fun hasFlag(list: List<FormatOption>, name: String): Boolean =
        list.any { it.name == name && it.value == null }

    @Test
    fun videoFormatsCapHeightAndMergeToMp4() {
        val opts = FormatSpec.options(DownloadFormat.VIDEO_720, template, playlist = false)
        val selector = optionValue(opts, "-f").orEmpty()
        assertTrue(selector.contains("height<=720"))
        assertEquals("mp4", optionValue(opts, "--merge-output-format"))
        assertTrue(hasFlag(opts, "--no-playlist"))
        assertEquals(template, optionValue(opts, "-o"))
    }

    @Test
    fun audioFormatsExtractWithRequestedCodec() {
        val mp3 = FormatSpec.options(DownloadFormat.AUDIO_MP3, template, playlist = true)
        assertTrue(hasFlag(mp3, "-x"))
        assertEquals("mp3", optionValue(mp3, "--audio-format"))
        assertEquals("bestaudio/best", optionValue(mp3, "-f"))
        assertFalse(hasFlag(mp3, "--no-playlist"))

        val opus = FormatSpec.options(DownloadFormat.AUDIO_OPUS, template, playlist = true)
        assertEquals("opus", optionValue(opus, "--audio-format"))
    }

    @Test
    fun subtitlesOnlySkipsMediaDownload() {
        val opts = FormatSpec.options(DownloadFormat.SUBTITLES, template, playlist = false)
        assertTrue(hasFlag(opts, "--skip-download"))
        assertTrue(hasFlag(opts, "--write-subs"))
        assertEquals("srt", optionValue(opts, "--convert-subs"))
        assertEquals("720", DownloadFormat.fromKey("video_720").key.takeLast(3))
    }

    @Test
    fun unknownFormatKeyFallsBackTo720p() {
        assertEquals(DownloadFormat.VIDEO_720, DownloadFormat.fromKey("nope"))
        assertEquals(DownloadFormat.VIDEO_720, DownloadFormat.fromKey(null))
        assertEquals(DownloadFormat.AUDIO_M4A, DownloadFormat.fromKey("audio_m4a"))
    }
}
