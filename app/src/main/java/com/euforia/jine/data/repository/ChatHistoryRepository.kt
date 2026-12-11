package com.euforia.jine.data.repository

import androidx.annotation.MainThread
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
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
    val status: HistoryStatus = HistoryStatus.LOADING,
    val checkpoint: FreeChatCheckpoint = FreeChatCheckpoint()
) {
    fun openMessages(): List<Message> {
        val ids = checkpoint.openMessageIds.toSet()
        return messages.filter { it.id in ids }
    }
}

/** Owns the visible history and the write queue. Callers and coroutine continuations share Main. */
@MainThread
internal class ChatHistoryRepository(
    private val store: ChatHistoryStore,
    private val scope: CoroutineScope,
    private val initialMessages: () -> List<Message>
) {
    private sealed interface Write {
        data class Narrative(val effect: HistoryEffect) : Write
        data class Free(val write: FreeChatWrite) : Write
    }

    private val current = MutableStateFlow(HistoryState())
    val state = current.asStateFlow()
    private val pending = ArrayDeque<Write>()
    private val wakeWriter = Channel<Unit>(Channel.CONFLATED)
    private val activeEngine = MutableStateFlow<Any?>(null)
    val engineOwner = activeEngine.asStateFlow()

    init {
        load()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            for (signal in wakeWriter) drainWrites()
        }
    }

    fun claimEngine(engine: Any): Boolean {
        if (activeEngine.value == null) activeEngine.value = engine
        return activeEngine.value === engine
    }

    fun releaseEngine(engine: Any) {
        if (activeEngine.value === engine) activeEngine.value = null
    }

    fun append(message: Message) {
        val snapshot = current.value
        check(snapshot.status.isReady)
        val effect = HistoryEffect.Append(message)
        publish(Write.Narrative(effect), snapshot.copy(messages = snapshot.messages.applyEffect(effect)))
    }

    fun markRead(id: String, readAt: Long) {
        val snapshot = current.value
        check(snapshot.status.isReady)
        val effect = HistoryEffect.Receipt(id, readAt)
        val messages = snapshot.messages.applyEffect(effect)
        if (messages !== snapshot.messages) publish(Write.Narrative(effect), snapshot.copy(messages = messages))
    }

    fun acceptFreeSticker(message: Message) = publishFree(FreeChatStep.Accept(message))

    fun readFreeSticker(id: String, readAt: Long) = publishFree(FreeChatStep.Read(id, readAt))

    fun commitFreeReaction(batchIds: List<String>, contents: List<MessageContent>, reactionId: String?, reply: Message) =
        publishFree(FreeChatStep.Commit(batchIds.toList(), contents.toList(), reactionId, reply))

    fun publishNextFreeReply(reactionId: String, index: Int, message: Message) =
        publishFree(FreeChatStep.Reply(reactionId, index, message))

    private fun publishFree(step: FreeChatStep) {
        val snapshot = current.value
        check(snapshot.status.isReady)
        val after = step.advance(snapshot.checkpoint, snapshot.openMessages())
        publish(
            Write.Free(FreeChatWrite(snapshot.checkpoint, after, step)),
            snapshot.copy(messages = snapshot.messages.applyEffect(step.effect), checkpoint = after)
        )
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

    private fun publish(operation: Write, state: HistoryState) {
        // Enqueue before notifying observers, which can synchronously publish more messages.
        pending.addLast(operation)
        val status = if (current.value.status == HistoryStatus.WRITE_ERROR) HistoryStatus.WRITE_ERROR else HistoryStatus.SAVING
        current.value = state.copy(status = status)
        wakeWriter.trySend(Unit)
    }

    private fun load() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val snapshot = try {
                val loaded = store.load(initialMessages)
                HistoryState(loaded.messages.toList(), HistoryStatus.SAVED, loaded.checkpoint).also {
                    validateOpenMessages(it.checkpoint, it.openMessages())
                }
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
                    is Write.Free -> store.writeFree(operation.write)
                    is Write.Narrative -> when (val effect = operation.effect) {
                        is HistoryEffect.Append -> store.append(effect.message)
                        is HistoryEffect.Receipt -> store.markRead(effect.id, effect.readAt)
                    }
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

private fun List<Message>.applyEffect(effect: HistoryEffect): List<Message> = when (effect) {
    is HistoryEffect.Append -> {
        check(none { it.id == effect.message.id }) { "Duplicate message ID" }
        this + effect.message
    }
    is HistoryEffect.Receipt -> {
        val index = indexOfFirst { it.id == effect.id }
        check(index >= 0) { "Read receipt for a missing message" }
        val message = this[index]
        check(message.sender == MessageSender.PCHAN && effect.readAt >= message.sentAt)
        if (message.isRead) this else toMutableList().apply { set(index, message.copy(readAt = effect.readAt)) }
    }
}
