package com.euforia.jine

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.euforia.jine.data.model.ActiveFreeReaction
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.MessageSender.AME
import com.euforia.jine.data.model.MessageSender.PCHAN
import com.euforia.jine.data.model.dialogue.DialogueAction.End
import com.euforia.jine.data.model.dialogue.DialogueAction.SendText
import com.euforia.jine.data.model.dialogue.DialogueDefinition
import com.euforia.jine.data.model.dialogue.DialogueNode
import com.euforia.jine.data.repository.ChatHistoryRepository
import com.euforia.jine.data.repository.HistoryStatus
import com.euforia.jine.ui.screens.ChatTimings
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.CommunicationState
import com.euforia.jine.ui.screens.StickerBatch
import com.euforia.jine.ui.screens.demoReplies
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FreeChatRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val owners = mutableListOf<ViewModelStore>()
    private val loveText = Text("dialogue.demo.reply.love.01")
    private val loveSticker = Sticker("pchan", "love")
    private val okText = Text("dialogue.demo.reply.ok.01")
    private val love = Message("love-sent", PCHAN, loveSticker, 100)
    private val first = Message("love-first", AME, loveText, 200)
    private val activeLove = ActiveFreeReaction("frozen", listOf(loveText, loveSticker), 1)
    private val validIds = setOf("ok", "love", "gomen", "pien")
    private var nextId = 0
    private var timeCalls = 0

    @Before fun setMain() = Dispatchers.setMain(dispatcher)

    @After fun dispose() {
        owners.forEach(ViewModelStore::clear)
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test
    fun unreadLoveRestartsFullReadPreparationAndReplyIntervals() = runTest(dispatcher) {
        val future = love.copy(sentAt = 20_000)
        val store = RecordingChatHistoryStore(listOf(future), FreeChatCheckpoint(1, listOf(future.id)))
        val chat = createEngine(repository(store))
        assertEquals(CommunicationState.READING, chat.state.communicationState)
        assertEquals(0, timeCalls)
        tick(649)
        assertEquals(listOf(future), chat.state.messages)
        tick(1)
        assertEquals(20_000L, chat.state.messages.first().readAt)
        tick(949)
        assertTrue(chat.ameMessages.isEmpty())
        tick(1)
        assertEquals(loveText, chat.ameMessages.single().content)
        assertEquals(11_600L, chat.ameMessages.single().sentAt)
        tick(699)
        assertEquals(1, chat.ameMessages.size)
        tick(1)
        assertEquals(listOf(loveText, loveSticker), chat.ameMessages.map { it.content })
        assertEquals(listOf("new-1", "new-2"), chat.ameMessages.map { it.id })
        assertEquals(12_300L, chat.ameMessages.last().sentAt)
        assertTrue(chat.ameMessages.all { it.readAt == null })
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        assertEquals(FreeChatCheckpoint(4), store.checkpoint)
    }

    @Test
    fun readLoveBeginsPreparationWithoutRewritingItsReceipt() = runTest(dispatcher) {
        val original = love.copy(readAt = 180)
        val store = RecordingChatHistoryStore(listOf(original), FreeChatCheckpoint(2, listOf(love.id)))
        val chat = createEngine(repository(store))
        tick(949)
        assertEquals(listOf(original), chat.state.messages)
        tick(1)
        assertEquals(10_950L, chat.ameMessages.single().sentAt)
        tick(699)
        assertEquals(1, chat.ameMessages.size)
        tick(1)
        assertEquals(listOf(loveText, loveSticker), chat.ameMessages.map { it.content })
        assertEquals(original, chat.state.messages.first())
        assertTrue(store.writes.all { it is HistoryWrite.Append })
    }

    @Test
    fun committedSequenceUsesItsSavedMiddleIndexEvenIfItsCatalogOrRulesHaveChanged() = runTest(dispatcher) {
        val middle = Sticker("ame", "already-removed")
        val last = Text("missing.locale.key")
        val displayed = listOf(love.copy(readAt = 150), first, Message("middle", AME, middle, 250))
        val checkpoint = FreeChatCheckpoint(4, activeReaction = ActiveFreeReaction("multi", listOf(loveText, middle, last), 2))
        val store = RecordingChatHistoryStore(displayed, checkpoint)
        val chat = createEngine(repository(store), replies = { error("Committed sequence was recalculated") })
        assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
        assertEquals(displayed, chat.state.messages)
        tick(699)
        assertEquals(displayed, chat.state.messages)
        tick(1)
        assertEquals(last, chat.ameMessages.last().content)
        assertEquals(FreeChatCheckpoint(5), store.checkpoint)
        tick(2_000)
        assertEquals(1, store.writes.size)
    }

    @Test
    fun preexistingUnreadMessagesAndCompletedReactionsRemainHistoryOnly() = runTest(dispatcher) {
        val history = listOf(love, first, Message("choice", PCHAN, Text("old.choice"), 150))
        val store = RecordingChatHistoryStore(history, FreeChatCheckpoint(7))
        val chat = createEngine(repository(store), replies = { error("Unexpected work") })
        tick(4_000)
        assertEquals(history, chat.state.messages)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        assertTrue(store.writes.isEmpty())
        assertEquals(0, timeCalls)
    }

    @Test
    fun reservedDialogueWaitsForTheActiveReplyAndTheAlreadyReadMixedLot() = runTest(dispatcher) {
        val ok = Message("ok-next", PCHAN, Sticker("pchan", "ok"), 180, 205)
        val gomen = Message("gomen-next", PCHAN, Sticker("pchan", "gomen"), 170, 200)
        val store = RecordingChatHistoryStore(
            listOf(love.copy(readAt = 150), first, ok, gomen),
            FreeChatCheckpoint(7, listOf(ok.id, gomen.id), activeLove)
        )
        val batches = mutableListOf<List<String>>()
        val chat = createEngine(repository(store), replies = { batch ->
            batches.add(batch.messages.map(Message::id))
            demoReplies(batch)
        })
        val dialogue = DialogueDefinition("after", "entry", mapOf("entry" to DialogueNode(listOf(SendText("next"), End))))
        assertTrue(chat.requestDialogue(dialogue))
        tick(699)
        assertEquals(1, chat.ameMessages.size)
        tick(1)
        assertEquals(loveSticker, chat.ameMessages.last().content)
        tick(949)
        assertEquals(2, chat.ameMessages.size)
        tick(1)
        assertEquals(listOf(ok.id, gomen.id), batches.single())
        assertEquals(listOf(loveText, loveSticker, Text("dialogue.demo.batch.mixed.01"), Text("next")), chat.ameMessages.map { it.content })
        assertEquals(listOf(200L, 10_700L, 11_650L, 11_650L), chat.ameMessages.map { it.sentAt })
        assertEquals(2, store.freeWrites.size)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun aWaitingOwnerResumesTheOptimisticCheckpointOnceAfterRelease() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val store = RecordingChatHistoryStore(emptyList()).apply { beforeWrite = { gate.await() } }
        val repository = repository(store)
        val firstOwner = ViewModelStore().also(owners::add)
        val firstEngine = createEngine(repository, firstOwner)
        assertTrue(firstEngine.sendSticker("love", validIds))
        tick(650)
        val second = createEngine(repository)
        assertFalse(second.state.canSendSticker)
        assertFalse(second.sendSticker("ok", validIds))
        val optimistic = firstEngine.state.messages
        assertTrue(store.disk.isEmpty())
        firstOwner.clear()
        runCurrent()
        assertEquals(optimistic, second.state.messages)
        assertEquals(CommunicationState.READING, second.state.communicationState)
        tick(949)
        assertTrue(second.ameMessages.isEmpty())
        tick(1)
        tick(700)
        val finished = second.state.messages
        assertEquals(listOf(loveText, loveSticker), second.ameMessages.map { it.content })
        gate.complete(Unit)
        runCurrent()
        assertEquals(finished, store.disk)
        assertEquals(FreeChatCheckpoint(4), store.checkpoint)
        tick(5_000)
        assertEquals(finished, second.state.messages)
        assertEquals(4, store.freeWrites.size)
    }

    @Test
    fun retryReadActivatesOnceAndZeroDelaysCompleteTheRecoveredLot() = runTest(dispatcher) {
        val store = RecordingChatHistoryStore(listOf(love), FreeChatCheckpoint(1, listOf(love.id))).apply {
            beforeLoad = { throw IOException("unavailable") }
        }
        val chat = createEngine(repository(store), timings = ChatTimings(0, 0, 0))
        assertEquals(HistoryStatus.READ_ERROR, chat.state.historyStatus)
        assertFalse(chat.sendSticker("love", validIds))
        assertEquals(0, timeCalls)
        store.beforeLoad = {}
        chat.retryHistoryRead()
        chat.retryHistoryRead()
        runCurrent()
        assertEquals(2, store.reads)
        assertEquals(listOf(loveText, loveSticker), chat.ameMessages.map { it.content })
        assertTrue(chat.state.messages.all { it.sentAt == 10_000L || it.id == love.id })
        assertEquals(10_000L, chat.state.messages.first().readAt)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        assertEquals(3, store.freeWrites.size)
    }

    private fun TestScope.repository(store: RecordingChatHistoryStore) =
        ChatHistoryRepository(store, backgroundScope) { error("Unexpected seed") }

    private fun createEngine(
        repository: ChatHistoryRepository,
        owner: ViewModelStore = ViewModelStore().also(owners::add),
        replies: (StickerBatch) -> List<MessageContent> = ::demoReplies,
        timings: ChatTimings = ChatTimings()
    ): ChatViewModel {
        val factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    history = repository,
                    timings = timings,
                    now = {
                        timeCalls++
                        10_000 + dispatcher.scheduler.currentTime
                    },
                    newMessageId = { "new-${++nextId}" },
                    dispatcher = dispatcher,
                    repliesFor = replies,
                    replyStickerExists = { it == loveSticker },
                    newReactionId = { "selected-once" }
                )
            }
        }
        return ViewModelProvider(owner, factory)[ChatViewModel::class.java]
    }

    private fun TestScope.tick(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private val ChatViewModel.state get() = uiState.value
    private val ChatViewModel.ameMessages get() = state.messages.filter { it.sender == AME }
}
