package com.euforia.jine.data.repository

import android.content.Context
import android.util.Log
import com.euforia.jine.data.model.Sticker
import com.euforia.jine.data.model.StickerCatalogs
import com.euforia.jine.data.model.StickerPack

internal fun loadStickerCatalogs(context: Context): StickerCatalogs =
    loadStickerCatalogs { pack -> StickerRepository.load(context, pack) }

internal fun loadStickerCatalogs(load: (StickerPack) -> List<Sticker>): StickerCatalogs {
    fun tryLoad(pack: StickerPack): List<Sticker>? = try {
        load(pack)
    } catch (error: StickerCatalogException) {
        Log.e("JineChat", "Could not load ${pack.id} stickers from ${pack.catalogPath}", error)
        null
    }

    return StickerCatalogs(pchan = tryLoad(StickerPack.PCHAN), ame = tryLoad(StickerPack.AME))
}
