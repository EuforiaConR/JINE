package com.euforia.jine.ui.screens

import com.euforia.jine.data.model.AME_PACK_ID
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageContent.Sticker
import com.euforia.jine.data.model.MessageContent.Text
import com.euforia.jine.data.model.PCHAN_PACK_ID

internal const val GENERIC_DEMO_REPLY = "dialogue.demo.reply.generic.01"

internal fun demoReplies(batch: StickerBatch): List<MessageContent> = when (batch.type) {
    StickerBatchType.SINGLE -> singleStickerReplies(batch.stickerIds.single())
    StickerBatchType.REPEATED -> if (batch.stickerIds.first() == "love") {
        listOf(Text("dialogue.demo.batch.repeated.love.01"))
    } else {
        listOf(Text("dialogue.demo.batch.repeated.generic.01"))
    }
    StickerBatchType.MIXED -> listOf(Text("dialogue.demo.batch.mixed.01"))
    StickerBatchType.SPAM -> listOf(Text("dialogue.demo.batch.spam.01"))
}

private fun singleStickerReplies(stickerId: String): List<MessageContent> = when (stickerId) {
    "ok" -> listOf(Text("dialogue.demo.reply.ok.01"))
    "saikouka" -> listOf(Text("dialogue.demo.reply.saikouka.01"), Sticker(AME_PACK_ID, "kanzennakyuutai"))
    "pien" -> listOf(Text("dialogue.demo.reply.pien.01"))
    "waritodoudemoii" -> listOf(Sticker(AME_PACK_ID, "kiitenai"))
    "gomen" -> listOf(Text("dialogue.demo.reply.gomen.01"))
    "bujishibou" -> listOf(Text("dialogue.demo.reply.bujishibou.01"), Sticker(AME_PACK_ID, "aseru"))
    "love" -> listOf(Text("dialogue.demo.reply.love.01"), Sticker(PCHAN_PACK_ID, "love"))
    "sorena" -> listOf(Sticker(PCHAN_PACK_ID, "sorena"))
    else -> emptyList()
}
