package com.euforia.jine

import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.MessageSender.AME
import com.euforia.jine.data.model.MessageSender.PCHAN
import com.euforia.jine.data.repository.ChatHistoryRepository
import com.euforia.jine.data.repository.FreeChatStep
import com.euforia.jine.data.repository.HistoryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FreeChatRepositoryTest {
    private val a = Message("a", PCHAN, Sticker("pchan", "love"), 40)
    private val b = Message("b", PCHAN, Sticker("pchan", "ok"), 30)
    private val c = Message("c", PCHAN, Sticker("pchan", "sorena"), 25)
    private val narrative = Message("narrative", AME, Text("story"), 20)
    private val firstReply = Message("response-1", AME, Text("first"), 80)
    private val secondReply = Message("response-2", AME, Sticker("ame", "old-art"), 85)

    @Test
    fun reentrantAdmissionAndBlockedWritingKeepEveryEffectInGlobalOrder() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = RecordingChatHistoryStore(emptyList()).apply { beforeWrite = { gate.await() } }
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected seed") }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.state.collect {
                if (it.checkpoint.openMessageIds == listOf(a.id) && it.checkpoint.revision == 1L) {
                    assertEquals(listOf(a), it.messages)
                    repository.acceptFreeSticker(b)
                }
            }
        }
        repository.acceptFreeSticker(a)
        runCurrent()
        repository.append(narrative)
        repository.readFreeSticker(a.id, 50)
        repository.readFreeSticker(b.id, 51)
        val selected = mutableListOf(firstReply.content, secondReply.content)
        repository.commitFreeReaction(listOf(a.id, b.id), selected, "reaction", firstReply)
        selected.clear()
        repository.acceptFreeSticker(c)
        repository.readFreeSticker(c.id, 55)
        assertEquals(1, repository.state.value.checkpoint.activeReaction?.nextIndex)
        repository.publishNextFreeReply("reaction", 1, secondReply)
        assertNull(repository.state.value.checkpoint.activeReaction)
        assertEquals(listOf(c.id), repository.state.value.checkpoint.openMessageIds)
        assertEquals(HistoryStatus.SAVING, repository.state.value.status)
        assertTrue(store.disk.isEmpty())
        gate.complete(Unit)
        runCurrent()

        assertEquals(
            listOf(
                HistoryWrite.Append(a), HistoryWrite.Append(b), HistoryWrite.Append(narrative),
                HistoryWrite.Receipt("a", 50), HistoryWrite.Receipt("b", 51), HistoryWrite.Append(firstReply),
                HistoryWrite.Append(c), HistoryWrite.Receipt("c", 55), HistoryWrite.Append(secondReply)
            ),
            store.writes
        )
        assertEquals((1L..8L).toList(), store.freeWrites.map { it.after.revision })
        val commitment = store.freeWrites.map { it.step }.filterIsInstance<FreeChatStep.Commit>().single()
        assertEquals(listOf(firstReply.content, secondReply.content), commitment.response)
        assertEquals(FreeChatCheckpoint(8, listOf("c")), store.checkpoint)
        assertEquals(repository.state.value.messages, store.disk)
        assertEquals(HistoryStatus.SAVED, repository.state.value.status)
    }

    @Test
    fun repeatedFailureBeforeAndAfterCommitNeverLetsLaterWritesOvertakeTheHead() = runTest {
        val store = RecordingChatHistoryStore(emptyList())
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected seed") }
        store.beforeWrite = { throw IOException("before commit") }
        repository.acceptFreeSticker(a)
        repository.readFreeSticker(a.id, 60)
        repository.commitFreeReaction(listOf(a.id), listOf(firstReply.content), null, firstReply)
        runCurrent()
        assertEquals(HistoryStatus.WRITE_ERROR, repository.state.value.status)
        assertEquals(FreeChatCheckpoint(3), repository.state.value.checkpoint)
        assertEquals(0L, store.checkpoint.revision)
        assertTrue(store.disk.isEmpty())

        store.beforeWrite = {}
        store.afterWrite = { throw IOException("uncertain confirmation") }
        repository.retryWrites()
        runCurrent()
        assertEquals(FreeChatCheckpoint(1, listOf(a.id)), store.checkpoint)
        assertEquals(listOf(a), store.disk)
        assertEquals(HistoryStatus.WRITE_ERROR, repository.state.value.status)
        assertEquals(listOf(0L, 0L), store.freeWrites.map { it.before.revision })

        store.afterWrite = {}
        repository.retryWrites()
        runCurrent()
        assertEquals(listOf(0L, 0L, 0L, 1L, 2L), store.freeWrites.map { it.before.revision })
        assertEquals(listOf(a.copy(readAt = 60), firstReply), store.disk)
        assertEquals(FreeChatCheckpoint(3), store.checkpoint)
        assertEquals(HistoryStatus.SAVED, repository.state.value.status)
    }
}
