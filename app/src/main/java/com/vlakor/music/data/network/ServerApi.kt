package com.vlakor.music.data.network

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

data class ServerInfo(
    @SerializedName("server_id") val serverId: String,
    @SerializedName("application_version") val applicationVersion: String,
    @SerializedName("api_version") val apiVersion: String,
    val capabilities: List<String> = emptyList()
)

data class LoginRequest(
    val username: String,
    val password: String,
    @SerializedName("client_type") val clientType: String = "native",
    val platform: String = "android",
    @SerializedName("device_name") val deviceName: String,
    @SerializedName("device_id") val deviceId: String? = null
)

data class ServerUser(
    val id: String,
    val username: String,
    val role: String
)

data class ServerSession(
    val id: String,
    @SerializedName("device_id") val deviceId: String? = null,
    @SerializedName("expires_at") val expiresAt: String
)

data class LoginResponse(
    val user: ServerUser,
    val session: ServerSession,
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("token_type") val tokenType: String? = null
)

data class CurrentSessionResponse(
    val user: ServerUser,
    val session: ServerSession
)

interface ServerApi {
    @GET("api/v1/server")
    suspend fun getServerInfo(): ServerInfo

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("api/v1/auth/session")
    suspend fun getCurrentSession(
        @Header("Authorization") authorization: String
    ): CurrentSessionResponse

    @POST("api/v1/auth/logout")
    suspend fun logout(
        @Header("Authorization") authorization: String
    ): Response<Unit>
}
