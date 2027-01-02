package com.vlakor.music.data.queue

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        QueueEntity::class,
        QueueItemEntity::class,
        DeviceQueueStateEntity::class,
        PendingQueueOperationEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun queueDao(): QueueDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS playback_queues (queueId TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, name TEXT, revision INTEGER NOT NULL, itemCount INTEGER NOT NULL, isActive INTEGER NOT NULL, updatedAt TEXT)")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN fileName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN displayTitle TEXT")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN streamUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN durationMs INTEGER")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN containerFormat TEXT")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN audioCodec TEXT")
                db.execSQL("ALTER TABLE queue_items ADD COLUMN scanStatus TEXT NOT NULL DEFAULT 'indexed'")
                db.execSQL("ALTER TABLE device_queue_states ADD COLUMN shuffleOrderJson TEXT")
            }
        }

        @Volatile
        private var instance: MusicDatabase? = null

        fun getInstance(context: Context): MusicDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MusicDatabase::class.java,
                    "music-queue.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
