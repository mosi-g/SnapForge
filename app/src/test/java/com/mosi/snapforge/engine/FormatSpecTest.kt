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
        // v6: presets cap the short side via -S res:N instead of -f height<=.
        assertTrue(optionValue(opts, "-S").orEmpty().contains("res:720"))
        assertTrue(optionValue(opts, "-f").orEmpty().isNotBlank())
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

    @Test
    fun exactFormatSelectionPassesSelectorAndMergeFormat() {
        val selection = DownloadSelection(
            label = "1080p • mp4 + بهترین صدا",
            formatSelector = "137+bestaudio/137",
            mergeOutputFormat = "mp4",
        )
        val opts = FormatSpec.optionsForSelection(selection, template, playlist = false)
        assertEquals("137+bestaudio/137", optionValue(opts, "-f"))
        assertEquals("mp4", optionValue(opts, "--merge-output-format"))
        assertTrue(hasFlag(opts, "--no-playlist"))
        assertFalse(hasFlag(opts, "--allow-unplayable-formats"))
    }

    @Test
    fun fallbackFormatSelectionAllowsUnplayableFormats() {
        val selection = DownloadSelection(
            label = "1080p • mp4",
            formatSelector = "137+bestaudio/137",
            mergeOutputFormat = "mp4",
            allowUnplayable = true,
        )
        val opts = FormatSpec.optionsForSelection(selection, template, playlist = false)
        assertEquals("137+bestaudio/137", optionValue(opts, "-f"))
        assertTrue(hasFlag(opts, "--allow-unplayable-formats"))

        val preset = DownloadSelection(
            label = "ویدیو 720p",
            presetKey = "video_720",
            allowUnplayable = true,
        )
        val presetOpts = FormatSpec.optionsForSelection(preset, template, playlist = false)
        assertTrue(hasFlag(presetOpts, "--allow-unplayable-formats"))
        assertTrue(optionValue(presetOpts, "-S").orEmpty().contains("res:720"))
    }

    @Test
    fun exactAudioSelectionDoesNotForceMergeOrReencode() {
        val selection = DownloadSelection(
            label = "صدا m4a",
            formatSelector = "140",
            audioOnly = true,
        )
        val opts = FormatSpec.optionsForSelection(selection, template, playlist = true)
        assertEquals("140", optionValue(opts, "-f"))
        assertFalse(hasFlag(opts, "-x"))
        assertEquals(null, optionValue(opts, "--merge-output-format"))
        assertFalse(hasFlag(opts, "--no-playlist"))
    }

    @Test
    fun presetSelectionFallsBackToPresetOptions() {
        val selection = DownloadSelection(label = "ویدیو 720p", presetKey = "video_720")
        val opts = FormatSpec.optionsForSelection(selection, template, playlist = true)
        assertTrue(optionValue(opts, "-S").orEmpty().contains("res:720"))
        assertEquals("mp4", optionValue(opts, "--merge-output-format"))
        assertFalse(hasFlag(opts, "--no-playlist"))
    }

    @Test
    fun exactFormatsAreClassifiedSortedAndGivenSelectors() {
        val formats = FormatSpec.exactFormats(
            listOf(
                FormatSpec.RawFormat(
                    formatId = "137",
                    ext = "mp4",
                    width = 1920,
                    height = 1080,
                    fps = 30,
                    vcodec = "avc1.640028",
                    acodec = "none",
                    fileSize = 50_000_000,
                    tbr = 4000,
                ),
                FormatSpec.RawFormat(
                    formatId = "22",
                    ext = "mp4",
                    width = 1280,
                    height = 720,
                    fps = 30,
                    vcodec = "avc1.64001F",
                    acodec = "mp4a.40.2",
                    fileSize = 20_000_000,
                    tbr = 1500,
                ),
                FormatSpec.RawFormat(
                    formatId = "140",
                    ext = "m4a",
                    vcodec = "none",
                    acodec = "mp4a.40.2",
                    abr = 128,
                    fileSize = 3_000_000,
                ),
                FormatSpec.RawFormat(
                    formatId = "251",
                    ext = "webm",
                    vcodec = "none",
                    acodec = "opus",
                    abr = 160,
                    fileSize = 3_500_000,
                ),
                FormatSpec.RawFormat(
                    formatId = "sb0",
                    ext = "mhtml",
                    vcodec = "none",
                    acodec = "none",
                ),
            )
        )
        assertEquals(4, formats.size)
        assertEquals("22", formats.first().formatId)

        val both = formats.first { it.formatId == "22" }
        assertEquals(FormatKind.VIDEO_WITH_AUDIO, both.kind)
        assertEquals("22", both.selector)
        assertEquals(null, both.mergeOutputFormat)

        val videoOnly = formats.first { it.formatId == "137" }
        assertEquals(FormatKind.VIDEO_ONLY, videoOnly.kind)
        assertEquals("137+bestaudio/137", videoOnly.selector)
        assertEquals("mp4", videoOnly.mergeOutputFormat)
        assertFalse(videoOnly.audioOnly)

        val audio = formats.first { it.formatId == "251" }
        assertEquals(FormatKind.AUDIO_ONLY, audio.kind)
        assertEquals("251", audio.selector)
        assertTrue(audio.audioOnly)
        assertEquals("140", formats.last().formatId)
    }

    @Test
    fun estimatedSizeUsesKnownSizeThenBitrateAndDuration() {
        val known = ExactFormat(
            formatId = "22",
            ext = "mp4",
            width = 1280,
            height = 720,
            fps = 30,
            videoCodec = "avc1",
            audioCodec = "mp4a",
            sizeBytes = 20_000_000,
            bitrateKbps = 1500,
            note = null,
            kind = FormatKind.VIDEO_WITH_AUDIO,
            selector = "22",
            audioOnly = false,
            mergeOutputFormat = null,
        )
        assertEquals(20_000_000L, FormatSpec.estimatedSizeBytes(known, durationSeconds = 100))

        val videoOnly = known.copy(
            formatId = "137",
            sizeBytes = 0,
            bitrateKbps = 4000,
            kind = FormatKind.VIDEO_ONLY,
            selector = "137+bestaudio/137",
        )
        // (4000 + 128) kbps for 100 seconds = 51_600_000 bytes.
        assertEquals(51_600_000L, FormatSpec.estimatedSizeBytes(videoOnly, durationSeconds = 100))
        assertEquals(0L, FormatSpec.estimatedSizeBytes(videoOnly.copy(bitrateKbps = 0), durationSeconds = 100))
        assertEquals(0L, FormatSpec.estimatedSizeBytes(videoOnly, durationSeconds = 0))

        val audio = known.copy(
            formatId = "140",
            sizeBytes = 0,
            bitrateKbps = 128,
            kind = FormatKind.AUDIO_ONLY,
            audioOnly = true,
        )
        assertEquals(1_600_000L, FormatSpec.estimatedSizeBytes(audio, durationSeconds = 100))
    }

    @Test
    fun thumbnailPresetSkipsMediaAndConvertsPicture() {
        val opts = FormatSpec.options(DownloadFormat.THUMBNAIL, template, playlist = false)
        assertTrue(hasFlag(opts, "--skip-download"))
        assertTrue(hasFlag(opts, "--write-thumbnail"))
        assertEquals("jpg", optionValue(opts, "--convert-thumbnails"))
        assertTrue(hasFlag(opts, "--no-playlist"))
        assertEquals("thumbnail", DownloadFormat.fromKey("thumbnail").key)
    }

    @Test
    fun downloadOptionsDisableAutomaticRetries() {
        // v8: network/login errors are a no-retry class; yt-dlp internal
        // retries are 0 for presets and exact-format selections alike.
        val preset = FormatSpec.options(DownloadFormat.VIDEO_720, template, playlist = false)
        assertEquals("0", optionValue(preset, "--retries"))
        assertEquals("0", optionValue(preset, "--fragment-retries"))
        assertEquals("0", optionValue(preset, "--extractor-retries"))
        val exact = FormatSpec.optionsForSelection(
            DownloadSelection(label = "720p", formatSelector = "136+140"),
            template,
            playlist = false,
        )
        assertEquals("0", optionValue(exact, "--retries"))
        assertEquals("0", optionValue(exact, "--fragment-retries"))
        assertEquals("0", optionValue(exact, "--extractor-retries"))
    }

    @Test
    fun customFileNameIsSanitizedAndEscapedForYtDlp() {
        assertEquals(null, FormatSpec.cleanFileName(null))
        assertEquals("my_video_", FormatSpec.cleanFileName("my:video?"))
        assertEquals("100% done", FormatSpec.cleanFileName("100% done"))
        assertEquals(null, FormatSpec.sanitizeFileName(null))
        assertEquals(null, FormatSpec.sanitizeFileName("   "))
        assertEquals(null, FormatSpec.sanitizeFileName("..."))
        assertEquals("my_video_", FormatSpec.sanitizeFileName("my:video?"))
        assertEquals("100%% done", FormatSpec.sanitizeFileName("100% done"))
        assertEquals(
            "/storage/emulated/0/Download/SnapForge/100%% done.%(ext)s",
            FormatSpec.outputTemplate("/storage/emulated/0/Download/SnapForge/", "100% done", playlist = false),
        )
        assertEquals(
            "/storage/emulated/0/Download/SnapForge/%(title)s [%(id)s].%(ext)s",
            FormatSpec.outputTemplate("/storage/emulated/0/Download/SnapForge", "custom", playlist = true),
        )
        assertEquals(
            "/storage/emulated/0/Download/SnapForge/%(title)s [%(id)s].%(ext)s",
            FormatSpec.outputTemplate("/storage/emulated/0/Download/SnapForge", "   ", playlist = false),
        )
    }
}
