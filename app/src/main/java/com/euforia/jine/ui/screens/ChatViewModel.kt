package com.euforia.jine.ui.screens

import android.content.Context
import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.euforia.jine.data.model.AME_PACK_ID
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.model.PCHAN_PACK_ID
import com.euforia.jine.data.model.dialogue.DialogueDefinition
import com.euforia.jine.data.model.dialogue.DialogueOption
import com.euforia.jine.data.repository.ChatHistoryRepository
import com.euforia.jine.data.repository.StickerCatalogException
import com.euforia.jine.data.repository.loadStickerCatalogs
import com.euforia.jine.data.repository.processChatHistory
import com.euforia.jine.domain.dialogue.DialogueEngine
import com.euforia.jine.domain.dialogue.DialogueExecutionException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger

internal data class ChatTimings(
    val readMs: Long = 650,
    val replyPreparationMs: Long = 950,
    val replyIntervalMs: Long = 700,
    val spamThreshold: Int = DEFAULT_SPAM_THRESHOLD
) {
    init {
        require(readMs >= 0 && replyPreparationMs >= 0 && replyIntervalMs >= 0)
        require(spamThreshold >= 2)
    }
}

internal class ChatViewModel(
    private val timings: ChatTimings = ChatTimings(),
    private val now: () -> Long = System::currentTimeMillis,
    private val newMessageId: () -> String = { UUID.randomUUID().toString() },
    private val repliesFor: (StickerBatch) -> List<MessageContent> = ::demoReplies,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val replyStickerExists: (MessageContent.Sticker) -> Boolean = { false },
    private val history: ChatHistoryRepository
) : ViewModel() {
    private class PendingSend(var message: Message, val reading: Job)

    private class NarrativeSession(val definition: DialogueDefinition) {
        var job: Job? = null
        var prompt: PendingPrompt? = null
    }

    private class PendingPrompt(val id: String, val options: List<DialogueOption>) {
        val answer = CompletableDeferred<DialogueAnswer>()
    }

    private data class DialogueAnswer(val choiceId: String, val messageId: String)

    // UI events and coroutine continuations share the main thread in production.
    private val engine = Any()
    private var communicationState = CommunicationState.AVAILABLE
    private var inputMode: ChatInputMode = ChatInputMode.Stickers
    private val pendingSends = linkedMapOf<String, PendingSend>()
    private var reactionCoordinator: Job? = null
    private var preparationInvalidated: CompletableDeferred<Unit>? = null
    private var narrativeSession: NarrativeSession? = null
    private var nextPromptNumber = 0L

    private val _uiState = MutableStateFlow(projectUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            history.state.collect { refreshUi() }
        }
    }

    private fun projectUiState(): ChatUiState {
        val snapshot = history.state.value
        return ChatUiState(snapshot.messages, communicationState, inputMode, snapshot.status)
    }

    private fun refreshUi() {
        _uiState.value = projectUiState()
    }

    @MainThread
    fun retryHistoryRead() = history.retryRead()

    @MainThread
    fun retryHistoryWrites() = history.retryWrites()

    private fun canUseHistory(): Boolean =
        viewModelScope.isActive && history.state.value.status.isReady && history.claimEngine(engine)

    @MainThread
    fun sendSticker(stickerId: String, validStickerIds: Set<String>): Boolean {
        if (inputMode != ChatInputMode.Stickers || stickerId !in validStickerIds || !canUseHistory()) return false
        val message = createStickerMessage(stickerId, validStickerIds, newMessageId, now) ?: return false

        val reading = viewModelScope.launch(dispatcher, start = CoroutineStart.LAZY) {
            delay(timings.readMs)
            ensureActive()
            markStickerRead(message.id)
        }
        val invalidatedWait = preparationInvalidated
        pendingSends[message.id] = PendingSend(message, reading)
        val newCoordinator = if (reactionCoordinator == null) {
            viewModelScope.launch(dispatcher, start = CoroutineStart.LAZY) { processBatches() }
                .also { reactionCoordinator = it }
        } else {
            null
        }

        // Register and publish the send before starting either job, including with zero delays.
        if (communicationState != CommunicationState.RESPONDING) communicationState = CommunicationState.READING
        append(message)
        invalidatedWait?.complete(Unit)
        reading.start()
        newCoordinator?.start()
        return true
    }

    @MainThread
    fun requestDialogue(definition: DialogueDefinition): Boolean {
        if (narrativeSession != null || !canUseHistory()) return false
        val session = NarrativeSession(definition)
        narrativeSession = session
        if (reactionCoordinator == null) {
            startDialogue(session)
        } else if (pendingSends.isEmpty() && communicationState == CommunicationState.RESPONDING) {
            // This reaction has already committed, and no later batch needs admission.
            hideInput()
        }
        return true
    }

    @MainThread
    fun chooseDialogueOption(promptId: String, choiceId: String): Boolean {
        if (!viewModelScope.isActive || !history.state.value.status.isReady) return false
        val session = narrativeSession ?: return false
        val prompt = session.prompt ?: return false
        val mode = inputMode as? ChatInputMode.Choices ?: return false
        if (session.job?.isActive != true || prompt.id != promptId || mode.promptId != promptId) return false
        val option = prompt.options.firstOrNull { it.id == choiceId } ?: return false

        session.prompt = null
        val message = try {
            newTextMessage(MessageSender.PCHAN, option.textKey)
        } catch (error: IOException) {
            prompt.answer.completeExceptionally(error)
            return false
        }
        inputMode = ChatInputMode.Hidden
        append(message)
        prompt.answer.complete(DialogueAnswer(choiceId, message.id))
        return true
    }

    private fun markStickerRead(messageId: String) {
        val send = pendingSends[messageId] ?: return
        val message = send.message
        if (message.isRead) return
        val read = message.copy(readAt = maxOf(message.sentAt, now()))
        send.message = read
        publishReadMessage(read)
    }

    private fun markNarrativeRead(messageId: String) {
        val message = history.state.value.messages.firstOrNull { it.id == messageId } ?: return
        if (message.isRead) return
        publishReadMessage(message.copy(readAt = maxOf(message.sentAt, now())))
    }

    private fun publishReadMessage(read: Message) {
        history.markRead(read.id, checkNotNull(read.readAt))
        refreshUi()
    }

    private suspend fun processBatches() {
        try {
            while (pendingSends.isNotEmpty()) {
                communicationState = CommunicationState.READING
                refreshUi()
                val batch = awaitPreparedBatch()
                val contents = resolveReplies(batch)
                currentCoroutineContext().ensureActive()

                // Close admission for a requested dialogue at the same boundary that commits the batch.
                pendingSends.clear()
                if (narrativeSession != null) hideInput()
                currentCoroutineContext().ensureActive()
                publishReply(contents.first())
                for (content in contents.drop(1)) {
                    delay(timings.replyIntervalMs)
                    currentCoroutineContext().ensureActive()
                    publishReply(content)
                }
            }
        } finally {
            reactionCoordinator = null
        }
        currentCoroutineContext().ensureActive()
        val session = narrativeSession
        if (session == null) {
            communicationState = CommunicationState.AVAILABLE
            refreshUi()
        } else {
            startDialogue(session)
        }
    }

    private suspend fun awaitPreparedBatch(): StickerBatch {
        while (true) {
            val unread = pendingSends.values.filter { !it.message.isRead }
            if (unread.isNotEmpty()) {
                unread.map { it.reading }.joinAll()
                continue
            }

            val preparedCount = pendingSends.size
            val invalidated = CompletableDeferred<Unit>()
            preparationInvalidated = invalidated
            try {
                withTimeoutOrNull(timings.replyPreparationMs) { invalidated.await() }
            } finally {
                preparationInvalidated = null
            }
            currentCoroutineContext().ensureActive()
            // Only this coordinator removes sends. A changed count also detects arrivals at the timeout.
            if (pendingSends.size == preparedCount) {
                return StickerBatch(pendingSends.values.map { it.message }, timings.spamThreshold)
            }
        }
    }

    private fun publishReply(content: MessageContent) {
        val reply = newMessage(MessageSender.AME, content)
        communicationState = CommunicationState.RESPONDING
        append(reply)
    }

    private fun hideInput() {
        inputMode = ChatInputMode.Hidden
        refreshUi()
    }

    private fun startDialogue(session: NarrativeSession) {
        val job = viewModelScope.launch(dispatcher, start = CoroutineStart.LAZY) { runDialogue(session) }
        session.job = job
        communicationState = CommunicationState.AVAILABLE
        hideInput()
        job.start()
    }

    private suspend fun runDialogue(session: NarrativeSession) {
        try {
            DialogueEngine.execute(
                session.definition,
                sendText = { textKey -> publishNarrativeMessage(MessageContent.Text(textKey)) },
                sendSticker = { packId, stickerId -> publishNarrativeMessage(MessageContent.Sticker(packId, stickerId)) },
                awaitChoice = { options -> awaitDialogueChoice(session, options) }
            )
        } catch (error: IOException) {
            logger.log(Level.WARNING, "Could not complete dialogue '${session.definition.id}'", error)
        } catch (error: DialogueExecutionException) {
            logger.log(Level.WARNING, "Could not complete dialogue '${session.definition.id}'", error)
        } finally {
            session.prompt?.answer?.cancel()
            session.prompt = null
            session.job = null
            if (narrativeSession === session) narrativeSession = null
        }
        currentCoroutineContext().ensureActive()
        inputMode = ChatInputMode.Stickers
        refreshUi()
    }

    private suspend fun awaitDialogueChoice(session: NarrativeSession, options: List<DialogueOption>): String {
        val prompt = PendingPrompt("dialogue-prompt-${++nextPromptNumber}", options)
        session.prompt = prompt
        inputMode = ChatInputMode.Choices(prompt.id, options.map { DialogueChoice(it.id, it.textKey) })
        refreshUi()

        val answer = prompt.answer.await()
        delay(timings.readMs)
        currentCoroutineContext().ensureActive()
        markNarrativeRead(answer.messageId)
        delay(timings.replyPreparationMs)
        return answer.choiceId
    }

    private fun publishNarrativeMessage(content: MessageContent) {
        append(newMessage(MessageSender.AME, content))
    }

    private fun append(message: Message) {
        history.append(message)
        refreshUi()
    }

    private fun newTextMessage(sender: MessageSender, textKey: String) = newMessage(sender, MessageContent.Text(textKey))

    private fun newMessage(sender: MessageSender, content: MessageContent) = Message(
        id = newMessageId(),
        sender = sender,
        content = content,
        sentAt = now()
    )

    override fun onCleared() {
        history.releaseEngine(engine)
        narrativeSession?.prompt?.answer?.cancel()
        narrativeSession = null
    }

    private fun resolveReplies(batch: StickerBatch): List<MessageContent> {
        val fallback = listOf(MessageContent.Text(GENERIC_DEMO_REPLY))
        val contents = try {
            repliesFor(batch).filterNot { it is MessageContent.Text && it.textKey.isBlank() }
        } catch (error: IOException) {
            logger.warning("Could not load a reply for a ${batch.type} batch")
            return fallback
        }
        for (content in contents) {
            if (content is MessageContent.Sticker && !isValidReplySticker(content)) {
                logger.warning("Invalid reply sticker '${content.packId}/${content.stickerId}' for a ${batch.type} batch")
                return fallback
            }
        }
        return contents.ifEmpty {
            logger.warning("No reply for a ${batch.type} batch")
            fallback
        }
    }

    private fun isValidReplySticker(sticker: MessageContent.Sticker): Boolean {
        if (sticker.packId != AME_PACK_ID && sticker.packId != PCHAN_PACK_ID) return false
        if (sticker.stickerId.isBlank()) return false
        return try {
            replyStickerExists(sticker)
        } catch (error: StickerCatalogException) {
            false
        }
    }

    companion object {
        private val logger: Logger = Logger.getLogger(ChatViewModel::class.java.name)

        fun factory(context: Context): ViewModelProvider.Factory {
            val application = context.applicationContext
            return viewModelFactory {
                initializer {
                    val catalogs by lazy { loadStickerCatalogs(application) }
                    ChatViewModel(
                        replyStickerExists = { catalogs.resolve(MessageSender.AME, it) != null },
                        history = processChatHistory(application) { initialMessages(System.currentTimeMillis()) }
                    )
                }
            }
        }
    }
}
