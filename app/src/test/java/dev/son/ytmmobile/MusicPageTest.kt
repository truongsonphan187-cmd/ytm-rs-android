package dev.son.ytmmobile

import org.junit.Assert.*
import org.junit.Test

class MusicPageTest {
    @Test fun restrictOrigins() {
        assertEquals("music.youtube.com",MusicPage.host(MusicPage.HOME))
        assertEquals("accounts.google.com",MusicPage.host(MusicPage.SIGN_IN))
        listOf("https://music.youtube.com.fake.org", "http://music.youtube.com",
            "https://accounts.google.com@fake.org","https://fake.org@music.youtube.com",
            "https://music.youtube.com:9443/", "file:///temp", "javascript:alert(1)",
            "https://fake.org\\@music.youtube.com",null).forEach { assertNull(MusicPage.host(it)) }
    }
    @Test fun onlyVideoIdsCanOpenRadio() {
        assertEquals("https://music.youtube.com/watch?v=abc1234-567&list=RDAMVMabc1234-567",
            MusicPage.radioUrl("abc1234-567"))
        assertEquals(MusicPage.HOME,MusicPage.radioUrl("abc1234-567&other=1"))
    }
    @Test fun preserveOrderAndUnicode() {
        val list = MusicPage.songs("""[["abcdefghijk","Một","Hà • 321 plays"],["12345678901","Hai","An"],["abcdefghijk","Một","Hà"]]""")
        assertEquals(listOf("Một","Hai","Một"),list.map{it.title})
        assertEquals("Hà",list.first().artist)
    }
    @Test fun ignoreMalformedRows() {
        listOf("null","not JSON","{}","[null]", """[["https://example.org","X"],["abcdefghijk",""]]""")
            .forEach { assertTrue(MusicPage.songs(it).isEmpty()) }
    }
}
