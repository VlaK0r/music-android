package com.vlakor.music

import com.vlakor.music.playback.resolveStreamUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaybackUriTest {
    @Test
    fun resolvesServerRelativeStreamPath() {
        assertEquals(
            "https://amusic.example.com/api/v1/files/123e4567-e89b-12d3-a456-426614174000/stream",
            resolveStreamUrl(
                "https://amusic.example.com/",
                "/api/v1/files/123e4567-e89b-12d3-a456-426614174000/stream"
            )
        )
    }

    @Test
    fun rejectsArbitraryOrUnsafeStreamUrls() {
        assertThrows(IllegalArgumentException::class.java) {
            resolveStreamUrl("https://amusic.example.com", "https://attacker.example/file.mp3")
        }
        assertThrows(IllegalArgumentException::class.java) {
            resolveStreamUrl("https://amusic.example.com", "/api/v1/files/../secret/stream")
        }
    }
}
