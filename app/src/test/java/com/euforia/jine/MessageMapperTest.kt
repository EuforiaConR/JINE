package com.euforia.jine

import com.euforia.jine.data.local.toEntity
import com.euforia.jine.data.local.toMessage
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.MessageSender.AME
import com.euforia.jine.data.model.MessageSender.PCHAN
import com.euforia.jine.data.repository.HistoryStorageException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MessageMapperTest {
    @Test
    fun allValidContentsAndReceiptsRoundTripWithoutResolvingAssets() {
        val history = listOf(
            Message("same-time-later", AME, Text(" missing.translation "), 99),
            Message("same-time-earlier", PCHAN, Text("choice.text"), 99, 105),
            Message("backward-clock", AME, Sticker("ame", "removed_from_assets"), -2),
            Message("shared", AME, Sticker("pchan", "removed_from_assets"), -2),
            Message("outgoing", PCHAN, Sticker("pchan", "known"), -2),
            Message("received", PCHAN, Sticker("pchan", "known"), -10, -9)
        )
        assertEquals(history, history.mapIndexed { i, message -> message.toEntity().copy(sequence = i + 1L).toMessage() })
        assertEquals("PCHAN", history.last().toEntity().sender)
        assertEquals("STICKER", history.last().toEntity().contentType)
        assertEquals("TEXT", history.first().toEntity().contentType)
    }

    @Test
    fun damagedRowsAndInvalidDomainMessagesFailInsteadOfInventingContents() {
        val text = Message("text", AME, Text("key"), 1).toEntity().copy(sequence = 1)
        val sticker = Message("sticker", PCHAN, Sticker("pchan", "test"), 3, 4).toEntity().copy(sequence = 2)
        val damaged = listOf(
            text.copy(sequence = 0), text.copy(id = " "), text.copy(sender = "NPC"),
            text.copy(textKey = null), text.copy(textKey = " "), text.copy(packId = "ame"),
            text.copy(contentType = "IMAGE"), text.copy(readAt = 1),
            sticker.copy(textKey = "extra"), sticker.copy(stickerId = ""), sticker.copy(stickerId = null),
            sticker.copy(packId = "ame"), sticker.copy(packId = "other"), sticker.copy(readAt = 2)
        )
        for (row in damaged) assertThrows(HistoryStorageException::class.java) { row.toMessage() }
        assertThrows(HistoryStorageException::class.java) {
            Message("bad", PCHAN, Sticker("ame", "test"), 3).toEntity()
        }
    }
}
