package com.vlakor.music.data.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET

data class ServerIdentity(
    @SerializedName("server_id") val serverId: String
)

interface ServerApi {
    @GET("api/v1/server")
    suspend fun getServerIdentity(): ServerIdentity
}
