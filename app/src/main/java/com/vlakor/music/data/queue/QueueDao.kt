package com.vlakor.music.data.queue

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items WHERE queueId = :queueId ORDER BY position ASC")
    fun observeItems(queueId: String): Flow<List<QueueItemEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItem(item: QueueItemEntity)

    @Query("DELETE FROM queue_items WHERE queueId = :queueId AND itemId = :itemId")
    suspend fun deleteItem(queueId: String, itemId: String)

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
}
