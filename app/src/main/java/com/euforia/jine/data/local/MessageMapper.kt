package com.euforia.jine.data.local

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.model.isValidFor
import com.euforia.jine.data.repository.HistoryStorageException

internal fun Message.toEntity(): MessageEntity {
    validateEnvelope(this)
    val columns = content.toColumns(sender)
    return MessageEntity(
        id = id,
        sender = when (sender) {
            MessageSender.AME -> "AME"
            MessageSender.PCHAN -> "PCHAN"
        },
        contentType = columns.type,
        textKey = columns.textKey,
        packId = columns.packId,
        stickerId = columns.stickerId,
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
    val content = ContentColumns(contentType, textKey, packId, stickerId).toContent(messageSender)
    return Message(id, messageSender, content, sentAt, readAt).also(::validateEnvelope)
}

internal data class ContentColumns(
    val type: String,
    val textKey: String? = null,
    val packId: String? = null,
    val stickerId: String? = null
)

internal fun MessageContent.toColumns(sender: MessageSender): ContentColumns {
    if (!isValidFor(sender)) throw HistoryStorageException("Invalid message content")
    return when (this) {
        is MessageContent.Text -> ContentColumns("TEXT", textKey = textKey)
        is MessageContent.Sticker -> ContentColumns("STICKER", packId = packId, stickerId = stickerId)
    }
}

internal fun ContentColumns.toContent(sender: MessageSender): MessageContent =
    when (type) {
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
    }.also { if (!it.isValidFor(sender)) throw HistoryStorageException("Invalid message content") }

private fun validateEnvelope(message: Message) {
    if (message.id.isBlank()) throw HistoryStorageException("Empty message ID")
    if (message.readAt != null && (message.sender != MessageSender.PCHAN || message.readAt < message.sentAt)) {
        throw HistoryStorageException("Invalid read receipt")
    }
}
