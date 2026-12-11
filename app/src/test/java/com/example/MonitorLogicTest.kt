package com.example

import com.example.data.preferences.AppSettings
import com.example.stream.HlsPlaylistParser
import com.example.stream.PromoQrParser
import com.example.stream.PromoTextAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorLogicTest {

    @Test
    fun `pickVariantPlaylistUrl selects highest bandwidth variant and resolves relative path`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720
            tracks-v1a1/mono.m3u8
        """.trimIndent()

        val selected = HlsPlaylistParser.pickVariantPlaylistUrl(
            "https://stream8.cinerama.uz/1014/playlist.m3u8",
            master
        )

        assertEquals("https://stream8.cinerama.uz/1014/tracks-v1a1/mono.m3u8", selected)
    }

    @Test
    fun `parseLatestSegment extracts init map and latest ts segment`() {
        val media = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            seg-100.ts
            #EXTINF:4.0,
            seg-101.ts
        """.trimIndent()

        val selection = HlsPlaylistParser.parseLatestSegment(
            "https://stream8.cinerama.uz/1014/tracks-v1a1/playlist.m3u8",
            media
        )

        assertEquals("https://stream8.cinerama.uz/1014/tracks-v1a1/init.mp4", selection?.initSegmentUrl)
        assertEquals("https://stream8.cinerama.uz/1014/tracks-v1a1/seg-101.ts", selection?.latestSegmentUrl)
    }

    @Test
    fun `extractCodeFromQrPayload extracts 4 digit code from milliydaman bot qr link`() {
        assertEquals("2717", PromoQrParser.extractCodeFromQrPayload("https://t.me/Milliydaman_bot?start=c_2717"))
        assertEquals("4829", PromoQrParser.extractCodeFromQrPayload("tg://resolve?domain=Milliydaman_bot&start=c_4829"))
        assertEquals("9104", PromoQrParser.extractCodeFromQrPayload("https://t.me/Milliydaman_bot?start=9104"))
        assertNull(PromoQrParser.extractCodeFromQrPayload("https://google.com/search?q=milliy"))
    }

    @Test
    fun `analyzeText extracts 2717 from exact milliydaman broadcast banner layout`() {
        val ocr = """
            QR KODNI SKANERLANG VA
            BOT ORQALI RO'YXATDAN O'TING
            2717 RAQAMINI @MILLIYDAMAN_BOT
            TELEGRAM BOTGA YUBORING
            MILLIYDAMAN LOYIHASI
            QANCHA KO'P QR KOD YOKI BONUS RAQAMNI TELEGRAM BOTGA YUBORSANGIZ
        """.trimIndent()

        val result = PromoTextAnalyzer.analyzeText(ocr, AppSettings.DEFAULT_KEYWORDS)
        assertTrue(result.bannerDetected)
        assertEquals("2717", result.detectedCode)
    }

    @Test
    fun `analyzeText extracts explicitly labeled 4 digit promo code`() {
        val ocr = """
            MILLIY TV LIVE
            PROMO KOD: 4829
            @Milliydaman_bot ga yuboring
        """.trimIndent()

        val result = PromoTextAnalyzer.analyzeText(ocr, AppSettings.DEFAULT_KEYWORDS)
        assertTrue(result.bannerDetected)
        assertEquals("4829", result.detectedCode)
    }

    @Test
    fun `analyzeText extracts standalone 4 digit code inside banner while ignoring phone and year`() {
        val ocr = """
            MILLIYDAMAN AKSIYA 2026
            Qisqa raqam +998901234567
            Soat 14:25
            Yutuq kodi 7391
        """.trimIndent()

        val result = PromoTextAnalyzer.analyzeText(ocr, AppSettings.DEFAULT_KEYWORDS)
        assertTrue(result.bannerDetected)
        assertEquals("7391", result.detectedCode)
    }

    @Test
    fun `analyzeText extracts explicitly labeled alphanumeric promo code`() {
        val ocr = """
            MILLIY TV LIVE
            PROMO KOD: ML7492
            @Milliydaman_bot ga yuboring
        """.trimIndent()

        val result = PromoTextAnalyzer.analyzeText(ocr, AppSettings.DEFAULT_KEYWORDS)
        assertTrue(result.bannerDetected)
        assertEquals("ML7492", result.detectedCode)
    }

    @Test
    fun `analyzeText extracts numeric promo code inside banner context while ignoring phone`() {
        val ocr = """
            MILLIYDAMAN AKSIYA
            Qisqa raqam +998901234567
            Bonus yutuq: 849201
        """.trimIndent()

        val result = PromoTextAnalyzer.analyzeText(ocr, AppSettings.DEFAULT_KEYWORDS)
        assertTrue(result.bannerDetected)
        assertEquals("849201", result.detectedCode)
    }

    @Test
    fun `analyzeText ignores ordinary TV broadcast text without promo banner`() {
        val ocr = """
            YANGILIKLAR 20:00
            TOSHKENT SHAHRI 2026
            16+ HD 1080
        """.trimIndent()

        val result = PromoTextAnalyzer.analyzeText(ocr, AppSettings.DEFAULT_KEYWORDS)
        assertFalse(result.bannerDetected)
        assertNull(result.detectedCode)
    }
}
