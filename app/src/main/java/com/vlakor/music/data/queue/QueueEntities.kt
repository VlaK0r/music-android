package com.vlakor.music.data.queue

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A queue occurrence; duplicate audio files are allowed by distinct itemId values. */
@Entity(
    tableName = "queue_items",
    primaryKeys = ["queueId", "itemId"],
    indices = [Index(value = ["queueId", "position"], unique = true)]
)
data class QueueItemEntity(
    val queueId: String,
    val itemId: String,
    val audioFileId: String,
    val position: Long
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
    val serverRevision: Long
)

@Entity(tableName = "pending_queue_operations")
data class PendingQueueOperationEntity(
    @PrimaryKey val operationId: String,
    val queueId: String,
    val operationType: String,
    val payloadJson: String,
    val createdAtEpochMs: Long
)
