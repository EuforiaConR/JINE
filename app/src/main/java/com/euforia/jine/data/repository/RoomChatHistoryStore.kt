package com.euforia.jine.data.repository

import android.content.Context
import androidx.annotation.MainThread
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteException
import com.euforia.jine.data.local.HistoryMetadataEntity
import com.euforia.jine.data.local.PchanDatabase
import com.euforia.jine.data.local.toEntity
import com.euforia.jine.data.local.toMessage
import com.euforia.jine.data.model.Message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private var processHistory: ChatHistoryRepository? = null

@MainThread
internal fun processChatHistory(context: Context, initialMessages: () -> List<Message>): ChatHistoryRepository =
    processHistory ?: ChatHistoryRepository(
        RoomChatHistoryStore(PchanDatabase.open(context.applicationContext)),
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        initialMessages
    ).also { processHistory = it }

internal class RoomChatHistoryStore(private val database: PchanDatabase) : ChatHistoryStore {
    private val dao = database.historyDao()

    override suspend fun load(initialMessages: () -> List<Message>): List<Message> = transaction {
        val metadata = dao.metadata()
        if (metadata.isEmpty()) {
            if (dao.hasMessages()) throw HistoryStorageException("History is missing its initialization marker")
            dao.insert(initialMessages().map { it.toEntity() })
            dao.initialize(HistoryMetadataEntity())
        } else if (metadata != listOf(HistoryMetadataEntity())) {
            throw HistoryStorageException("Invalid history initialization marker")
        }
        dao.messages().map { it.toMessage() }
    }

    override suspend fun append(message: Message) = transaction {
        val candidate = message.toEntity()
        val existing = dao.message(message.id)?.toMessage()
        if (existing == null) {
            dao.insert(listOf(candidate))
        } else if (existing.copy(readAt = message.readAt) != message ||
            (message.readAt != null && existing.readAt != message.readAt)
        ) {
            throw HistoryStorageException("Conflicting message ID")
        }
    }

    override suspend fun markRead(id: String, readAt: Long) = transaction {
        if (dao.markRead(id, readAt) == 0 && dao.message(id)?.toMessage()?.readAt != readAt) {
            throw HistoryStorageException("Missing message or conflicting read receipt")
        }
    }

    private suspend fun <T> transaction(block: suspend () -> T): T = try {
        database.useWriterConnection { it.immediateTransaction { block() } }
    } catch (error: SQLiteException) {
        throw HistoryStorageException("SQLite could not access chat history", error)
    } catch (error: IllegalStateException) {
        // Room uses IllegalStateException for schema mismatches as well as programming errors.
        val detail = error.message.orEmpty()
        if (detail.startsWith("Room cannot verify the data integrity") ||
            detail.startsWith("Pre-packaged database has an invalid schema") ||
            (detail.startsWith("A migration from ") && "was required but not found" in detail)
        ) {
            throw HistoryStorageException("Incompatible chat history schema", error)
        }
        throw error
    }
}
