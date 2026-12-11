package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class AccountStatus {
    DISCONNECTED,
    CONNECTING,
    WAIT_CODE,
    WAIT_PASSWORD,
    CONNECTED,
    ERROR
}

enum class LogLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@Entity(tableName = "telegram_accounts")
data class TelegramAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phoneNumber: String,
    val apiId: Int,
    val apiHash: String,
    val dbDirName: String,
    val status: AccountStatus = AccountStatus.DISCONNECTED,
    val statusMessage: String = "Ulanmagan",
    val userDisplayName: String = "",
    val username: String = "",
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "monitor_logs")
data class MonitorLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel = LogLevel.INFO,
    val tag: String,
    val message: String
)

@Entity(tableName = "sent_codes")
data class SentCodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val accountPhone: String,
    val targetBot: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String,
    val screenshotPath: String? = null
)

class DbConverters {
    @TypeConverter
    fun fromAccountStatus(value: AccountStatus): String = value.name

    @TypeConverter
    fun toAccountStatus(value: String): AccountStatus =
        runCatching { AccountStatus.valueOf(value) }.getOrDefault(AccountStatus.DISCONNECTED)

    @TypeConverter
    fun fromLogLevel(value: LogLevel): String = value.name

    @TypeConverter
    fun toLogLevel(value: String): LogLevel =
        runCatching { LogLevel.valueOf(value) }.getOrDefault(LogLevel.INFO)
}
