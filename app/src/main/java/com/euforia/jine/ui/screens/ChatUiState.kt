package com.euforia.jine.ui.screens

import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.repository.HistoryStatus

internal enum class CommunicationState {
    AVAILABLE,
    READING,
    RESPONDING
}

internal data class ChatUiState(
    val messages: List<Message>,
    val communicationState: CommunicationState = CommunicationState.AVAILABLE,
    val inputMode: ChatInputMode = ChatInputMode.Stickers,
    val historyStatus: HistoryStatus = HistoryStatus.SAVED
) {
    val canSendSticker: Boolean
        get() = historyStatus.isReady && inputMode == ChatInputMode.Stickers
}

internal fun initialMessages(sentAt: Long): List<Message> {
    return listOf("greeting", "question", "long_message").map { name ->
        Message(
            id = "preview_$name",
            sender = MessageSender.AME,
            content = MessageContent.Text("dialogue.preview.$name"),
            sentAt = sentAt
        )
    }
}
