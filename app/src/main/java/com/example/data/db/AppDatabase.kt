package com.example.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitorDao {
    @Query("SELECT * FROM telegram_accounts ORDER BY createdAt ASC")
    fun observeAccounts(): Flow<List<TelegramAccountEntity>>

    @Query("SELECT * FROM telegram_accounts ORDER BY createdAt ASC")
    suspend fun getAllAccounts(): List<TelegramAccountEntity>

    @Query("SELECT * FROM telegram_accounts WHERE id = :id")
    suspend fun getAccountById(id: Long): TelegramAccountEntity?

    @Query("SELECT * FROM telegram_accounts WHERE phoneNumber = :phone LIMIT 1")
    suspend fun getAccountByPhone(phone: String): TelegramAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: TelegramAccountEntity): Long

    @Update
    suspend fun updateAccount(account: TelegramAccountEntity)

    @Query("DELETE FROM telegram_accounts WHERE id = :id")
    suspend fun deleteAccountById(id: Long)

    @Query("UPDATE telegram_accounts SET status = :status, statusMessage = :message WHERE id = :id")
    suspend fun updateAccountStatus(id: Long, status: AccountStatus, message: String)

    @Query(
        "UPDATE telegram_accounts SET status = :status, statusMessage = :message, " +
            "userDisplayName = :displayName, username = :username, lastUsedAt = :lastUsedAt WHERE id = :id"
    )
    suspend fun updateAccountConnected(
        id: Long,
        status: AccountStatus,
        message: String,
        displayName: String,
        username: String,
        lastUsedAt: Long
    )

    @Query("UPDATE telegram_accounts SET isActive = :active WHERE id = :id")
    suspend fun setAccountActive(id: Long, active: Boolean)

    @Query("UPDATE telegram_accounts SET isActive = :active WHERE status = 'CONNECTED'")
    suspend fun setAllConnectedAccountsActive(active: Boolean)

    @Query("UPDATE telegram_accounts SET apiId = :apiId, apiHash = :apiHash")
    suspend fun updateAllAccountsApiCredentials(apiId: Int, apiHash: String)

    @Query("SELECT * FROM monitor_logs ORDER BY id DESC LIMIT 400")
    fun observeLogs(): Flow<List<MonitorLogEntity>>

    @Insert
    suspend fun insertLog(log: MonitorLogEntity)

    @Query("DELETE FROM monitor_logs")
    suspend fun clearLogs()

    @Query("DELETE FROM monitor_logs WHERE id NOT IN (SELECT id FROM monitor_logs ORDER BY id DESC LIMIT 400)")
    suspend fun trimOldLogs()

    @Query("SELECT * FROM sent_codes ORDER BY timestamp DESC LIMIT 200")
    fun observeSentCodes(): Flow<List<SentCodeEntity>>

    @Insert
    suspend fun insertSentCode(sentCode: SentCodeEntity)

    @Query("DELETE FROM sent_codes")
    suspend fun clearSentCodes()
}

@Database(
    entities = [TelegramAccountEntity::class, MonitorLogEntity::class, SentCodeEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(DbConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun monitorDao(): MonitorDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sent_codes ADD COLUMN screenshotPath TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "milliydaman_monitor.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
