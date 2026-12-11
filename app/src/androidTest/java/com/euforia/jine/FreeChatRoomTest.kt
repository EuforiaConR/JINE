package com.euforia.jine

import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.euforia.jine.data.local.FreeChatHeader
import com.euforia.jine.data.local.HistoryMetadataEntity
import com.euforia.jine.data.local.PchanDatabase
import com.euforia.jine.data.local.toEntity
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.MessageSender.AME
import com.euforia.jine.data.model.MessageSender.PCHAN
import com.euforia.jine.data.repository.FreeChatStep
import com.euforia.jine.data.repository.FreeChatWrite
import com.euforia.jine.data.repository.HistorySnapshot
import com.euforia.jine.data.repository.HistoryStorageException
import com.euforia.jine.data.repository.RoomChatHistoryStore
import com.euforia.jine.data.repository.advance
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FreeChatRoomTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    @get:Rule val temp = TemporaryFolder(context.cacheDir)
    private val love = Message("original-love", PCHAN, Sticker("pchan", "love"), 30)
    private val ok = Message("later-ok", PCHAN, Sticker("pchan", "ok"), 20)
    private val first = Message("first", AME, Text("dialogue.demo.reply.love.01"), 50)
    private val second = Message("second", AME, Sticker("pchan", "love"), 60)

    @Test
    fun migrationPreservesAuthenticV1HistoryAndSequenceWithAnEmptyCheckpoint() = runBlocking {
        val file = File(temp.root, "old-history.db")
        val original = listOf(
            3L to Message("old-text", AME, Text("old.key"), 110),
            7L to Message("old-choice", PCHAN, Text("choice.key"), 110, 122),
            15L to Message("old-ame", AME, Sticker("ame", "retired"), 15),
            17L to Message("old-shared", AME, Sticker("pchan", "love"), 14),
            21L to love
        )
        createV1(file, original, initialized = true)
        open(file).useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            assertEquals(HistorySnapshot(original.map { it.second }), store.load { error("Unexpected seed") })
            assertEquals(original.map { it.first }, db.historyDao().messages().map { it.sequence })
            assertEquals(listOf(HistoryMetadataEntity()), db.historyDao().metadata())
            assertEquals(listOf(FreeChatHeader()), db.freeChatDao().headers())
            store.append(second)
            assertEquals(22L, db.historyDao().message(second.id)?.sequence)
        }
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            connection.prepare("PRAGMA user_version").use {
                assertTrue(it.step())
                assertEquals(2L, it.getLong(0))
            }
        }
    }

    @Test
    fun migrationDistinguishesEmptyInitializedV1FromAFirstOpen() = runBlocking {
        for (initialized in listOf(true, false)) {
            val file = File(temp.root, "empty-$initialized.db")
            createV1(file, emptyList(), initialized)
            open(file).useHistoryDatabase { db ->
                val store = RoomChatHistoryStore(db)
                val expected = if (initialized) emptyList() else listOf(first)
                assertEquals(HistorySnapshot(expected), store.load {
                    check(!initialized) { "Unexpected seed" }
                    listOf(first)
                })
                assertEquals(listOf(FreeChatHeader()), db.freeChatDao().headers())
                assertEquals(listOf(HistoryMetadataEntity()), db.historyDao().metadata())
            }
            open(file).useHistoryDatabase { db ->
                assertEquals(if (initialized) emptyList() else listOf(first), RoomChatHistoryStore(db).load { error("Unexpected seed") }.messages)
            }
        }
    }

    @Test
    fun reopenedRoomContinuesCommittedLoveThenItsNextBatchAndRetriesDoNotDuplicate() = runBlocking {
        val file = File(temp.root, "free-history.db")
        var snapshot = HistorySnapshot(emptyList())
        val nextReply = Message("ok-reply", AME, Text("dialogue.demo.reply.ok.01"), 100)
        lateinit var oldWrite: FreeChatWrite
        open(file).useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            assertEquals(snapshot, store.load { emptyList() })
            suspend fun apply(step: FreeChatStep) {
                val write = snapshot.writeFor(step)
                store.writeFree(write)
                store.writeFree(write)
                snapshot = store.load { error("Unexpected seed") }
                assertEquals(write.after, snapshot.checkpoint)
                oldWrite = write
            }
            apply(FreeChatStep.Accept(love))
            apply(FreeChatStep.Read(love.id, 40))
            apply(FreeChatStep.Commit(listOf(love.id), listOf(first.content, second.content), "love-reaction", first))
            apply(FreeChatStep.Accept(ok))
            apply(FreeChatStep.Read(ok.id, 45))
        }
        open(file).useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            assertEquals(snapshot, store.load { error("Unexpected seed") })
            assertEquals(listOf(ok.id), snapshot.checkpoint.openMessageIds)
            assertEquals(1, snapshot.checkpoint.activeReaction?.nextIndex)
            val missing = snapshot.writeFor(FreeChatStep.Reply("love-reaction", 1, second))
            store.writeFree(missing)
            store.writeFree(missing)
            val activeClosed = store.load { error("Unexpected seed") }
            assertNull(activeClosed.checkpoint.activeReaction)
            assertEquals(listOf(ok.id), activeClosed.checkpoint.openMessageIds)
            val next = activeClosed.writeFor(FreeChatStep.Commit(listOf(ok.id), listOf(nextReply.content), null, nextReply))
            store.writeFree(next)
            expectStorageFailure { store.writeFree(oldWrite) }
            expectStorageFailure { store.writeFree(next.copy(step = (next.step as FreeChatStep.Commit).copy(firstReply = nextReply.copy(sentAt = 999)))) }
            snapshot = store.load { error("Unexpected seed") }
        }
        open(file).useHistoryDatabase { db ->
            val loaded = RoomChatHistoryStore(db).load { error("Unexpected seed") }
            assertEquals(snapshot, loaded)
            assertEquals(listOf(love.copy(readAt = 40), first, ok.copy(readAt = 45), second, nextReply), loaded.messages)
            assertEquals(FreeChatCheckpoint(7), loaded.checkpoint)
        }
    }

    @Test
    fun constraintFailureAfterMessageInsertionRollsBackBothMessageAndCheckpoint() = runBlocking {
        val file = File(temp.root, "free-rollback.db")
        val original = HistorySnapshot(listOf(first))
        open(file).useHistoryDatabase { db -> RoomChatHistoryStore(db).load { original.messages } }
        BundledSQLiteDriver().open(file.absolutePath).use {
            it.execSQL(
                "CREATE TRIGGER reject_pending BEFORE INSERT ON free_chat_pending_sends " +
                    "BEGIN SELECT RAISE(ABORT, 'fixture rejects pending id'); END"
            )
        }
        val write = original.writeFor(FreeChatStep.Accept(love))
        open(file).useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            expectStorageFailure { store.writeFree(write) }
            assertEquals(original, store.load { error("Unexpected seed") })
            assertNull(db.historyDao().message(love.id))
        }
        BundledSQLiteDriver().open(file.absolutePath).use { it.execSQL("DROP TRIGGER reject_pending") }
        open(file).useHistoryDatabase { db ->
            val store = RoomChatHistoryStore(db)
            store.writeFree(write)
            assertEquals(HistorySnapshot(listOf(first, love), write.after), store.load { error("Unexpected seed") })
        }
    }

    @Test
    fun malformedCheckpointsFailWithoutChangingTheStoredHistory() = runBlocking {
        val mutations = listOf(
            "DELETE FROM free_chat_checkpoint",
            "UPDATE free_chat_checkpoint SET revision = -1",
            "UPDATE free_chat_checkpoint SET reaction_id = 'no-items', next_index = 1",
            "UPDATE free_chat_checkpoint SET revision = 1; INSERT INTO free_chat_pending_sends VALUES (1, 'original-love')",
            "UPDATE free_chat_checkpoint SET revision = 1; INSERT INTO free_chat_pending_sends VALUES (0, 'absent')",
            "UPDATE free_chat_checkpoint SET revision = 1; INSERT INTO free_chat_pending_sends VALUES (0, 'first')",
            "UPDATE free_chat_checkpoint SET revision = 1; INSERT INTO free_chat_pending_sends VALUES (0, 'choice')",
            "UPDATE free_chat_checkpoint SET revision = 1; INSERT INTO free_chat_pending_sends VALUES (0, 'later-ok'); INSERT INTO free_chat_pending_sends VALUES (1, 'original-love')",
            "UPDATE free_chat_checkpoint SET revision = 3, reaction_id = 'r', next_index = 0; INSERT INTO free_chat_reply_items VALUES (0, 'TEXT', 'first', NULL, NULL); INSERT INTO free_chat_reply_items VALUES (1, 'TEXT', 'last', NULL, NULL)",
            "UPDATE free_chat_checkpoint SET revision = 3, reaction_id = 'r', next_index = 1; INSERT INTO free_chat_reply_items VALUES (0, 'TEXT', 'first', NULL, NULL); INSERT INTO free_chat_reply_items VALUES (1, 'STICKER', NULL, 'other-pack', 'bad')",
            "UPDATE free_chat_checkpoint SET revision = 3, reaction_id = 'r', next_index = 1; INSERT INTO free_chat_reply_items VALUES (0, 'TEXT', 'first', NULL, NULL); INSERT INTO free_chat_reply_items VALUES (2, 'TEXT', 'third', NULL, NULL)"
        )
        val history = listOf(first, love, ok, Message("choice", PCHAN, Text("old-choice"), 22))
        for ((index, sql) in mutations.withIndex()) {
            val file = File(temp.root, "invalid-$index.db")
            open(file).useHistoryDatabase { db -> RoomChatHistoryStore(db).load { history } }
            BundledSQLiteDriver().open(file.absolutePath).use { connection ->
                connection.execSQL("PRAGMA foreign_keys = OFF")
                for (statement in sql.split("; ")) connection.execSQL(statement)
            }
            open(file).useHistoryDatabase { db ->
                expectStorageFailure { RoomChatHistoryStore(db).load { error("Unexpected seed") } }
                assertEquals(history.map { it.id }, db.historyDao().messages().map { it.id })
            }
        }
    }

    private fun HistorySnapshot.writeFor(step: FreeChatStep): FreeChatWrite {
        val open = checkpoint.openMessageIds.toSet()
        return FreeChatWrite(checkpoint, step.advance(checkpoint, messages.filter { it.id in open }), step)
    }

    private fun open(file: File) = PchanDatabase.open(context, file.absolutePath)

    private fun createV1(file: File, messages: List<Pair<Long, Message>>, initialized: Boolean) {
        val schema = instrumentation.context.assets.open("com.euforia.jine.data.local.PchanDatabase/1.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        BundledSQLiteDriver().open(file.absolutePath).use { connection ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                connection.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: JSONArray()
                for (i in 0 until indices.length()) {
                    connection.execSQL(indices.getJSONObject(i).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            val metadata = schema.getJSONArray("setupQueries")
            for (i in 0 until metadata.length()) connection.execSQL(metadata.getString(i))
            if (initialized) connection.execSQL("INSERT INTO history_metadata VALUES (1, 1)")
            for ((sequence, message) in messages) {
                val row = message.toEntity()
                connection.prepare("INSERT INTO messages VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)").use { insert ->
                    insert.bindLong(1, sequence)
                    insert.bindText(2, row.id)
                    insert.bindText(3, row.sender)
                    insert.bindText(4, row.contentType)
                    insert.bindOptional(5, row.textKey)
                    insert.bindOptional(6, row.packId)
                    insert.bindOptional(7, row.stickerId)
                    insert.bindLong(8, row.sentAt)
                    val readAt = row.readAt
                    if (readAt == null) insert.bindNull(9) else insert.bindLong(9, readAt)
                    insert.step()
                }
            }
            connection.execSQL("PRAGMA user_version = 1")
        }
    }

    private fun SQLiteStatement.bindOptional(index: Int, value: String?) {
        if (value == null) bindNull(index) else bindText(index, value)
    }

    private suspend fun expectStorageFailure(action: suspend () -> Unit) {
        try {
            action()
            error("Expected a history storage failure")
        } catch (_: HistoryStorageException) {
            // The caller checks the state that remains on disk.
        }
    }
}
