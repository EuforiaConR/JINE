package com.euforia.jine.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "messages", indices = [Index(value = ["id"], unique = true)])
internal data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val id: String,
    val sender: String,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "text_key") val textKey: String?,
    @ColumnInfo(name = "pack_id") val packId: String?,
    @ColumnInfo(name = "sticker_id") val stickerId: String?,
    @ColumnInfo(name = "sent_at") val sentAt: Long,
    @ColumnInfo(name = "read_at") val readAt: Long?
)

@Entity(tableName = "history_metadata")
internal data class HistoryMetadataEntity(
    @PrimaryKey val id: Int = 1,
    val initialized: Boolean = true
)
