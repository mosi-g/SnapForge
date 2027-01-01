package com.mosi.snapforge.ui

import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.engine.DownloadQueueManager
import com.mosi.snapforge.engine.DownloadSelection
import com.mosi.snapforge.engine.LinkGuard
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Enqueue + queue operations, split from MainViewModel unchanged. */

internal fun MainViewModel.enqueueSelection(selection: DownloadSelection) {
    val state = _uiState.value
    val url = state.infoUrl ?: state.info?.webpageUrl ?: state.info?.url ?: state.url
    if (LinkGuard.isPrivateOrLocalUrl(url)) {
        _uiState.update { it.copy(error = strings.privateLinkError, statusMessage = null) }
        return
    }
    val title = state.info?.title?.takeIf { it.isNotBlank() }
        ?: state.info?.fulltitle?.takeIf { it.isNotBlank() }
        ?: url
    val item = QueueItem(
        id = UUID.randomUUID().toString(),
        url = url,
        title = title,
        thumbnail = state.info?.thumbnail,
        formatLabel = selection.label,
        presetKey = selection.presetKey,
        selector = selection.formatSelector,
        audioOnly = selection.audioOnly,
        mergeOutputFormat = selection.mergeOutputFormat,
        allowUnplayable = selection.allowUnplayable,
        customFileName = selection.customFileName,
        playlist = state.playlist,
        // Playlists never reuse the single-video probe (see manager).
        infoJsonPath = if (state.playlist) null else state.infoJsonPath,
    )
    var rememberedMedia = state.lastMediaType
    var rememberedFormatId = state.lastFormatId
    var rememberedPreset = state.lastPresetKey
    if (state.rememberChoice) {
        rememberedMedia = selection.mediaType
            ?: if (selection.audioOnly) "audio" else "video"
        rememberedFormatId = selection.formatId
        rememberedPreset = selection.presetKey
        val editor = prefs.edit().putString(KEY_LAST_MEDIA_TYPE, rememberedMedia)
        if (!rememberedFormatId.isNullOrBlank()) {
            editor.putString(KEY_LAST_FORMAT_ID, rememberedFormatId)
        } else {
            editor.remove(KEY_LAST_FORMAT_ID)
        }
        if (!rememberedPreset.isNullOrBlank()) {
            editor.putString(KEY_LAST_PRESET_KEY, rememberedPreset)
        } else {
            editor.remove(KEY_LAST_PRESET_KEY)
        }
        editor.apply()
    }
    DownloadQueueManager.enqueue(item)
    _uiState.update {
        it.copy(
            info = null,
            infoUrl = null,
            infoAllowUnplayable = false,
            infoJsonPath = null,
            statusMessage = strings.addedToQueue(selection.label),
            error = null,
            lastMediaType = rememberedMedia,
            lastFormatId = rememberedFormatId,
            lastPresetKey = rememberedPreset,
        )
    }
}

// ---------------------------------------------------------------------
// Queue operations (worker + foreground service live in
// DownloadQueueManager / DownloadService; UI observes their state)
// ---------------------------------------------------------------------

internal fun MainViewModel.cancelQueueItem(id: String) {
    DownloadQueueManager.cancel(id)
}

internal fun MainViewModel.retryQueueItem(id: String) {
    DownloadQueueManager.retry(id)
}


