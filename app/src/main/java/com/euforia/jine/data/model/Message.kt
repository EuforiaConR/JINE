package com.euforia.jine.data.model

enum class MessageSender {
    AME,
    PCHAN
}

sealed interface MessageContent {
    data class Text(val textKey: String) : MessageContent

    data class Sticker(
        val packId: String,
        val stickerId: String
    ) : MessageContent
}

internal fun MessageContent.isValidFor(sender: MessageSender): Boolean = when (this) {
    is MessageContent.Text -> textKey.isNotBlank()
    is MessageContent.Sticker -> stickerId.isNotBlank() &&
        (packId == PCHAN_PACK_ID || (sender == MessageSender.AME && packId == AME_PACK_ID))
}

data class Message(
    val id: String,
    val sender: MessageSender,
    val content: MessageContent,
    val sentAt: Long,
    val readAt: Long? = null
) {
    val isRead: Boolean
        get() = readAt != null
}
