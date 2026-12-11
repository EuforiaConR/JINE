package com.euforia.jine.data.repository

import com.euforia.jine.data.model.ActiveFreeReaction
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.model.Message
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.model.PCHAN_PACK_ID
import com.euforia.jine.data.model.isValidFor

internal sealed interface HistoryEffect {
    data class Append(val message: Message) : HistoryEffect
    data class Receipt(val id: String, val readAt: Long) : HistoryEffect
}

internal data class FreeChatWrite(
    val before: FreeChatCheckpoint,
    val after: FreeChatCheckpoint,
    val step: FreeChatStep
)

internal sealed interface FreeChatStep {
    val effect: HistoryEffect

    data class Accept(val message: Message) : FreeChatStep {
        override val effect = HistoryEffect.Append(message)
    }

    data class Read(val id: String, val readAt: Long) : FreeChatStep {
        override val effect = HistoryEffect.Receipt(id, readAt)
    }

    data class Commit(
        val batchIds: List<String>,
        val response: List<MessageContent>,
        val reactionId: String?,
        val firstReply: Message
    ) : FreeChatStep {
        override val effect = HistoryEffect.Append(firstReply)
    }

    data class Reply(val reactionId: String, val index: Int, val message: Message) : FreeChatStep {
        override val effect = HistoryEffect.Append(message)
    }
}

internal fun FreeChatStep.advance(
    before: FreeChatCheckpoint,
    openMessages: List<Message>
): FreeChatCheckpoint {
    validateOpenMessages(before, openMessages)
    if (before.revision == Long.MAX_VALUE) throw HistoryStorageException("Free chat revision exhausted")
    val next = before.copy(revision = before.revision + 1)
    return when (this) {
        is FreeChatStep.Accept -> {
            if (!message.isFreeSticker() || message.isRead || message.id in before.openMessageIds) {
                throw HistoryStorageException("Invalid free sticker admission")
            }
            next.copy(openMessageIds = before.openMessageIds + message.id)
        }
        is FreeChatStep.Read -> {
            val message = openMessages.firstOrNull { it.id == id }
            if (message == null || message.isRead || readAt < message.sentAt) {
                throw HistoryStorageException("Invalid free sticker receipt")
            }
            next
        }
        is FreeChatStep.Commit -> {
            if (batchIds.isEmpty() || batchIds != before.openMessageIds || before.activeReaction != null ||
                openMessages.any { !it.isRead } || !firstReply.matchesReply(response.firstOrNull()) ||
                response.any { !it.isValidFor(MessageSender.AME) }
            ) {
                throw HistoryStorageException("Free reaction does not match its prepared batch")
            }
            val reaction = if (response.size == 1) {
                if (reactionId != null) throw HistoryStorageException("Unexpected free reaction ID")
                null
            } else {
                if (reactionId.isNullOrBlank()) throw HistoryStorageException("Missing free reaction ID")
                ActiveFreeReaction(reactionId, response.toList(), nextIndex = 1)
            }
            next.copy(openMessageIds = emptyList(), activeReaction = reaction)
        }
        is FreeChatStep.Reply -> {
            val reaction = before.activeReaction
            if (reaction == null || reaction.id != reactionId || reaction.nextIndex != index ||
                !message.matchesReply(reaction.contents.getOrNull(index))
            ) {
                throw HistoryStorageException("Free reply does not match its reaction")
            }
            val following = if (index == reaction.contents.lastIndex) null else reaction.copy(nextIndex = index + 1)
            next.copy(activeReaction = following)
        }
    }
}

internal fun validateOpenMessages(checkpoint: FreeChatCheckpoint, messages: List<Message>) {
    if (messages.map { it.id } != checkpoint.openMessageIds || messages.any { !it.isFreeSticker() }) {
        throw HistoryStorageException("Invalid open free chat batch")
    }
}

private fun Message.isFreeSticker(): Boolean =
    id.isNotBlank() && sender == MessageSender.PCHAN && (content as? MessageContent.Sticker)?.packId == PCHAN_PACK_ID &&
        content.isValidFor(sender)

private fun Message.matchesReply(expected: MessageContent?): Boolean =
    sender == MessageSender.AME && !isRead && content == expected
