package com.example.stream

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class DetectionSource(val label: String) {
    NONE("Yo'q"),
    QR("QR Kod"),
    OCR("Ekran matni"),
    QR_AND_OCR("QR + Ekran")
}

data class PromoDetectionResult(
    val fullText: String,
    val bannerDetected: Boolean,
    val matchedKeywords: List<String>,
    val detectedCode: String?,
    val qrRawValue: String? = null,
    val detectionSource: DetectionSource = DetectionSource.NONE
)

object PromoQrParser {

    // Matches Telegram deep links like:
    // https://t.me/Milliydaman_bot?start=c_2717
    // https://t.me/Milliydaman_bot?start=2717
    // tg://resolve?domain=Milliydaman_bot&start=c_2717
    private val telegramStartCodeRegex = Regex(
        pattern = """(?i)[?&]start=(?:[a-z0-9]{1,8}_)?(\d{4})\b"""
    )

    private val telegramTrailingCodeRegex = Regex(
        pattern = """(?i)(?:t\.me|telegram\.me|tg://).*?(?:=|_|/)(\d{4})(?:\b|$)"""
    )

    private val bareFourDigitRegex = Regex("""^\s*(?:c_)?(\d{4})\s*$""", RegexOption.IGNORE_CASE)

    fun extractCodeFromQrPayload(rawValue: String?): String? {
        val trimmed = rawValue?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val startMatch = telegramStartCodeRegex.find(trimmed)?.groupValues?.getOrNull(1)
        if (!startMatch.isNullOrBlank()) return startMatch

        val trailingMatch = telegramTrailingCodeRegex.find(trimmed)?.groupValues?.getOrNull(1)
        if (!trailingMatch.isNullOrBlank()) return trailingMatch

        val bareMatch = bareFourDigitRegex.find(trimmed)?.groupValues?.getOrNull(1)
        if (!bareMatch.isNullOrBlank()) return bareMatch

        return null
    }
}

object PromoTextAnalyzer {

    // Priority 1: Milliydaman TV banner pattern: "2717 RAQAMINI @MILLIYDAMAN_BOT TELEGRAM BOTGA YUBORING"
    private val numberBeforeLabelRegex = Regex(
        pattern = """(?<![:\d])\b(\d{4})\s+(?:RAQAMINI|RAQAMNI|KODINI|KODNI|RAQAM|KOD)\b""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    // Priority 2: Explicitly labeled 4-digit promo code ("KOD: 2717", "PROMOKOD 2717", "c_2717")
    private val labeledFourDigitRegex = Regex(
        pattern = """(?i)(?:promo\s*kod|promokod|kod|code|bonus|raqam)\s*(?:[:\-–=#]\s*(\d{4})|\s+(\d{4}))\b"""
    )

    private val deepLinkParamRegex = Regex(
        pattern = """(?i)(?:start=|c_)(\d{4})\b"""
    )

    private val labeledGenericCodeRegex = Regex(
        pattern = """(?i)(?:promo\s*kod|promokod|kod|code|bonus)\s*(?:[:\-–=#]\s*([A-Z0-9]{4,8})|\s+([A-Z0-9]*\d[A-Z0-9]{3,7}))\b"""
    )

    // Priority 3: Standalone 4-digit number inside promo banner context (e.g., "2717")
    private val standaloneFourDigitsRegex = Regex(
        pattern = """(?<![:\d.])\b(\d{4})\b(?![:\d.])"""
    )

    // Priority 4: 4-8 char alphanumeric/numeric token with at least one digit inside banner context
    private val standaloneFallbackRegex = Regex(
        pattern = """(?<![:\d+])\b(?=[A-Z0-9]{4,8}\b)(?=.*\d)[A-Z0-9]{4,8}\b(?![:\d])"""
    )

    private val ignoredFourDigits = setOf(
        "2020", "2021", "2022", "2023", "2024", "2025", "2026", "2027", "2028", "2029", "2030",
        "1080", "1440", "2160", "0000"
    )

    private val ignoredWords = setOf(
        "MILLIY", "MILLIYTV", "MILLIYDAMAN", "LOYIHASI", "PROMO", "PROMOKOD", "BONUS", "AKSIYA",
        "YUTUQ", "KODNI", "BOTGA", "YUBORING", "UCHUN", "QATNASHING", "RAQAMINI", "RAQAMNI",
        "SKANERLANG", "ORQALI", "TELEGRAM", "YUBORSANGIZ", "GOLIB", "IMKONIYATINGIZ",
        "HD", "LIVE", "ONLINE", "EFIR", "TELEKANAL", "KANAL", "UZBEKISTAN", "TOSHKENT",
        "1080P", "720P", "480P", "360P"
    )

    fun analyzeText(rawText: String, configuredKeywords: String): PromoDetectionResult {
        val cleaned = rawText.trim()
        if (cleaned.isBlank()) {
            return PromoDetectionResult(
                fullText = "",
                bannerDetected = false,
                matchedKeywords = emptyList(),
                detectedCode = null
            )
        }

        val upper = cleaned.uppercase()
        val keywords = configuredKeywords
            .split(",", ";", "\n")
            .map { it.trim().uppercase() }
            .filter { it.length >= 2 }

        val matchedKeywords = keywords.filter { kw -> upper.contains(kw) }
        val hasPromoContext = matchedKeywords.isNotEmpty() ||
            upper.contains("@MILLIYDAMAN") ||
            upper.contains("MILLIYDAMAN") ||
            upper.contains("LOYIHASI") ||
            upper.contains("RAQAMINI") ||
            upper.contains("SKANERLANG") ||
            upper.contains("BOTGA YUBORING") ||
            upper.contains("BOT")

        // 1. "2717 RAQAMINI @MILLIYDAMAN_BOT"
        val beforeLabel4 = numberBeforeLabelRegex.findAll(upper)
            .map { it.groupValues[1].trim() }
            .firstOrNull { isValidCandidate(it) }

        if (beforeLabel4 != null) {
            return PromoDetectionResult(
                fullText = cleaned,
                bannerDetected = true,
                matchedKeywords = matchedKeywords,
                detectedCode = beforeLabel4,
                detectionSource = DetectionSource.OCR
            )
        }

        // 2. Explicitly labeled 4-digit code ("KOD: 4829") or start=c_2717
        val labeled4 = labeledFourDigitRegex.findAll(upper)
            .mapNotNull { match ->
                (match.groupValues[1].ifBlank { match.groupValues[2] }).trim().takeIf { it.isNotEmpty() }
            }
            .firstOrNull { isValidCandidate(it) }
            ?: deepLinkParamRegex.find(upper)?.groupValues?.getOrNull(1)?.takeIf { isValidCandidate(it) }

        if (labeled4 != null) {
            return PromoDetectionResult(
                fullText = cleaned,
                bannerDetected = true,
                matchedKeywords = matchedKeywords,
                detectedCode = labeled4,
                detectionSource = DetectionSource.OCR
            )
        }

        // 3. Explicitly labeled alphanumeric code
        val labeledAlnum = labeledGenericCodeRegex.findAll(upper)
            .mapNotNull { match ->
                (match.groupValues[1].ifBlank { match.groupValues[2] }).trim().takeIf { it.isNotEmpty() }
            }
            .firstOrNull { isValidCandidate(it) }

        if (labeledAlnum != null) {
            return PromoDetectionResult(
                fullText = cleaned,
                bannerDetected = true,
                matchedKeywords = matchedKeywords,
                detectedCode = labeledAlnum,
                detectionSource = DetectionSource.OCR
            )
        }

        // 4. Inside promo banner context, look for standalone 4-digit code (ignoring phone numbers, clocks, years)
        if (hasPromoContext) {
            val filteredLines = upper.lines().filterNot { line ->
                line.contains("+998") || line.contains("HTTP") || (line.contains(":") && line.contains("/"))
            }.joinToString(" ")

            val fourDigitMatch = standaloneFourDigitsRegex.findAll(filteredLines)
                .map { it.groupValues[1].trim() }
                .firstOrNull { isValidCandidate(it) }

            if (fourDigitMatch != null) {
                return PromoDetectionResult(
                    fullText = cleaned,
                    bannerDetected = true,
                    matchedKeywords = matchedKeywords,
                    detectedCode = fourDigitMatch,
                    detectionSource = DetectionSource.OCR
                )
            }

            val fallbackMatch = standaloneFallbackRegex.findAll(filteredLines)
                .map { it.value.trim() }
                .firstOrNull { isValidCandidate(it) }

            return PromoDetectionResult(
                fullText = cleaned,
                bannerDetected = true,
                matchedKeywords = matchedKeywords,
                detectedCode = fallbackMatch,
                detectionSource = if (fallbackMatch != null) DetectionSource.OCR else DetectionSource.NONE
            )
        }

        return PromoDetectionResult(
            fullText = cleaned,
            bannerDetected = false,
            matchedKeywords = emptyList(),
            detectedCode = null
        )
    }

    private fun isValidCandidate(token: String): Boolean {
        if (token.length < 4 || token.length > 8) return false
        if (token in ignoredWords || token in ignoredFourDigits) return false
        if (token.startsWith("998")) return false
        return true
    }
}

class PromoOcrDetector {
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    suspend fun detectFromBitmap(bitmap: Bitmap, configuredKeywords: String): PromoDetectionResult = coroutineScope {
        val qrDeferred = async { detectQrFromFrameAndBanner(bitmap) }
        val textDeferred = async { recognizeText(bitmap) }

        val (qrRaw, qrCode) = qrDeferred.await()
        val fullText = textDeferred.await()
        var ocrResult = PromoTextAnalyzer.analyzeText(fullText, configuredKeywords)

        // If full-frame OCR didn't isolate the code clearly, also inspect the lower-half banner strip
        if (ocrResult.detectedCode == null && bitmap.height >= 240) {
            val bannerCrop = cropBottomBanner(bitmap)
            if (bannerCrop != null) {
                val bannerText = runCatching { recognizeText(bannerCrop) }.getOrDefault("")
                bannerCrop.recycle()
                val bannerOcr = PromoTextAnalyzer.analyzeText(bannerText, configuredKeywords)
                if (bannerOcr.detectedCode != null || (!ocrResult.bannerDetected && bannerOcr.bannerDetected)) {
                    ocrResult = bannerOcr.copy(
                        fullText = bannerOcr.fullText.ifBlank { fullText }
                    )
                }
            }
        }

        val finalCode = qrCode ?: ocrResult.detectedCode
        val source = when {
            qrCode != null && ocrResult.detectedCode != null -> DetectionSource.QR_AND_OCR
            qrCode != null -> DetectionSource.QR
            ocrResult.detectedCode != null -> DetectionSource.OCR
            else -> DetectionSource.NONE
        }

        PromoDetectionResult(
            fullText = ocrResult.fullText.ifBlank { qrRaw.orEmpty() },
            bannerDetected = ocrResult.bannerDetected || qrCode != null,
            matchedKeywords = ocrResult.matchedKeywords,
            detectedCode = finalCode,
            qrRawValue = qrRaw,
            detectionSource = source
        )
    }

    private suspend fun detectQrFromFrameAndBanner(bitmap: Bitmap): Pair<String?, String?> {
        val fullBarcodes = runCatching { scanQrBarcodes(bitmap) }.getOrDefault(emptyList())
        for (barcode in fullBarcodes) {
            val raw = barcode.rawValue ?: continue
            val code = PromoQrParser.extractCodeFromQrPayload(raw)
            if (code != null) return raw to code
        }

        // Upscaled crop of the lower-left / lower-half banner area where TV QR codes appear
        if (bitmap.width >= 200 && bitmap.height >= 200) {
            val qrCrop = cropBannerQrRegion(bitmap)
            if (qrCrop != null) {
                val cropBarcodes = runCatching { scanQrBarcodes(qrCrop) }.getOrDefault(emptyList())
                qrCrop.recycle()
                for (barcode in cropBarcodes) {
                    val raw = barcode.rawValue ?: continue
                    val code = PromoQrParser.extractCodeFromQrPayload(raw)
                    if (code != null) return raw to code
                }
            }
        }
        return null to null
    }

    private fun cropBottomBanner(source: Bitmap): Bitmap? {
        return runCatching {
            val top = (source.height * 0.45f).toInt().coerceIn(0, source.height - 1)
            val cropHeight = (source.height - top).coerceAtLeast(1)
            Bitmap.createBitmap(source, 0, top, source.width, cropHeight)
        }.getOrNull()
    }

    private fun cropBannerQrRegion(source: Bitmap): Bitmap? {
        return runCatching {
            val top = (source.height * 0.45f).toInt().coerceIn(0, source.height - 1)
            val cropHeight = (source.height - top).coerceAtLeast(1)
            val cropWidth = (source.width * 0.55f).toInt().coerceIn(1, source.width)
            val cropped = Bitmap.createBitmap(source, 0, top, cropWidth, cropHeight)
            val scaled = Bitmap.createScaledBitmap(cropped, cropped.width * 2, cropped.height * 2, true)
            if (scaled != cropped) cropped.recycle()
            scaled
        }.getOrNull()
    }

    private suspend fun recognizeText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        textRecognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) cont.resume(visionText.text)
            }
            .addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
    }

    private suspend fun scanQrBarcodes(bitmap: Bitmap): List<Barcode> = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        barcodeScanner.process(image)
            .addOnSuccessListener { barcodes ->
                if (cont.isActive) cont.resume(barcodes)
            }
            .addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
    }
}
