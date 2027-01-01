package com.mosi.snapforge.engine

/** Pure helpers for the bundled yt-dlp engine version. */
object EngineSupport {
    /** Pinned yt-dlp release bundled as app/src/main/res/raw/ytdlp. */
    const val BUNDLED_YTDLP_VERSION = "2026.12.12"

    /**
     * Compares yt-dlp release tags such as 2026.12.12 or 2026.12.12.123456.
     * Returns true only when [candidate] is a valid numeric tag newer than
     * [baseline]. Non-numeric or missing tags never count as newer.
     */
    fun isNewerVersion(candidate: String?, baseline: String): Boolean {
        val left = parse(candidate) ?: return false
        val right = parse(baseline) ?: return false
        val size = maxOf(left.size, right.size)
        for (index in 0 until size) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parse(tag: String?): List<Int>? {
        val parts = tag?.trim()?.split('.') ?: return null
        if (parts.isEmpty() || parts.any { it.isEmpty() || it.any { ch -> !ch.isDigit() } }) {
            return null
        }
        return parts.map { it.toIntOrNull() ?: return null }
    }
}
