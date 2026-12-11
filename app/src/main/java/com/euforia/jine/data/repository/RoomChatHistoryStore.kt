package com.euforia.jine.data.repository

import android.content.Context
import androidx.annotation.MainThread
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteException
import com.euforia.jine.data.local.HistoryMetadataEntity
import com.euforia.jine.data.local.FreeChatHeader
import com.euforia.jine.data.local.PchanDatabase
import com.euforia.jine.data.local.toCheckpoint
import com.euforia.jine.data.local.toHeader
import com.euforia.jine.data.local.toPendingSends
import com.euforia.jine.data.local.toReplyItems
import com.euforia.jine.data.local.toEntity
import com.euforia.jine.data.local.toMessage
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.FreeChatCheckpoint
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
    private val free = database.freeChatDao()

    override suspend fun load(initialMessages: () -> List<Message>): HistorySnapshot = transaction {
        val metadata = dao.metadata()
        if (metadata.isEmpty()) {
            if (dao.hasMessages()) throw HistoryStorageException("History is missing its initialization marker")
            if (free.headers().isEmpty() && free.pendingSends().isEmpty() && free.replyItems().isEmpty()) {
                free.insertHeader(FreeChatHeader())
            }
            if (checkpoint() != FreeChatCheckpoint()) {
                throw HistoryStorageException("Uninitialized history has free chat work")
            }
            dao.insert(initialMessages().map { it.toEntity() })
            dao.initialize(HistoryMetadataEntity())
        } else if (metadata != listOf(HistoryMetadataEntity())) {
            throw HistoryStorageException("Invalid history initialization marker")
        }
        val checkpoint = checkpoint()
        validateOpenMessages(checkpoint, free.openMessages().map { it.toMessage() })
        HistorySnapshot(dao.messages().map { it.toMessage() }, checkpoint)
    }

    override suspend fun append(message: Message) = transaction { appendMessage(message) }

    private suspend fun appendMessage(message: Message) {
        val candidate = message.toEntity()
        val existing = dao.message(message.id)?.toMessage()
        if (existing == null) {
            dao.insert(listOf(candidate))
        } else {
            verifyAppend(message, existing)
        }
    }

    override suspend fun markRead(id: String, readAt: Long) = transaction { markMessageRead(id, readAt) }

    private suspend fun markMessageRead(id: String, readAt: Long) {
        if (dao.markRead(id, readAt) == 0 && dao.message(id)?.toMessage()?.readAt != readAt) {
            throw HistoryStorageException("Missing message or conflicting read receipt")
        }
    }

    override suspend fun writeFree(write: FreeChatWrite) = transaction {
        val stored = checkpoint()
        val openMessages = free.openMessages().map { it.toMessage() }
        val effect = write.step.effect
        if (stored == write.after && write.before.revision != Long.MAX_VALUE && stored.revision == write.before.revision + 1) {
            validateOpenMessages(stored, openMessages)
            when (effect) {
                is HistoryEffect.Append -> verifyAppend(effect.message, dao.message(effect.message.id)?.toMessage())
                is HistoryEffect.Receipt -> if (dao.message(effect.id)?.toMessage()?.readAt != effect.readAt) {
                    throw HistoryStorageException("Free receipt does not match the confirmed write")
                }
            }
            return@transaction
        }
        if (stored != write.before || write.step.advance(stored, openMessages) != write.after) {
            throw HistoryStorageException("Unexpected free chat revision or transition")
        }
        when (effect) {
            is HistoryEffect.Append -> appendMessage(effect.message)
            is HistoryEffect.Receipt -> markMessageRead(effect.id, effect.readAt)
        }
        saveCheckpoint(write.after)
    }

    private suspend fun checkpoint(): FreeChatCheckpoint {
        val header = free.headers().singleOrNull() ?: throw HistoryStorageException("Missing or duplicate free chat header")
        return header.toCheckpoint(free.pendingSends(), free.replyItems())
    }

    private suspend fun saveCheckpoint(checkpoint: FreeChatCheckpoint) {
        val header = checkpoint.toHeader()
        if (free.updateHeader(header.revision, header.reactionId, header.nextIndex) != 1) {
            throw HistoryStorageException("Missing free chat header")
        }
        free.clearPendingSends()
        free.insertPendingSends(checkpoint.toPendingSends())
        free.clearReplyItems()
        free.insertReplyItems(checkpoint.toReplyItems())
    }

    private fun verifyAppend(message: Message, existing: Message?) {
        if (existing == null || existing.copy(readAt = message.readAt) != message ||
            (message.readAt != null && existing.readAt != message.readAt)
        ) {
            throw HistoryStorageException("Missing or conflicting message ID")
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
