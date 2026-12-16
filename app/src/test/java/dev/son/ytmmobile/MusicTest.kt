package dev.son.ytmmobile

import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*
import java.io.IOException

class MusicTest {
    @Test fun blocksFromSeekToEnd() {
        val info = StreamInfo("https://example.org", 300000, 251)
        assertEquals(500L..262643L,info.block(500,300000))
        assertEquals(262644L..299999L,info.block(262644,300000))
        assertEquals(299999L..299999L,info.block(299999,300000))
        assertEquals(100L..109L,info.block(100,110))
    }
    @Test fun acceptOnlySongLinks() {
        val id = "abcDE-123_4"
        assertEquals(id,Music.sharedId("Nhạc hay https://music.youtube.com/watch?si=ignore&v=$id&list=RD"))
        assertEquals(id,Music.sharedId("https://youtu.be/$id?si=ignore"))
        assertNull(Music.sharedId("https://music.youtube.com.invalid/watch?v=$id"))
        assertNull(Music.sharedId("https://youtube.com@invalid.com/watch?v=$id"))
        assertNull(Music.sharedId("https://music.youtube.com/watch?v=invalid"))
    }
    @Test fun parseSearchAndRadio() {
        val search = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"abcdefghijk"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Một ngày"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Hạ An"}]}}}]}}"""
        val radio = """{"playlistPanelVideoRenderer":{"videoId":"01234567890","title":{"runs":[{"text":"Bài sau"}]}}}"""
        val songs = Music.parse(JSONObject("""{"contents":[$search,$search,{},$radio]}"""))
        assertEquals(listOf(Song("abcdefghijk","Một ngày","Hạ An"), Song("01234567890","Bài sau","")),songs)
    }
    @Test fun preferOpusAndRejectForeignHosts() {
        val result = JSONObject("""{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[
          {"itag":140,"contentLength":"999","url":"https://a.googlevideo.com/aac"},
          {"itag":251,"contentLength":"999","url":"https://a.googlevideo.com.invalid/bad"},
          {"itag":251,"contentLength":"999","url":"https://a.googlevideo.com/opus"}]}}""")
        assertEquals("https://a.googlevideo.com/opus",Music.audio(result).url)
        assertEquals(140,Music.audio(result,140).tag)
    }
    @Test(expected=IOException::class) fun blocked() {
        Music.audio(JSONObject("""{"playabilityStatus":{"status":"LOGIN_REQUIRED"}}"""))
    }
    @Test fun guestSmoke() {
        org.junit.Assume.assumeTrue(System.getenv("LIVE_MUSIC_TEST") == "1")
        val songs = Music.search("Có em chờ")
        assertTrue("search empty",songs.isNotEmpty())
        val seed = songs.first().id
        val radio = Music.sharedRadio(seed)
        assertTrue("empty radio",radio.size > 1)
        assertEquals(seed,radio.first().id)
        assertEquals(1,radio.count { it.id == seed })
        val url = Music.stream(seed).url+"&range=0-8191"
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout=10000
            c.readTimeout=15000
            c.setRequestProperty("User-Agent",Music.UA)
            assertTrue("audio HTTP ${c.responseCode}", c.responseCode in 200..206)
            assertTrue(c.contentType.startsWith("audio/"))
            assertEquals(8192,c.contentLength)
            assertEquals(8192,c.inputStream.use { it.readNBytes(8192).size })
        } finally { c.disconnect() }
    }
}
