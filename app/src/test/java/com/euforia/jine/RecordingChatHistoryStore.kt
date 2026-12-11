package com.euforia.jine

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.repository.ChatHistoryStore
import com.euforia.jine.data.repository.FreeChatWrite
import com.euforia.jine.data.repository.HistoryEffect
import com.euforia.jine.data.repository.HistorySnapshot

internal sealed interface HistoryWrite {
    data class Append(val message: Message) : HistoryWrite
    data class Receipt(val id: String, val readAt: Long) : HistoryWrite
}

internal class RecordingChatHistoryStore(
    initial: List<Message>? = null,
    initialCheckpoint: FreeChatCheckpoint = FreeChatCheckpoint()
) : ChatHistoryStore {
    var disk = initial.orEmpty()
        private set
    var checkpoint = initialCheckpoint
        private set
    private var initialized = initial != null
    var reads = 0
        private set
    var seeds = 0
        private set
    val writes = mutableListOf<HistoryWrite>()
    val freeWrites = mutableListOf<FreeChatWrite>()
    var beforeLoad: suspend () -> Unit = {}
    var beforeWrite: suspend (HistoryWrite) -> Unit = {}
    var afterWrite: suspend (HistoryWrite) -> Unit = {}

    override suspend fun load(initialMessages: () -> List<Message>): HistorySnapshot {
        reads++
        beforeLoad()
        if (!initialized) {
            disk = initialMessages()
            seeds++
            initialized = true
        }
        return HistorySnapshot(disk, checkpoint)
    }

    override suspend fun append(message: Message) {
        record(HistoryWrite.Append(message))
    }

    override suspend fun markRead(id: String, readAt: Long) {
        record(HistoryWrite.Receipt(id, readAt))
    }

    override suspend fun writeFree(write: FreeChatWrite) {
        freeWrites.add(write)
        val effect = when (val mutation = write.step.effect) {
            is HistoryEffect.Append -> HistoryWrite.Append(mutation.message)
            is HistoryEffect.Receipt -> HistoryWrite.Receipt(mutation.id, mutation.readAt)
        }
        record(effect, write)
    }

    private suspend fun record(write: HistoryWrite, free: FreeChatWrite? = null) {
        writes.add(write)
        beforeWrite(write)
        if (free == null || checkpoint != free.after) {
            if (free != null) check(checkpoint == free.before)
            when (write) {
                is HistoryWrite.Append -> if (disk.none { it.id == write.message.id }) disk = disk + write.message
                is HistoryWrite.Receipt -> disk = disk.map {
                    if (it.id == write.id && it.readAt == null) it.copy(readAt = write.readAt) else it
                }
            }
            if (free != null) checkpoint = free.after
        }
        afterWrite(write)
    }
}
