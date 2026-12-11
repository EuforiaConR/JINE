package com.euforia.jine

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.repository.ChatHistoryRepository
import com.euforia.jine.data.repository.HistoryState
import com.euforia.jine.data.repository.HistoryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ChatHistoryRepositoryTest {
    private val a = Message("a", MessageSender.PCHAN, MessageContent.Text("choice"), 100)
    private val b = Message("b", MessageSender.AME, MessageContent.Text("reply"), 100)
    private val c = Message("c", MessageSender.AME, MessageContent.Sticker("pchan", "love"), 90)
    private val receipt = HistoryWrite.Receipt(a.id, 150)

    @Test
    fun failedLoadStaysGatedAndRetryRestoresWithoutSeedingOrWriting() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = RecordingChatHistoryStore(listOf(a, b)).apply { beforeLoad = { gate.await() } }
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected welcome") }
        assertEquals(HistoryStatus.LOADING, repository.state.value.status)
        repository.retryRead()
        gate.completeExceptionally(IOException("Fixture failed"))
        runCurrent()
        assertEquals(HistoryState(status = HistoryStatus.READ_ERROR), repository.state.value)
        store.beforeLoad = {}
        repository.retryRead()
        runCurrent()
        assertEquals(HistoryState(listOf(a, b), HistoryStatus.SAVED), repository.state.value)
        assertEquals(2, store.reads)
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun fourIncrementalWritesStayOrderedWhileTheFirstIsBlocked() = runTest {
        val store = RecordingChatHistoryStore(emptyList())
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        store.beforeWrite = {
            if (it == HistoryWrite.Append(a)) first.await()
            if (it == HistoryWrite.Append(b)) second.await()
        }
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected welcome") }
        repository.append(a)
        runCurrent()
        repository.append(b)
        repository.markRead(a.id, receipt.readAt)
        repository.append(c)
        repository.markRead(a.id, 160)
        val visible = listOf(a.copy(readAt = 150), b, c)
        assertEquals(HistoryState(visible, HistoryStatus.SAVING), repository.state.value)
        assertEquals(emptyList<Message>(), store.disk)
        first.complete(Unit)
        runCurrent()
        assertEquals(listOf(a), store.disk)
        assertEquals(HistoryState(visible, HistoryStatus.SAVING), repository.state.value)
        second.complete(Unit)
        runCurrent()
        assertEquals(listOf(HistoryWrite.Append(a), HistoryWrite.Append(b), receipt, HistoryWrite.Append(c)), store.writes)
        assertEquals(visible, store.disk)
        assertEquals(HistoryState(visible, HistoryStatus.SAVED), repository.state.value)
    }

    @Test
    fun ambiguousFailureStaysAtTheHeadAndAnEngineChangeDoesNotCancelTheQueue() = runTest {
        val store = RecordingChatHistoryStore(emptyList())
        store.afterWrite = { if (it == HistoryWrite.Append(a)) throw IOException("Ambiguous confirmation") }
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected welcome") }
        val first = Any()
        val next = Any()
        assertTrue(repository.claimEngine(first))
        repository.append(a)
        repository.append(b)
        runCurrent()
        assertEquals(HistoryState(listOf(a, b), HistoryStatus.WRITE_ERROR), repository.state.value)
        assertEquals(listOf(a), store.disk)
        assertFalse(repository.claimEngine(next))
        repository.releaseEngine(first)
        assertTrue(repository.claimEngine(next))
        repository.markRead(a.id, receipt.readAt)
        repository.append(c)
        runCurrent()
        assertEquals(listOf(HistoryWrite.Append(a)), store.writes)
        store.afterWrite = {}
        repository.retryWrites()
        runCurrent()
        assertEquals(listOf(HistoryWrite.Append(a), HistoryWrite.Append(a), HistoryWrite.Append(b), receipt, HistoryWrite.Append(c)), store.writes)
        assertEquals(repository.state.value.messages, store.disk)
        assertEquals(HistoryStatus.SAVED, repository.state.value.status)
        assertEquals(1, store.reads)
    }

    @Test
    fun reentrantObserverCannotPutANewerMessageBeforeTheOlderOne() = runTest {
        val store = RecordingChatHistoryStore(emptyList())
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected welcome") }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.state.collect { if (it.messages == listOf(a)) repository.append(b) }
        }
        repository.append(a)
        runCurrent()
        assertEquals(listOf(HistoryWrite.Append(a), HistoryWrite.Append(b)), store.writes)
        assertEquals(HistoryState(listOf(a, b), HistoryStatus.SAVED), repository.state.value)
    }

    @Test
    fun cancellationDuringWriteDoesNotConfirmOrReportAFailure() = runTest {
        val store = RecordingChatHistoryStore(emptyList()).apply { beforeWrite = { awaitCancellation() } }
        val repository = ChatHistoryRepository(store, backgroundScope) { error("Unexpected welcome") }
        repository.append(a)
        runCurrent()
        backgroundScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        runCurrent()
        assertEquals(HistoryState(listOf(a), HistoryStatus.SAVING), repository.state.value)
        assertTrue(store.disk.isEmpty())
    }
}
