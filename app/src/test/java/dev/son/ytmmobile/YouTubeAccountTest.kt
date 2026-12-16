package dev.son.ytmmobile

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class YouTubeAccountTest {
    @Test fun liveRadioBlendsWithSimulatedLikesAndDisconnects() {
        org.junit.Assume.assumeTrue(System.getenv("LIVE_MUSIC_TEST") == "1")
        val seed = Music.search("Bước qua mùa cô đơn").first()
        val liked = Music.search("Có em chờ").first { it.id != seed.id }
        try {
            YouTubeAccount.use(MusicProfile("test","Test",listOf(liked)))
            val songs = YouTubeAccount.radio(seed.id)
            assertTrue(songs.size >= 3)
            assertEquals(songs.size,songs.map { it.id }.distinct().size)
            assertFalse(songs.any { it.id == seed.id || it.id == liked.id })
        } finally {
            YouTubeAccount.use(null)
        }
        assertNull(YouTubeAccount.current)
    }
    @Test fun interleaveRespectingSeedAndDuplicates() {
        fun song(i:Int) = Song(i.toString(),"","")
        val primary = listOf(1,2,3,4,5).map(::song)
        val personal = listOf(1,0,9,9,8).map(::song)
        assertEquals(listOf(1,2,9,3,4,8,5).map(::song), YouTubeAccount.interleave(primary,personal,setOf("0")))
        assertEquals(primary, YouTubeAccount.interleave(primary,emptyList(),emptySet()))
    }
    private val channel = JSONObject("""{"items":[{"id":"UCabc","snippet":{"title":"Nhạc Việt"}}]}""")
    @Test fun changedChannelCannotReadLikes() {
        var calls = 0
        assertThrows(ChannelChanged::class.java) {
            YouTubeAccount.load("UCdifferent") { calls++; channel }
        }
        assertEquals(1,calls)
    }
    @Test fun sameChannelRestores() {
        val restored = YouTubeAccount.load("UCabc") { if (it.startsWith("channels")) channel else JSONObject() }
        assertEquals("UCabc",restored.channelId)
    }
    private fun video(id:String,category:String="10") =
        """{"id":"$id","snippet":{"categoryId":"$category","title":"Nhạc","channelTitle":"Vũ - Topic"}}"""

    @Test fun likedMusicOnlyAndOpaquePagination() {
        val paths = mutableListOf<String>()
        val song = video("abcdefghijk")
        val other = video("abcdefghij2","20")
        val profile = YouTubeAccount.load { path ->
            paths.add(path)
            when (paths.size) {
                1 -> channel
                2 -> JSONObject("""{"items":[$song,$other,{},${video("bad")}],"nextPageToken":"a+b&c"}""")
                else -> JSONObject("""{"items":[$song,${video("abcdefghij3")}],"nextPageToken":"a+b&c"}""")
            }
        }
        assertEquals(3,paths.size)
        assertTrue(paths.first().contains("mine=true"))
        assertTrue(paths.last().contains("myRating=like"))
        assertTrue(paths.last().endsWith("pageToken=a%2Bb%26c"))
        assertEquals("Nhạc Việt",profile.name)
        assertEquals(listOf("abcdefghijk","abcdefghij3"),profile.likes.map { it.id })
        assertEquals("Vũ",profile.likes.first().artist)
    }

    @Test fun noLikesKeepsChannel() {
        val profile = YouTubeAccount.load { if (it.startsWith("channels")) channel else JSONObject() }
        assertTrue(profile.likes.isEmpty())
        assertEquals("UCabc",profile.channelId)
    }

    @Test(expected=IOException::class) fun noChannelDoesNotAuthenticate() {
        YouTubeAccount.load { JSONObject("""{"items":[]}""") }
    }

    @Test fun capAtFivePages() {
        var count=0
        YouTubeAccount.load {
            if (it.startsWith("channels")) channel else JSONObject().put("nextPageToken", (++count).toString())
        }
        assertEquals(5,count)
    }

    @Test fun expiredToken() {
        val e = assertThrows(GoogleFailure::class.java) {
            YouTubeAccount.load { throw GoogleFailure(401,"secret") }
        }
        assertTrue(e.explanation.contains("hết hạn"))
        assertFalse(e.toString().contains("secret"))
    }
}
