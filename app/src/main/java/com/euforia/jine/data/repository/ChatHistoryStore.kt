package com.euforia.jine.data.repository

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.FreeChatCheckpoint
import java.io.IOException

internal data class HistorySnapshot(
    val messages: List<Message>,
    val checkpoint: FreeChatCheckpoint = FreeChatCheckpoint()
)

internal interface ChatHistoryStore {
    suspend fun load(initialMessages: () -> List<Message>): HistorySnapshot
    suspend fun append(message: Message)
    suspend fun markRead(id: String, readAt: Long)
    suspend fun writeFree(write: FreeChatWrite)
}

internal class HistoryStorageException(message: String, cause: Exception? = null) : IOException(message, cause)
