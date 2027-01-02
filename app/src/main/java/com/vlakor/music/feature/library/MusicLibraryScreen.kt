package com.vlakor.music.feature.library

import android.content.ComponentName
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vlakor.music.data.network.CatalogueAlbumGroup
import com.vlakor.music.data.network.CatalogueAlbumGroupPage
import com.vlakor.music.data.network.CatalogueApi
import com.vlakor.music.data.network.CatalogueApiFactory
import com.vlakor.music.data.network.CatalogueArtist
import com.vlakor.music.data.network.CatalogueAudioFile
import com.vlakor.music.data.network.CatalogueGenre
import com.vlakor.music.data.network.CatalogueRelease
import com.vlakor.music.data.network.CatalogueReleaseDetail
import com.vlakor.music.data.network.CatalogueSearchResult
import com.vlakor.music.data.network.CatalogueTrack
import com.vlakor.music.data.network.CatalogueTrackDetail
import com.vlakor.music.data.queue.QueueEntity
import com.vlakor.music.data.queue.QueueItemEntity
import com.vlakor.music.data.queue.QueueOverview
import com.vlakor.music.data.queue.QueueRepository
import com.vlakor.music.playback.MusicPlaybackService
import com.vlakor.music.playback.resolveStreamUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException



private data class PlaybackUiState(
    val title: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
    val hasMediaItem: Boolean = false
)

private fun playbackUiState(player: Player): PlaybackUiState {
    val duration = player.duration.takeIf { it >= 0L } ?: 0L
    val title = player.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
    return PlaybackUiState(
        title = title,
        isPlaying = player.isPlaying,
        isBuffering = player.playbackState == Player.STATE_BUFFERING,
        positionMs = player.currentPosition.coerceAtLeast(0L),
        durationMs = duration,
        errorMessage = if (player.playerError != null) {
            "Не удалось воспроизвести файл. Проверьте соединение и формат аудио."
        } else null,
        hasMediaItem = player.currentMediaItem != null
    )
}

private data class MusicPlaybackController(
    val controller: MediaController?,
    val uiState: PlaybackUiState,
    val connectionError: String?,
    val serverUrl: String
) {
    fun play(file: CatalogueAudioFile, title: String) {
        val player = controller ?: return
        val item = MediaItem.Builder()
            .setMediaId(file.id)
            .setUri(resolveStreamUrl(serverUrl, file.streamUrl))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .build()
        player.setMediaItem(item)
        player.prepare()
        player.play()
    }

    fun togglePlayback() {
        val player = controller ?: return
        if (!uiState.hasMediaItem) return
        if (player.isPlaying || player.playWhenReady) player.pause() else player.play()
    }

    fun seekTo(positionMs: Float) {
        val player = controller ?: return
        if (uiState.durationMs > 0L) {
            player.seekTo(positionMs.toLong().coerceIn(0L, uiState.durationMs))
        }
    }

    fun playQueue(
        items: List<QueueItemEntity>,
        startItemId: String? = null,
        positionMs: Long = 0L,
        repeatMode: String = "off",
        autoPlay: Boolean = true
    ) {
        val player = controller ?: return
        if (items.isEmpty()) {
            player.clearMediaItems()
            return
        }
        val mediaItems = items.map { item ->
            val title = item.displayTitle
                ?.takeIf { it.isNotBlank() }
                ?: item.fileName.substringBeforeLast('.', item.fileName)
            MediaItem.Builder()
                .setMediaId(item.itemId)
                .setUri(resolveStreamUrl(serverUrl, item.streamUrl))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setSubtitle(item.fileName)
                        .build()
                )
                .build()
        }
        val startIndex = items.indexOfFirst { it.itemId == startItemId }.let {
            if (it < 0) 0 else it
        }
        player.shuffleModeEnabled = false
        setRepeatMode(repeatMode)
        player.setMediaItems(mediaItems, startIndex, positionMs.coerceAtLeast(0L))
        player.prepare()
        if (autoPlay) player.play() else player.pause()
    }

    fun setRepeatMode(mode: String) {
        controller?.repeatMode = when (mode) {
            "one" -> Player.REPEAT_MODE_ONE
            "all" -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun next() {
        val player = controller ?: return
        if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)) {
            player.seekToNextMediaItem()
        }
    }

    fun previous() {
        val player = controller ?: return
        if (player.currentPosition > 5_000L) {
            player.seekTo(0L)
        } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) {
            player.seekToPreviousMediaItem()
        }
    }

    fun stop() {
        controller?.stop()
    }
}

@Composable
private fun rememberMusicPlayback(
    serverUrl: String,
    accessToken: String
): MusicPlaybackController {
    val context = LocalContext.current
    var controller by remember(serverUrl, accessToken) {
        mutableStateOf<MediaController?>(null)
    }
    var connectionError by remember(serverUrl, accessToken) {
        mutableStateOf<String?>(null)
    }
    var uiState by remember(serverUrl, accessToken) {
        mutableStateOf(PlaybackUiState())
    }

    DisposableEffect(context, serverUrl, accessToken) {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MusicPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                try {
                    controller = future.get()
                    connectionError = null
                } catch (_: Exception) {
                    controller = null
                    connectionError = "Не удалось подключить службу воспроизведения."
                }
            },
            ContextCompat.getMainExecutor(context)
        )
        onDispose {
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    DisposableEffect(controller) {
        val activeController = controller
        if (activeController == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    uiState = playbackUiState(player)
                }

                override fun onPlayerError(error: PlaybackException) {
                    uiState = playbackUiState(activeController)
                }
            }
            activeController.addListener(listener)
            uiState = playbackUiState(activeController)
            onDispose { activeController.removeListener(listener) }
        }
    }

    LaunchedEffect(controller, uiState.isPlaying) {
        val activeController = controller ?: return@LaunchedEffect
        while (uiState.isPlaying) {
            uiState = uiState.copy(
                positionMs = activeController.currentPosition.coerceAtLeast(0L),
                durationMs = activeController.duration.takeIf { it >= 0L } ?: 0L
            )
            delay(500)
        }
    }

    return MusicPlaybackController(controller, uiState, connectionError, serverUrl)
}

@Composable
private fun PlaybackBar(
    controllerConnected: Boolean,
    state: PlaybackUiState,
    connectionError: String?,
    onToggle: () -> Unit,
    onSeek: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = state.title ?: if (connectionError != null) "Плеер недоступен"
                    else if (controllerConnected) "Плеер готов" else "Подключаем плеер…",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.hasMediaItem) {
                if (state.isBuffering) {
                    Text("Загрузка аудио…", style = MaterialTheme.typography.bodySmall)
                }
                Slider(
                    value = state.positionMs.toFloat().coerceIn(
                        0f,
                        state.durationMs.coerceAtLeast(1L).toFloat()
                    ),
                    onValueChange = onSeek,
                    enabled = state.durationMs > 0L,
                    valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatDuration(state.positionMs), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onPrevious) { Text("◀") }
                    Button(onClick = onToggle) {
                        Text(if (state.isPlaying) "Пауза" else "Продолжить")
                    }
                    TextButton(onClick = onNext) { Text("▶") }
                    Text(formatDuration(state.durationMs), style = MaterialTheme.typography.bodySmall)
                }
            }
            val error = state.errorMessage ?: connectionError
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun describeNetworkError(error: IOException): String {
    var root: Throwable = error
    val visited = mutableSetOf<Throwable>()
    while (root.cause != null && visited.add(root)) {
        root = root.cause!!
    }

    val reason = when (root) {
        is UnknownHostException -> "DNS не смог найти адрес сервера."
        is SocketTimeoutException -> "Истекло время ожидания ответа сервера."
        is ConnectException -> "Не удалось установить соединение с сервером."
        is SSLException -> "Ошибка HTTPS или проверки TLS-сертификата."
        is EOFException -> "Сервер преждевременно закрыл соединение."
        is ProtocolException -> "Получен некорректный HTTP-ответ."
        is SocketException -> "Сетевое соединение было прервано."
        else -> "Сетевая операция завершилась ошибкой."
    }

    val detail = root.message
        ?.replace(Regex("(?i)Bearer\\s+\\S+"), "Bearer [скрыт]")
        ?.replace(Regex("(?i)https?://\\S+"), "[адрес сервера]")
        ?.take(160)
        ?.takeIf { it.isNotBlank() }

    return buildString {
        append(reason)
        append(" [")
        append(root.javaClass.simpleName)
        append("]")
        if (detail != null) {
            append(": ")
            append(detail)
        }
    }
}

private enum class LibrarySection(val title: String) {
    ALBUMS("Альбомы"),
    ARTISTS("Исполнители"),
    GENRES("Жанры"),
    SEARCH("Поиск"),
    QUEUE("Очередь")
}

private sealed interface LibraryRoute {
    data object Home : LibraryRoute
    data class Artist(val id: String) : LibraryRoute
    data class AlbumGroup(val id: String) : LibraryRoute
    data class Release(val id: String) : LibraryRoute
    data class Track(val id: String) : LibraryRoute
}

private sealed interface LibraryContent
private data class AlbumGroupsContent(val items: List<CatalogueAlbumGroup>, val total: Int) : LibraryContent
private data class ArtistsContent(val items: List<CatalogueArtist>, val total: Int) : LibraryContent
private data class GenresContent(val items: List<CatalogueGenre>, val total: Int) : LibraryContent
private data class SearchContent(val items: List<CatalogueSearchResult>, val total: Int) : LibraryContent
private data class ArtistContent(val artist: CatalogueArtist, val albums: List<CatalogueAlbumGroup>) : LibraryContent
private data class AlbumGroupContent(val album: CatalogueAlbumGroup, val releases: List<CatalogueRelease>) : LibraryContent
private data class ReleaseContent(val release: CatalogueReleaseDetail) : LibraryContent
private data class TrackContent(val track: CatalogueTrackDetail, val files: List<CatalogueAudioFile>) : LibraryContent
private data class QueueContent(val overview: QueueOverview) : LibraryContent

@Composable
fun MusicLibraryScreen(
    serverUrl: String,
    accessToken: String,
    username: String,
    onLogout: () -> Unit,
    isLoggingOut: Boolean
) {
    val api = remember(serverUrl) { CatalogueApiFactory.create(serverUrl) }
    val authorization = remember(accessToken) { "Bearer $accessToken" }
    val playback = rememberMusicPlayback(serverUrl, accessToken)
    val context = LocalContext.current
    val deviceId = remember {
        context.getSharedPreferences("music_app", android.content.Context.MODE_PRIVATE)
            .getString("device_id", "") ?: ""
    }
    val queueRepository = remember(serverUrl, accessToken, deviceId) {
        QueueRepository(context, serverUrl, accessToken, deviceId)
    }
    val scope = rememberCoroutineScope()

    var queueOverview by remember { mutableStateOf<QueueOverview?>(null) }
    var queueStatusMessage by remember { mutableStateOf<String?>(null) }

    var section by remember { mutableStateOf(LibrarySection.ALBUMS) }
    var route by remember { mutableStateOf<LibraryRoute>(LibraryRoute.Home) }
    var content by remember { mutableStateOf<LibraryContent?>(null) }
    var query by remember { mutableStateOf("") }
    var searchRequest by remember { mutableIntStateOf(0) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val activeQueueId = queueOverview?.activeQueue?.queueId
    val queueRepeatMode = queueOverview?.playbackState?.repeatMode ?: "off"
    val queueShuffleEnabled = queueOverview?.playbackState?.shuffleEnabled ?: false
    val queueShuffleOrder = queueOverview?.playbackState?.shuffleOrderJson

    fun skipToNext() {
        val activeQueue = queueOverview?.activeQueue
        val player = playback.controller
        val currentId = player?.currentMediaItem?.mediaId
        val currentBelongsToQueue = currentId != null &&
            queueOverview?.items?.any { it.itemId == currentId } == true
        if (activeQueue != null && player != null && currentBelongsToQueue && !player.hasNextMediaItem()) {
            scope.launch {
                try {
                    val updated = queueRepository.consumeItem(activeQueue.queueId, currentId!!, "")
                    queueOverview = updated
                    if (section == LibrarySection.QUEUE) content = QueueContent(updated)
                    player.clearMediaItems()
                    queueStatusMessage = "Последняя композиция удалена из завершённой очереди."
                } catch (error: Exception) {
                    queueStatusMessage = error.message ?: "Не удалось завершить текущую композицию в очереди."
                }
            }
        } else {
            playback.next()
        }
    }

    DisposableEffect(
        playback.controller,
        activeQueueId,
        queueRepeatMode,
        queueShuffleEnabled,
        queueShuffleOrder,
        queueOverview?.items
    ) {
        val player = playback.controller
        val queueId = activeQueueId
        if (player == null || queueId == null) {
            onDispose { }
        } else {
            var previousItemId = player.currentMediaItem?.mediaId
            var previousItemIndex = player.currentMediaItemIndex

            fun launchConsume(itemId: String, nextItemId: String) {
                scope.launch {
                    try {
                        val updated = queueRepository.consumeItem(queueId, itemId, nextItemId)
                        queueOverview = updated
                        if (section == LibrarySection.QUEUE) content = QueueContent(updated)
                        val oldIndex = (0 until player.mediaItemCount).firstOrNull { index ->
                            player.getMediaItemAt(index).mediaId == itemId
                        }
                        if (oldIndex != null) {
                            player.removeMediaItem(oldIndex)
                        }
                        previousItemIndex = player.currentMediaItemIndex
                        queueStatusMessage = if (updated.isOfflineCopy) {
                            "Переход сохранён локально и будет отправлен серверу при подключении."
                        } else {
                            "Очередь синхронизирована."
                        }
                    } catch (error: Exception) {
                        queueStatusMessage = error.message ?: "Не удалось синхронизировать переход очереди."
                    }
                }
            }

            val listener = object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val oldId = previousItemId
                    val oldIndex = previousItemIndex
                    val newId = mediaItem?.mediaId
                    val newIndex = player.currentMediaItemIndex
                    previousItemId = newId
                    previousItemIndex = newIndex
                    if (oldId.isNullOrBlank() || newId.isNullOrBlank() || oldId == newId) return
                    val queueItems = queueOverview?.items.orEmpty()
                    if (queueItems.none { it.itemId == oldId } || queueItems.none { it.itemId == newId }) return

                    val explicitForward = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK &&
                        (newIndex == oldIndex + 1 ||
                            (queueRepeatMode == "all" && oldIndex == player.mediaItemCount - 1 && newIndex == 0))
                    val naturalAdvance = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                        queueRepeatMode == "off"

                    if (explicitForward || naturalAdvance) {
                        launchConsume(oldId, newId)
                    } else {
                        scope.launch {
                            queueRepository.updatePlaybackState(
                                queueId,
                                newId,
                                player.currentPosition,
                                player.isPlaying,
                                queueShuffleEnabled,
                                queueRepeatMode,
                                queueShuffleOrder
                            )
                        }
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    val currentId = player.currentMediaItem?.mediaId ?: return
                    if (queueOverview?.items?.none { it.itemId == currentId } != false) return
                    scope.launch {
                        queueRepository.updatePlaybackState(
                            queueId,
                            currentId,
                            player.currentPosition,
                            isPlaying,
                            queueShuffleEnabled,
                            queueRepeatMode,
                            queueShuffleOrder
                        )
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState != Player.STATE_ENDED || queueRepeatMode != "off") return
                    val currentId = player.currentMediaItem?.mediaId ?: return
                    if (queueOverview?.items?.none { it.itemId == currentId } != false) return
                    launchConsume(currentId, "")
                    player.clearMediaItems()
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
    }

    LaunchedEffect(playback.controller, activeQueueId, playback.uiState.isPlaying) {
        val player = playback.controller ?: return@LaunchedEffect
        val queueId = activeQueueId ?: return@LaunchedEffect
        while (playback.uiState.isPlaying) {
            kotlinx.coroutines.delay(10_000)
            val currentId = player.currentMediaItem?.mediaId ?: continue
            if (queueOverview?.items?.any { it.itemId == currentId } == true) {
                queueRepository.updatePlaybackState(
                    queueId,
                    currentId,
                    player.currentPosition,
                    true,
                    queueShuffleEnabled,
                    queueRepeatMode,
                    queueShuffleOrder
                )
            }
        }
    }


    LaunchedEffect(serverUrl, accessToken, route, section, searchRequest, refreshTrigger, queueRepository) {
        if (route == LibraryRoute.Home &&
            section == LibrarySection.SEARCH &&
            searchRequest == 0
        ) {
            content = SearchContent(emptyList(), 0)
            return@LaunchedEffect
        }

        var requestPath = "каталог"
        isLoading = true
        errorMessage = null
        try {
            val loaded = withContext(Dispatchers.IO) {
                when (val currentRoute = route) {
                    LibraryRoute.Home -> when (section) {
                        LibrarySection.ALBUMS -> {
                            requestPath = "GET /api/v1/album-groups"
                            val page = api.listAlbumGroups(authorization, limit = 100)
                            AlbumGroupsContent(page.items, page.page.total)
                        }
                        LibrarySection.ARTISTS -> {
                            requestPath = "GET /api/v1/artists"
                            val page = api.listArtists(authorization, limit = 100)
                            ArtistsContent(page.items, page.page.total)
                        }
                        LibrarySection.GENRES -> {
                            requestPath = "GET /api/v1/genres"
                            val page = api.listGenres(authorization, limit = 100)
                            GenresContent(page.items, page.page.total)
                        }
                        LibrarySection.SEARCH -> {
                            val text = query.trim()
                            if (text.isEmpty()) {
                                SearchContent(emptyList(), 0)
                            } else {
                                requestPath = "GET /api/v1/search"
                                val page = api.search(authorization, text, limit = 100)
                                SearchContent(page.items, page.page.total)
                            }
                        }
                        LibrarySection.QUEUE -> {
                            requestPath = "GET /api/v1/queue"
                            QueueContent(queueRepository.loadOverview())
                        }
                    }
                    is LibraryRoute.Artist -> {
                        requestPath = "GET /api/v1/artists/{artistId}"
                        val artist = api.getArtist(authorization, currentRoute.id)
                        requestPath = "GET /api/v1/album-groups?artist_id=…"
                        val albums = api.listAlbumGroups(
                            authorization,
                            limit = 100,
                            artistId = currentRoute.id
                        )
                        ArtistContent(artist, albums.items)
                    }
                    is LibraryRoute.AlbumGroup -> {
                        requestPath = "GET /api/v1/album-groups/{albumGroupId}"
                        val album = api.getAlbumGroup(authorization, currentRoute.id)
                        requestPath = "GET /api/v1/releases?album_group_id=…"
                        val releases = api.listReleases(
                            authorization,
                            albumGroupId = currentRoute.id,
                            limit = 100
                        )
                        AlbumGroupContent(album, releases.items)
                    }
                    is LibraryRoute.Release -> {
                        requestPath = "GET /api/v1/releases/{releaseId}"
                        ReleaseContent(api.getRelease(authorization, currentRoute.id))
                    }
                    is LibraryRoute.Track -> {
                        requestPath = "GET /api/v1/tracks/{trackId}"
                        val track = api.getTrack(authorization, currentRoute.id)
                        requestPath = "GET /api/v1/tracks/{trackId}/files"
                        val files = api.getTrackFiles(authorization, currentRoute.id)
                        TrackContent(track, files.items)
                    }
                }
            }
            content = loaded
            if (loaded is QueueContent) {
                queueOverview = loaded.overview
                queueStatusMessage = if (loaded.overview.isOfflineCopy) {
                    "Показана локальная копия очереди. Непереданные изменения останутся на устройстве."
                } else null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            errorMessage = when (error) {
                is HttpException -> when (error.code()) {
                    401 -> "Сессия истекла. Выйдите из аккаунта и войдите снова."
                    404 -> "Элемент каталога не найден на сервере."
                    else -> "Ошибка сервера: HTTP ${error.code()}."
                }
                is IOException -> "$requestPath — ${describeNetworkError(error)}"
                else -> "$requestPath — " +
                    (error.message?.takeIf { it.isNotBlank() } ?: "Не удалось загрузить каталог.")
            }
        } finally {
            isLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Music", style = MaterialTheme.typography.headlineMedium)
                Text(username, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(
                onClick = {
                    playback.stop()
                    onLogout()
                },
                enabled = !isLoggingOut
            ) {
                Text(if (isLoggingOut) "Выход…" else "Выйти")
            }
        }

        if (queueStatusMessage != null) {
            Text(
                queueStatusMessage ?: "",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LibrarySection.entries.forEach { item ->
                if (section == item && route == LibraryRoute.Home) {
                    Button(onClick = { }) { Text(item.title) }
                } else {
                    TextButton(onClick = {
                        section = item
                        route = LibraryRoute.Home
                        content = null
                        errorMessage = null
                        if (item == LibrarySection.SEARCH) searchRequest = 0
                    }) {
                        Text(item.title)
                    }
                }
            }
        }

        if (route == LibraryRoute.Home && section == LibrarySection.SEARCH) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Название, исполнитель, альбом…") },
                    singleLine = true
                )
                Button(
                    onClick = { searchRequest += 1 },
                    enabled = query.isNotBlank() && !isLoading
                ) { Text("Найти") }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (route != LibraryRoute.Home) {
            TextButton(onClick = {
                route = LibraryRoute.Home
                content = null
                errorMessage = null
            }) {
                Text("← Назад к каталогу")
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (errorMessage != null) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(errorMessage ?: "", color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { refreshTrigger += 1 }) { Text("Повторить") }
            }
        } else {
            when (val current = content) {
                is AlbumGroupsContent -> AlbumGroupsList(
                    items = current.items,
                    total = current.total,
                    serverUrl = serverUrl,
                    token = accessToken,
                    onOpen = { route = LibraryRoute.AlbumGroup(it); content = null }
                )
                is ArtistsContent -> ArtistsList(current.items, current.total) {
                    route = LibraryRoute.Artist(it)
                    content = null
                }
                is GenresContent -> GenresList(current.items, current.total)
                is SearchContent -> SearchResultsList(
                    current.items,
                    current.total,
                    serverUrl,
                    accessToken
                ) { result ->
                    route = when (result.resourceType) {
                        "artist" -> LibraryRoute.Artist(result.id)
                        "album_group" -> LibraryRoute.AlbumGroup(result.id)
                        "release" -> LibraryRoute.Release(result.id)
                        "track" -> LibraryRoute.Track(result.id)
                        else -> LibraryRoute.Home
                    }
                    content = null
                    if (result.resourceType == "genre") {
                        section = LibrarySection.GENRES
                    }
                }
                is ArtistContent -> ArtistDetails(
                    current.artist,
                    current.albums,
                    serverUrl,
                    accessToken
                ) { route = LibraryRoute.AlbumGroup(it); content = null }
                is AlbumGroupContent -> AlbumGroupDetails(
                    current.album,
                    current.releases,
                    serverUrl,
                    accessToken
                ) { route = LibraryRoute.Release(it); content = null }
                is ReleaseContent -> ReleaseDetails(
                    current.release,
                    serverUrl,
                    accessToken
                ) { route = LibraryRoute.Track(it); content = null }
                is TrackContent -> TrackDetails(
                    current.track,
                    current.files,
                    onPlayFile = { file -> playback.play(file, current.track.title) },
                    onAddToQueue = { file ->
                        scope.launch {
                            try {
                                val result = queueRepository.addFile(file, current.track.title)
                                queueStatusMessage = result.message
                                if (section == LibrarySection.QUEUE) {
                                    val overview = queueRepository.loadOverview()
                                    queueOverview = overview
                                    content = QueueContent(overview)
                                }
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось добавить композицию в очередь."
                            }
                        }
                    }
                )
                is QueueContent -> QueueSection(
                    overview = current.overview,
                    onPlayAll = {
                        val active = current.overview.activeQueue
                        if (active != null) {
                            scope.launch {
                                try {
                                    val ordered = queueRepository.playbackItems(active.queueId)
                                    val state = queueOverview?.playbackState
                                    val startId = state?.currentItemId
                                        ?.takeIf { id -> ordered.any { it.itemId == id } }
                                        ?: ordered.firstOrNull()?.itemId
                                    playback.playQueue(
                                        ordered,
                                        startId,
                                        state?.positionMs ?: 0L,
                                        state?.repeatMode ?: "off"
                                    )
                                    if (startId != null) {
                                        queueRepository.updatePlaybackState(
                                            active.queueId, startId, state?.positionMs ?: 0L,
                                            true, state?.shuffleEnabled ?: false, state?.repeatMode ?: "off"
                                        )
                                    }
                                } catch (error: Exception) {
                                    queueStatusMessage = error.message ?: "Не удалось запустить очередь."
                                }
                            }
                        }
                    },
                    onPlayItem = { item ->
                        val active = current.overview.activeQueue
                        if (active != null) {
                            scope.launch {
                                try {
                                    val ordered = queueRepository.playbackItems(active.queueId)
                                    playback.playQueue(ordered, item.itemId, 0L, current.overview.playbackState?.repeatMode ?: "off")
                                    queueRepository.updatePlaybackState(
                                        active.queueId, item.itemId, 0L, true,
                                        current.overview.playbackState?.shuffleEnabled ?: false,
                                        current.overview.playbackState?.repeatMode ?: "off"
                                    )
                                } catch (error: Exception) {
                                    queueStatusMessage = error.message ?: "Не удалось запустить композицию."
                                }
                            }
                        }
                    },
                    onRemove = { item ->
                        scope.launch {
                            try {
                                val currentPlayer = playback.controller
                                val playingItemId = currentPlayer?.currentMediaItem?.mediaId
                                val currentPosition = currentPlayer?.currentPosition ?: 0L
                                val wasPlaying = currentPlayer?.isPlaying == true
                                val result = queueRepository.removeItem(item.queueId, item.itemId)
                                queueStatusMessage = result.message
                                val overview = queueRepository.loadOverview()
                                queueOverview = overview
                                content = QueueContent(overview)
                                if (playingItemId == item.itemId) {
                                    val nextId = overview.playbackState?.currentItemId
                                    if (nextId != null) {
                                        val ordered = queueRepository.playbackItems(item.queueId)
                                        playback.playQueue(
                                            ordered,
                                            nextId,
                                            0L,
                                            overview.playbackState?.repeatMode ?: "off",
                                            autoPlay = wasPlaying
                                        )
                                    } else {
                                        playback.stop()
                                    }
                                } else if (playingItemId != null) {
                                    val ordered = queueRepository.playbackItems(item.queueId)
                                    playback.playQueue(
                                        ordered,
                                        playingItemId,
                                        currentPosition,
                                        overview.playbackState?.repeatMode ?: "off",
                                        autoPlay = wasPlaying
                                    )
                                }
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось удалить композицию."
                            }
                        }
                    },
                    onActivate = { queue ->
                        scope.launch {
                            try {
                                playback.stop()
                                val overview = queueRepository.activateQueue(queue.queueId)
                                queueOverview = overview
                                content = QueueContent(overview)
                                queueStatusMessage = "Открыта очередь «${queue.name ?: "Автоматическая"}»."
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось открыть очередь."
                            }
                        }
                    },
                    onCreateQueue = {
                        scope.launch {
                            try {
                                playback.stop()
                                val overview = queueRepository.createAutomaticQueue()
                                queueOverview = overview
                                content = QueueContent(overview)
                                queueStatusMessage = "Создана новая автоматическая очередь."
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось создать очередь."
                            }
                        }
                    },
                    onSaveQueue = { name ->
                        scope.launch {
                            try {
                                val result = queueRepository.saveActiveQueue(name)
                                queueStatusMessage = result.message
                                val overview = queueRepository.loadOverview()
                                queueOverview = overview
                                content = QueueContent(overview)
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось сохранить очередь."
                            }
                        }
                    },
                    onToggleShuffle = {
                        val active = current.overview.activeQueue
                        if (active != null) scope.launch {
                            try {
                                val state = queueOverview?.playbackState
                                val enable = !(state?.shuffleEnabled ?: false)
                                val ordered = queueRepository.setShuffleEnabled(active.queueId, state?.currentItemId, enable)
                                val overview = queueRepository.loadOverview()
                                queueOverview = overview
                                content = QueueContent(overview)
                                val updatedState = overview.playbackState
                                if (updatedState?.currentItemId != null) {
                                    playback.playQueue(
                                        ordered,
                                        updatedState.currentItemId,
                                        updatedState.positionMs,
                                        updatedState.repeatMode,
                                        autoPlay = updatedState.isPlaying
                                    )
                                }
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось изменить перемешивание."
                            }
                        }
                    },
                    onCycleRepeat = {
                        val active = current.overview.activeQueue
                        if (active != null) scope.launch {
                            try {
                                val oldMode = queueOverview?.playbackState?.repeatMode ?: "off"
                                val nextMode = when (oldMode) {
                                    "off" -> "all"
                                    "all" -> "one"
                                    else -> "off"
                                }
                                queueRepository.setRepeatMode(active.queueId, nextMode)
                                playback.setRepeatMode(nextMode)
                                val overview = queueRepository.loadOverview()
                                queueOverview = overview
                                content = QueueContent(overview)
                            } catch (error: Exception) {
                                queueStatusMessage = error.message ?: "Не удалось изменить повтор."
                            }
                        }
                    },
                    onNext = { skipToNext() },
                    onPrevious = { playback.previous() }
                )
                null -> Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Откройте раздел, чтобы загрузить музыку.")
                }
            }
        }

        PlaybackBar(
            controllerConnected = playback.controller != null,
            state = playback.uiState,
            connectionError = playback.connectionError,
            onToggle = { playback.togglePlayback() },
            onSeek = { playback.seekTo(it) },
            onPrevious = { playback.previous() },
            onNext = { skipToNext() }
        )
    }
}

@Composable
private fun ColumnScope.AlbumGroupsList(
    items: List<CatalogueAlbumGroup>,
    total: Int,
    serverUrl: String,
    token: String,
    onOpen: (String) -> Unit
) {
    CatalogueListHeader("Альбомы", items.size, total)
    LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items, key = { it.id }) { album ->
            CatalogueCard(
                title = album.title,
                subtitle = listOfNotNull(album.artistCredit?.displayName, album.primaryType).joinToString(" • "),
                artworkUrl = album.artworkUrl,
                serverUrl = serverUrl,
                token = token,
                onClick = { onOpen(album.id) }
            )
        }
    }
}

@Composable
private fun ColumnScope.ArtistsList(
    items: List<CatalogueArtist>,
    total: Int,
    onOpen: (String) -> Unit
) {
    CatalogueListHeader("Исполнители", items.size, total)
    LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items, key = { it.id }) { artist ->
            CatalogueCard(
                title = artist.name,
                subtitle = artist.disambiguation ?: artist.artistType.orEmpty(),
                onClick = { onOpen(artist.id) }
            )
        }
    }
}

@Composable
private fun ColumnScope.GenresList(items: List<CatalogueGenre>, total: Int) {
    CatalogueListHeader("Жанры", items.size, total)
    LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items, key = { it.id }) { genre ->
            CatalogueCard(title = genre.name, subtitle = "Жанр")
        }
    }
}

@Composable
private fun ColumnScope.SearchResultsList(
    items: List<CatalogueSearchResult>,
    total: Int,
    serverUrl: String,
    token: String,
    onOpen: (CatalogueSearchResult) -> Unit
) {
    CatalogueListHeader("Результаты поиска", items.size, total)
    if (items.isEmpty()) {
        EmptyLibraryMessage("Ничего не найдено. Попробуйте другое название.")
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items, key = { "${it.resourceType}:${it.id}" }) { result ->
                CatalogueCard(
                    title = result.title,
                    subtitle = listOfNotNull(result.resourceType.toRussianType(), result.subtitle).joinToString(" • "),
                    artworkUrl = result.artworkUrl,
                    serverUrl = serverUrl,
                    token = token,
                    onClick = { onOpen(result) }
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ArtistDetails(
    artist: CatalogueArtist,
    albums: List<CatalogueAlbumGroup>,
    serverUrl: String,
    token: String,
    onOpenAlbum: (String) -> Unit
) {
    Text(artist.name, style = MaterialTheme.typography.headlineSmall)
    if (!artist.disambiguation.isNullOrBlank()) {
        Text(artist.disambiguation, style = MaterialTheme.typography.bodySmall)
    }
    CatalogueListHeader("Альбомы исполнителя", albums.size, albums.size)
    if (albums.isEmpty()) {
        EmptyLibraryMessage("У этого исполнителя пока нет альбомных групп.")
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(albums, key = { it.id }) { album ->
                CatalogueCard(
                    title = album.title,
                    subtitle = album.primaryType ?: "",
                    artworkUrl = album.artworkUrl,
                    serverUrl = serverUrl,
                    token = token,
                    onClick = { onOpenAlbum(album.id) }
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.AlbumGroupDetails(
    album: CatalogueAlbumGroup,
    releases: List<CatalogueRelease>,
    serverUrl: String,
    token: String,
    onOpenRelease: (String) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Artwork(
            artworkUrl = album.artworkUrl,
            serverUrl = serverUrl,
            token = token,
            modifier = Modifier.size(104.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(album.title, style = MaterialTheme.typography.titleLarge)
            Text(album.artistCredit?.displayName ?: "Исполнитель неизвестен")
            Text(album.primaryType ?: "Альбом")
        }
    }
    CatalogueListHeader("Издания", releases.size, releases.size)
    if (releases.isEmpty()) {
        EmptyLibraryMessage("У этого альбома пока нет найденных изданий.")
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(releases, key = { it.id }) { release ->
                CatalogueCard(
                    title = release.title,
                    subtitle = listOfNotNull(release.releaseDateText, release.countryCode).joinToString(" • "),
                    artworkUrl = release.artworkUrl ?: album.artworkUrl,
                    serverUrl = serverUrl,
                    token = token,
                    onClick = { onOpenRelease(release.id) }
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ReleaseDetails(
    release: CatalogueReleaseDetail,
    serverUrl: String,
    token: String,
    onOpenTrack: (String) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Artwork(
            artworkUrl = release.artworkUrl,
            serverUrl = serverUrl,
            token = token,
            modifier = Modifier.size(104.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(release.title, style = MaterialTheme.typography.titleLarge)
            Text(release.artistCredit?.displayName ?: "")
            Text(release.releaseDateText ?: "")
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    val allTracks = release.media.flatMap { it.tracks }
    CatalogueListHeader("Композиции", allTracks.size, allTracks.size)
    if (allTracks.isEmpty()) {
        EmptyLibraryMessage("В этом издании нет доступного списка композиций.")
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            release.media.forEach { medium ->
                item(key = "medium:${medium.id}") {
                    Text(
                        medium.title ?: "Диск ${medium.position}" + (medium.format?.let { " • $it" } ?: ""),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                    )
                }
                items(medium.tracks, key = { it.id }) { track ->
                    TrackRow(track) { onOpenTrack(track.id) }
                }
            }
        }
    }
}


@Composable
private fun ColumnScope.QueueSection(
    overview: QueueOverview,
    onPlayAll: () -> Unit,
    onPlayItem: (QueueItemEntity) -> Unit,
    onRemove: (QueueItemEntity) -> Unit,
    onActivate: (QueueEntity) -> Unit,
    onCreateQueue: () -> Unit,
    onSaveQueue: (String) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    var saveName by remember(overview.activeQueue?.queueId) { mutableStateOf("") }
    val active = overview.activeQueue

    Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
        if (active == null) {
            EmptyLibraryMessage("Пока нет доступной очереди. Создайте новую или подключитесь к серверу.")
            Button(
                onClick = onCreateQueue,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Создать очередь")
            }
            return@Column
        }

        Text(
            text = active.name ?: if (active.kind == "saved") "Сохранённая очередь" else "Автоматическая очередь",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            "${overview.items.size} композиций • версия ${active.revision}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = saveName,
                onValueChange = { saveName = it.take(200) },
                modifier = Modifier.weight(1f),
                label = { Text("Название сохранённой очереди") },
                singleLine = true
            )
            Button(
                onClick = { onSaveQueue(saveName.trim()) },
                enabled = saveName.isNotBlank()
            ) {
                Text("Сохранить")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            overview.queues.forEach { queue ->
                val label = queue.name
                    ?: if (queue.kind == "saved") "Сохранённая" else "Автоматическая"
                if (queue.isActive) {
                    Button(onClick = { }) { Text(label) }
                } else {
                    TextButton(
                        onClick = { onActivate(queue) },
                        enabled = !overview.isOfflineCopy
                    ) {
                        Text(label)
                    }
                }
            }
            TextButton(
                onClick = onCreateQueue,
                enabled = !overview.isOfflineCopy
            ) {
                Text("+ Новая")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onPlayAll, enabled = overview.items.isNotEmpty()) {
                Text("Воспроизвести")
            }
            TextButton(onClick = onPrevious) { Text("Назад") }
            TextButton(onClick = onNext) { Text("Далее") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = onToggleShuffle) {
                Text(if (overview.playbackState?.shuffleEnabled == true) "Перемешивание: вкл." else "Перемешивание: выкл.")
            }
            TextButton(onClick = onCycleRepeat) {
                val repeat = overview.playbackState?.repeatMode ?: "off"
                Text(
                    when (repeat) {
                        "one" -> "Повтор: одного"
                        "all" -> "Повтор: очереди"
                        else -> "Повтор: выкл."
                    }
                )
            }
        }

        if (overview.isOfflineCopy) {
            Text(
                "Нет соединения с сервером. Изменения хранятся локально.",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall
            )
        } else if (overview.pendingOperations > 0) {
            Text(
                "Ожидают синхронизации: ${overview.pendingOperations}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (overview.items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Очередь пуста. Добавляйте композиции из каталога.",
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(overview.items, key = { it.itemId }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onPlayItem(item) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.displayTitle ?: item.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${formatDuration(item.durationMs)} • ${item.containerFormat ?: item.audioCodec ?: "аудио"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            TextButton(onClick = { onRemove(item) }) {
                                Text("Удалить")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.TrackDetails(
    track: CatalogueTrackDetail,
    files: List<CatalogueAudioFile>,
    onPlayFile: (CatalogueAudioFile) -> Unit,
    onAddToQueue: (CatalogueAudioFile) -> Unit
) {
    Text(track.title, style = MaterialTheme.typography.headlineSmall)
    Text("Композиция ${track.trackNumberText}")
    Text("Длительность: ${formatDuration(track.lengthMs)}")
    Spacer(modifier = Modifier.height(16.dp))
    Text("Аудиофайлы", style = MaterialTheme.typography.titleMedium)
    if (files.isEmpty()) {
        EmptyLibraryMessage("На сервере пока нет связанного аудиофайла.")
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(files, key = { it.id }) { file ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.fileName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOfNotNull(
                                    file.containerFormat,
                                    file.audioCodec,
                                    file.sampleRateHz?.let { "${it / 1000.0} кГц" },
                                    file.channels?.let { "${it} канал(а)" }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "${formatBytes(file.fileSizeBytes)} • ${formatDuration(file.durationMs)} • ${file.scanStatus}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(
                                onClick = { onPlayFile(file) },
                                enabled = file.scanStatus == "indexed"
                            ) {
                                Text("Слушать")
                            }
                            TextButton(
                                onClick = { onAddToQueue(file) },
                                enabled = file.scanStatus == "indexed"
                            ) {
                                Text("В очередь")
                            }
                        }
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        "Воспроизводится оригинальный файл с сервера без предварительной конвертации.",
        color = MaterialTheme.colorScheme.secondary,
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun TrackRow(track: CatalogueTrack, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(track.trackNumberText, style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${formatDuration(track.lengthMs)} • аудиофайлов: ${track.fileCount}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun CatalogueListHeader(title: String, shown: Int, total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text("$shown из $total", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CatalogueCard(
    title: String,
    subtitle: String,
    artworkUrl: String? = null,
    serverUrl: String = "",
    token: String = "",
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(
                artworkUrl = artworkUrl,
                serverUrl = serverUrl,
                token = token,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onClick != null) {
                Text("›", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun Artwork(
    artworkUrl: String?,
    serverUrl: String,
    token: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedUrl = remember(artworkUrl, serverUrl) {
        when {
            artworkUrl.isNullOrBlank() -> null
            artworkUrl.startsWith("https://", ignoreCase = true) ||
                artworkUrl.startsWith("http://", ignoreCase = true) -> artworkUrl
            else -> serverUrl.trimEnd('/') + "/" + artworkUrl.trimStart('/')
        }
    }
    val request = remember(resolvedUrl, token) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .addHeader("Authorization", "Bearer $token")
                .crossfade(true)
                .build()
        }
    }

    // Keep the placeholder underneath the image: it remains visible while
    // loading and whenever the server has no artwork or the request fails.
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "♪",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = "Обложка",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.EmptyLibraryMessage(message: String) {
    Box(
        modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(message, color = MaterialTheme.colorScheme.secondary)
    }
}

private fun String.toRussianType(): String = when (this) {
    "artist" -> "Исполнитель"
    "album_group" -> "Альбом"
    "release" -> "Издание"
    "track" -> "Композиция"
    "genre" -> "Жанр"
    else -> this
}

private fun formatDuration(milliseconds: Long?): String {
    if (milliseconds == null || milliseconds < 0) return "—"
    val seconds = milliseconds / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f ГБ", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format("%.1f МБ", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format("%.1f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}
