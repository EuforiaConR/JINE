package com.euforia.jine.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.euforia.jine.data.model.ActiveFreeReaction
import com.euforia.jine.data.model.FreeChatCheckpoint
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.repository.HistoryStorageException

@Entity(tableName = "free_chat_checkpoint")
internal data class FreeChatHeader(
    @PrimaryKey val id: Int = 1,
    val revision: Long = 0,
    @ColumnInfo(name = "reaction_id") val reactionId: String? = null,
    @ColumnInfo(name = "next_index") val nextIndex: Int? = null
)

@Entity(
    tableName = "free_chat_pending_sends",
    foreignKeys = [ForeignKey(entity = MessageEntity::class, parentColumns = ["id"], childColumns = ["message_id"])],
    indices = [Index(value = ["message_id"], unique = true)]
)
internal data class FreeChatPendingSend(
    @PrimaryKey val position: Int,
    @ColumnInfo(name = "message_id") val messageId: String
)

@Entity(tableName = "free_chat_reply_items")
internal data class FreeChatReplyItem(
    @PrimaryKey val position: Int,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "text_key") val textKey: String?,
    @ColumnInfo(name = "pack_id") val packId: String?,
    @ColumnInfo(name = "sticker_id") val stickerId: String?
)

internal fun FreeChatCheckpoint.toHeader() =
    FreeChatHeader(revision = revision, reactionId = activeReaction?.id, nextIndex = activeReaction?.nextIndex)

internal fun FreeChatCheckpoint.toPendingSends() =
    openMessageIds.mapIndexed(::FreeChatPendingSend)

internal fun FreeChatCheckpoint.toReplyItems(): List<FreeChatReplyItem> =
    activeReaction?.contents.orEmpty().mapIndexed { position, content ->
        val columns = content.toColumns(MessageSender.AME)
        FreeChatReplyItem(position, columns.type, columns.textKey, columns.packId, columns.stickerId)
    }

internal fun FreeChatHeader.toCheckpoint(
    pending: List<FreeChatPendingSend>,
    replies: List<FreeChatReplyItem>
): FreeChatCheckpoint {
    val ids = pending.map { it.messageId }
    if (id != 1 || revision < 0 || ids.any { it.isBlank() } || ids.toSet().size != ids.size ||
        pending.indices.any { pending[it].position != it } || replies.indices.any { replies[it].position != it } ||
        (revision == 0L && (pending.isNotEmpty() || reactionId != null))
    ) {
        throw HistoryStorageException("Invalid free chat checkpoint")
    }
    val reaction = if (reactionId == null && nextIndex == null && replies.isEmpty()) {
        null
    } else {
        if (reactionId.isNullOrBlank() || nextIndex == null || nextIndex !in 1 until replies.size) {
            throw HistoryStorageException("Invalid active free reaction")
        }
        ActiveFreeReaction(
            reactionId,
            replies.map { ContentColumns(it.contentType, it.textKey, it.packId, it.stickerId).toContent(MessageSender.AME) },
            nextIndex
        )
    }
    return FreeChatCheckpoint(revision, ids, reaction)
}
