package com.vlakor.music.data.queue

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        QueueItemEntity::class,
        DeviceQueueStateEntity::class,
        PendingQueueOperationEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun queueDao(): QueueDao
}
