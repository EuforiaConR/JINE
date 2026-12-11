package com.euforia.jine.data.model

internal data class FreeChatCheckpoint(
    val revision: Long = 0,
    val openMessageIds: List<String> = emptyList(),
    val activeReaction: ActiveFreeReaction? = null
)

internal data class ActiveFreeReaction(
    val id: String,
    val contents: List<MessageContent>,
    val nextIndex: Int
)
