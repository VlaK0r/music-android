package com.vlakor.music

import com.google.gson.Gson
import com.vlakor.music.data.network.CurrentQueueResponse
import com.vlakor.music.data.network.QueueAddItemRequest
import com.vlakor.music.data.network.QueueConsumeRequest
import com.vlakor.music.data.network.QueueItemsResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueApiModelTest {
    private val gson = Gson()

    @Test
    fun parsesCurrentQueueAndDevicePlaybackState() {
        val json = """
            {
              "queue": {
                "id": "queue-1",
                "kind": "saved",
                "name": "Evening",
                "origin_device_id": "device-1",
                "origin_device_name": "Android",
                "revision": 7,
                "item_count": 1,
                "created_at": "2027-01-02T12:00:00Z",
                "updated_at": "2027-01-02T13:00:00Z"
              },
              "playback_state": {
                "queue_id": "queue-1",
                "current_item_id": "occurrence-1",
                "position_ms": 12500,
                "playback_status": "playing",
                "shuffle_enabled": true,
                "repeat_mode": "all",
                "revision": 3,
                "updated_at": "2027-01-02T13:00:00Z"
              }
            }
        """.trimIndent()

        val result = gson.fromJson(json, CurrentQueueResponse::class.java)
        assertEquals("queue-1", result.queue.id)
        assertEquals("Evening", result.queue.name)
        assertEquals(7L, result.queue.revision)
        assertEquals("occurrence-1", result.playbackState.currentItemId)
        assertEquals(12500L, result.playbackState.positionMs)
        assertTrue(result.playbackState.shuffleEnabled)
        assertEquals("all", result.playbackState.repeatMode)
    }

    @Test
    fun parsesQueueOccurrencesWithoutCollapsingDuplicateFiles() {
        val json = """
            {
              "items": [
                {
                  "id": "occurrence-a",
                  "position": 0,
                  "file": {
                    "id": "file-1",
                    "file_name": "track.flac",
                    "file_size_bytes": 1000,
                    "container_format": "flac",
                    "audio_codec": "flac",
                    "duration_ms": 120000,
                    "bitrate_bps": 800000,
                    "sample_rate_hz": 96000,
                    "channels": 2,
                    "bits_per_sample": 24,
                    "recording_id": null,
                    "release_track_id": null,
                    "scan_status": "indexed",
                    "stream_url": "/api/v1/files/file-1/stream"
                  },
                  "added_at": "2027-01-02T12:00:00Z"
                },
                {
                  "id": "occurrence-b",
                  "position": 1,
                  "file": {
                    "id": "file-1",
                    "file_name": "track.flac",
                    "file_size_bytes": 1000,
                    "container_format": "flac",
                    "audio_codec": "flac",
                    "duration_ms": 120000,
                    "bitrate_bps": 800000,
                    "sample_rate_hz": 96000,
                    "channels": 2,
                    "bits_per_sample": 24,
                    "recording_id": null,
                    "release_track_id": null,
                    "scan_status": "indexed",
                    "stream_url": "/api/v1/files/file-1/stream"
                  },
                  "added_at": "2027-01-02T12:01:00Z"
                }
              ],
              "page": { "limit": 200, "offset": 0, "total": 2, "has_more": false }
            }
        """.trimIndent()

        val result = gson.fromJson(json, QueueItemsResponse::class.java)
        assertEquals(2, result.items.size)
        assertEquals("file-1", result.items[0].file.id)
        assertEquals("file-1", result.items[1].file.id)
        assertEquals("occurrence-a", result.items[0].id)
        assertEquals("occurrence-b", result.items[1].id)
        assertEquals(96000L, result.items[0].file.sampleRateHz)
        assertEquals("/api/v1/files/file-1/stream", result.items[0].file.streamUrl)
        assertFalse(result.page.hasMore)
    }

    @Test
    fun serializesStableItemAndConsumeIdentifiersUsingServerFieldNames() {
        val addJson = gson.toJson(QueueAddItemRequest("occurrence-1", "file-1"))
        assertTrue(addJson.contains("\"item_id\":\"occurrence-1\""))
        assertTrue(addJson.contains("\"file_id\":\"file-1\""))
        assertFalse(addJson.contains("\"position\""))

        val consumeJson = gson.toJson(QueueConsumeRequest("queue-1", "occurrence-1", "occurrence-2"))
        assertTrue(consumeJson.contains("\"queue_id\":\"queue-1\""))
        assertTrue(consumeJson.contains("\"item_id\":\"occurrence-1\""))
        assertTrue(consumeJson.contains("\"next_item_id\":\"occurrence-2\""))
    }
}
