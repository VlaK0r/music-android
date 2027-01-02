package com.vlakor.music.data.network

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

data class QueuePageInfo(
    val limit: Int,
    val offset: Int,
    val total: Int,
    @SerializedName("has_more") val hasMore: Boolean = false
)

data class QueueSummaryDto(
    val id: String,
    val kind: String,
    val name: String? = null,
    @SerializedName("origin_device_id") val originDeviceId: String? = null,
    @SerializedName("origin_device_name") val originDeviceName: String? = null,
    val revision: Long,
    @SerializedName("item_count") val itemCount: Int,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)

data class QueueListResponse(
    val items: List<QueueSummaryDto>,
    val page: QueuePageInfo
)

data class QueueFileDto(
    val id: String,
    @SerializedName("file_name") val fileName: String,
    @SerializedName("file_size_bytes") val fileSizeBytes: Long,
    @SerializedName("container_format") val containerFormat: String? = null,
    @SerializedName("audio_codec") val audioCodec: String? = null,
    @SerializedName("duration_ms") val durationMs: Long? = null,
    @SerializedName("bitrate_bps") val bitrateBps: Long? = null,
    @SerializedName("sample_rate_hz") val sampleRateHz: Long? = null,
    val channels: Int? = null,
    @SerializedName("bits_per_sample") val bitsPerSample: Int? = null,
    @SerializedName("recording_id") val recordingId: String? = null,
    @SerializedName("release_track_id") val releaseTrackId: String? = null,
    @SerializedName("scan_status") val scanStatus: String,
    @SerializedName("stream_url") val streamUrl: String
)

data class QueueItemDto(
    val id: String,
    val position: Int,
    val file: QueueFileDto,
    @SerializedName("added_at") val addedAt: String? = null
)

data class QueueItemsResponse(
    val items: List<QueueItemDto>,
    val page: QueuePageInfo
)

data class QueuePlaybackStateDto(
    @SerializedName("queue_id") val queueId: String,
    @SerializedName("current_item_id") val currentItemId: String? = null,
    @SerializedName("position_ms") val positionMs: Long,
    @SerializedName("playback_status") val playbackStatus: String,
    @SerializedName("shuffle_enabled") val shuffleEnabled: Boolean,
    @SerializedName("repeat_mode") val repeatMode: String,
    val revision: Long,
    @SerializedName("updated_at") val updatedAt: String? = null
)

data class CurrentQueueResponse(
    val queue: QueueSummaryDto,
    @SerializedName("playback_state") val playbackState: QueuePlaybackStateDto
)

data class QueueCreateItemRequest(
    @SerializedName("file_id") val fileId: String
)

data class QueueCreateRequest(
    val items: List<QueueCreateItemRequest> = emptyList()
)

data class QueueAddItemRequest(
    @SerializedName("item_id") val itemId: String,
    @SerializedName("file_id") val fileId: String,
    val position: Int? = null
)

data class QueueSaveRequest(
    @SerializedName("queue_id") val queueId: String,
    val name: String
)

data class QueueActivateRequest(
    @SerializedName("queue_id") val queueId: String
)

data class QueuePlaybackStateRequest(
    @SerializedName("queue_id") val queueId: String,
    @SerializedName("current_item_id") val currentItemId: String?,
    @SerializedName("position_ms") val positionMs: Long,
    @SerializedName("playback_status") val playbackStatus: String,
    @SerializedName("shuffle_enabled") val shuffleEnabled: Boolean,
    @SerializedName("repeat_mode") val repeatMode: String,
    @SerializedName("expected_revision") val expectedRevision: Long
)

data class QueueConsumeRequest(
    @SerializedName("queue_id") val queueId: String,
    @SerializedName("item_id") val itemId: String,
    @SerializedName("next_item_id") val nextItemId: String = ""
)

interface QueueApi {
    @GET("api/v1/queue")
    suspend fun getCurrentQueue(
        @Header("Authorization") authorization: String
    ): Response<CurrentQueueResponse>

    @GET("api/v1/queues")
    suspend fun listQueues(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 200,
        @Query("offset") offset: Int = 0
    ): Response<QueueListResponse>

    @POST("api/v1/queues")
    suspend fun createQueue(
        @Header("Authorization") authorization: String,
        @Body request: QueueCreateRequest = QueueCreateRequest()
    ): Response<QueueSummaryDto>

    @GET("api/v1/queues/{queueId}")
    suspend fun getQueue(
        @Header("Authorization") authorization: String,
        @Path("queueId") queueId: String
    ): Response<QueueSummaryDto>

    @GET("api/v1/queues/{queueId}/items")
    suspend fun getQueueItems(
        @Header("Authorization") authorization: String,
        @Path("queueId") queueId: String,
        @Query("limit") limit: Int = 200,
        @Query("offset") offset: Int = 0
    ): Response<QueueItemsResponse>

    @POST("api/v1/queues/{queueId}/items")
    suspend fun addQueueItem(
        @Header("Authorization") authorization: String,
        @Header("If-Match") ifMatch: String,
        @Path("queueId") queueId: String,
        @Body request: QueueAddItemRequest
    ): Response<QueueItemDto>

    @DELETE("api/v1/queues/{queueId}/items/{itemId}")
    suspend fun removeQueueItem(
        @Header("Authorization") authorization: String,
        @Header("If-Match") ifMatch: String,
        @Path("queueId") queueId: String,
        @Path("itemId") itemId: String
    ): Response<Unit>

    @POST("api/v1/queue/save")
    suspend fun saveQueue(
        @Header("Authorization") authorization: String,
        @Header("If-Match") ifMatch: String,
        @Body request: QueueSaveRequest
    ): Response<QueueSummaryDto>

    @PUT("api/v1/queue/activate")
    suspend fun activateQueue(
        @Header("Authorization") authorization: String,
        @Body request: QueueActivateRequest
    ): Response<CurrentQueueResponse>

    @GET("api/v1/queues/{queueId}/state")
    suspend fun getQueueState(
        @Header("Authorization") authorization: String,
        @Path("queueId") queueId: String
    ): Response<QueuePlaybackStateDto>

    @PUT("api/v1/queue/state")
    suspend fun updateQueueState(
        @Header("Authorization") authorization: String,
        @Body request: QueuePlaybackStateRequest
    ): Response<QueuePlaybackStateDto>

    @POST("api/v1/queue/consume")
    suspend fun consumeQueueItem(
        @Header("Authorization") authorization: String,
        @Header("If-Match") ifMatch: String,
        @Body request: QueueConsumeRequest
    ): Response<CurrentQueueResponse>
}
