package com.euforia.jine

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.repository.ChatHistoryStore

internal sealed interface HistoryWrite {
    data class Append(val message: Message) : HistoryWrite
    data class Receipt(val id: String, val readAt: Long) : HistoryWrite
}

internal class RecordingChatHistoryStore(initial: List<Message>? = null) : ChatHistoryStore {
    var disk = initial.orEmpty()
        private set
    private var initialized = initial != null
    var reads = 0
        private set
    var seeds = 0
        private set
    val writes = mutableListOf<HistoryWrite>()
    var beforeLoad: suspend () -> Unit = {}
    var beforeWrite: suspend (HistoryWrite) -> Unit = {}
    var afterWrite: suspend (HistoryWrite) -> Unit = {}

    override suspend fun load(initialMessages: () -> List<Message>): List<Message> {
        reads++
        beforeLoad()
        if (!initialized) {
            disk = initialMessages()
            seeds++
            initialized = true
        }
        return disk
    }

    override suspend fun append(message: Message) {
        val write = HistoryWrite.Append(message)
        writes.add(write)
        beforeWrite(write)
        if (disk.none { it.id == message.id }) disk = disk + message
        afterWrite(write)
    }

    override suspend fun markRead(id: String, readAt: Long) {
        val write = HistoryWrite.Receipt(id, readAt)
        writes.add(write)
        beforeWrite(write)
        disk = disk.map { if (it.id == id && it.readAt == null) it.copy(readAt = readAt) else it }
        afterWrite(write)
    }
}
