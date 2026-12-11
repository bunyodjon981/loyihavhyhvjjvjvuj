package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.preferences.AppSettings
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: AppSettings,
    accountsCount: Int,
    isBatteryIgnored: Boolean,
    onSaveApiCredentials: (apiId: String, apiHash: String) -> String?,
    onSavePollInterval: (Int) -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showApiDialog by remember { mutableStateOf(false) }

    val hasValidApi = settings.defaultApiId.isNotBlank() && settings.defaultApiHash.length >= 16
    val maskedHash = remember(settings.defaultApiHash) {
        if (settings.defaultApiHash.length > 8) {
            "${settings.defaultApiHash.take(4)}••••••••${settings.defaultApiHash.takeLast(4)}"
        } else if (settings.defaultApiHash.isNotBlank()) {
            "••••••••"
        } else {
            "Kiritilmagan"
        }
    }

    if (showApiDialog) {
        ApiCredentialsDialog(
            initialApiId = settings.defaultApiId,
            initialApiHash = settings.defaultApiHash,
            onSave = { id, hash ->
                val error = onSaveApiCredentials(id, hash)
                if (error == null) {
                    showApiDialog = false
                }
                error
            },
            onDismiss = { showApiDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Sozlamalar",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NeonCyan
                )
                Text(
                    text = "Telegram API, QR/OCR aniqlash va tizim boshqaruvi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Telegram API Configuration Card
        item {
            GlassNeonCard(accentColor = if (hasValidApi) NeonEmerald else NeonAmber) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = "Telegram API",
                            tint = if (hasValidApi) NeonEmerald else NeonAmber
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Telegram API Sozlamalari",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    NeonStatusBadge(
                        label = if (hasValidApi) "SAQLANGAN" else "SOZLANMAGAN",
                        color = if (hasValidApi) NeonEmerald else NeonAmber
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("API ID:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Text(
                        text = settings.defaultApiId.ifBlank { "Kiritilmagan" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = NeonCyan
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("API Hash:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Text(
                        text = maskedHash,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Saqlangan API ID va API Hash barcha ($accountsCount ta) akkauntlar va yangi ulanishlar uchun avtomatik qo'llanadi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { showApiDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = DeepObsidian
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("api_setup_button")
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = "API sozlash")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("API sozlash", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Dual QR + OCR Detection Info Card
        item {
            GlassNeonCard(accentColor = NeonViolet) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = "Ikki yo'lli aniqlash",
                        tint = NeonViolet
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ikki yo'lli Kod Aniqlash",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "1. QR Kod skaneri: Ekrandagi QR havoladan (t.me/Milliydaman_bot?start=c_XXXX) oxirgi 4 xonali kodni avtomatik ajratadi.\n" +
                        "2. Ekran matni (OCR): QR o'qilmasa ham bannerdagi 4 xonali raqamni (masalan: 2717) aniq ajratib @Milliydaman_bot ga yuboradi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Polling Interval Card
        item {
            GlassNeonCard(accentColor = NeonCyan) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = "Tekshiruv tezligi",
                        tint = NeonCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tekshiruv oralig'i (${settings.pollIntervalSec} sek)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Batareya va internetni tejash uchun kadr tekshirish tezligini tanlang:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 5, 10, 15).forEach { sec ->
                        val selected = settings.pollIntervalSec == sec
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) NeonCyan else DeepObsidian.copy(alpha = 0.7f))
                                .border(
                                    1.dp,
                                    if (selected) NeonCyan else TextSecondary.copy(alpha = 0.35f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSavePollInterval(sec) }
                        ) {
                            Text(
                                text = "${sec}s",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) DeepObsidian else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Battery Optimization Card
        item {
            GlassNeonCard(accentColor = if (isBatteryIgnored) NeonEmerald else NeonAmber) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = "Batareya",
                            tint = if (isBatteryIgnored) NeonEmerald else NeonAmber
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "24/7 Fon Cheklovi",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (isBatteryIgnored) "Cheklanmagan (Unrestricted)" else "Cheklov o'chirilmagan",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isBatteryIgnored) NeonEmerald else NeonAmber
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        border = BorderStroke(1.dp, if (isBatteryIgnored) NeonEmerald else NeonAmber)
                    ) {
                        Text(
                            text = if (isBatteryIgnored) "Tekshirish" else "O'chirish",
                            color = if (isBatteryIgnored) NeonEmerald else NeonAmber
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun ApiCredentialsDialog(
    initialApiId: String,
    initialApiHash: String,
    onSave: (apiId: String, apiHash: String) -> String?,
    onDismiss: () -> Unit
) {
    var apiId by remember(initialApiId) { mutableStateOf(initialApiId) }
    var apiHash by remember(initialApiHash) { mutableStateOf(initialApiHash) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        GlassNeonCard(accentColor = NeonCyan, cornerRadius = 22.dp, contentPadding = 18.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "API sozlash",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Yopish", tint = TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "my.telegram.org saytidan olingan API ID va API Hash ni kiriting:",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))

            NeonTextField(
                value = apiId,
                onValueChange = {
                    apiId = it.filter(Char::isDigit)
                    errorMsg = null
                },
                label = "API ID",
                placeholder = "Masalan: 34079230",
                modifier = Modifier.testTag("api_id_input")
            )
            Spacer(modifier = Modifier.height(10.dp))

            NeonTextField(
                value = apiHash,
                onValueChange = {
                    apiHash = it.trim()
                    errorMsg = null
                },
                label = "API Hash",
                placeholder = "32 belgili api_hash",
                modifier = Modifier.testTag("api_hash_input")
            )

            if (!errorMsg.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCrimson
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    val err = onSave(apiId, apiHash)
                    if (err != null) {
                        errorMsg = err
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonEmerald,
                    contentColor = DeepObsidian
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_api_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = "Saqlash")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Saqlash", fontWeight = FontWeight.Bold)
            }
        }
    }
}
