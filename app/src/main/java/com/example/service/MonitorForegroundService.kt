package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.MonitorApplication
import com.example.R
import com.example.data.db.LogLevel
import com.example.data.db.MonitorLogEntity
import com.example.state.MonitorRuntimeState
import com.example.stream.HlsFrameGrabber
import com.example.stream.PromoOcrDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MonitorForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var networkObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val frameGrabber by lazy { HlsFrameGrabber(applicationContext) }
    private val ocrDetector by lazy { PromoOcrDetector() }
    private val networkMonitor by lazy { NetworkMonitor(applicationContext) }

    private var lastAutoSentCode: String? = null
    private var lastAutoSentAtMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        networkMonitor.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            return START_NOT_STICKY
        }

        acquireLocks()
        val initialOnline = networkMonitor.checkCurrentConnectivity()
        MonitorRuntimeState.setNetworkStatus(initialOnline)

        val initialNotification = buildNotification(
            statusLine = if (initialOnline) "Boshlanmoqda..." else "Internet o'chirildi (kutilmoqda)",
            lastCode = MonitorRuntimeState.state.value.lastSentCode ?: "Yo'q"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        MonitorRuntimeState.setServiceRunning(
            running = true,
            wakeLockHeld = wakeLock?.isHeld == true
        )

        startNetworkObserver()
        startMonitoringLoop()
        return START_STICKY
    }

    private fun startNetworkObserver() {
        if (networkObserverJob?.isActive == true) return
        val app = application as MonitorApplication
        val dao = app.database.monitorDao()

        var previousOnline = networkMonitor.isOnline.value
        networkObserverJob = serviceScope.launch {
            networkMonitor.isOnline.collect { online ->
                MonitorRuntimeState.setNetworkStatus(online)
                if (online != previousOnline) {
                    previousOnline = online
                    if (!online) {
                        dao.insertLog(
                            MonitorLogEntity(
                                level = LogLevel.WARNING,
                                tag = "Tarmoq",
                                message = "Internet o'chirildi — kuzatuv to'xtatildi, internet yoqilsa avtomatik ishga tushadi"
                            )
                        )
                        updateNotification(
                            statusLine = "Internet o'chirildi (avto-kutish)",
                            lastCode = MonitorRuntimeState.state.value.lastSentCode ?: "Yo'q"
                        )
                    } else {
                        dao.insertLog(
                            MonitorLogEntity(
                                level = LogLevel.SUCCESS,
                                tag = "Tarmoq",
                                message = "Internet yoqildi — kuzatuv avtomatik davom etmoqda"
                            )
                        )
                        app.telegramSessionManager.restoreSavedSessions()
                        updateNotification(
                            statusLine = "Internet ulandi • Faol",
                            lastCode = MonitorRuntimeState.state.value.lastSentCode ?: "Yo'q"
                        )
                    }
                }
            }
        }
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return

        val app = application as MonitorApplication
        val dao = app.database.monitorDao()
        val settingsRepo = app.settingsRepository
        val telegramManager = app.telegramSessionManager

        monitorJob = serviceScope.launch {
            dao.insertLog(
                MonitorLogEntity(
                    level = LogLevel.INFO,
                    tag = "Servis",
                    message = "24/7 kuzatuv servisi ishga tushdi (WakeLock + Batareya tejash rejimi)"
                )
            )
            telegramManager.restoreSavedSessions()
            delay(1500L)
            val startSettings = settingsRepo.getCurrentSettings()
            val timeNow = formatTime(System.currentTimeMillis())
            telegramManager.notifyAllActiveSavedMessages(
                "✅ MILLIYDAMAN AUTO MONITOR ishga tushdi!\n⏰ Vaqt: $timeNow\n🤖 Maqsad bot: ${startSettings.targetBot}"
            )

            while (isActive) {
                val online = networkMonitor.isOnline.value
                if (!online) {
                    MonitorRuntimeState.setNetworkStatus(false)
                    // Wait cleanly without throwing errors until connectivity returns
                    networkMonitor.isOnline.first { it }
                    if (!isActive) break
                    MonitorRuntimeState.setNetworkStatus(true)
                    delay(1200L)
                }

                val settings = settingsRepo.getCurrentSettings()
                val checkTime = System.currentTimeMillis()
                ensureWakeLock()

                val capture = frameGrabber.captureLatestFrame(
                    streamUrl = settings.streamUrl,
                    skipIfSameSegment = true
                )

                if (capture.bitmap != null) {
                    val previewBitmap = scalePreviewBitmap(capture.bitmap)
                    val detection = runCatching {
                        ocrDetector.detectFromBitmap(capture.bitmap, settings.bannerKeywords)
                    }.getOrNull()

                    if (capture.bitmap != previewBitmap && !capture.bitmap.isRecycled) {
                        capture.bitmap.recycle()
                    }

                    if (detection != null) {
                        MonitorRuntimeState.updateFrameAnalysis(
                            bitmap = previewBitmap,
                            bannerDetected = detection.bannerDetected,
                            matchedKeywords = detection.matchedKeywords,
                            detectedCode = detection.detectedCode,
                            ocrText = detection.fullText,
                            checkTimeMs = checkTime
                        )

                        val code = detection.detectedCode
                        if (code != null) {
                            val cooldownPassed = code != lastAutoSentCode ||
                                (checkTime - lastAutoSentAtMs) > DUPLICATE_COOLDOWN_MS

                            if (cooldownPassed) {
                                lastAutoSentCode = code
                                lastAutoSentAtMs = checkTime
                                val screenshotPath = frameGrabber.saveScreenshotToHistory(previewBitmap)
                                dao.insertLog(
                                    MonitorLogEntity(
                                        level = LogLevel.SUCCESS,
                                        tag = detection.detectionSource.label,
                                        message = "Efirda 4 xonali kod aniqlandi (${detection.detectionSource.label}): $code"
                                    )
                                )
                                telegramManager.sendPromoCode(
                                    code = code,
                                    isManual = false,
                                    screenshotPath = screenshotPath
                                )
                            }
                        } else if (detection.bannerDetected) {
                            dao.insertLog(
                                MonitorLogEntity(
                                    level = LogLevel.INFO,
                                    tag = "Banner",
                                    message = "Promo-banner ko'rindi (${detection.matchedKeywords.joinToString(", ")})"
                                )
                            )
                        }
                    }
                } else if (!capture.skippedDuplicateSegment) {
                    // Only log actual stream errors when online, avoiding noise if internet just dropped
                    if (networkMonitor.checkCurrentConnectivity()) {
                        dao.insertLog(
                            MonitorLogEntity(
                                level = LogLevel.WARNING,
                                tag = "Oqim",
                                message = capture.errorMessage ?: "Oqim kadrini olib bo'lmadi"
                            )
                        )
                    }
                }

                val statusText = if (networkMonitor.isOnline.value) {
                    "Tekshiruv: ${formatTime(checkTime)}"
                } else {
                    "Internet o'chirildi (kutilmoqda)"
                }
                updateNotification(
                    statusLine = statusText,
                    lastCode = MonitorRuntimeState.state.value.lastSentCode ?: "Hali yo'q"
                )

                delay(settings.pollIntervalSec * 1000L)
            }
        }
    }

    private fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
        networkObserverJob?.cancel()
        networkObserverJob = null

        val app = application as MonitorApplication
        val timeNow = formatTime(System.currentTimeMillis())

        MonitorRuntimeState.setServiceRunning(running = false, wakeLockHeld = false)
        releaseLocks()
        stopForeground(STOP_FOREGROUND_REMOVE)

        serviceScope.launch {
            runCatching {
                app.telegramSessionManager.notifyAllActiveSavedMessages(
                    "🛑 MILLIYDAMAN AUTO MONITOR to'xtatildi.\n⏰ Vaqt: $timeNow"
                )
            }
            app.database.monitorDao().insertLog(
                MonitorLogEntity(
                    level = LogLevel.WARNING,
                    tag = "Servis",
                    message = "24/7 kuzatuv servisi to'xtatildi"
                )
            )
            stopSelf()
        }
    }

    private fun acquireLocks() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock == null) {
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "MilliydamanMonitor::LiveStreamWakeLock"
            ).apply {
                setReferenceCounted(false)
            }
        }
        ensureWakeLock()

        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (wifiLock == null) {
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifiManager.createWifiLock(lockMode, "MilliydamanMonitor::WifiLock").apply {
                setReferenceCounted(false)
            }
        }
        if (wifiLock?.isHeld == false) {
            runCatching { wifiLock?.acquire() }
        }
    }

    private fun ensureWakeLock() {
        if (wakeLock?.isHeld == false) {
            runCatching { wakeLock?.acquire(10 * 60 * 1000L) }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    private fun scalePreviewBitmap(source: Bitmap): Bitmap {
        val maxWidth = 854
        if (source.width <= maxWidth) return source
        val ratio = maxWidth.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(statusLine: String, lastCode: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(statusLine, lastCode))
    }

    private fun buildNotification(statusLine: String, lastCode: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MonitorForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_monitor)
            .setContentTitle("MILLIYDAMAN • 24/7 Kuzatuv")
            .setContentText("$statusLine | Oxirgi kod: $lastCode")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$statusLine\n" +
                        "Ekran o'chgan/bloklangan holatda ham faol\n" +
                        "Oxirgi yuborilgan kod: $lastCode"
                )
            )
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "To'xtatish", stopPendingIntent)
            .build()
    }

    private fun formatTime(timeMs: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timeMs))
    }

    override fun onDestroy() {
        networkMonitor.stop()
        monitorJob?.cancel()
        networkObserverJob?.cancel()
        serviceScope.cancel()
        releaseLocks()
        MonitorRuntimeState.setServiceRunning(running = false, wakeLockHeld = false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "milliydaman_monitor_live_v2"
        private const val NOTIFICATION_ID = 1014
        private const val DUPLICATE_COOLDOWN_MS = 90_000L
        const val ACTION_START = "com.example.action.START_MONITOR"
        const val ACTION_STOP = "com.example.action.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context, MonitorForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MonitorForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
