package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.LogLevel
import com.example.data.db.MonitorLogEntity
import com.example.data.db.SentCodeEntity
import com.example.ui.components.GlassNeonCard
import com.example.ui.components.NeonStatusBadge
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    logs: List<MonitorLogEntity>,
    sentCodes: List<SentCodeEntity>,
    isBatteryIgnored: Boolean,
    onOpenBatterySettings: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Battery Optimization & 24/7 Guide Card
        item {
            GlassNeonCard(
                accentColor = if (isBatteryIgnored) NeonEmerald else NeonAmber
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = "Batareya optimizatsiyasi",
                            tint = if (isBatteryIgnored) NeonEmerald else NeonAmber
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "24/7 Ekran O'chganda Ishlash",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    NeonStatusBadge(
                        label = if (isBatteryIgnored) "CHKLOVSIZ" else "CHEKLANGAN",
                        color = if (isBatteryIgnored) NeonEmerald else NeonAmber
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Telefon ekrani o'chganda va bloklanganda fon servisi uzilmasligi uchun batareya optimizatsiyasini \"Cheklovsiz / Unrestricted\" holatiga o'tkazing (Xiaomi/MIUI da Avtostartni ham yoqing).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onOpenBatterySettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isBatteryIgnored) NeonEmerald.copy(alpha = 0.2f) else NeonAmber,
                        contentColor = if (isBatteryIgnored) NeonEmerald else DeepObsidian
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("battery_optimization_button")
                ) {
                    Text(
                        text = if (isBatteryIgnored) {
                            "Batareya sozlamalarini tekshirish"
                        } else {
                            "Batareya cheklovini o'chirish (Unrestricted)"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Sent Codes Strip
        if (sentCodes.isNotEmpty()) {
            item {
                Text(
                    text = "Yuborilgan kodlar tarixi",
                    style = MaterialTheme.typography.titleSmall,
                    color = NeonCyan
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sentCodes.take(20), key = { it.id }) { item ->
                        val chipColor = if (item.status == "SENT") NeonEmerald else NeonCrimson
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(chipColor.copy(alpha = 0.12f))
                                .border(1.dp, chipColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = item.code,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = chipColor
                            )
                            Text(
                                text = "${timeFormatter.format(Date(item.timestamp))} • ${item.accountPhone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Logs Header + Clear Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = "Jonli loglar",
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Jonli Loglar (${logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                OutlinedButton(
                    onClick = onClearLogs,
                    enabled = logs.isNotEmpty(),
                    border = BorderStroke(1.dp, NeonCrimson.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("clear_logs_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Tozalash", tint = NeonCrimson, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Loglarni tozalash", color = NeonCrimson, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                GlassNeonCard(accentColor = TextMuted) {
                    Text(
                        text = "Hozircha loglar yo'q. Servisni ishga tushiring yoki akkaunt ulang.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(logs, key = { it.id }) { log ->
                val levelColor = when (log.level) {
                    LogLevel.SUCCESS -> NeonEmerald
                    LogLevel.WARNING -> NeonAmber
                    LogLevel.ERROR -> NeonCrimson
                    LogLevel.INFO -> NeonCyan
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepObsidian.copy(alpha = 0.78f))
                        .border(1.dp, levelColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = timeFormatter.format(Date(log.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[${log.tag}]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = levelColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = log.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}
