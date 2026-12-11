package com.example.stream

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class FrameCaptureResult(
    val bitmap: Bitmap?,
    val segmentUrl: String?,
    val skippedDuplicateSegment: Boolean = false,
    val errorMessage: String? = null
)

class HlsFrameGrabber(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private var lastCapturedSegmentUrl: String? = null

    suspend fun captureLatestFrame(
        streamUrl: String,
        skipIfSameSegment: Boolean = true
    ): FrameCaptureResult = withContext(Dispatchers.IO) {
        try {
            val masterText = fetchText(streamUrl)
                ?: return@withContext FrameCaptureResult(null, null, errorMessage = "Playlist yuklab bo'lmadi")

            val variantUrl = HlsPlaylistParser.pickVariantPlaylistUrl(streamUrl, masterText)
            val mediaPlaylistUrl = variantUrl ?: streamUrl
            val mediaText = if (variantUrl != null) {
                fetchText(variantUrl)
                    ?: return@withContext FrameCaptureResult(null, null, errorMessage = "Oqim variant playlisti olinmadi")
            } else {
                masterText
            }

            val selection = HlsPlaylistParser.parseLatestSegment(mediaPlaylistUrl, mediaText)
                ?: return@withContext FrameCaptureResult(null, null, errorMessage = "HLS segment topilmadi")

            val isSameSegment = selection.latestSegmentUrl == lastCapturedSegmentUrl
            if (skipIfSameSegment && isSameSegment) {
                return@withContext FrameCaptureResult(
                    bitmap = null,
                    segmentUrl = selection.latestSegmentUrl,
                    skippedDuplicateSegment = true,
                    errorMessage = null
                )
            }

            val tempFile = File(context.cacheDir, "live_frame_segment.ts")

            FileOutputStream(tempFile).use { fos ->
                if (!selection.initSegmentUrl.isNullOrBlank()) {
                    val initBytes = fetchBytes(selection.initSegmentUrl)
                    if (initBytes != null) {
                        fos.write(initBytes)
                    }
                }
                val segmentBytes = fetchBytes(selection.latestSegmentUrl)
                    ?: return@withContext FrameCaptureResult(null, selection.latestSegmentUrl, errorMessage = "Segment yuklanmadi")
                fos.write(segmentBytes)
            }

            lastCapturedSegmentUrl = selection.latestSegmentUrl

            val retriever = MediaMetadataRetriever()
            val bitmap = try {
                retriever.setDataSource(tempFile.absolutePath)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val timeUs = if (durationMs > 800L) (durationMs / 2L) * 1000L else -1L
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                runCatching { retriever.release() }
            }

            if (bitmap == null) {
                FrameCaptureResult(null, selection.latestSegmentUrl, errorMessage = "Video kadrni ajratib bo'lmadi")
            } else {
                FrameCaptureResult(bitmap, selection.latestSegmentUrl, skippedDuplicateSegment = false, errorMessage = null)
            }
        } catch (t: Throwable) {
            FrameCaptureResult(null, null, errorMessage = t.message ?: "Oqim xatosi")
        }
    }

    fun saveScreenshotToHistory(bitmap: Bitmap): String? {
        return runCatching {
            val dir = File(context.filesDir, "screenshots").apply { mkdirs() }
            val outFile = File(dir, "shot_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            // Keep max 80 screenshots to avoid filling phone storage
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            if (files.size > 80) {
                files.drop(80).forEach { runCatching { it.delete() } }
            }
            outFile.absolutePath
        }.getOrNull()
    }

    private fun fetchText(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MilliydamanMonitor/1.0 (Android)")
            .build()
        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()
        }
    }

    private fun fetchBytes(url: String): ByteArray? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MilliydamanMonitor/1.0 (Android)")
            .build()
        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.bytes()
        }
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
