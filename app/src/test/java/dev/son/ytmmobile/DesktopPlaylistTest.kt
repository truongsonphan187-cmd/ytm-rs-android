package dev.son.ytmmobile

import org.junit.Assert.*
import org.junit.Test

class DesktopPlaylistTest {
    @Test fun orderedDuplicatesAndUnicode() {
        val row = """{"videoId":"1234567890a","artists":["Vũ.","Hà"],"title":"Một ngày","url":"https://example.org"}"""
        val file = """{"name":"Nhạc Việt","tracks":[$row,$row]}"""
        val list = DesktopPlaylist.read(file.byteInputStream())
        assertEquals("Nhạc Việt",list.name)
        assertEquals(2,list.songs.size)
        assertEquals("Vũ., Hà",list.songs.first().artist)
        assertEquals(list.songs.first(),list.songs.last())
        assertFalse(list.songs.first().artwork.contains("example.org"))
    }
    @Test(expected=IllegalArgumentException::class) fun invalidId() {
        DesktopPlaylist.read("""{"name":"X","tracks":[{"videoId":"../bad"}]}""".byteInputStream())
    }
    @Test(expected=IllegalArgumentException::class) fun oversize() {
        DesktopPlaylist.read(ByteArray(4*1024*1024+1).inputStream())
    }
    @Test fun mixUsesAllSeedsWithoutRepeats() {
        fun s(i: Int) = Song(i.toString(),"","")
        val stations = listOf(listOf(s(1),s(4),s(7)),listOf(s(2),s(5),s(4)),listOf(s(3),s(6)))
        assertEquals(listOf(s(4),s(5),s(6),s(7)),DesktopPlaylist.mix(stations,setOf("1","2","3")))
    }
}
