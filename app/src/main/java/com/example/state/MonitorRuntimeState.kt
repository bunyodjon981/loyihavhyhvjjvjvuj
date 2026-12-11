package com.example.state

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MonitorRuntimeUiState(
    val isServiceRunning: Boolean = false,
    val isOnline: Boolean = true,
    val isPausedForNoInternet: Boolean = false,
    val wakeLockHeld: Boolean = false,
    val bannerDetected: Boolean = false,
    val bannerSummary: String = "Kuzatilmoqda — banner aniqlanmadi",
    val lastDetectedCode: String? = null,
    val lastSentCode: String? = null,
    val lastCheckTimeMs: Long? = null,
    val latestOcrText: String = "",
    val checksCount: Int = 0,
    val latestFrameBitmap: Bitmap? = null,
    val botLiveStatus: String = "Tekshirilmagan"
)

object MonitorRuntimeState {
    private val _state = MutableStateFlow(MonitorRuntimeUiState())
    val state: StateFlow<MonitorRuntimeUiState> = _state.asStateFlow()

    fun setServiceRunning(running: Boolean, wakeLockHeld: Boolean) {
        _state.update {
            it.copy(
                isServiceRunning = running,
                wakeLockHeld = wakeLockHeld,
                isPausedForNoInternet = if (!running) false else it.isPausedForNoInternet,
                bannerSummary = when {
                    !running -> "Servis to'xtatilgan"
                    !it.isOnline -> "Internet o'chirildi — qayta yoqilganda avtomatik ishga tushadi"
                    else -> "Efir skanerlanmoqda..."
                }
            )
        }
    }

    fun setNetworkStatus(isOnline: Boolean) {
        _state.update { current ->
            val paused = current.isServiceRunning && !isOnline
            current.copy(
                isOnline = isOnline,
                isPausedForNoInternet = paused,
                bannerSummary = when {
                    !isOnline -> "Internet o'chirildi — qayta yoqilganda avtomatik ishga tushadi"
                    current.isServiceRunning -> "Internet ulandi • Efir skanerlanmoqda..."
                    else -> current.bannerSummary
                }
            )
        }
    }

    fun updateFrameAnalysis(
        bitmap: Bitmap?,
        bannerDetected: Boolean,
        matchedKeywords: List<String>,
        detectedCode: String?,
        ocrText: String,
        checkTimeMs: Long
    ) {
        _state.update { current ->
            val summary = when {
                !current.isOnline -> "Internet o'chirildi — qayta yoqilganda avtomatik ishga tushadi"
                detectedCode != null -> "Promo-banner topildi • Kod: $detectedCode"
                bannerDetected -> "Banner aniqlandi (${matchedKeywords.joinToString(", ").ifBlank { "Promo" }})"
                else -> "Banner yo'q (oddiy efir)"
            }
            current.copy(
                latestFrameBitmap = bitmap ?: current.latestFrameBitmap,
                bannerDetected = bannerDetected,
                bannerSummary = summary,
                lastDetectedCode = detectedCode ?: current.lastDetectedCode,
                latestOcrText = ocrText,
                lastCheckTimeMs = checkTimeMs,
                checksCount = current.checksCount + 1
            )
        }
    }

    fun markCodeSent(code: String) {
        _state.update { it.copy(lastSentCode = code, lastDetectedCode = code) }
    }

    fun setBotLiveStatus(status: String) {
        _state.update { it.copy(botLiveStatus = status) }
    }
}
