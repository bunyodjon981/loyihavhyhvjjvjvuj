package com.example.telegram

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.data.db.AccountStatus
import com.example.data.db.LogLevel
import com.example.data.db.MonitorDao
import com.example.data.db.MonitorLogEntity
import com.example.data.db.SentCodeEntity
import com.example.data.db.TelegramAccountEntity
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsRepository
import com.example.state.MonitorRuntimeState
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.dto.MessageText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class TelegramSessionManager(
    private val context: Context,
    private val dao: MonitorDao,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private class ManagedSession(
        val accountId: Long,
        val client: TdlClient,
        val stateMutex: Mutex = Mutex(),
        var authJob: Job? = null,
        var messageJob: Job? = null,
        var watchdogJob: Job? = null,
        var pendingPhone: String? = null,
        var pendingPassword: String? = null,
        var botChatId: Long? = null,
        var savedMessagesChatId: Long? = null,
        var lastAutoSendAtMs: Long = 0L,
        var lastAutoReplyTag: String = "",
        var lastAutoReplyAtMs: Long = 0L,
        @Volatile var tdlibParamsSubmitted: Boolean = false,
        @Volatile var phoneSubmitted: Boolean = false,
        @Volatile var isReady: Boolean = false,
        @Volatile var currentAuthState: AuthorizationState? = null
    )

    private val sessions = ConcurrentHashMap<Long, ManagedSession>()

    suspend fun restoreSavedSessions() {
        val accounts = dao.getAllAccounts()
        // Reset any leftover CONNECTING accounts from a previous killed session
        accounts.filter { it.status == AccountStatus.CONNECTING && sessions[it.id] == null }
            .forEach { stale ->
                dao.updateAccountStatus(stale.id, AccountStatus.DISCONNECTED, "Qayta ulash talab qilinadi")
            }

        val toRestore = accounts.filter {
            it.status == AccountStatus.CONNECTED ||
                it.status == AccountStatus.WAIT_CODE ||
                it.status == AccountStatus.WAIT_PASSWORD
        }
        if (toRestore.isEmpty()) return
        val needRestore = toRestore.filter { sessions[it.id] == null }
        if (needRestore.isEmpty()) return
        addLog(LogLevel.INFO, "Telegram", "${needRestore.size} ta saqlangan sessiya tiklanmoqda...")
        for (acc in needRestore) {
            startOrAttachSession(acc, submitPhoneOnWait = false)
        }
    }

    suspend fun requestAuthCode(phoneNumberRaw: String): Result<Long> = mutex.withLock {
        val phone = normalizePhone(phoneNumberRaw)
        if (!phone.startsWith("+") || phone.length < 9) {
            return Result.failure(IllegalArgumentException("Telefon raqamni +998901234567 ko'rinishida kiriting"))
        }
        if (!isNetworkAvailable()) {
            return Result.failure(IllegalStateException("Internet yo'q! Avval internetni yoqing"))
        }

        val settings = settingsRepository.getCurrentSettings()
        val apiId = settings.defaultApiId.ifBlank { AppSettings.resolvedBundledApiId() }.toIntOrNull()
            ?: return Result.failure(IllegalStateException("Telegram API ID sozlanmagan"))
        val apiHash = settings.defaultApiHash.ifBlank { AppSettings.resolvedBundledApiHash() }
        if (apiHash.length < 16) {
            return Result.failure(IllegalStateException("Telegram API Hash sozlanmagan"))
        }

        val existing = dao.getAccountByPhone(phone)
        val account = if (existing != null) {
            closeSessionOnly(existing.id)
            if (existing.status != AccountStatus.CONNECTED) {
                deleteTdlibDir(existing.dbDirName)
            }
            val updated = existing.copy(
                apiId = apiId,
                apiHash = apiHash,
                status = AccountStatus.CONNECTING,
                statusMessage = "Kod so'ralmoqda..."
            )
            dao.updateAccount(updated)
            updated
        } else {
            // New account starts turned OFF (isActive = false) until user switches it ON
            val newEntity = TelegramAccountEntity(
                phoneNumber = phone,
                apiId = apiId,
                apiHash = apiHash,
                dbDirName = "acc_${System.currentTimeMillis()}_${(100..999).random()}",
                status = AccountStatus.CONNECTING,
                statusMessage = "Kod so'ralmoqda...",
                isActive = false
            )
            val newId = dao.insertAccount(newEntity)
            newEntity.copy(id = newId)
        }

        startOrAttachSession(account, submitPhoneOnWait = true)
        addLog(LogLevel.INFO, "Telegram", "$phone uchun tasdiqlash kodi so'raldi")
        return Result.success(account.id)
    }

    suspend fun submitVerificationCode(
        accountId: Long,
        codeRaw: String,
        passwordRaw: String
    ): Result<Unit> {
        val session = sessions[accountId]
        val account = dao.getAccountById(accountId)
            ?: return Result.failure(IllegalStateException("Akkaunt topilmadi"))

        if (session == null) {
            startOrAttachSession(account, submitPhoneOnWait = false)
            delay(500)
        }

        val activeSession = sessions[accountId]
            ?: return Result.failure(IllegalStateException("Sessiya ishga tushmadi"))

        if (activeSession.currentAuthState == null) {
            val stateRes = activeSession.client.getAuthorizationState()
            if (stateRes is TdlResult.Success) {
                activeSession.currentAuthState = stateRes.result
            }
        }

        val cleanedPassword = passwordRaw.trim()
        if (cleanedPassword.isNotEmpty()) {
            activeSession.pendingPassword = cleanedPassword
        }

        val state = activeSession.currentAuthState
        return when (state) {
            is AuthorizationStateWaitPassword -> {
                if (cleanedPassword.isEmpty()) {
                    return Result.failure(IllegalArgumentException("2FA parolni kiriting"))
                }
                dao.updateAccountStatus(accountId, AccountStatus.CONNECTING, "2FA parol tekshirilmoqda...")
                when (val res = activeSession.client.checkAuthenticationPassword(cleanedPassword)) {
                    is TdlResult.Success -> {
                        addLog(LogLevel.INFO, "Telegram", "${account.phoneNumber}: 2FA parol yuborildi")
                        Result.success(Unit)
                    }
                    is TdlResult.Failure -> {
                        val msg = "2FA parol xatosi: ${res.message}"
                        dao.updateAccountStatus(accountId, AccountStatus.WAIT_PASSWORD, msg)
                        addLog(LogLevel.ERROR, "Telegram", msg)
                        Result.failure(IllegalStateException(msg))
                    }
                }
            }
            else -> {
                val cleanedCode = codeRaw.replace(".", "").replace("-", "").replace(" ", "").trim()
                if (cleanedCode.length < 4) {
                    return Result.failure(IllegalArgumentException("Telegramga kelgan kodni kiriting"))
                }
                dao.updateAccountStatus(accountId, AccountStatus.CONNECTING, "Kod tekshirilmoqda...")
                when (val res = activeSession.client.checkAuthenticationCode(cleanedCode)) {
                    is TdlResult.Success -> {
                        addLog(LogLevel.INFO, "Telegram", "${account.phoneNumber}: login kodi tekshirildi")
                        Result.success(Unit)
                    }
                    is TdlResult.Failure -> {
                        val msg = "Kod xatosi: ${res.message}"
                        dao.updateAccountStatus(accountId, AccountStatus.WAIT_CODE, msg)
                        addLog(LogLevel.ERROR, "Telegram", msg)
                        Result.failure(IllegalStateException(msg))
                    }
                }
            }
        }
    }

    suspend fun reconnectAccount(accountId: Long) {
        val account = dao.getAccountById(accountId) ?: return
        closeSessionOnly(accountId)
        if (!isNetworkAvailable()) {
            dao.updateAccountStatus(accountId, AccountStatus.ERROR, "Internet yo'q! Avval internetni yoqing")
            return
        }
        val settings = settingsRepository.getCurrentSettings()
        val apiId = settings.defaultApiId.ifBlank { AppSettings.resolvedBundledApiId() }.toIntOrNull() ?: account.apiId
        val apiHash = settings.defaultApiHash.ifBlank { AppSettings.resolvedBundledApiHash() }.ifBlank { account.apiHash }
        val refreshed = account.copy(
            apiId = apiId,
            apiHash = apiHash,
            status = AccountStatus.CONNECTING,
            statusMessage = "Kod so'ralmoqda..."
        )
        dao.updateAccount(refreshed)
        if (account.status == AccountStatus.ERROR || account.status == AccountStatus.DISCONNECTED) {
            deleteTdlibDir(account.dbDirName)
        }
        startOrAttachSession(refreshed, submitPhoneOnWait = true)
        addLog(LogLevel.INFO, "Telegram", "${account.phoneNumber} qayta ulanmoqda")
    }

    suspend fun applyApiCredentialsToAllAccounts(apiId: Int, apiHash: String) {
        dao.updateAllAccountsApiCredentials(apiId, apiHash)
        addLog(LogLevel.SUCCESS, "API Sozlash", "API ID ($apiId) va API Hash barcha akkauntlarga saqlandi")
    }

    suspend fun disconnectAccount(accountId: Long) {
        val account = dao.getAccountById(accountId) ?: return
        val session = sessions.remove(accountId)
        if (session != null) {
            session.watchdogJob?.cancel()
            runCatching { session.client.logOut() }
            runCatching { session.client.close() }
            session.authJob?.cancel()
            session.messageJob?.cancel()
        }
        deleteTdlibDir(account.dbDirName)
        dao.updateAccountStatus(accountId, AccountStatus.DISCONNECTED, "Sessiya uzildi")
        dao.setAccountActive(accountId, false)
        addLog(LogLevel.WARNING, "Telegram", "${account.phoneNumber} sessiyasi uzildi")
    }

    suspend fun deleteAccount(accountId: Long) {
        val account = dao.getAccountById(accountId) ?: return
        closeSessionOnly(accountId)
        deleteTdlibDir(account.dbDirName)
        dao.deleteAccountById(accountId)
        addLog(LogLevel.INFO, "Telegram", "${account.phoneNumber} ro'yxatdan o'chirildi")
    }

    suspend fun toggleAccountActive(accountId: Long, active: Boolean) {
        dao.setAccountActive(accountId, active)
        val account = dao.getAccountById(accountId) ?: return
        if (active && account.status == AccountStatus.CONNECTED && sessions[accountId] == null) {
            startOrAttachSession(account, submitPhoneOnWait = false)
        }
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        if (active) {
            notifySavedMessagesForAccount(
                accountId,
                "✅ MILLIYDAMAN AUTO MONITOR: ${account.phoneNumber} akkaunti faollashtirildi.\n⏰ Vaqt: $timeStr"
            )
        } else {
            notifySavedMessagesForAccount(
                accountId,
                "⏸ MILLIYDAMAN AUTO MONITOR: ${account.phoneNumber} akkaunti o'chirildi.\n⏰ Vaqt: $timeStr"
            )
        }
    }

    suspend fun setAllConnectedAccountsActive(active: Boolean) {
        dao.setAllConnectedAccountsActive(active)
        val accounts = dao.getAllAccounts().filter { it.status == AccountStatus.CONNECTED }
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        for (acc in accounts) {
            if (active && sessions[acc.id] == null) {
                startOrAttachSession(acc, submitPhoneOnWait = false)
            }
            val msg = if (active) {
                "✅ MILLIYDAMAN AUTO MONITOR: Barcha akkauntlar bilan birga ishga tushdi.\n⏰ Vaqt: $timeStr"
            } else {
                "🛑 MILLIYDAMAN AUTO MONITOR: Barcha akkauntlar o'chirildi.\n⏰ Vaqt: $timeStr"
            }
            notifySavedMessagesForAccount(acc.id, msg)
        }
    }

    suspend fun notifyAllActiveSavedMessages(messageText: String) {
        val activeConnected = dao.getAllAccounts().filter {
            it.status == AccountStatus.CONNECTED && it.isActive
        }
        for (acc in activeConnected) {
            notifySavedMessagesForAccount(acc.id, messageText)
        }
    }

    suspend fun notifySavedMessagesForAccount(accountId: Long, messageText: String) {
        var session = sessions[accountId] ?: return
        var attempts = 0
        while (!session.isReady && attempts < 20) {
            delay(250L)
            session = sessions[accountId] ?: return
            attempts++
        }
        if (!session.isReady) return
        runCatching {
            val chatId = session.savedMessagesChatId ?: run {
                val meRes = session.client.getMe()
                if (meRes !is TdlResult.Success) return
                val chatRes = session.client.createPrivateChat(userId = meRes.result.id, force = false)
                if (chatRes !is TdlResult.Success) return
                chatRes.result.id.also { session.savedMessagesChatId = it }
            }

            val content = InputMessageText(
                text = FormattedText(text = messageText, entities = emptyArray()),
                linkPreviewOptions = null,
                clearDraft = true
            )
            session.client.sendMessage(
                chatId = chatId,
                topicId = null,
                replyTo = null,
                options = null,
                replyMarkup = null,
                inputMessageContent = content
            )
        }
    }

    suspend fun sendPromoCode(
        code: String,
        isManual: Boolean,
        screenshotPath: String? = null
    ): Result<Int> {
        val trimmedCode = code.trim()
        if (trimmedCode.isEmpty()) {
            return Result.failure(IllegalArgumentException("Yuboriladigan kod bo'sh"))
        }

        val settings = settingsRepository.getCurrentSettings()
        val targetBot = settings.targetBot
        val accounts = dao.getAllAccounts()
        val eligibleAccounts = accounts.filter {
            it.status == AccountStatus.CONNECTED && it.isActive && sessions[it.id]?.isReady == true
        }

        if (eligibleAccounts.isEmpty()) {
            val msg = "Yoqilgan va ulangan Telegram akkaunt topilmadi"
            addLog(LogLevel.WARNING, "Yuborish", "$trimmedCode yuborilmadi: $msg")
            dao.insertSentCode(
                SentCodeEntity(
                    code = trimmedCode,
                    accountPhone = "-",
                    targetBot = targetBot,
                    status = "FAILED",
                    screenshotPath = screenshotPath
                )
            )
            return Result.failure(IllegalStateException(msg))
        }

        val targets = if (settings.sendWithAllActiveAccounts) {
            eligibleAccounts
        } else {
            listOf(eligibleAccounts.first())
        }

        var successCount = 0
        var lastError = "Yuborib bo'lmadi"

        for (account in targets) {
            val session = sessions[account.id] ?: continue
            val sendRes = sendMessageToBot(session, targetBot, trimmedCode)
            if (sendRes.isSuccess) {
                successCount++
                session.lastAutoSendAtMs = System.currentTimeMillis()
                dao.insertSentCode(
                    SentCodeEntity(
                        code = trimmedCode,
                        accountPhone = account.phoneNumber,
                        targetBot = targetBot,
                        status = "SENT",
                        screenshotPath = screenshotPath
                    )
                )
                addLog(
                    LogLevel.SUCCESS,
                    if (isManual) "Qo'lda" else "Avto",
                    "${account.phoneNumber} -> $targetBot: \"$trimmedCode\" yuborildi"
                )
            } else {
                lastError = sendRes.exceptionOrNull()?.message ?: "Noma'lum xato"
                dao.insertSentCode(
                    SentCodeEntity(
                        code = trimmedCode,
                        accountPhone = account.phoneNumber,
                        targetBot = targetBot,
                        status = "FAILED",
                        screenshotPath = screenshotPath
                    )
                )
                addLog(
                    LogLevel.ERROR,
                    "Yuborish",
                    "${account.phoneNumber} xatosi: $lastError"
                )
            }
        }

        return if (successCount > 0) {
            MonitorRuntimeState.markCodeSent(trimmedCode)
            Result.success(successCount)
        } else {
            Result.failure(IllegalStateException(lastError))
        }
    }

    suspend fun pingBotLive(): Result<String> {
        val settings = settingsRepository.getCurrentSettings()
        val readyAccount = dao.getAllAccounts().firstOrNull {
            it.status == AccountStatus.CONNECTED && it.isActive && sessions[it.id]?.isReady == true
        } ?: dao.getAllAccounts().firstOrNull {
            it.status == AccountStatus.CONNECTED && sessions[it.id]?.isReady == true
        } ?: return Result.failure(IllegalStateException("Ulangan Telegram akkaunt yo'q"))

        val session = sessions[readyAccount.id]
            ?: return Result.failure(IllegalStateException("Sessiya topilmadi"))

        val botUsername = settings.targetBot.removePrefix("@").trim()
        val chatResult = session.client.searchPublicChat(botUsername)
        return when (chatResult) {
            is TdlResult.Success -> {
                session.botChatId = chatResult.result.id
                val statusText = "${settings.targetBot} faol (ID: ${chatResult.result.id})"
                MonitorRuntimeState.setBotLiveStatus(statusText)
                addLog(LogLevel.SUCCESS, "Bot Live", "$statusText • Akkaunt: ${readyAccount.phoneNumber}")
                Result.success(statusText)
            }
            is TdlResult.Failure -> {
                val err = "Bot topilmadi: ${chatResult.message}"
                MonitorRuntimeState.setBotLiveStatus(err)
                addLog(LogLevel.ERROR, "Bot Live", err)
                Result.failure(IllegalStateException(err))
            }
        }
    }

    private suspend fun sendMessageToBot(
        session: ManagedSession,
        targetBot: String,
        text: String
    ): Result<Unit> {
        val cleanUsername = targetBot.removePrefix("@").trim()
        val chatId = session.botChatId ?: when (val res = session.client.searchPublicChat(cleanUsername)) {
            is TdlResult.Success -> res.result.id.also { session.botChatId = it }
            is TdlResult.Failure -> return Result.failure(IllegalStateException(res.message))
        }

        val content = InputMessageText(
            text = FormattedText(text = text, entities = emptyArray()),
            linkPreviewOptions = null,
            clearDraft = true
        )

        return when (
            val msgRes = session.client.sendMessage(
                chatId = chatId,
                topicId = null,
                replyTo = null,
                options = null,
                replyMarkup = null,
                inputMessageContent = content
            )
        ) {
            is TdlResult.Success -> Result.success(Unit)
            is TdlResult.Failure -> Result.failure(IllegalStateException(msgRes.message))
        }
    }

    private fun startOrAttachSession(account: TelegramAccountEntity, submitPhoneOnWait: Boolean) {
        val client = try {
            TdlClient.create()
        } catch (t: Throwable) {
            scope.launch {
                val msg = "TDLib ishga tushmadi: ${t.message ?: t.javaClass.simpleName}"
                dao.updateAccountStatus(account.id, AccountStatus.ERROR, msg)
                addLog(LogLevel.ERROR, "Telegram", "${account.phoneNumber}: $msg")
            }
            return
        }

        val session = ManagedSession(
            accountId = account.id,
            client = client,
            pendingPhone = if (submitPhoneOnWait) account.phoneNumber else null
        )
        sessions[account.id] = session

        session.authJob = scope.launch {
            try {
                val collectorJob = launch {
                    client.authorizationStateUpdates.collect { update ->
                        handleAuthorizationState(account, session, update.authorizationState)
                    }
                }
                // Let SharedFlow collector subscribe, then actively wake up TDLib client loop
                delay(40L)
                when (val initRes = client.getAuthorizationState()) {
                    is TdlResult.Success -> {
                        handleAuthorizationState(account, session, initRes.result)
                    }
                    is TdlResult.Failure -> {
                        session.watchdogJob?.cancel()
                        val err = "TDLib holat xatosi: ${initRes.message}"
                        dao.updateAccountStatus(account.id, AccountStatus.ERROR, err)
                        addLog(LogLevel.ERROR, "Telegram", "${account.phoneNumber}: $err")
                    }
                }
                collectorJob.join()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                session.watchdogJob?.cancel()
                val err = "Ulanish xatosi: ${t.message ?: t.javaClass.simpleName}"
                dao.updateAccountStatus(account.id, AccountStatus.ERROR, err)
                addLog(LogLevel.ERROR, "Telegram", "${account.phoneNumber}: $err")
            }
        }

        if (submitPhoneOnWait) {
            session.watchdogJob = scope.launch {
                delay(25_000L)
                val current = dao.getAccountById(account.id)
                if (current?.status == AccountStatus.CONNECTING) {
                    val err = "Telegramdan javob kelmadi. Internetni tekshirib qayta urining"
                    dao.updateAccountStatus(account.id, AccountStatus.ERROR, err)
                    addLog(LogLevel.ERROR, "Telegram", "${account.phoneNumber}: $err")
                }
            }
        }

        session.messageJob = scope.launch {
            runCatching {
                client.newMessageUpdates.collect { update ->
                    val message = update.message
                    if (message.isOutgoing) return@collect
                    val botId = session.botChatId ?: return@collect
                    if (message.chatId != botId) return@collect

                    val content = message.content
                    if (content is MessageText) {
                        handleBotReply(account, session, content.text.text)
                    }
                }
            }
        }
    }

    private suspend fun handleAuthorizationState(
        account: TelegramAccountEntity,
        session: ManagedSession,
        state: AuthorizationState
    ) {
        session.stateMutex.withLock {
            session.currentAuthState = state
            when (state) {
                is AuthorizationStateWaitTdlibParameters -> {
                    if (session.tdlibParamsSubmitted) return
                    session.tdlibParamsSubmitted = true
                    val baseDir = File(context.filesDir, "tdlib/${account.dbDirName}").apply { mkdirs() }
                    val filesDir = File(context.filesDir, "tdlib_files/${account.dbDirName}").apply { mkdirs() }
                    val settings = settingsRepository.getCurrentSettings()
                    val resolvedApiId = settings.defaultApiId.ifBlank { AppSettings.resolvedBundledApiId() }
                        .toIntOrNull() ?: account.apiId
                    val resolvedApiHash = settings.defaultApiHash.ifBlank { AppSettings.resolvedBundledApiHash() }
                        .ifBlank { account.apiHash }
                    val res = session.client.setTdlibParameters(
                        useTestDc = false,
                        databaseDirectory = baseDir.absolutePath,
                        filesDirectory = filesDir.absolutePath,
                        databaseEncryptionKey = ByteArray(0),
                        useFileDatabase = true,
                        useChatInfoDatabase = true,
                        useMessageDatabase = true,
                        useSecretChats = false,
                        apiId = resolvedApiId,
                        apiHash = resolvedApiHash,
                        systemLanguageCode = "uz",
                        deviceModel = Build.MODEL.takeIf { !it.isNullOrBlank() } ?: "Android",
                        systemVersion = Build.VERSION.RELEASE.takeIf { !it.isNullOrBlank() } ?: "14",
                        applicationVersion = "1.0.0"
                    )
                    if (res is TdlResult.Failure) {
                        session.tdlibParamsSubmitted = false
                        session.watchdogJob?.cancel()
                        val err = "TDLib parametr xatosi: ${res.message}"
                        dao.updateAccountStatus(account.id, AccountStatus.ERROR, err)
                        addLog(LogLevel.ERROR, "Telegram", "${account.phoneNumber}: $err")
                    }
                }

                is AuthorizationStateWaitPhoneNumber -> {
                    val phoneToSend = session.pendingPhone
                    if (phoneToSend != null && !session.phoneSubmitted) {
                        session.phoneSubmitted = true
                        session.pendingPhone = null
                        dao.updateAccountStatus(account.id, AccountStatus.CONNECTING, "Telegramga raqam yuborilmoqda...")
                        val res = session.client.setAuthenticationPhoneNumber(
                            phoneNumber = phoneToSend,
                            settings = null
                        )
                        if (res is TdlResult.Failure) {
                            session.phoneSubmitted = false
                            session.watchdogJob?.cancel()
                            val err = "Raqam xatosi: ${res.message}"
                            dao.updateAccountStatus(account.id, AccountStatus.ERROR, err)
                            addLog(LogLevel.ERROR, "Telegram", "$phoneToSend: $err")
                        }
                    } else if (!session.phoneSubmitted) {
                        session.watchdogJob?.cancel()
                        dao.updateAccountStatus(
                            account.id,
                            AccountStatus.DISCONNECTED,
                            "Qayta ulash talab qilinadi"
                        )
                    }
                }

                is AuthorizationStateWaitCode -> {
                    session.isReady = false
                    session.watchdogJob?.cancel()
                    dao.updateAccountStatus(
                        account.id,
                        AccountStatus.WAIT_CODE,
                        "Telegramga kelgan kodni kiriting"
                    )
                    addLog(LogLevel.INFO, "Telegram", "${account.phoneNumber}: tasdiqlash kodi kutilmoqda")
                }

                is AuthorizationStateWaitPassword -> {
                    session.isReady = false
                    session.watchdogJob?.cancel()
                    val savedPwd = session.pendingPassword
                    if (!savedPwd.isNullOrBlank()) {
                        session.pendingPassword = null
                        dao.updateAccountStatus(account.id, AccountStatus.CONNECTING, "2FA tekshirilmoqda...")
                        val res = session.client.checkAuthenticationPassword(savedPwd)
                        if (res is TdlResult.Failure) {
                            val msg = "2FA xatosi: ${res.message}"
                            dao.updateAccountStatus(account.id, AccountStatus.WAIT_PASSWORD, msg)
                            addLog(LogLevel.ERROR, "Telegram", "${account.phoneNumber}: $msg")
                        }
                    } else {
                        val hint = state.passwordHint.takeIf { it.isNotBlank() }?.let { " (Hint: $it)" } ?: ""
                        dao.updateAccountStatus(
                            account.id,
                            AccountStatus.WAIT_PASSWORD,
                            "2FA parol talab qilinadi$hint"
                        )
                        addLog(LogLevel.WARNING, "Telegram", "${account.phoneNumber}: 2FA parol kutilmoqda")
                    }
                }

                is AuthorizationStateReady -> {
                    session.isReady = true
                    session.watchdogJob?.cancel()
                    val meRes = session.client.getMe()
                    var fullName = account.phoneNumber
                    var uname = ""
                    if (meRes is TdlResult.Success) {
                        val user = meRes.result
                        fullName = listOf(user.firstName, user.lastName)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .ifBlank { account.phoneNumber }
                        uname = user.usernames?.activeUsernames?.firstOrNull()
                            ?.let { "@$it" } ?: ""
                    }
                    dao.updateAccountConnected(
                        id = account.id,
                        status = AccountStatus.CONNECTED,
                        message = "Ulangan",
                        displayName = fullName,
                        username = uname,
                        lastUsedAt = System.currentTimeMillis()
                    )
                    addLog(
                        LogLevel.SUCCESS,
                        "Telegram",
                        "${account.phoneNumber} ($fullName) muvaffaqiyatli qo'shildi"
                    )
                }

                is AuthorizationStateClosed -> {
                    session.isReady = false
                    session.watchdogJob?.cancel()
                }

                else -> Unit
            }
        }
    }

    private suspend fun handleBotReply(
        account: TelegramAccountEntity,
        session: ManagedSession,
        botText: String
    ) {
        val now = System.currentTimeMillis()
        if (now - session.lastAutoSendAtMs > 180_000L) return

        addLog(LogLevel.INFO, "Bot javobi", "${account.phoneNumber} <- $botText")
        val settings = settingsRepository.getCurrentSettings()
        val lower = botText.lowercase()

        val replyField: Pair<String, String>? = when {
            (lower.contains("ism") || lower.contains("familiya") || lower.contains("f.i.o") || lower.contains("name")) &&
                settings.autoFillName.isNotBlank() -> "ism" to settings.autoFillName

            (lower.contains("telefon") || lower.contains("raqam") || lower.contains("nomer") || lower.contains("phone")) &&
                settings.autoFillPhone.isNotBlank() -> "telefon" to settings.autoFillPhone

            (lower.contains("viloyat") || lower.contains("hudud") || lower.contains("shahar") || lower.contains("tuman") || lower.contains("region")) &&
                settings.autoFillRegion.isNotBlank() -> "viloyat" to settings.autoFillRegion

            else -> null
        }

        if (replyField != null) {
            val (tag, value) = replyField
            if (session.lastAutoReplyTag == tag && now - session.lastAutoReplyAtMs < 15_000L) {
                return
            }
            session.lastAutoReplyTag = tag
            session.lastAutoReplyAtMs = now
            val res = sendMessageToBot(session, settings.targetBot, value)
            if (res.isSuccess) {
                addLog(LogLevel.SUCCESS, "Avto-to'ldirish", "Botga $tag yuborildi: $value")
            }
        }
    }

    private suspend fun closeSessionOnly(accountId: Long) {
        val existing = sessions.remove(accountId) ?: return
        existing.watchdogJob?.cancel()
        existing.authJob?.cancel()
        existing.messageJob?.cancel()
        runCatching { existing.client.close() }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun deleteTdlibDir(dbDirName: String) {
        runCatching {
            File(context.filesDir, "tdlib/$dbDirName").deleteRecursively()
            File(context.filesDir, "tdlib_files/$dbDirName").deleteRecursively()
        }
    }

    private fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.isEmpty()) "" else "+$digits"
    }

    private suspend fun addLog(level: LogLevel, tag: String, message: String) {
        dao.insertLog(MonitorLogEntity(level = level, tag = tag, message = message))
        dao.trimOldLogs()
    }
}
