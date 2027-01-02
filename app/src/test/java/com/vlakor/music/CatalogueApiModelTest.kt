package com.vlakor.music

import com.google.gson.Gson
import com.vlakor.music.data.network.CatalogueAlbumGroupPage
import com.vlakor.music.data.network.CatalogueArtistPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueApiModelTest {
    private val gson = Gson()

    @Test
    fun parsesArtistPageUsingServerFieldNames() {
        val json = """
            {
              "items": [
                {
                  "id": "artist-id",
                  "name": "Artist",
                  "sort_name": "Artist, The",
                  "disambiguation": "Live project",
                  "artist_type": "Group"
                }
              ],
              "page": {"limit": 50, "offset": 0, "total": 1, "has_more": false}
            }
        """.trimIndent()

        val result = gson.fromJson(json, CatalogueArtistPage::class.java)
        assertEquals("Artist", result.items.single().name)
        assertEquals("Artist, The", result.items.single().sortName)
        assertEquals(1, result.page.total)
        assertTrue(!result.page.hasMore)
    }

    @Test
    fun parsesAlbumGroupArtworkAndArtistCredit() {
        val json = """
            {
              "items": [
                {
                  "id": "album-id",
                  "title": "Album",
                  "artist_credit": {"display_name": "Artist", "sort_name": null},
                  "primary_type": "Album",
                  "secondary_types": [],
                  "release_count": 2,
                  "artwork_url": "/api/v1/album-groups/album-id/artwork"
                }
              ],
              "page": {"limit": 50, "offset": 0, "total": 1, "has_more": false}
            }
        """.trimIndent()

        val result = gson.fromJson(json, CatalogueAlbumGroupPage::class.java)
        assertEquals("Album", result.items.single().title)
        assertEquals("Artist", result.items.single().artistCredit?.displayName)
        assertEquals(2, result.items.single().releaseCount)
        assertEquals("/api/v1/album-groups/album-id/artwork", result.items.single().artworkUrl)
    }
}
