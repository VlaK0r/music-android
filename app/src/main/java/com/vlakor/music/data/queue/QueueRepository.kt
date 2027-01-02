package com.vlakor.music.data.queue

import android.content.Context
import com.google.gson.Gson
import com.vlakor.music.data.network.CurrentQueueResponse
import com.vlakor.music.data.network.QueueActivateRequest
import com.vlakor.music.data.network.QueueAddItemRequest
import com.vlakor.music.data.network.QueueApi
import com.vlakor.music.data.network.QueueApiFactory
import com.vlakor.music.data.network.QueueConsumeRequest
import com.vlakor.music.data.network.QueueCreateRequest
import com.vlakor.music.data.network.QueueFileDto
import com.vlakor.music.data.network.QueueItemDto
import com.vlakor.music.data.network.QueuePlaybackStateDto
import com.vlakor.music.data.network.QueuePlaybackStateRequest
import com.vlakor.music.data.network.QueueSaveRequest
import com.vlakor.music.data.network.QueueSummaryDto
import com.vlakor.music.data.network.CatalogueAudioFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response
import retrofit2.HttpException
import java.io.IOException
import java.util.UUID

data class QueueOverview(
    val activeQueue: QueueEntity?,
    val queues: List<QueueEntity>,
    val items: List<QueueItemEntity>,
    val playbackState: DeviceQueueStateEntity?,
    val isOfflineCopy: Boolean,
    val pendingOperations: Int
)

data class QueueMutationResult(
    val synchronized: Boolean,
    val message: String
)

private data class AddQueueOperationPayload(
    val itemId: String,
    val fileId: String,
    val position: Int? = null
)

private data class DeleteQueueOperationPayload(val itemId: String)
private data class ConsumeQueueOperationPayload(val itemId: String, val nextItemId: String)
private data class SaveQueueOperationPayload(val name: String)

private const val OP_ADD = "ADD_ITEM"
private const val OP_DELETE = "DELETE_ITEM"
private const val OP_CONSUME = "CONSUME_ITEM"
private const val OP_SAVE = "SAVE_QUEUE"
private const val OP_STATE = "PLAYBACK_STATE"

class QueueRepository(
    context: Context,
    serverUrl: String,
    accessToken: String,
    private val deviceId: String
) {
    private val database = MusicDatabase.getInstance(context)
    private val dao = database.queueDao()
    private val api: QueueApi = QueueApiFactory.create(serverUrl)
    private val authorization = "Bearer $accessToken"
    private val gson = Gson()
    private val syncMutex = Mutex()

    init {
        require(accessToken.isNotBlank()) { "A signed-in session is required for queue access." }
    }

    suspend fun loadOverview(): QueueOverview {
        return try {
            val current = requireBody(api.getCurrentQueue(authorization))
            val queueList = fetchAllQueues()
            dao.clearActiveQueue()
            dao.putQueues(queueList.map { it.toEntity(isActive = it.id == current.queue.id) })
            val active = current.queue.toEntity(isActive = true)
            val items = refreshQueueItems(current.queue.id, active)
            dao.setActiveQueue(active.queueId)
            current.playbackState.toEntity(deviceId, dao.getDeviceState(deviceId, active.queueId))
                .let { dao.putDeviceState(it) }

            flushPendingOperations()
            val latestActive = dao.getQueue(active.queueId) ?: active
            QueueOverview(
                activeQueue = latestActive,
                queues = dao.observeQueues().first(),
                items = dao.getItems(active.queueId),
                playbackState = dao.getDeviceState(deviceId, active.queueId),
                isOfflineCopy = false,
                pendingOperations = dao.pendingOperations().size
            )
        } catch (error: IOException) {
            localOverview(error)
        } catch (error: HttpException) {
            if (error.code() >= 500) localOverview(error) else throw error
        }
    }

    suspend fun refreshQueue(queueId: String): QueueOverview {
        val existing = dao.getQueue(queueId)
        val remote = requireBody(api.getQueue(authorization, queueId))
        val queue = remote.toEntity(existing?.isActive == true)
        val items = refreshQueueItems(queueId, queue)
        val state = requireBody(api.getQueueState(authorization, queueId))
        dao.putDeviceState(state.toEntity(deviceId, dao.getDeviceState(deviceId, queueId)))
        return QueueOverview(
            activeQueue = if (queue.isActive) queue else dao.getActiveQueue(),
            queues = dao.observeQueues().first(),
            items = items,
            playbackState = dao.getDeviceState(deviceId, queueId),
            isOfflineCopy = false,
            pendingOperations = dao.pendingOperations().size
        )
    }

    suspend fun createAutomaticQueue(): QueueOverview {
        requireBody(api.createQueue(authorization, QueueCreateRequest()))
        return loadCurrentWithoutFlush()
    }

    suspend fun activateQueue(queueId: String): QueueOverview {
        val response = requireBody(api.activateQueue(authorization, QueueActivateRequest(queueId)))
        val queue = response.queue.toEntity(isActive = true)
        val items = refreshQueueItems(queueId, queue)
        dao.clearActiveQueue()
        dao.setActiveQueue(queueId)
        response.playbackState.toEntity(deviceId, dao.getDeviceState(deviceId, queueId))
            .let { dao.putDeviceState(it) }
        refreshQueueList()
        return QueueOverview(
            activeQueue = dao.getQueue(queueId) ?: queue,
            queues = dao.observeQueues().first(),
            items = items,
            playbackState = dao.getDeviceState(deviceId, queueId),
            isOfflineCopy = false,
            pendingOperations = dao.pendingOperations().size
        )
    }

    suspend fun addFile(file: CatalogueAudioFile, displayTitle: String): QueueMutationResult {
        val queue = dao.getActiveQueue() ?: loadCurrentWithoutFlush().activeQueue
            ?: throw IOException("Не удалось определить активную очередь.")
        val currentItems = dao.getItems(queue.queueId)
        val itemId = UUID.randomUUID().toString()
        val item = QueueItemEntity(
            queueId = queue.queueId,
            itemId = itemId,
            audioFileId = file.id,
            position = (currentItems.maxOfOrNull { it.position } ?: -1L) + 1L,
            fileName = file.fileName,
            displayTitle = displayTitle.takeIf { it.isNotBlank() },
            streamUrl = file.streamUrl,
            durationMs = file.durationMs,
            fileSizeBytes = file.fileSizeBytes,
            containerFormat = file.containerFormat,
            audioCodec = file.audioCodec,
            scanStatus = file.scanStatus
        )
        val payload = AddQueueOperationPayload(itemId, file.id)
        val operation = PendingQueueOperationEntity(
            operationId = UUID.randomUUID().toString(),
            queueId = queue.queueId,
            operationType = OP_ADD,
            payloadJson = gson.toJson(payload),
            createdAtEpochMs = System.currentTimeMillis()
        )
        dao.addLocalItemAndOperation(item, operation)
        dao.putQueue(queue.copy(itemCount = queue.itemCount + 1))
        return try {
            flushPendingOperations()
            QueueMutationResult(true, "Композиция добавлена в очередь.")
        } catch (_: IOException) {
            QueueMutationResult(false, "Добавлено локально. Синхронизация продолжится при восстановлении соединения.")
        }
    }

    suspend fun removeItem(queueId: String, itemId: String): QueueMutationResult {
        val queue = dao.getQueue(queueId) ?: throw IOException("Очередь не найдена.")
        val previousItems = dao.getItems(queueId)
        val currentState = dao.getDeviceState(deviceId, queueId)
        val operation = PendingQueueOperationEntity(
            operationId = UUID.randomUUID().toString(),
            queueId = queueId,
            operationType = OP_DELETE,
            payloadJson = gson.toJson(DeleteQueueOperationPayload(itemId)),
            createdAtEpochMs = System.currentTimeMillis()
        )
        dao.removeLocalItemAndOperation(queueId, itemId, operation)
        dao.putQueue(queue.copy(itemCount = (queue.itemCount - 1).coerceAtLeast(0)))

        if (currentState?.currentItemId == itemId) {
            val remaining = previousItems.filterNot { it.itemId == itemId }
            val orderedRemaining = if (currentState.shuffleEnabled) {
                val shuffledIds = currentState.shuffleOrderJson?.let {
                    runCatching { gson.fromJson(it, Array<String>::class.java).toList() }.getOrNull()
                }.orEmpty()
                val byId = remaining.associateBy { it.itemId }
                shuffledIds.mapNotNull { byId[it] } + remaining.filterNot { it.itemId in shuffledIds }
            } else {
                remaining
            }
            val oldOrder = if (currentState.shuffleEnabled) {
                currentState.shuffleOrderJson?.let {
                    runCatching { gson.fromJson(it, Array<String>::class.java).toList() }.getOrNull()
                }.orEmpty()
            } else {
                previousItems.map { it.itemId }
            }
            val oldIndex = oldOrder.indexOf(itemId)
            val survivingOrder = orderedRemaining.map { it.itemId }
            val nextId = if (survivingOrder.isEmpty()) {
                null
            } else {
                val nextInOrder = oldOrder.drop((oldIndex + 1).coerceAtLeast(0))
                    .firstOrNull { it in survivingOrder }
                nextInOrder ?: if (currentState.repeatMode == "all") survivingOrder.first() else null
            }
            updatePlaybackState(
                queueId = queueId,
                currentItemId = nextId,
                positionMs = 0L,
                isPlaying = currentState.isPlaying && nextId != null,
                shuffleEnabled = currentState.shuffleEnabled,
                repeatMode = currentState.repeatMode,
                shuffleOrderJson = currentState.shuffleOrderJson
            )
        }

        return try {
            flushPendingOperations()
            QueueMutationResult(true, "Композиция удалена из очереди.")
        } catch (_: IOException) {
            QueueMutationResult(false, "Удалено локально. Изменение синхронизируется при восстановлении соединения.")
        }
    }


    suspend fun saveActiveQueue(name: String): QueueMutationResult {
        val queue = dao.getActiveQueue() ?: throw IOException("Активная очередь не найдена.")
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 200) {
            "Название очереди должно содержать от 1 до 200 символов."
        }
        val operation = PendingQueueOperationEntity(
            operationId = UUID.randomUUID().toString(),
            queueId = queue.queueId,
            operationType = OP_SAVE,
            payloadJson = gson.toJson(SaveQueueOperationPayload(trimmed)),
            createdAtEpochMs = System.currentTimeMillis()
        )
        dao.enqueueOperation(operation)
        dao.putQueue(queue.copy(kind = "saved", name = trimmed))
        return try {
            flushPendingOperations()
            QueueMutationResult(true, "Очередь сохранена под именем «$trimmed».")
        } catch (_: IOException) {
            QueueMutationResult(false, "Имя сохранено локально. Сервер получит его при восстановлении соединения.")
        }
    }

    suspend fun flushPendingOperations() = syncMutex.withLock {
        val operations = dao.pendingOperations()
        for (operation in operations) {
            when (operation.operationType) {
                OP_ADD -> syncAdd(operation)
                OP_DELETE -> syncDelete(operation)
                OP_CONSUME -> syncConsume(operation)
                OP_SAVE -> syncSave(operation)
                OP_STATE -> syncState(operation)
            }
        }
    }

    suspend fun updatePlaybackState(
        queueId: String,
        currentItemId: String?,
        positionMs: Long,
        isPlaying: Boolean,
        shuffleEnabled: Boolean,
        repeatMode: String,
        shuffleOrderJson: String? = null
    ) {
        require(deviceId.isNotBlank()) { "Устройство не зарегистрировано. Войдите в аккаунт снова." }
        val old = dao.getDeviceState(deviceId, queueId)
            ?: requireBody(api.getQueueState(authorization, queueId))
                .toEntity(deviceId, null)
        val desired = old.copy(
            currentItemId = currentItemId,
            positionMs = positionMs.coerceAtLeast(0L),
            isPlaying = isPlaying,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            shuffleOrderJson = shuffleOrderJson ?: old.shuffleOrderJson
        )
        dao.putDeviceState(desired)
        dao.clearPendingOperations(queueId, OP_STATE)
        dao.enqueueOperation(
            PendingQueueOperationEntity(
                operationId = UUID.randomUUID().toString(),
                queueId = queueId,
                operationType = OP_STATE,
                payloadJson = gson.toJson(desired.toRequest()),
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
        try {
            flushPendingOperations()
        } catch (_: IOException) {
            // The Room state and stable outbox operation remain authoritative locally.
        }
    }

    suspend fun playbackItems(queueId: String): List<QueueItemEntity> {
        val items = dao.getItems(queueId)
        val state = dao.getDeviceState(deviceId, queueId)
            ?: requireBody(api.getQueueState(authorization, queueId))
                .toEntity(deviceId, null)
        if (!state.shuffleEnabled) return items
        val order = state.shuffleOrderJson?.let {
            runCatching { gson.fromJson(it, Array<String>::class.java).toList() }.getOrNull()
        }.orEmpty()
        if (order.isEmpty()) return setShuffleEnabled(queueId, state.currentItemId, true)
        val byId = items.associateBy { it.itemId }
        val ordered = order.mapNotNull { byId[it] }
        val missing = items.filterNot { it.itemId in order }
        return ordered + missing
    }

    suspend fun setShuffleEnabled(
        queueId: String,
        currentItemId: String?,
        enabled: Boolean
    ): List<QueueItemEntity> {
        val items = dao.getItems(queueId)
        val current = dao.getDeviceState(deviceId, queueId)
            ?: requireBody(api.getQueueState(authorization, queueId))
                .toEntity(deviceId, null)
        val itemIds = items.map { it.itemId }
        val orderedIds = if (!enabled) {
            itemIds
        } else {
            val stored = current.shuffleOrderJson?.let {
                runCatching { gson.fromJson(it, Array<String>::class.java).toList() }.getOrNull()
            }.orEmpty()
            val valid = stored.filter { it in itemIds }.distinct().toMutableList()
            val missing = itemIds.filterNot { it in valid }.toMutableList()
            java.util.Collections.shuffle(missing)
            valid.addAll(missing)
            if (currentItemId != null && currentItemId in valid) {
                valid.remove(currentItemId)
                valid.add(0, currentItemId)
            }
            valid
        }
        updatePlaybackState(
            queueId = queueId,
            currentItemId = currentItemId,
            positionMs = current.positionMs,
            isPlaying = current.isPlaying,
            shuffleEnabled = enabled,
            repeatMode = current.repeatMode,
            shuffleOrderJson = gson.toJson(orderedIds)
        )
        val byId = items.associateBy { it.itemId }
        return orderedIds.mapNotNull { byId[it] }
    }

    suspend fun setRepeatMode(queueId: String, repeatMode: String) {
        require(repeatMode in setOf("off", "one", "all")) { "Неизвестный режим повтора." }
        val current = dao.getDeviceState(deviceId, queueId)
            ?: requireBody(api.getQueueState(authorization, queueId))
                .toEntity(deviceId, null)
        updatePlaybackState(
            queueId = queueId,
            currentItemId = current.currentItemId,
            positionMs = current.positionMs,
            isPlaying = current.isPlaying,
            shuffleEnabled = current.shuffleEnabled,
            repeatMode = repeatMode,
            shuffleOrderJson = current.shuffleOrderJson
        )
    }

    suspend fun consumeItem(
        queueId: String,
        itemId: String,
        nextItemId: String
    ): QueueOverview {
        val queue = dao.getQueue(queueId) ?: throw IOException("Очередь не найдена.")
        val currentState = dao.getDeviceState(deviceId, queueId)
        val operation = PendingQueueOperationEntity(
            operationId = UUID.randomUUID().toString(),
            queueId = queueId,
            operationType = OP_CONSUME,
            payloadJson = gson.toJson(ConsumeQueueOperationPayload(itemId, nextItemId)),
            createdAtEpochMs = System.currentTimeMillis()
        )
        dao.removeLocalItemAndOperation(queueId, itemId, operation)
        dao.putQueue(queue.copy(itemCount = (queue.itemCount - 1).coerceAtLeast(0)))
        if (currentState != null && currentState.currentItemId == itemId) {
            dao.putDeviceState(
                currentState.copy(
                    currentItemId = nextItemId.takeIf { it.isNotBlank() },
                    positionMs = 0L,
                    isPlaying = nextItemId.isNotBlank()
                )
            )
        }
        try {
            flushPendingOperations()
        } catch (_: IOException) {
            // The occurrence has been removed locally and the exact consume
            // request remains in the outbox for an idempotent retry.
        }
        val active = dao.getActiveQueue()
        return QueueOverview(
            activeQueue = active,
            queues = dao.observeQueues().first(),
            items = dao.getItems(queueId),
            playbackState = dao.getDeviceState(deviceId, queueId),
            isOfflineCopy = dao.pendingOperations().any { it.queueId == queueId && it.operationType == OP_CONSUME },
            pendingOperations = dao.pendingOperations().size
        )
    }


    private suspend fun loadCurrentWithoutFlush(): QueueOverview {
        val current = requireBody(api.getCurrentQueue(authorization))
        val queueList = fetchAllQueues()
        dao.clearActiveQueue()
        dao.putQueues(queueList.map { it.toEntity(isActive = it.id == current.queue.id) })
        val queue = current.queue.toEntity(isActive = true)
        val items = refreshQueueItems(queue.queueId, queue)
        dao.setActiveQueue(queue.queueId)
        current.playbackState.toEntity(deviceId, dao.getDeviceState(deviceId, queue.queueId))
            .let { dao.putDeviceState(it) }
        return QueueOverview(
            activeQueue = dao.getQueue(queue.queueId) ?: queue,
            queues = dao.observeQueues().first(),
            items = items,
            playbackState = dao.getDeviceState(deviceId, queue.queueId),
            isOfflineCopy = false,
            pendingOperations = dao.pendingOperations().size
        )
    }

    private suspend fun refreshQueueList() {
        val queues = fetchAllQueues()
        val activeId = dao.getActiveQueue()?.queueId
        dao.putQueues(queues.map { it.toEntity(isActive = it.id == activeId) })
        if (activeId != null) dao.setActiveQueue(activeId)
    }

    private suspend fun fetchAllQueues(): List<QueueSummaryDto> {
        val result = mutableListOf<QueueSummaryDto>()
        var offset = 0
        do {
            val page = requireBody(api.listQueues(authorization, limit = 200, offset = offset))
            result += page.items
            offset += page.items.size
            if (page.items.isEmpty() || !page.page.hasMore) break
        } while (offset < page.page.total)
        return result
    }

    private suspend fun refreshQueueItems(
        queueId: String,
        queue: QueueEntity
    ): List<QueueItemEntity> {
        val remoteItems = mutableListOf<QueueItemDto>()
        var offset = 0
        do {
            val page = requireBody(api.getQueueItems(authorization, queueId, limit = 200, offset = offset))
            remoteItems += page.items
            offset += page.items.size
            if (page.items.isEmpty() || !page.page.hasMore) break
        } while (offset < page.page.total)

        // Overlay pending local operations over the latest shared snapshot.
        // A refresh after a 409 must never discard an offline add, resurrect a
        // locally removed occurrence, or undo a not-yet-synchronized consume.
        val localItems = dao.getItems(queueId).associateBy { it.itemId }
        val pending = dao.pendingOperations().filter { it.queueId == queueId }
        val hiddenItemIds = pending
            .filter { it.operationType == OP_DELETE || it.operationType == OP_CONSUME }
            .mapNotNull { operation ->
                when (operation.operationType) {
                    OP_DELETE -> runCatching {
                        gson.fromJson(operation.payloadJson, DeleteQueueOperationPayload::class.java).itemId
                    }.getOrNull()
                    OP_CONSUME -> runCatching {
                        gson.fromJson(operation.payloadJson, ConsumeQueueOperationPayload::class.java).itemId
                    }.getOrNull()
                    else -> null
                }
            }.toSet()

        val remoteIds = remoteItems.mapTo(mutableSetOf()) { it.id }
        val merged = remoteItems
            .filterNot { it.id in hiddenItemIds }
            .map { item ->
                item.toEntity(queueId, localItems[item.id]?.displayTitle)
            }
            .toMutableList()

        pending.filter { it.operationType == OP_ADD }.forEach { operation ->
            val payload = runCatching {
                gson.fromJson(operation.payloadJson, AddQueueOperationPayload::class.java)
            }.getOrNull() ?: return@forEach
            if (payload.itemId !in remoteIds && payload.itemId !in hiddenItemIds) {
                localItems[payload.itemId]?.let { merged += it }
            }
        }

        val items = merged.mapIndexed { index, item ->
            item.copy(position = index.toLong())
        }
        dao.replaceQueueSnapshot(queue.copy(itemCount = items.size), items)
        return items
    }

    private suspend fun syncAdd(operation: PendingQueueOperationEntity) {
        val payload = gson.fromJson(operation.payloadJson, AddQueueOperationPayload::class.java)
        var queue = requireBody(api.getQueue(authorization, operation.queueId))
        var response = api.addQueueItem(
            authorization,
            etag(queue.revision),
            operation.queueId,
            QueueAddItemRequest(payload.itemId, payload.fileId, payload.position)
        )
        if (response.code() == 409) {
            refreshQueueItems(operation.queueId, queue.toEntity(dao.getQueue(operation.queueId)?.isActive == true))
            queue = requireBody(api.getQueue(authorization, operation.queueId))
            response = api.addQueueItem(
                authorization,
                etag(queue.revision),
                operation.queueId,
                QueueAddItemRequest(payload.itemId, payload.fileId, payload.position)
            )
        }
        requireSuccess(response)
        dao.acknowledgeOperation(operation.operationId)
        val latest = requireBody(api.getQueue(authorization, operation.queueId))
        refreshQueueItems(operation.queueId, latest.toEntity(dao.getQueue(operation.queueId)?.isActive == true))
    }

    private suspend fun syncDelete(operation: PendingQueueOperationEntity) {
        val payload = gson.fromJson(operation.payloadJson, DeleteQueueOperationPayload::class.java)
        var queue = requireBody(api.getQueue(authorization, operation.queueId))
        var response = api.removeQueueItem(
            authorization,
            etag(queue.revision),
            operation.queueId,
            payload.itemId
        )
        if (response.code() == 409) {
            refreshQueueItems(operation.queueId, queue.toEntity(dao.getQueue(operation.queueId)?.isActive == true))
            queue = requireBody(api.getQueue(authorization, operation.queueId))
            response = api.removeQueueItem(
                authorization,
                etag(queue.revision),
                operation.queueId,
                payload.itemId
            )
        }
        requireSuccess(response)
        dao.acknowledgeOperation(operation.operationId)
        val latest = requireBody(api.getQueue(authorization, operation.queueId))
        refreshQueueItems(operation.queueId, latest.toEntity(dao.getQueue(operation.queueId)?.isActive == true))
    }

    private suspend fun syncConsume(operation: PendingQueueOperationEntity) {
        val payload = gson.fromJson(operation.payloadJson, ConsumeQueueOperationPayload::class.java)
        var queue = requireBody(api.getQueue(authorization, operation.queueId))
        var response = api.consumeQueueItem(
            authorization,
            etag(queue.revision),
            QueueConsumeRequest(operation.queueId, payload.itemId, payload.nextItemId)
        )
        if (response.code() == 409) {
            refreshQueueItems(
                operation.queueId,
                queue.toEntity(dao.getQueue(operation.queueId)?.isActive == true)
            )
            queue = requireBody(api.getQueue(authorization, operation.queueId))
            response = api.consumeQueueItem(
                authorization,
                etag(queue.revision),
                QueueConsumeRequest(operation.queueId, payload.itemId, payload.nextItemId)
            )
        }
        val consumed = requireBody(response)
        val updatedQueue = consumed.queue.toEntity(dao.getQueue(operation.queueId)?.isActive == true)
        refreshQueueItems(operation.queueId, updatedQueue)
        consumed.playbackState.toEntity(deviceId, dao.getDeviceState(deviceId, operation.queueId))
            .let { dao.putDeviceState(it) }
        dao.acknowledgeOperation(operation.operationId)
    }

    private suspend fun syncSave(operation: PendingQueueOperationEntity) {
        val payload = gson.fromJson(operation.payloadJson, SaveQueueOperationPayload::class.java)
        var queue = requireBody(api.getQueue(authorization, operation.queueId))
        var response = api.saveQueue(
            authorization,
            etag(queue.revision),
            QueueSaveRequest(operation.queueId, payload.name)
        )
        if (response.code() == 409) {
            queue = requireBody(api.getQueue(authorization, operation.queueId))
            response = api.saveQueue(
                authorization,
                etag(queue.revision),
                QueueSaveRequest(operation.queueId, payload.name)
            )
        }
        val saved = requireBody(response)
        dao.putQueue(saved.toEntity(dao.getQueue(operation.queueId)?.isActive == true))
        dao.acknowledgeOperation(operation.operationId)
    }

    private suspend fun syncState(operation: PendingQueueOperationEntity) {
        val payload = gson.fromJson(operation.payloadJson, QueuePlaybackStateRequest::class.java)
        var response = api.updateQueueState(authorization, payload)
        if (response.code() == 409) {
            val latest = requireBody(api.getQueueState(authorization, operation.queueId))
            response = api.updateQueueState(
                authorization,
                payload.copy(expectedRevision = latest.revision)
            )
        }
        if (response.code() == 422) {
            val queueItems = refreshQueueItems(
                operation.queueId,
                requireBody(api.getQueue(authorization, operation.queueId))
                    .toEntity(dao.getQueue(operation.queueId)?.isActive == true)
            )
            val validCurrent = payload.currentItemId?.takeIf { id -> queueItems.any { it.itemId == id } }
            response = api.updateQueueState(
                authorization,
                payload.copy(
                    currentItemId = validCurrent,
                    playbackStatus = if (validCurrent == null) "paused" else payload.playbackStatus,
                    positionMs = if (validCurrent == null) 0L else payload.positionMs,
                    expectedRevision = requireBody(api.getQueueState(authorization, operation.queueId)).revision
                )
            )
        }
        val state = requireBody(response)
        dao.putDeviceState(state.toEntity(deviceId, dao.getDeviceState(deviceId, operation.queueId)))
        dao.acknowledgeOperation(operation.operationId)
    }

    private suspend fun localOverview(cause: Throwable): QueueOverview {
        val queues = dao.observeQueues().first()
        val active = dao.getActiveQueue()
        return QueueOverview(
            activeQueue = active,
            queues = queues,
            items = active?.let { dao.getItems(it.queueId) } ?: emptyList(),
            playbackState = active?.let { dao.getDeviceState(deviceId, it.queueId) },
            isOfflineCopy = true,
            pendingOperations = dao.pendingOperations().size
        )
    }

    private fun QueueSummaryDto.toEntity(isActive: Boolean) = QueueEntity(
        queueId = id,
        kind = kind,
        name = name,
        revision = revision,
        itemCount = itemCount,
        isActive = isActive,
        updatedAt = updatedAt
    )

    private fun QueueItemDto.toEntity(queueId: String, previousTitle: String?) = QueueItemEntity(
        queueId = queueId,
        itemId = id,
        audioFileId = file.id,
        position = position.toLong(),
        fileName = file.fileName,
        displayTitle = previousTitle,
        streamUrl = file.streamUrl,
        durationMs = file.durationMs,
        fileSizeBytes = file.fileSizeBytes,
        containerFormat = file.containerFormat,
        audioCodec = file.audioCodec,
        scanStatus = file.scanStatus
    )

    private fun QueuePlaybackStateDto.toEntity(
        deviceId: String,
        previous: DeviceQueueStateEntity?
    ) = DeviceQueueStateEntity(
        deviceId = deviceId,
        queueId = queueId,
        currentItemId = currentItemId,
        positionMs = positionMs,
        isPlaying = playbackStatus == "playing",
        shuffleEnabled = shuffleEnabled,
        repeatMode = repeatMode,
        serverRevision = revision,
        shuffleOrderJson = previous?.shuffleOrderJson
    )

    private fun DeviceQueueStateEntity.toRequest() = QueuePlaybackStateRequest(
        queueId = queueId,
        currentItemId = currentItemId,
        positionMs = positionMs,
        playbackStatus = if (isPlaying) "playing" else "paused",
        shuffleEnabled = shuffleEnabled,
        repeatMode = repeatMode,
        expectedRevision = serverRevision
    )

    private fun etag(revision: Long): String = "\"$revision\""

    private fun <T> requireBody(response: Response<T>): T {
        requireSuccess(response)
        return response.body() ?: throw IOException("Сервер вернул пустой ответ.")
    }

    private fun requireSuccess(response: Response<*>) {
        if (!response.isSuccessful) throw HttpException(response)
    }
}
