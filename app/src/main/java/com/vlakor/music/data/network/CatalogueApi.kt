package com.vlakor.music.data.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

data class CataloguePageInfo(
    val limit: Int,
    val offset: Int,
    val total: Int,
    @SerializedName("has_more") val hasMore: Boolean = false
)

data class ArtistCredit(
    @SerializedName("display_name") val displayName: String,
    @SerializedName("sort_name") val sortName: String? = null
)

data class CatalogueArtist(
    val id: String,
    val name: String,
    @SerializedName("sort_name") val sortName: String? = null,
    val disambiguation: String? = null,
    @SerializedName("artist_type") val artistType: String? = null
)

data class CatalogueArtistPage(
    val items: List<CatalogueArtist>,
    val page: CataloguePageInfo
)

data class CatalogueAlbumGroup(
    val id: String,
    val title: String,
    @SerializedName("artist_credit") val artistCredit: ArtistCredit? = null,
    @SerializedName("primary_type") val primaryType: String? = null,
    @SerializedName("secondary_types") val secondaryTypes: List<String> = emptyList(),
    @SerializedName("release_count") val releaseCount: Int = 0,
    @SerializedName("artwork_url") val artworkUrl: String? = null
)

data class CatalogueAlbumGroupPage(
    val items: List<CatalogueAlbumGroup>,
    val page: CataloguePageInfo
)

data class CatalogueGenre(
    val id: String,
    val name: String
)

data class CatalogueGenrePage(
    val items: List<CatalogueGenre>,
    val page: CataloguePageInfo
)

data class CatalogueRelease(
    val id: String,
    @SerializedName("album_group_id") val albumGroupId: String,
    val title: String,
    @SerializedName("artist_credit") val artistCredit: ArtistCredit? = null,
    @SerializedName("release_date_text") val releaseDateText: String? = null,
    @SerializedName("country_code") val countryCode: String? = null,
    @SerializedName("artwork_url") val artworkUrl: String? = null
)

data class CatalogueReleasePage(
    val items: List<CatalogueRelease>,
    val page: CataloguePageInfo
)

data class CatalogueReleaseMedium(
    val id: String,
    val position: Int,
    val format: String? = null,
    val title: String? = null,
    val tracks: List<CatalogueTrack> = emptyList()
)

data class CatalogueReleaseDetail(
    val id: String,
    @SerializedName("album_group_id") val albumGroupId: String,
    val title: String,
    @SerializedName("artist_credit") val artistCredit: ArtistCredit? = null,
    @SerializedName("release_date_text") val releaseDateText: String? = null,
    @SerializedName("country_code") val countryCode: String? = null,
    @SerializedName("artwork_url") val artworkUrl: String? = null,
    val media: List<CatalogueReleaseMedium> = emptyList()
)

data class CatalogueTrack(
    val id: String,
    @SerializedName("medium_id") val mediumId: String,
    val position: Int,
    @SerializedName("track_number_text") val trackNumberText: String,
    val title: String,
    @SerializedName("length_ms") val lengthMs: Long? = null,
    @SerializedName("file_count") val fileCount: Int = 0,
    val recording: CatalogueRecording? = null
)

data class CatalogueRecording(
    val id: String,
    val title: String,
    @SerializedName("length_ms") val lengthMs: Long? = null
)

data class CatalogueAudioFile(
    val id: String,
    @SerializedName("file_name") val fileName: String,
    @SerializedName("file_size_bytes") val fileSizeBytes: Long,
    @SerializedName("container_format") val containerFormat: String? = null,
    @SerializedName("audio_codec") val audioCodec: String? = null,
    @SerializedName("duration_ms") val durationMs: Long? = null,
    @SerializedName("bitrate_bps") val bitrateBps: Long? = null,
    @SerializedName("sample_rate_hz") val sampleRateHz: Int? = null,
    val channels: Int? = null,
    @SerializedName("scan_status") val scanStatus: String,
    @SerializedName("stream_url") val streamUrl: String
)

data class CatalogueAudioFileList(
    val items: List<CatalogueAudioFile>
)

data class CatalogueTrackDetail(
    val id: String,
    @SerializedName("medium_id") val mediumId: String,
    val position: Int,
    @SerializedName("track_number_text") val trackNumberText: String,
    val title: String,
    @SerializedName("length_ms") val lengthMs: Long? = null,
    @SerializedName("file_count") val fileCount: Int = 0,
    val recording: CatalogueRecording? = null
)

data class CatalogueSearchResult(
    @SerializedName("resource_type") val resourceType: String,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    @SerializedName("artwork_url") val artworkUrl: String? = null
)

data class CatalogueSearchPage(
    val items: List<CatalogueSearchResult>,
    val page: CataloguePageInfo
)

interface CatalogueApi {
    @GET("api/v1/artists")
    suspend fun listArtists(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "sort_name",
        @Query("order") order: String = "asc"
    ): CatalogueArtistPage

    @GET("api/v1/album-groups")
    suspend fun listAlbumGroups(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "title",
        @Query("order") order: String = "asc",
        @Query("artist_id") artistId: String? = null
    ): CatalogueAlbumGroupPage

    @GET("api/v1/genres")
    suspend fun listGenres(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "name",
        @Query("order") order: String = "asc"
    ): CatalogueGenrePage

    @GET("api/v1/artists/{artistId}")
    suspend fun getArtist(
        @Header("Authorization") authorization: String,
        @Path("artistId") artistId: String
    ): CatalogueArtist

    @GET("api/v1/album-groups/{albumGroupId}")
    suspend fun getAlbumGroup(
        @Header("Authorization") authorization: String,
        @Path("albumGroupId") albumGroupId: String
    ): CatalogueAlbumGroup

    @GET("api/v1/releases")
    suspend fun listReleases(
        @Header("Authorization") authorization: String,
        @Query("album_group_id") albumGroupId: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "date",
        @Query("order") order: String = "asc"
    ): CatalogueReleasePage

    @GET("api/v1/releases/{releaseId}")
    suspend fun getRelease(
        @Header("Authorization") authorization: String,
        @Path("releaseId") releaseId: String
    ): CatalogueReleaseDetail

    @GET("api/v1/tracks/{trackId}")
    suspend fun getTrack(
        @Header("Authorization") authorization: String,
        @Path("trackId") trackId: String
    ): CatalogueTrackDetail

    @GET("api/v1/tracks/{trackId}/files")
    suspend fun getTrackFiles(
        @Header("Authorization") authorization: String,
        @Path("trackId") trackId: String
    ): CatalogueAudioFileList

    @GET("api/v1/search")
    suspend fun search(
        @Header("Authorization") authorization: String,
        @Query("q") query: String,
        @Query("types") types: String = "artist,album_group,release,track,genre",
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): CatalogueSearchPage
}
