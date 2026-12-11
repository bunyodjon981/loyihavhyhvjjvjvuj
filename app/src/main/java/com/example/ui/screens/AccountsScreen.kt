package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.db.AccountStatus
import com.example.data.db.TelegramAccountEntity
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

@Composable
fun AccountsScreen(
    accounts: List<TelegramAccountEntity>,
    selectedAccountId: Long?,
    authErrorMessage: String?,
    isBusy: Boolean,
    onRequestCode: (phone: String) -> Unit,
    onSelectAccountForAuth: (Long?) -> Unit,
    onConnectAccount: (accountId: Long?, code: String, password: String) -> Unit,
    onReconnectAccount: (Long) -> Unit,
    onDisconnectAccount: (Long) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onToggleAccountActive: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedAuthAccount = remember(accounts, selectedAccountId) {
        accounts.firstOrNull { it.id == selectedAccountId }
    }

    if (showAddDialog) {
        AddTelegramAccountDialog(
            authAccount = selectedAuthAccount,
            authErrorMessage = authErrorMessage,
            isBusy = isBusy,
            onRequestCode = onRequestCode,
            onSubmitCodeOrPassword = { code, pwd ->
                onConnectAccount(selectedAuthAccount?.id, code, pwd)
            },
            onDismiss = {
                showAddDialog = false
                onSelectAccountForAuth(null)
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header with top-right + button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Akkauntlar",
                        style = MaterialTheme.typography.headlineSmall,
                        color = NeonCyan
                    )
                    Text(
                        text = "Cheksiz Telegram akkaunt qo'shish (${accounts.size} ta)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = {
                        onSelectAccountForAuth(null)
                        showAddDialog = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NeonCyan)
                        .testTag("add_account_plus_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Yangi akkaunt qo'shish",
                        tint = DeepObsidian,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Empty State: "Akkaunt topilmadi"
        if (accounts.isEmpty()) {
            item {
                GlassNeonCard(accentColor = NeonCyan) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonOff,
                            contentDescription = "Akkaunt topilmadi",
                            tint = NeonCyan,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Akkaunt topilmadi",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tepa o'ng tarafdagi + tugmasini bosib Telegram akkaunt qo'shing",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // Numbered Account Cards (1, 2, 3...) with On/Off Switch
            itemsIndexed(accounts, key = { _, item -> item.id }) { index, acc ->
                val statusColor = when (acc.status) {
                    AccountStatus.CONNECTED -> if (acc.isActive) NeonEmerald else NeonCyan
                    AccountStatus.WAIT_CODE, AccountStatus.WAIT_PASSWORD -> NeonAmber
                    AccountStatus.CONNECTING -> NeonCyan
                    AccountStatus.ERROR -> NeonCrimson
                    AccountStatus.DISCONNECTED -> TextMuted
                }
                GlassNeonCard(
                    accentColor = statusColor,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(statusColor.copy(alpha = 0.18f))
                                    .border(1.dp, statusColor, CircleShape)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.userDisplayName.ifBlank { acc.phoneNumber },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${acc.phoneNumber} ${acc.username}".trim(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = TextSecondary
                                )
                            }
                        }

                        // Enable/Disable Switch (starts OFF when added, auto-starts when toggled ON)
                        Switch(
                            checked = acc.isActive,
                            enabled = acc.status == AccountStatus.CONNECTED,
                            onCheckedChange = { onToggleAccountActive(acc.id, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = DeepObsidian,
                                checkedTrackColor = NeonEmerald,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DeepObsidian
                            ),
                            modifier = Modifier.testTag("account_switch_${acc.id}")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NeonStatusBadge(
                            label = when {
                                acc.status == AccountStatus.CONNECTED && acc.isActive -> "YOQILGAN • ISHLAMOQDA"
                                acc.status == AccountStatus.CONNECTED && !acc.isActive -> "ULANGAN • O'CHIRILGAN"
                                else -> acc.statusMessage
                            },
                            color = statusColor,
                            pulsing = acc.status == AccountStatus.CONNECTING || (acc.status == AccountStatus.CONNECTED && acc.isActive)
                        )

                        IconButton(onClick = { onDeleteAccount(acc.id) }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "O'chirish",
                                tint = NeonCrimson
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (acc.status == AccountStatus.WAIT_CODE || acc.status == AccountStatus.WAIT_PASSWORD) {
                            OutlinedButton(
                                onClick = {
                                    onSelectAccountForAuth(acc.id)
                                    showAddDialog = true
                                },
                                border = BorderStroke(1.dp, NeonAmber),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Kod/2FA kiritish", color = NeonAmber, style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onSelectAccountForAuth(acc.id)
                                    onReconnectAccount(acc.id)
                                    showAddDialog = true
                                },
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Qayta ulash", color = NeonCyan, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        OutlinedButton(
                            onClick = { onDisconnectAccount(acc.id) },
                            border = BorderStroke(1.dp, NeonCrimson.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.LinkOff, contentDescription = null, tint = NeonCrimson, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sessiyani uzish", color = NeonCrimson, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun AddTelegramAccountDialog(
    authAccount: TelegramAccountEntity?,
    authErrorMessage: String?,
    isBusy: Boolean,
    onRequestCode: (String) -> Unit,
    onSubmitCodeOrPassword: (code: String, password: String) -> Unit,
    onDismiss: () -> Unit
) {
    var phone by remember(authAccount?.phoneNumber) {
        mutableStateOf(authAccount?.phoneNumber ?: "+998")
    }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(authAccount?.status) {
        if (authAccount?.status == AccountStatus.CONNECTED) {
            onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        GlassNeonCard(accentColor = NeonCyan, cornerRadius = 22.dp, contentPadding = 18.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Akkaunt qo'shish",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Yopish", tint = TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (authAccount?.status) {
                AccountStatus.WAIT_CODE -> {
                    Text(
                        text = "${authAccount.phoneNumber} ga kelgan tasdiqlash kodini kiriting:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    NeonTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = "Tasdiqlash kodi",
                        placeholder = "12345",
                        modifier = Modifier.testTag("dialog_code_input")
                    )
                    val codeErr = authErrorMessage ?: authAccount.statusMessage.takeIf { it.contains("xato", ignoreCase = true) }
                    if (!codeErr.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = codeErr,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCrimson
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onSubmitCodeOrPassword(code, "") },
                        enabled = !isBusy && code.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = DeepObsidian),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_confirm_code_button")
                    ) {
                        Text("Tasdiqlash", fontWeight = FontWeight.Bold)
                    }
                }

                AccountStatus.WAIT_PASSWORD -> {
                    Text(
                        text = authAccount.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonAmber
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    NeonTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "2FA parol",
                        placeholder = "Telegram parolingiz",
                        visualTransformation = PasswordVisualTransformation(),
                        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, tint = NeonViolet) },
                        modifier = Modifier.testTag("dialog_password_input")
                    )
                    if (!authErrorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = authErrorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCrimson
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onSubmitCodeOrPassword("", password) },
                        enabled = !isBusy && password.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = DeepObsidian),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_confirm_password_button")
                    ) {
                        Text("2FA Tasdiqlash", fontWeight = FontWeight.Bold)
                    }
                }

                AccountStatus.CONNECTING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = NeonCyan)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = authAccount.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = onDismiss,
                            border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Text("Bekor qilish", color = TextSecondary)
                        }
                    }
                }

                else -> {
                    Text(
                        text = "Telegram telefon raqamingizni kiriting:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    NeonTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = "Telefon raqam",
                        placeholder = "+998901234567",
                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = NeonCyan) },
                        modifier = Modifier.testTag("dialog_phone_input")
                    )
                    val displayedError = authErrorMessage
                        ?: authAccount?.statusMessage?.takeIf { authAccount.status == AccountStatus.ERROR }
                    if (!displayedError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCrimson
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onRequestCode(phone) },
                        enabled = !isBusy && phone.length >= 9,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = DeepObsidian),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_request_code_button")
                    ) {
                        Text("Kod so'rash", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
