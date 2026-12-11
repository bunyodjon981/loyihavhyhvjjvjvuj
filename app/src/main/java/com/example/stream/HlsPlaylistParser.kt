package com.example.stream

import java.net.URI

data class MediaPlaylistSelection(
    val initSegmentUrl: String?,
    val latestSegmentUrl: String
)

object HlsPlaylistParser {

    /**
     * If [playlistContent] is a master playlist (#EXT-X-STREAM-INF), returns the resolved URL
     * of the best quality variant playlist (preferring ~720p/medium-high for crisp OCR).
     * Otherwise returns null (meaning [playlistContent] is already a media playlist).
     */
    fun pickVariantPlaylistUrl(baseUrl: String, playlistContent: String): String? {
        val lines = playlistContent.lines().map { it.trim() }
        if (lines.none { it.startsWith("#EXT-X-STREAM-INF") }) {
            return null
        }

        val variants = mutableListOf<Pair<Int, String>>()
        var pendingBandwidth = 0
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                pendingBandwidth = bwMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                variants.add(pendingBandwidth to resolveUrl(baseUrl, line))
                pendingBandwidth = 0
            }
        }
        if (variants.isEmpty()) return null
        return variants.maxByOrNull { it.first }?.second
    }

    /**
     * Extracts the newest media segment URL (and optional #EXT-X-MAP init segment URL)
     * from a media `.m3u8` playlist.
     */
    fun parseLatestSegment(baseUrl: String, playlistContent: String): MediaPlaylistSelection? {
        val lines = playlistContent.lines().map { it.trim() }
        var initSegmentUrl: String? = null
        var latestSegmentUrl: String? = null

        for (line in lines) {
            if (line.startsWith("#EXT-X-MAP:")) {
                val uriMatch = Regex("URI=\"([^\"]+)\"").find(line)
                val rawUri = uriMatch?.groupValues?.getOrNull(1)
                if (!rawUri.isNullOrBlank()) {
                    initSegmentUrl = resolveUrl(baseUrl, rawUri)
                }
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                latestSegmentUrl = resolveUrl(baseUrl, line)
            }
        }

        return latestSegmentUrl?.let {
            MediaPlaylistSelection(initSegmentUrl = initSegmentUrl, latestSegmentUrl = it)
        }
    }

    fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        return runCatching {
            URI(baseUrl).resolve(trimmed).toString()
        }.getOrElse { trimmed }
    }
}
