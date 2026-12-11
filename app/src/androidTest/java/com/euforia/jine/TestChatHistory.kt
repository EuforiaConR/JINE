package com.euforia.jine

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.local.PchanDatabase
import com.euforia.jine.data.repository.ChatHistoryRepository
import com.euforia.jine.data.repository.ChatHistoryStore
import com.euforia.jine.ui.screens.initialMessages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.Closeable

internal inline fun <T> PchanDatabase.useHistoryDatabase(action: (PchanDatabase) -> T): T = try {
    action(this)
} finally {
    close()
}

internal class TestChatHistory(
    initial: List<Message>? = null,
    private val backingStore: ChatHistoryStore? = null
) : ChatHistoryStore, Closeable {
    private val job = SupervisorJob()
    private var initialized = initial != null
    var persisted = initial.orEmpty()
        private set
    var beforeLoad: suspend () -> Unit = {}
    var beforeWrite: suspend () -> Unit = {}
    var writes = 0
        private set

    fun repository(now: () -> Long = System::currentTimeMillis) =
        ChatHistoryRepository(this, CoroutineScope(job + Dispatchers.Main.immediate)) { initialMessages(now()) }

    override suspend fun load(initialMessages: () -> List<Message>): List<Message> {
        beforeLoad()
        if (backingStore != null) {
            persisted = backingStore.load(initialMessages)
            return persisted
        }
        if (!initialized) {
            persisted = initialMessages()
            initialized = true
        }
        return persisted
    }

    override suspend fun append(message: Message) {
        writes++
        beforeWrite()
        backingStore?.append(message)
        persisted = persisted + message
    }

    override suspend fun markRead(id: String, readAt: Long) {
        writes++
        beforeWrite()
        backingStore?.markRead(id, readAt)
        persisted = persisted.map { if (it.id == id && it.readAt == null) it.copy(readAt = readAt) else it }
    }

    override fun close() = job.cancel()
}
