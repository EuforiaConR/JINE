package com.euforia.jine

import android.content.Context
import com.euforia.jine.data.model.MessageContent
import com.euforia.jine.data.model.MessageSender
import com.euforia.jine.data.repository.loadStickerCatalogs

internal fun realReplyStickerValidator(context: Context): (MessageContent.Sticker) -> Boolean {
    val catalogs by lazy { loadStickerCatalogs(context.applicationContext) }
    return { catalogs.resolve(MessageSender.AME, it) != null }
}
