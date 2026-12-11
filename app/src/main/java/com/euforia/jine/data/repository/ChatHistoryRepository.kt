package com.euforia.jine.data.repository

import androidx.annotation.MainThread
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.logging.Logger

internal enum class HistoryStatus {
    LOADING, READ_ERROR, SAVED, SAVING, WRITE_ERROR;

    val isReady: Boolean get() = this != LOADING && this != READ_ERROR
}

internal data class HistoryState(
    val messages: List<Message> = emptyList(),
    val status: HistoryStatus = HistoryStatus.LOADING
)

/** Owns the visible history and the write queue. Callers and coroutine continuations share Main. */
@MainThread
internal class ChatHistoryRepository(
    private val store: ChatHistoryStore,
    private val scope: CoroutineScope,
    private val initialMessages: () -> List<Message>
) {
    private sealed interface Write {
        data class Append(val message: Message) : Write
        data class MarkRead(val id: String, val readAt: Long) : Write
    }

    private val current = MutableStateFlow(HistoryState())
    val state = current.asStateFlow()
    private val pending = ArrayDeque<Write>()
    private val wakeWriter = Channel<Unit>(Channel.CONFLATED)
    private var activeEngine: Any? = null

    init {
        load()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            for (signal in wakeWriter) drainWrites()
        }
    }

    fun claimEngine(engine: Any): Boolean {
        if (activeEngine == null) activeEngine = engine
        return activeEngine === engine
    }

    fun releaseEngine(engine: Any) {
        if (activeEngine === engine) activeEngine = null
    }

    fun append(message: Message) {
        val snapshot = current.value
        check(snapshot.status.isReady)
        check(snapshot.messages.none { it.id == message.id }) { "Duplicate message ID" }
        publish(Write.Append(message), snapshot.messages + message)
    }

    fun markRead(id: String, readAt: Long) {
        val snapshot = current.value
        check(snapshot.status.isReady)
        val index = snapshot.messages.indexOfFirst { it.id == id }
        check(index >= 0) { "Read receipt for a missing message" }
        val message = snapshot.messages[index]
        check(message.sender == MessageSender.PCHAN && readAt >= message.sentAt)
        if (message.isRead) return
        val messages = snapshot.messages.toMutableList()
        messages[index] = message.copy(readAt = readAt)
        publish(Write.MarkRead(id, readAt), messages)
    }

    fun retryRead() {
        if (current.value.status != HistoryStatus.READ_ERROR) return
        current.value = HistoryState()
        load()
    }

    fun retryWrites() {
        if (current.value.status != HistoryStatus.WRITE_ERROR) return
        current.value = current.value.copy(status = HistoryStatus.SAVING)
        wakeWriter.trySend(Unit)
    }

    private fun publish(operation: Write, messages: List<Message>) {
        // Enqueue before notifying observers, which can synchronously publish more messages.
        pending.addLast(operation)
        val status = if (current.value.status == HistoryStatus.WRITE_ERROR) HistoryStatus.WRITE_ERROR else HistoryStatus.SAVING
        current.value = HistoryState(messages, status)
        wakeWriter.trySend(Unit)
    }

    private fun load() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val snapshot = try {
                HistoryState(store.load(initialMessages).toList(), HistoryStatus.SAVED)
            } catch (_: IOException) {
                ensureActive()
                logger.warning("Could not load JINE history")
                HistoryState(status = HistoryStatus.READ_ERROR)
            }
            ensureActive()
            current.value = snapshot
        }
    }

    private suspend fun CoroutineScope.drainWrites() {
        if (current.value.status != HistoryStatus.SAVING) return
        while (pending.isNotEmpty()) {
            try {
                when (val operation = pending.first()) {
                    is Write.Append -> store.append(operation.message)
                    is Write.MarkRead -> store.markRead(operation.id, operation.readAt)
                }
            } catch (_: IOException) {
                ensureActive()
                logger.warning("Could not save JINE history")
                current.value = current.value.copy(status = HistoryStatus.WRITE_ERROR)
                return
            }
            ensureActive()
            pending.removeFirst()
        }
        current.value = current.value.copy(status = HistoryStatus.SAVED)
    }

    private companion object {
        val logger: Logger = Logger.getLogger(ChatHistoryRepository::class.java.name)
    }
}
