package com.mosi.snapforge

import android.app.Application
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.DownloadQueueManager

class SnapForgeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // v7: start unpacking/warming the yt-dlp engine the moment the
        // process starts, in parallel with the first screen, instead of
        // waiting for the ViewModel. First link check then usually finds
        // the engine already warm.
        DownloadEngine.prewarm(this)
        // v8: the download queue is process-wide (foreground service),
        // not tied to the UI. Init here so a service restart after a
        // process kill reloads the persisted queue and resumes it.
        DownloadQueueManager.init(this)
    }
}
