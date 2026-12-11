package com.euforia.jine.data.local

import com.euforia.jine.data.model.AME_PACK_ID
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.model.PCHAN_PACK_ID
import com.euforia.jine.data.repository.HistoryStorageException

internal fun Message.toEntity(): MessageEntity {
    validateMessage(this)
    val text = content as? MessageContent.Text
    val sticker = content as? MessageContent.Sticker
    return MessageEntity(
        id = id,
        sender = when (sender) {
            MessageSender.AME -> "AME"
            MessageSender.PCHAN -> "PCHAN"
        },
        contentType = when (content) {
            is MessageContent.Text -> "TEXT"
            is MessageContent.Sticker -> "STICKER"
        },
        textKey = text?.textKey,
        packId = sticker?.packId,
        stickerId = sticker?.stickerId,
        sentAt = sentAt,
        readAt = readAt
    )
}

internal fun MessageEntity.toMessage(): Message {
    if (sequence <= 0) throw HistoryStorageException("Invalid message sequence")
    val messageSender = when (sender) {
        "AME" -> MessageSender.AME
        "PCHAN" -> MessageSender.PCHAN
        else -> throw HistoryStorageException("Invalid message sender")
    }
    val content = when (contentType) {
        "TEXT" -> {
            if (textKey == null || packId != null || stickerId != null) {
                throw HistoryStorageException("Invalid text fields")
            }
            MessageContent.Text(textKey)
        }
        "STICKER" -> {
            if (textKey != null || packId == null || stickerId == null) {
                throw HistoryStorageException("Invalid sticker fields")
            }
            MessageContent.Sticker(packId, stickerId)
        }
        else -> throw HistoryStorageException("Invalid content type")
    }
    return Message(id, messageSender, content, sentAt, readAt).also(::validateMessage)
}

private fun validateMessage(message: Message) {
    if (message.id.isBlank()) throw HistoryStorageException("Empty message ID")
    if (message.readAt != null && (message.sender != MessageSender.PCHAN || message.readAt < message.sentAt)) {
        throw HistoryStorageException("Invalid read receipt")
    }
    when (val content = message.content) {
        is MessageContent.Text -> if (content.textKey.isBlank()) throw HistoryStorageException("Empty text key")
        is MessageContent.Sticker -> {
            val validPack = content.packId == PCHAN_PACK_ID ||
                (message.sender == MessageSender.AME && content.packId == AME_PACK_ID)
            if (!validPack || content.stickerId.isBlank()) throw HistoryStorageException("Invalid sticker reference")
        }
    }
}
