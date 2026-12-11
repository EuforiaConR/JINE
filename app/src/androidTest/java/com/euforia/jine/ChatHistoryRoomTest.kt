package com.euforia.jine

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.euforia.jine.data.local.HistoryMetadataEntity
import com.euforia.jine.data.local.FreeChatHeader
import com.euforia.jine.data.local.PchanDatabase
import com.euforia.jine.data.local.toEntity
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.MessageSender.AME
import com.euforia.jine.data.model.MessageSender.PCHAN
import com.euforia.jine.data.repository.HistoryStorageException
import com.euforia.jine.data.repository.RoomChatHistoryStore
import com.euforia.jine.ui.screens.initialMessages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ChatHistoryRoomTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val temp = TemporaryFolder(context.cacheDir)
    private val file get() = File(temp.root, "history-test.db")
    private fun open() = PchanDatabase.open(context, file.absolutePath)
    private val welcome = initialMessages(77)

    @Test
    fun initializesOnceAndRollsBackBothTablesWhenAnInsertFails() = runBlocking {
        open().useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            expectStorageFailure { store.load { welcome + welcome.first() } }
            assertTrue(db.historyDao().messages().isEmpty())
            assertTrue(db.historyDao().metadata().isEmpty())
            assertEquals(welcome, store.load { welcome }.messages)
            assertEquals(listOf(HistoryMetadataEntity()), db.historyDao().metadata())
        }
        open().useHistoryDatabase { db ->
            assertEquals(welcome, RoomChatHistoryStore(db).load { error("Unexpected seed") }.messages)
        }
    }

    @Test
    fun initializedEmptyHistoryIsValidAndUnmarkedHistoryIsAnError() = runBlocking {
        open().useHistoryDatabase { db ->
            val dao = db.historyDao()
            dao.initialize(HistoryMetadataEntity())
            db.freeChatDao().insertHeader(FreeChatHeader())
            assertTrue(RoomChatHistoryStore(db).load { error("Unexpected seed") }.messages.isEmpty())
        }
        val other = File(temp.root, "unmarked.db")
        PchanDatabase.open(context, other.absolutePath).useHistoryDatabase { db ->
            db.historyDao().insert(listOf(welcome.first().toEntity()))
            expectStorageFailure { RoomChatHistoryStore(db).load { error("Unexpected seed") } }
            assertEquals(listOf(welcome.first().id), db.historyDao().messages().map { it.id })
        }
    }

    @Test
    fun closeAndReopenKeepsAllContentsInInsertionOrderAndPreservesFirstReceipt() = runBlocking {
        val entries = listOf(
            Message("z", PCHAN, Text("choice.test"), 100),
            Message("b", AME, Text("story.test"), 100),
            Message("y", AME, Sticker("ame", "asset_removed_later"), 20),
            Message("c", AME, Sticker("pchan", "love"), 20),
            Message("a", PCHAN, Sticker("pchan", "love"), 10)
        )
        val expected = welcome + entries.mapIndexed { index, message ->
            when (index) {
                0 -> message.copy(readAt = 102)
                4 -> message.copy(readAt = 15)
                else -> message
            }
        }
        open().useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            store.load { welcome }
            for (message in entries) store.append(message)
            store.markRead("z", 102)
            store.markRead("a", 15)
            val original = db.historyDao().messages()
            store.append(entries.first())
            store.markRead("z", 102)
            expectStorageFailure { store.markRead("z", 103) }
            expectStorageFailure { store.markRead("b", 103) }
            expectStorageFailure { store.markRead("missing", 103) }
            expectStorageFailure { store.append(entries.first().copy(content = Text("conflict"))) }
            assertEquals(original, db.historyDao().messages())
        }
        open().useHistoryDatabase { db ->
            assertEquals(expected, RoomChatHistoryStore(db).load { error("Unexpected seed") }.messages)
            assertEquals(expected.indices.map { it + 1L }, db.historyDao().messages().map { it.sequence })
        }
    }

    @Test
    fun invalidRowAndUnsupportedSchemaDoNotEraseHistory() = runBlocking {
        open().useHistoryDatabase { db ->
            RoomChatHistoryStore(db).load { welcome }
            db.historyDao().insert(listOf(welcome.first().copy(id = "bad").toEntity().copy(contentType = "IMAGE")))
            expectStorageFailure { RoomChatHistoryStore(db).load { error("Unexpected seed") } }
            assertEquals(welcome.map { it.id } + "bad", db.historyDao().messages().map { it.id })
        }
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            connection.prepare("PRAGMA user_version = 99").use { it.step() }
        }
        open().useHistoryDatabase { db ->
            expectStorageFailure { RoomChatHistoryStore(db).load { error("Unexpected seed") } }
        }
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            connection.prepare("SELECT COUNT(*) FROM messages").use {
                assertTrue(it.step())
                assertEquals(4L, it.getLong(0))
            }
        }
    }

    @Test
    fun corruptFileIsReportedAndLeftOnDisk() = runBlocking {
        val broken = "Invalid SQLite file".repeat(100).toByteArray()
        file.writeBytes(broken)
        open().useHistoryDatabase { db ->
            expectStorageFailure { RoomChatHistoryStore(db).load { error("Unexpected seed") } }
        }
        assertArrayEquals(broken, file.readBytes())
    }

    private suspend fun expectStorageFailure(action: suspend () -> Unit) {
        try {
            action()
            error("Expected a history storage failure")
        } catch (_: HistoryStorageException) {
            // Expected. Each caller also checks that the stored history survives.
        }
    }
}
