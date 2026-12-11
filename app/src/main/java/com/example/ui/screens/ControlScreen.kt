package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.AccountStatus
import com.example.data.db.TelegramAccountEntity
import com.example.data.preferences.AppSettings
import com.example.state.MonitorRuntimeUiState
import com.example.ui.components.GlassNeonCard
import com.example.ui.components.NeonStatusBadge
import com.example.ui.components.NeonTextField
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ControlScreen(
    runtimeState: MonitorRuntimeUiState,
    accounts: List<TelegramAccountEntity>,
    settings: AppSettings,
    isBatteryIgnored: Boolean,
    isNotificationAllowed: Boolean,
    isBusy: Boolean,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onToggleAccountActive: (Long, Boolean) -> Unit,
    onToggleAllAccounts: (Boolean) -> Unit,
    onSendManualCode: (String) -> Unit,
    onCheckBotLive: () -> Unit,
    onOpenLiveScreen: () -> Unit,
    onRefreshFrame: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var manualCode by remember { mutableStateOf("") }

    val connectedAccounts = remember(accounts) {
        accounts.filter { it.status == AccountStatus.CONNECTED }
    }
    val activeConnected = remember(connectedAccounts) {
        connectedAccounts.filter { it.isActive }
    }
    val allConnectedActive = connectedAccounts.isNotEmpty() && activeConnected.size == connectedAccounts.size

    val lastCheckFormatted = remember(runtimeState.lastCheckTimeMs) {
        runtimeState.lastCheckTimeMs?.let {
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
        } ?: "Hali tekshirilmagan"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Brand + Live Video shortcut
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MILLIYDAMAN",
                        style = MaterialTheme.typography.displaySmall,
                        color = NeonCyan
                    )
                    Text(
                        text = "AUTO MONITOR • 24/7 EFIR NAZORATI",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onOpenLiveScreen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCrimson,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("header_live_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LiveTv,
                        contentDescription = "Jonli efir",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("LIVE", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Internet Off Banner (Graceful auto-pause notice, never an error!)
        if (!runtimeState.isOnline) {
            item {
                GlassNeonCard(
                    accentColor = NeonAmber,
                    contentPadding = 12.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = "Internet o'chirilgan",
                            tint = NeonAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Internet o'chirildi",
                                style = MaterialTheme.typography.titleSmall,
                                color = NeonAmber
                            )
                            Text(
                                text = "Kuzatuv vaqtincha to'xtatildi. Internet qayta yoqilganda ilova o'zi avtomatik ishga tushadi.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Notification Permission Reminder if blocked
        if (!isNotificationAllowed) {
            item {
                GlassNeonCard(
                    accentColor = NeonCrimson,
                    contentPadding = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsOff,
                                contentDescription = "Bildirishnoma ruxsati",
                                tint = NeonCrimson,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Tepadan bildirishnoma ko'rinishi uchun ruxsat bering",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            border = androidx.compose.foundation.BorderStroke(1.dp, NeonCrimson),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Yoqish", color = NeonCrimson, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Battery optimization reminder banner if restricted
        if (!isBatteryIgnored) {
            item {
                GlassNeonCard(
                    accentColor = NeonAmber,
                    contentPadding = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BatteryAlert,
                                contentDescription = "Batareya ogohlantirishi",
                                tint = NeonAmber,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Ekran o'chganda ham ishlashi uchun batareya cheklovini o'chiring",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onOpenBatterySettings,
                            border = androidx.compose.foundation.BorderStroke(1.dp, NeonAmber),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Sozlash", color = NeonAmber, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Start / Stop Foreground Service Card
        item {
            GlassNeonCard(
                accentColor = when {
                    !runtimeState.isOnline -> NeonAmber
                    runtimeState.isServiceRunning -> NeonEmerald
                    else -> NeonCyan
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "24/7 Fon Servisi",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    NeonStatusBadge(
                        label = when {
                            !runtimeState.isOnline && runtimeState.isServiceRunning -> "INTERNET KUTILMOQDA"
                            runtimeState.isServiceRunning -> "FAOL • WAKELOCK"
                            else -> "TO'XTATILGAN"
                        },
                        color = when {
                            !runtimeState.isOnline && runtimeState.isServiceRunning -> NeonAmber
                            runtimeState.isServiceRunning -> NeonEmerald
                            else -> NeonCrimson
                        },
                        pulsing = runtimeState.isServiceRunning && runtimeState.isOnline
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartService,
                        enabled = !runtimeState.isServiceRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonEmerald,
                            contentColor = DeepObsidian,
                            disabledContainerColor = NeonEmerald.copy(alpha = 0.2f),
                            disabledContentColor = TextMuted
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("start_service_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Ishga tushirish")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ishga tushirish", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onStopService,
                        enabled = runtimeState.isServiceRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCrimson,
                            contentColor = TextPrimary,
                            disabledContainerColor = NeonCrimson.copy(alpha = 0.2f),
                            disabledContentColor = TextMuted
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("stop_service_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "To'xtatish")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("To'xtatish", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Home Quick Accounts & All-Accounts Toggle Card
        item {
            GlassNeonCard(accentColor = NeonEmerald) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = "Akkauntlar",
                            tint = NeonEmerald
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Barcha akkauntlarni yoqish",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = if (connectedAccounts.isEmpty()) {
                                    "Ulangan akkaunt topilmadi"
                                } else {
                                    "${activeConnected.size} / ${connectedAccounts.size} ta faol"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    Switch(
                        checked = allConnectedActive,
                        enabled = connectedAccounts.isNotEmpty(),
                        onCheckedChange = { onToggleAllAccounts(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DeepObsidian,
                            checkedTrackColor = NeonEmerald
                        ),
                        modifier = Modifier.testTag("home_all_accounts_switch")
                    )
                }

                if (connectedAccounts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        connectedAccounts.forEachIndexed { idx, acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DeepObsidian.copy(alpha = 0.55f))
                                    .border(
                                        1.dp,
                                        (if (acc.isActive) NeonEmerald else TextMuted).copy(alpha = 0.35f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${acc.userDisplayName.ifBlank { acc.phoneNumber }} (${acc.phoneNumber})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (acc.isActive) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = acc.isActive,
                                    onCheckedChange = { onToggleAccountActive(acc.id, it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = DeepObsidian,
                                        checkedTrackColor = NeonCyan
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Status Card
        item {
            GlassNeonCard(accentColor = NeonCyan) {
                Text(
                    text = "Jonli Holat",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan
                )
                Spacer(modifier = Modifier.height(10.dp))

                StatusInfoRow(
                    label = "Servis holati",
                    value = when {
                        !runtimeState.isOnline -> "Internet o'chirilgan (kutish)"
                        runtimeState.isServiceRunning -> "Ishlamoqda (${runtimeState.checksCount} tekshiruv)"
                        else -> "O'chirilgan"
                    },
                    valueColor = when {
                        !runtimeState.isOnline -> NeonAmber
                        runtimeState.isServiceRunning -> NeonEmerald
                        else -> TextSecondary
                    }
                )
                StatusInfoRow(
                    label = "Oxirgi 4 xonali kod",
                    value = runtimeState.lastSentCode ?: runtimeState.lastDetectedCode ?: "Hali aniqlanmadi",
                    valueColor = if (runtimeState.lastSentCode != null) NeonEmerald else NeonCyan,
                    mono = true
                )
                StatusInfoRow(
                    label = "Banner holati",
                    value = runtimeState.bannerSummary,
                    valueColor = if (runtimeState.bannerDetected) NeonAmber else TextPrimary
                )
                StatusInfoRow(
                    label = "Oxirgi tekshiruv",
                    value = lastCheckFormatted,
                    valueColor = TextPrimary,
                    mono = true
                )
                StatusInfoRow(
                    label = "Ulangan akkaunt",
                    value = when {
                        activeConnected.isNotEmpty() ->
                            "${activeConnected.size} ta faol (${activeConnected.first().phoneNumber})"
                        connectedAccounts.isNotEmpty() ->
                            "${connectedAccounts.size} ta o'chirilgan (yoqing)"
                        else -> "Akkaunt topilmadi"
                    },
                    valueColor = if (activeConnected.isNotEmpty()) NeonEmerald else NeonAmber
                )
            }
        }

        // Manual Code Send Card
        item {
            GlassNeonCard(accentColor = NeonViolet) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = "Qo'lda kod",
                        tint = NeonViolet
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Qo'lda kod yuborish (${settings.targetBot})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeonTextField(
                        value = manualCode,
                        onValueChange = { manualCode = it.uppercase() },
                        label = "4 xonali kod",
                        placeholder = "Masalan: 4829",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_code_input")
                    )
                    Button(
                        onClick = {
                            onSendManualCode(manualCode)
                            manualCode = ""
                        },
                        enabled = !isBusy && manualCode.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = DeepObsidian
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("manual_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Yuborish")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Yuborish", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Live & Bot Live Buttons Card
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenLiveScreen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCrimson.copy(alpha = 0.22f),
                        contentColor = TextPrimary
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCrimson),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("open_live_button")
                ) {
                    Icon(Icons.Filled.LiveTv, contentDescription = "Live Video", tint = NeonCrimson)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Live Video", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onCheckBotLive,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan.copy(alpha = 0.16f),
                        contentColor = NeonCyan
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("bot_live_button")
                ) {
                    Icon(Icons.Filled.SmartToy, contentDescription = "Bot Live")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bot Live", fontWeight = FontWeight.Bold)
                }
            }

            if (runtimeState.botLiveStatus != "Tekshirilmagan") {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NeonCyan.copy(alpha = 0.08f))
                        .border(1.dp, NeonCyan.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = runtimeState.botLiveStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Telegramda ochish",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonEmerald,
                        modifier = Modifier.clickable {
                            val cleanBot = settings.targetBot.removePrefix("@").trim()
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$cleanBot"))
                                )
                            }
                        }
                    )
                }
            }
        }

        // Stream Frame Preview Window
        item {
            GlassNeonCard(accentColor = NeonCyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Oqim kadri",
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Oqim Kadri (OCR Preview)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    OutlinedButton(
                        onClick = onRefreshFrame,
                        enabled = !isBusy,
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("refresh_frame_button")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Yangilash",
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Yangilash", color = NeonCyan, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .clickable { onOpenLiveScreen() }
                ) {
                    val bmp = runtimeState.latestFrameBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Jonli efir kadri",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.bg_stream_standby_1797009551876),
                            contentDescription = "Efir kutish ekrani",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, DeepObsidian.copy(alpha = 0.9f))
                                )
                            )
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (bmp != null) "Pramoy video uchun bosing ->" else "Jonli efirni ochish uchun bosing",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Live",
                                tint = NeonEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (runtimeState.latestOcrText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "OCR matn: ${runtimeState.latestOcrText.replace("\n", " ").take(140)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun StatusInfoRow(
    label: String,
    value: String,
    valueColor: Color,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = if (mono) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
            fontFamily = if (mono) JetBrainsMonoFontFamily else null,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
