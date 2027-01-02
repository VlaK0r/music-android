package com.vlakor.music.playback

import com.vlakor.music.data.network.ServerUrl

/**
 * Resolve only the server's documented audio endpoint. Do not accept an
 * arbitrary URL from catalogue metadata for an authenticated media request.
 */
internal fun resolveStreamUrl(serverUrl: String, streamPath: String): String {
    val path = streamPath.trim().removePrefix("/")
    require(Regex("api/v1/files/[A-Za-z0-9-]+/stream").matches(path)) {
        "The server returned an invalid audio stream path."
    }
    return ServerUrl.normalize(serverUrl) + path
}
