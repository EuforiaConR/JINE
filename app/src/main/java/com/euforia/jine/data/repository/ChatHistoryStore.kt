package com.euforia.jine.data.repository

import com.euforia.jine.data.model.Message
import java.io.IOException

internal interface ChatHistoryStore {
    suspend fun load(initialMessages: () -> List<Message>): List<Message>
    suspend fun append(message: Message)
    suspend fun markRead(id: String, readAt: Long)
}

internal class HistoryStorageException(message: String, cause: Exception? = null) : IOException(message, cause)
