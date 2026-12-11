package com.euforia.jine

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.repository.ChatHistoryRepository
import com.euforia.jine.data.repository.HistoryStatus
import com.euforia.jine.data.repository.StickerCatalogException
import com.euforia.jine.data.model.dialogue.DialogueAction
import com.euforia.jine.data.model.dialogue.DialogueDefinition
import com.euforia.jine.data.model.dialogue.DialogueNode
import com.euforia.jine.ui.screens.ChatTimings
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.CommunicationState
import com.euforia.jine.ui.screens.GENERIC_DEMO_REPLY
import com.euforia.jine.ui.screens.StickerBatch
import com.euforia.jine.ui.screens.StickerBatchType
import com.euforia.jine.ui.screens.demoReplies
import com.euforia.jine.ui.screens.initialMessages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val writer = SupervisorJob()
    private val historyStore = RecordingChatHistoryStore()
    private val validIds = setOf("ok", "saikouka", "pien", "waritodoudemoii", "gomen", "bujishibou", "love", "sorena")
    private val batches = mutableListOf<StickerBatch>()
    private val epoch = 1_700_000_000_000L
    private var nextId = 0

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun clearViewModel() {
        try {
            store.clear()
            writer.cancel()
            dispatcher.scheduler.runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun initialMessagesAndInvalidSendsDoNotScheduleCommunication() = runTest(dispatcher) {
        val chat = createChat()
        val initial = chat.state.messages
        assertEquals(listOf("preview_greeting", "preview_question", "preview_long_message"), initial.map { it.id })
        assertEquals(
            listOf("greeting", "question", "long_message").map { MessageContent.Text("dialogue.preview.$it") },
            initial.map { it.content }
        )
        assertTrue(initial.all { it.sender == MessageSender.AME && it.sentAt == epoch && !it.isRead })
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)

        assertFalse(chat.sendSticker("unknown", validIds))
        assertFalse(chat.sendSticker("ok", emptySet()))

        advanceUntilIdle()
        assertEquals(0L, testScheduler.currentTime)
        assertEquals(initial, chat.state.messages)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        assertTrue(batches.isEmpty())
        assertTrue(historyStore.writes.isEmpty())
    }

    @Test
    fun loadingAndReadErrorRejectActionsBeforeCreatingIdsOrTimestamps() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        historyStore.beforeLoad = { gate.await() }
        var clockCalls = 0
        val chat = createChat(now = {
            clockCalls++
            epoch
        })
        val story = DialogueDefinition("test", "start", mapOf("start" to DialogueNode(listOf(DialogueAction.End))))
        fun assertRejected(status: HistoryStatus) {
            assertEquals(status, chat.state.historyStatus)
            assertTrue(chat.state.messages.isEmpty())
            assertFalse(chat.sendSticker("ok", validIds))
            assertFalse(chat.requestDialogue(story))
            assertFalse(chat.chooseDialogueOption("prompt", "choice"))
            assertEquals(0, clockCalls)
            assertTrue(historyStore.writes.isEmpty())
        }
        assertRejected(HistoryStatus.LOADING)
        gate.completeExceptionally(IOException("Fixture read failure"))
        runCurrent()
        assertRejected(HistoryStatus.READ_ERROR)
        historyStore.beforeLoad = {}
        chat.retryHistoryRead()
        runCurrent()
        assertEquals(1, clockCalls)
        assertEquals(HistoryStatus.SAVED, chat.state.historyStatus)
        send(chat, "ok")
        assertEquals("test-1", chat.outgoing.single().id)
    }

    @Test
    fun aNewEngineRestoresTheConfirmedPrefixAndCompletesBothPendingGroupsInOrder() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(1_800)
        send(chat, "ok")
        val confirmed = historyStore.disk
        assertEquals(chat.state.messages, confirmed)
        assertEquals(
            listOf(
                HistoryWrite.Append(chat.outgoing.first().copy(readAt = null)),
                HistoryWrite.Receipt(chat.outgoing.first().id, epoch + 650),
                HistoryWrite.Append(chat.replies.single()),
                HistoryWrite.Append(chat.outgoing.last())
            ),
            historyStore.writes
        )
        assertNull(chat.outgoing.last().readAt)
        assertEquals(4L, historyStore.checkpoint.revision)
        store.clear()
        runCurrent()

        val replacement = createChat()
        assertEquals(confirmed, replacement.state.messages)
        assertEquals(CommunicationState.RESPONDING, replacement.state.communicationState)
        tick(649)
        assertNull(replacement.outgoing.last().readAt)
        tick(1)
        assertEquals(epoch + 2_450, replacement.outgoing.last().readAt)
        tick(49)
        assertEquals(1, replacement.replies.size)
        tick(1)
        assertEquals(Sticker("pchan", "love"), replacement.replies.last().content)
        assertEquals(epoch + 2_500, replacement.replies.last().sentAt)
        tick(949)
        assertEquals(2, replacement.replies.size)
        tick(1)
        assertEquals(Text("dialogue.demo.reply.ok.01"), replacement.replies.last().content)
        assertEquals(epoch + 3_450, replacement.replies.last().sentAt)
        assertEquals(confirmed.map { it.id }, replacement.state.messages.take(confirmed.size).map { it.id })
        assertEquals(CommunicationState.AVAILABLE, replacement.state.communicationState)
        assertTrue(replacement.state.canSendSticker)
        assertEquals(1, historyStore.seeds)
        assertEquals(7, historyStore.writes.size)
        assertEquals((1L..7L).toList(), historyStore.freeWrites.map { it.after.revision })
        assertTrue(historyStore.checkpoint.openMessageIds.isEmpty())
        assertNull(historyStore.checkpoint.activeReaction)
    }

    @Test
    fun oneSendPerTapKeepsRepeatedAndDifferentStickersAtTheSameInstant() = runTest(dispatcher) {
        val chat = createChat()
        val initial = chat.state.messages
        assertTrue(chat.sendSticker("love", validIds))
        assertEquals(initial, chat.state.messages.dropLast(1))
        assertEquals(1, chat.outgoing.size)
        assertTrue(chat.sendSticker("love", validIds))
        assertTrue(chat.sendSticker("ok", validIds))
        assertEquals(initial, chat.state.messages.take(3))
        assertEquals(listOf("test-1", "test-2", "test-3"), chat.outgoing.map { it.id })
        assertEquals(listOf("love", "love", "ok"), chat.outgoing.map {
            (it.content as MessageContent.Sticker).stickerId
        })
        assertTrue(chat.outgoing.all { it.sentAt == epoch && !it.isRead })
        runCurrent()
        tick(650)
        assertTrue(chat.outgoing.all { it.readAt == epoch + 650 })
        tick(950)
        assertEquals(chat.outgoing, batches.single().messages)
        assertEquals(listOf(Text("dialogue.demo.batch.mixed.01")), chat.replyContents)
    }

    @Test
    fun staggeredReadsProduceOneRepeatedReactionAfterTheLastRead() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        val first = chat.outgoing.single()
        assertEquals(CommunicationState.READING, chat.state.communicationState)
        assertTrue(chat.state.canSendSticker)
        assertNull(first.readAt)

        tick(400)
        send(chat, "love")
        val second = chat.outgoing.last()
        assertNotEquals(first.id, second.id)
        assertEquals(epoch + 400, second.sentAt)
        tick(250)
        assertEquals(listOf(epoch + 650, null), chat.outgoing.map { it.readAt })

        tick(250)
        send(chat, "love")
        val third = chat.outgoing.last()
        tick(150)
        assertEquals(listOf(epoch + 650, epoch + 1_050, null), chat.outgoing.map { it.readAt })
        tick(500)
        assertEquals(epoch + 1_550, chat.outgoing.last().readAt)
        tick(949)
        assertTrue(chat.replyContents.isEmpty())
        assertTrue(batches.isEmpty())
        tick(1)

        assertEquals(listOf(first.id, second.id, third.id), batches.single().messages.map { it.id })
        assertEquals(chat.outgoing, batches.single().messages)
        assertEquals(StickerBatchType.REPEATED, batches.single().type)
        assertEquals(listOf(Text("dialogue.demo.batch.repeated.love.01")), chat.replyContents)
        assertEquals(listOf(epoch + 2_500), chat.replies.map { it.sentAt })
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun sendDuringPreparationRestartsTheFullIntervalAfterItsRead() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(650)
        assertTrue(chat.outgoing.single().isRead)
        assertEquals(CommunicationState.READING, chat.state.communicationState)
        tick(550)
        send(chat, "ok")
        tick(400)
        assertTrue(batches.isEmpty())
        assertTrue(chat.replyContents.isEmpty())
        assertNull(chat.outgoing.last().readAt)
        tick(250)
        assertEquals(epoch + 1_850, chat.outgoing.last().readAt)
        tick(949)
        assertTrue(batches.isEmpty())
        tick(1)

        assertEquals(listOf("love", "ok"), batches.single().stickerIds)
        assertEquals(StickerBatchType.MIXED, batches.single().type)
        assertEquals(listOf(Text("dialogue.demo.batch.mixed.01")), chat.replyContents)
        assertEquals(epoch + 2_800, chat.replies.single().sentAt)
    }

    @Test
    fun invalidSendsDoNotRestartPreparation() = runTest(dispatcher) {
        val chat = createChat()
        assertTrue(chat.state.canSendSticker)
        send(chat, "love")
        tick(1_200)
        val waiting = chat.state
        assertFalse(chat.sendSticker("unknown", validIds))
        assertFalse(chat.sendSticker("ok", emptySet()))
        assertEquals(waiting, chat.state)
        assertTrue(batches.isEmpty())

        tick(400)
        assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
        assertTrue(chat.state.canSendSticker)
        assertEquals(listOf(Text("dialogue.demo.reply.love.01")), chat.replyContents)
        assertEquals(StickerBatchType.SINGLE, batches.single().type)
        tick(699)
        assertEquals(1, chat.replies.size)
        tick(1)
        assertEquals(listOf(Text("dialogue.demo.reply.love.01"), Sticker("pchan", "love")), chat.replyContents)
        assertEquals(listOf(epoch + 1_600, epoch + 2_300), chat.replies.map { it.sentAt })
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun newSendDuringAReactionIsReadIndependentlyAndWaitsForTheNextPreparation() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(1_600)
        tick(200)
        send(chat, "ok")
        assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
        assertNull(chat.outgoing.last().readAt)
        tick(500)
        assertEquals(2, chat.replies.size)
        assertEquals(CommunicationState.READING, chat.state.communicationState)
        assertNull(chat.outgoing.last().readAt)
        tick(150)
        assertEquals(epoch + 2_450, chat.outgoing.last().readAt)
        tick(949)
        assertEquals(1, batches.size)
        tick(1)

        assertEquals(listOf(listOf("love"), listOf("ok")), batches.map { it.stickerIds })
        assertEquals(
            listOf(Text("dialogue.demo.reply.love.01"), Sticker("pchan", "love"), Text("dialogue.demo.reply.ok.01")),
            chat.replyContents
        )
        assertEquals(listOf(epoch + 1_600, epoch + 2_300, epoch + 3_400), chat.replies.map { it.sentAt })
        assertEquals(listOf("test-1", "test-2", "test-3", "test-4", "test-5"), chat.state.messages.drop(3).map { it.id })
        assertTrue(chat.replies.all { !it.isRead })
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)

        send(chat, "pien")
        assertEquals(CommunicationState.READING, chat.state.communicationState)
        advanceUntilIdle()
        assertEquals(Text("dialogue.demo.reply.pien.01"), chat.replyContents.last())
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun nextBatchAlreadyReadStillPreparesAfterTheActiveReactionAndCanGrow() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(1_600)
        send(chat, "ok")
        tick(25)
        send(chat, "gomen")
        tick(650)
        assertTrue(chat.outgoing.all { it.isRead })
        assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
        tick(25)
        assertEquals(2, chat.replies.size)
        assertEquals(CommunicationState.READING, chat.state.communicationState)

        tick(350)
        send(chat, "pien")
        tick(600)
        assertEquals(1, batches.size)
        tick(50)
        assertEquals(epoch + 3_300, chat.outgoing.last().readAt)
        tick(949)
        assertEquals(1, batches.size)
        tick(1)
        assertEquals(listOf(listOf("love"), listOf("ok", "gomen", "pien")), batches.map { it.stickerIds })
        assertEquals(listOf(epoch + 1_600, epoch + 2_300, epoch + 4_250), chat.replies.map { it.sentAt })
        assertEquals(Text("dialogue.demo.batch.mixed.01"), chat.replyContents.last())
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun aReadNextBatchCannotReuseTimeSpentWaitingForTheActiveReaction() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(1_600)
        send(chat, "ok")
        tick(650)
        assertTrue(chat.outgoing.last().isRead)
        assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
        tick(50)
        assertEquals(CommunicationState.READING, chat.state.communicationState)
        tick(949)
        assertEquals(2, chat.replies.size)
        tick(1)
        assertEquals(epoch + 3_250, chat.replies.last().sentAt)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun continuousSendsAreKeptInOrderAndProduceASingleSpamReaction() = runTest(dispatcher) {
        val chat = createChat(timings = ChatTimings(spamThreshold = 3))
        val ids = List(20) { if (it % 2 == 0) "ok" else "love" }
        for (id in ids) {
            send(chat, id)
            tick(500)
            assertTrue(chat.replyContents.isEmpty())
        }
        tick(150)
        assertTrue(chat.outgoing.all { it.isRead })
        tick(949)
        assertTrue(batches.isEmpty())
        tick(1)
        assertEquals(ids, batches.single().stickerIds)
        assertEquals(chat.outgoing, batches.single().messages)
        assertEquals(ids.size, chat.outgoing.map { it.id }.distinct().size)
        assertEquals(StickerBatchType.SPAM, batches.single().type)
        assertEquals(listOf(Text("dialogue.demo.batch.spam.01")), chat.replyContents)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun aSendProcessedAtTheDeadlineBeforeEmissionStillJoinsTheOpenBatch() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(650)
        advanceTimeBy(950)
        assertTrue(batches.isEmpty())
        send(chat, "ok")
        assertTrue(batches.isEmpty())
        tick(1_600)
        assertEquals(listOf("love", "ok"), batches.single().stickerIds)
        assertEquals(epoch + 3_200, chat.replies.single().sentAt)
    }

    @Test
    fun zeroDelayJobsCanCompleteInlineAndTheNextSendStartsAnotherCoordinator() = runTest(dispatcher) {
        val chat = createChat(
            timings = ChatTimings(readMs = 0, replyPreparationMs = 0, replyIntervalMs = 0),
            workerDispatcher = UnconfinedTestDispatcher(testScheduler)
        )
        send(chat, "love")
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        assertEquals(epoch, chat.outgoing.single().readAt)
        send(chat, "ok")
        assertEquals(listOf(listOf("love"), listOf("ok")), batches.map { it.stickerIds })
        assertEquals(listOf("test-1", "test-2", "test-3", "test-4", "test-5"), chat.state.messages.drop(3).map { it.id })
        assertTrue(chat.outgoing.all { it.isRead })
        assertEquals(3, chat.replies.size)
        assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
    }

    @Test
    fun emptyBlankAndRecoverableRepliesFallBackOncePerBatchAndKeepAcceptingSends() = runTest(dispatcher) {
        val chat = createChat(repliesFor = { batch ->
            when (batch.stickerIds.single()) {
                "ok" -> listOf(Text(" "), Text(""))
                "love" -> throw IOException("Reply content unavailable")
                "pien" -> listOf(Text(""), Text("dialogue.demo.reply.pien.01"), Text(" "))
                else -> emptyList()
            }
        })
        for (id in listOf("ok", "love", "new", "pien")) {
            send(chat, id, validIds + "new")
            advanceUntilIdle()
            assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        }
        assertEquals(4, batches.size)
        assertTrue(chat.outgoing.all { it.isRead })
        assertEquals(List(3) { Text(GENERIC_DEMO_REPLY) } + Text("dialogue.demo.reply.pien.01"), chat.replyContents)
    }

    @Test
    fun singleStickersAndMixedRepliesUseTheSameTimingAndReceivedMessageFields() = runTest(dispatcher) {
        val cases = mapOf(
            "waritodoudemoii" to listOf(Sticker("ame", "kiitenai")),
            "sorena" to listOf(Sticker("pchan", "sorena")),
            "saikouka" to listOf(Text("dialogue.demo.reply.saikouka.01"), Sticker("ame", "kanzennakyuutai")),
            "bujishibou" to listOf(Text("dialogue.demo.reply.bujishibou.01"), Sticker("ame", "aseru"))
        )
        val chat = createChat()
        for ((id, expected) in cases) {
            val start = epoch + testScheduler.currentTime
            val previousReplies = chat.replies.size
            send(chat, id)
            tick(650)
            assertEquals(start + 650, chat.outgoing.last().readAt)
            tick(949)
            assertEquals(previousReplies, chat.replies.size)
            tick(1)
            assertEquals(listOf(expected.first()), chat.replyContents.drop(previousReplies))
            if (expected.size == 2) {
                assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
                tick(699)
                assertEquals(previousReplies + 1, chat.replies.size)
                tick(1)
            }
            val replies = chat.replies.drop(previousReplies)
            assertEquals(expected, replies.map { it.content })
            assertEquals(expected.indices.map { start + 1_600 + it * 700L }, replies.map { it.sentAt })
            assertTrue(replies.all { it.sender == MessageSender.AME && it.readAt == null })
            assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        }
        assertEquals(chat.state.messages.size, chat.state.messages.map { it.id }.distinct().size)
    }

    @Test
    fun badStickerReplacesTheWholeReactionAndTheNextBatchStillRuns() = runTest(dispatcher) {
        val invalid = mapOf(
            "unknown-pack" to Sticker("unknown", "love"),
            "other-pack" to Sticker("ame", "love"),
            "empty-id" to Sticker("pchan", ""),
            "missing-id" to Sticker("ame", "missing"),
            "broken-catalog" to Sticker("ame", "kiitenai")
        )
        val chat = createChat(
            repliesFor = { batch ->
                val sticker = invalid[batch.stickerIds.single()]
                if (sticker == null) listOf(Text("  retained.key  ")) else listOf(Text("partial.key"), sticker)
            },
            replyStickerExists = { sticker ->
                if (sticker.stickerId == "kiitenai") throw StickerCatalogException("ame.json", "Fixture failure")
                sticker in demoReplyStickers
            }
        )
        for (id in invalid.keys) {
            val before = chat.replies.size
            send(chat, id, invalid.keys)
            tick(1_599)
            assertEquals(before, chat.replies.size)
            tick(1)
            assertEquals(listOf(Text(GENERIC_DEMO_REPLY)), chat.replyContents.drop(before))
            assertEquals(CommunicationState.AVAILABLE, chat.state.communicationState)
        }
        send(chat, "ok")
        advanceUntilIdle()
        assertEquals(List(invalid.size) { Text(GENERIC_DEMO_REPLY) } + Text("  retained.key  "), chat.replyContents)
    }

    @Test
    fun eachReplyPackCanWorkWhileTheOtherIsUnavailable() = runTest(dispatcher) {
        var availablePack = "ame"
        val chat = createChat(replyStickerExists = { it.packId == availablePack && it in demoReplyStickers })
        val fallback = Text(GENERIC_DEMO_REPLY)
        send(chat, "sorena")
        tick(1_600)
        send(chat, "waritodoudemoii")
        tick(1_600)
        availablePack = "pchan"
        send(chat, "waritodoudemoii")
        tick(1_600)
        send(chat, "sorena")
        tick(1_600)
        assertEquals(listOf(fallback, Sticker("ame", "kiitenai"), fallback, Sticker("pchan", "sorena")), chat.replyContents)
    }

    @Test
    fun contentsAreResolvedAndValidatedOnceAndSnapshottedBeforePublication() = runTest(dispatcher) {
        val sticker = Sticker("pchan", "love")
        val contents = mutableListOf<MessageContent>(Text("first"), sticker)
        val validated = mutableListOf<Sticker>()
        val chat = createChat(
            repliesFor = { contents },
            replyStickerExists = {
                validated.add(it)
                it == sticker
            }
        )
        send(chat, "love")
        tick(1_600)
        assertEquals(listOf(Text("first")), chat.replyContents)
        assertEquals(listOf(sticker), validated)
        contents.clear()
        contents.add(Text("changed"))
        tick(700)
        assertEquals(listOf(Text("first"), sticker), chat.replyContents)
        assertEquals(listOf(sticker), validated)
        assertEquals(1, batches.size)
    }

    @Test
    fun cancelledReplyResolutionDoesNotPublishAFallback() = runTest(dispatcher) {
        val chat = createChat(repliesFor = { throw CancellationException("Fixture cancellation") })
        send(chat, "ok")
        advanceUntilIdle()
        assertTrue(chat.outgoing.single().isRead)
        assertTrue(chat.replies.isEmpty())
        assertEquals(1, batches.size)
    }

    @Test
    fun backwardWallClockDoesNotMoveMessagesOrOverwriteReadAt() = runTest(dispatcher) {
        var wallTime = epoch
        val chat = createChat(now = { wallTime })
        send(chat, "ok")
        val first = chat.outgoing.single()
        wallTime -= 5_000
        tick(300)
        send(chat, "pien")
        val second = chat.outgoing.last()
        assertTrue(second.sentAt < first.sentAt)
        tick(350)
        assertEquals(first.sentAt, chat.outgoing.first().readAt)
        wallTime += 10_000
        advanceUntilIdle()
        assertEquals(listOf(first.id, second.id), chat.outgoing.map { it.id })
        assertEquals(first.sentAt, chat.outgoing.first().readAt)
        assertEquals(wallTime, chat.outgoing.last().readAt)
        assertEquals(1_900L, testScheduler.currentTime)
    }

    @Test
    fun clearingDuringReadingCancelsAllPendingWork() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "ok")
        tick(200)
        assertClearingStopsChat(chat)
        assertTrue(batches.isEmpty())
    }

    @Test
    fun clearingDuringPreparationCancelsTheReaction() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "ok")
        tick(1_200)
        assertTrue(chat.outgoing.single().isRead)
        assertClearingStopsChat(chat)
        assertTrue(batches.isEmpty())
    }

    @Test
    fun clearingBetweenReplyEmissionsCancelsTheRestAndTheNextBatchRead() = runTest(dispatcher) {
        val chat = createChat()
        send(chat, "love")
        tick(1_800)
        assertEquals(listOf(Text("dialogue.demo.reply.love.01")), chat.replyContents)
        assertEquals(CommunicationState.RESPONDING, chat.state.communicationState)
        send(chat, "ok")
        assertClearingStopsChat(chat)
        assertEquals(1, batches.size)
        assertNull(chat.outgoing.last().readAt)
    }

    private fun TestScope.assertClearingStopsChat(chat: ChatViewModel) {
        val beforeClear = chat.state
        store.clear()
        advanceUntilIdle()
        assertFalse(chat.sendSticker("ok", validIds))
        assertEquals(beforeClear, chat.state)
    }

    private fun createChat(
        now: () -> Long = { epoch + dispatcher.scheduler.currentTime },
        timings: ChatTimings = ChatTimings(),
        workerDispatcher: CoroutineDispatcher = dispatcher,
        repliesFor: (StickerBatch) -> List<MessageContent> = ::demoReplies,
        replyStickerExists: (Sticker) -> Boolean = { it in demoReplyStickers }
    ): ChatViewModel {
        val history = ChatHistoryRepository(
            historyStore, CoroutineScope(writer + UnconfinedTestDispatcher(dispatcher.scheduler))
        ) { initialMessages(now()) }
        val factory = viewModelFactory {
            initializer {
                ChatViewModel(timings, now, { "test-${++nextId}" }, {
                    batches.add(it)
                    repliesFor(it)
                }, workerDispatcher, replyStickerExists, history)
            }
        }
        return ViewModelProvider(store, factory)[ChatViewModel::class.java]
    }

    private fun send(chat: ChatViewModel, id: String, allowed: Set<String> = validIds) {
        assertTrue(chat.sendSticker(id, allowed))
        dispatcher.scheduler.runCurrent()
    }

    private fun TestScope.tick(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private val ChatViewModel.state get() = uiState.value
    private val ChatViewModel.outgoing get() = state.messages.filter { it.sender == MessageSender.PCHAN }
    private val ChatViewModel.replies get() = state.messages.drop(3).filter { it.sender == MessageSender.AME }
    private val ChatViewModel.replyContents get() = replies.map { it.content }

    private val demoReplyStickers = setOf(
        Sticker("ame", "kiitenai"), Sticker("ame", "kanzennakyuutai"), Sticker("ame", "aseru"),
        Sticker("pchan", "love"), Sticker("pchan", "sorena")
    )
}
