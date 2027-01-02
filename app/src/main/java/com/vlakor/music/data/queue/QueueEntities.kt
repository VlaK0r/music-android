package com.vlakor.music.data.queue

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playback_queues")
data class QueueEntity(
    @PrimaryKey val queueId: String,
    val kind: String,
    val name: String?,
    val revision: Long,
    val itemCount: Int,
    val isActive: Boolean,
    val updatedAt: String?
)

/** One occurrence in a shared queue. Duplicate files have different itemIds. */
@Entity(
    tableName = "queue_items",
    primaryKeys = ["queueId", "itemId"],
    indices = [Index(value = ["queueId", "position"], unique = true)]
)
data class QueueItemEntity(
    val queueId: String,
    val itemId: String,
    val audioFileId: String,
    val position: Long,
    val fileName: String = "",
    val displayTitle: String? = null,
    val streamUrl: String = "",
    val durationMs: Long? = null,
    val fileSizeBytes: Long = 0L,
    val containerFormat: String? = null,
    val audioCodec: String? = null,
    val scanStatus: String = "indexed"
)

@Entity(tableName = "device_queue_states", primaryKeys = ["deviceId", "queueId"])
data class DeviceQueueStateEntity(
    val deviceId: String,
    val queueId: String,
    val currentItemId: String?,
    val positionMs: Long,
    val isPlaying: Boolean,
    val shuffleEnabled: Boolean,
    val repeatMode: String,
    val serverRevision: Long,
    val shuffleOrderJson: String? = null
)

@Entity(tableName = "pending_queue_operations")
data class PendingQueueOperationEntity(
    @PrimaryKey val operationId: String,
    val queueId: String,
    val operationType: String,
    val payloadJson: String,
    val createdAtEpochMs: Long
)
