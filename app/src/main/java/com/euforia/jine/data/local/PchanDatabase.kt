package com.euforia.jine.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL

@Database(
    entities = [MessageEntity::class, HistoryMetadataEntity::class, FreeChatHeader::class, FreeChatPendingSend::class, FreeChatReplyItem::class],
    version = 2,
    exportSchema = true
)
internal abstract class PchanDatabase : RoomDatabase() {
    abstract fun historyDao(): ChatHistoryDao
    abstract fun freeChatDao(): FreeChatDao

    companion object {
        fun open(context: Context, name: String = "pchan_game.db"): PchanDatabase =
            Room.databaseBuilder(context.applicationContext, PchanDatabase::class.java, name)
                .setDriver(BundledSQLiteDriver())
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE free_chat_checkpoint (id INTEGER NOT NULL PRIMARY KEY, revision INTEGER NOT NULL, " +
                "reaction_id TEXT, next_index INTEGER)"
        )
        connection.execSQL(
            "CREATE TABLE free_chat_pending_sends (position INTEGER NOT NULL PRIMARY KEY, message_id TEXT NOT NULL, " +
                "FOREIGN KEY(message_id) REFERENCES messages(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"
        )
        connection.execSQL("CREATE UNIQUE INDEX index_free_chat_pending_sends_message_id ON free_chat_pending_sends(message_id)")
        connection.execSQL(
            "CREATE TABLE free_chat_reply_items (position INTEGER NOT NULL PRIMARY KEY, " +
                "content_type TEXT NOT NULL, text_key TEXT, pack_id TEXT, sticker_id TEXT)"
        )
        connection.execSQL("INSERT INTO free_chat_checkpoint (id, revision) VALUES (1, 0)")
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

@Dao
internal interface FreeChatDao {
    @Query("SELECT * FROM free_chat_checkpoint")
    suspend fun headers(): List<FreeChatHeader>

    @Query("SELECT * FROM free_chat_pending_sends ORDER BY position ASC")
    suspend fun pendingSends(): List<FreeChatPendingSend>

    @Query("SELECT * FROM free_chat_reply_items ORDER BY position ASC")
    suspend fun replyItems(): List<FreeChatReplyItem>

    @Query("SELECT messages.* FROM messages JOIN free_chat_pending_sends ON messages.id = message_id ORDER BY sequence ASC")
    suspend fun openMessages(): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHeader(header: FreeChatHeader)

    @Query("UPDATE free_chat_checkpoint SET revision = :revision, reaction_id = :reactionId, next_index = :nextIndex WHERE id = 1")
    suspend fun updateHeader(revision: Long, reactionId: String?, nextIndex: Int?): Int

    @Query("DELETE FROM free_chat_pending_sends")
    suspend fun clearPendingSends()

    @Query("DELETE FROM free_chat_reply_items")
    suspend fun clearReplyItems()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPendingSends(sends: List<FreeChatPendingSend>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReplyItems(items: List<FreeChatReplyItem>)
}
