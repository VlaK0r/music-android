package com.vlakor.music.data.queue

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {
    @Query("SELECT * FROM playback_queues ORDER BY updatedAt DESC, queueId ASC")
    fun observeQueues(): Flow<List<QueueEntity>>

    @Query("SELECT * FROM playback_queues WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveQueue(): QueueEntity?

    @Query("SELECT * FROM playback_queues WHERE queueId = :queueId LIMIT 1")
    suspend fun getQueue(queueId: String): QueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putQueue(queue: QueueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putQueues(queues: List<QueueEntity>)

    @Query("UPDATE playback_queues SET isActive = 0")
    suspend fun clearActiveQueue()

    @Query("UPDATE playback_queues SET isActive = 1 WHERE queueId = :queueId")
    suspend fun setActiveQueue(queueId: String)

    @Query("SELECT * FROM queue_items WHERE queueId = :queueId ORDER BY position ASC")
    fun observeItems(queueId: String): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE queueId = :queueId ORDER BY position ASC")
    suspend fun getItems(queueId: String): List<QueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: QueueItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items WHERE queueId = :queueId")
    suspend fun clearItems(queueId: String)

    @Query("DELETE FROM queue_items WHERE queueId = :queueId AND itemId = :itemId")
    suspend fun deleteItem(queueId: String, itemId: String)

    @Transaction
    suspend fun replaceQueueSnapshot(queue: QueueEntity, items: List<QueueItemEntity>) {
        putQueue(queue)
        clearItems(queue.queueId)
        if (items.isNotEmpty()) insertItems(items)
    }

    @Transaction
    suspend fun addLocalItemAndOperation(
        item: QueueItemEntity,
        operation: PendingQueueOperationEntity
    ) {
        insertItem(item)
        enqueueOperation(operation)
    }

    @Transaction
    suspend fun removeLocalItemAndOperation(
        queueId: String,
        itemId: String,
        operation: PendingQueueOperationEntity
    ) {
        deleteItem(queueId, itemId)
        enqueueOperation(operation)
    }

    @Query("SELECT * FROM device_queue_states WHERE deviceId = :deviceId AND queueId = :queueId")
    suspend fun getDeviceState(deviceId: String, queueId: String): DeviceQueueStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDeviceState(state: DeviceQueueStateEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun enqueueOperation(operation: PendingQueueOperationEntity)

    @Query("SELECT * FROM pending_queue_operations ORDER BY createdAtEpochMs ASC")
    suspend fun pendingOperations(): List<PendingQueueOperationEntity>

    @Query("DELETE FROM pending_queue_operations WHERE operationId = :operationId")
    suspend fun acknowledgeOperation(operationId: String)

    @Query("DELETE FROM pending_queue_operations WHERE queueId = :queueId AND operationType = :operationType")
    suspend fun clearPendingOperations(queueId: String, operationType: String)
}
