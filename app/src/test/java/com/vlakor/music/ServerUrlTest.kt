package com.vlakor.music

import com.vlakor.music.data.network.ServerUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ServerUrlTest {
    @Test
    fun trimsWhitespaceAndAddsTrailingSlash() {
        assertEquals(
            "https://music.example.com/",
            ServerUrl.normalize("  https://music.example.com  ")
        )
    }

    @Test
    fun preservesReverseProxyPath() {
        assertEquals(
            "https://example.com/music/",
            ServerUrl.normalize("https://example.com/music")
        )
    }

    @Test
    fun rejectsPlainHttp() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerUrl.normalize("http://192.168.1.10:8090")
        }
    }

    @Test
    fun rejectsCredentialsInUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerUrl.normalize("https://user:password@example.com")
        }
    }

    @Test
    fun rejectsQueryParameters() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerUrl.normalize("https://example.com?token=secret")
        }
    }
}
