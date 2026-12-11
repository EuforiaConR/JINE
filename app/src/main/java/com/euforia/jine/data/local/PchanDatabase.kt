package com.euforia.jine.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

@Database(entities = [MessageEntity::class, HistoryMetadataEntity::class], version = 1, exportSchema = true)
internal abstract class PchanDatabase : RoomDatabase() {
    abstract fun historyDao(): ChatHistoryDao

    companion object {
        fun open(context: Context, name: String = "pchan_game.db"): PchanDatabase =
            Room.databaseBuilder(context.applicationContext, PchanDatabase::class.java, name)
                .setDriver(BundledSQLiteDriver())
                .build()
    }
}

@Dao
internal interface ChatHistoryDao {
    @Query("SELECT * FROM messages ORDER BY sequence ASC")
    suspend fun messages(): List<MessageEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM messages)")
    suspend fun hasMessages(): Boolean

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun message(id: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(messages: List<MessageEntity>)

    @Query("UPDATE messages SET read_at = :readAt WHERE id = :id AND sender = 'PCHAN' AND read_at IS NULL AND sent_at <= :readAt")
    suspend fun markRead(id: String, readAt: Long): Int

    @Query("SELECT * FROM history_metadata")
    suspend fun metadata(): List<HistoryMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun initialize(marker: HistoryMetadataEntity)
}
