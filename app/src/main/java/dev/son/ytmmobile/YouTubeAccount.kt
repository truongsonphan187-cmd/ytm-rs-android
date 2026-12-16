package dev.son.ytmmobile

import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

data class MusicProfile(val channelId: String, val name: String, val likes: List<Song>)

class GoogleFailure(val code: Int, val reason: String) : IOException("YouTube HTTP $code") {
    val explanation get() = when {
        code == 401 -> "Quyền truy cập đã hết hạn. Hãy kết nối lại."
        reason == "quotaExceeded" -> "YouTube đã hết hạn mức hôm nay. Hãy thử lại sau."
        reason == "accessNotConfigured" -> "Dự án Google chưa bật YouTube Data API."
        code == 403 -> "Chưa được phép đọc YouTube. Hãy kiểm tra quyền trên Google."
        else -> "YouTube chưa phản hồi. Hãy thử lại sau."
    }
}

class ChannelChanged : IOException("YouTube channel changed")

object YouTubeAccount {
    @Volatile var current: MusicProfile? = null
        private set
    fun use(profile: MusicProfile?) { current = profile }

    fun interleave(primary: List<Song>, personal: List<Song>, exclude: Set<String>): List<Song> {
        val used = exclude.toMutableSet()
        val extra = personal.iterator()
        return buildList {
            var count = 0
            for (song in primary) {
                if (!used.add(song.id)) continue
                add(song)
                if (++count % 2 == 0) {
                    while (extra.hasNext()) {
                        val next = extra.next()
                        if (used.add(next.id)) { add(next); break }
                    }
                }
            }
        }
    }

    fun radio(seed: String): List<Song> {
        val profile = current
        val primary = Music.radio(seed).filterNot { it.id == seed }
        val liked = profile?.likes?.filterNot { it.id == seed }?.randomOrNull() ?: return primary
        if (profile !== current || primary.isEmpty()) return primary
        val extra = runCatching { Music.radio(liked.id) }.getOrDefault(emptyList())
        if (profile !== current) return primary
        return interleave(primary,extra,setOf(seed,liked.id))
    }

    const val SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
    private const val API = "https://www.googleapis.com/youtube/v3/"
    private val validId = Regex("[A-Za-z0-9_-]{11}")

    // Only the two fixed Data API endpoints below receive the short-lived access token.
    fun read(token: String, expectedChannel: String?): MusicProfile = load(expectedChannel) { path ->
        val connection = URL(API + path).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 10000
            connection.readTimeout = 12000
            connection.setRequestProperty("Authorization","Bearer $token")
            val code = connection.responseCode
            if (code != 200) {
                val reason = runCatching {
                    val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    JSONObject(body).getJSONObject("error").getJSONArray("errors").getJSONObject(0).optString("reason")
                }.getOrDefault("")
                throw GoogleFailure(code,reason)
            }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }

    internal fun load(expectedChannel: String? = null, get: (String) -> JSONObject): MusicProfile {
        val channels = get("channels?part=snippet&mine=true&fields=items(id,snippet(title))")
            .optJSONArray("items")
        val channel = channels?.optJSONObject(0) ?: throw IOException("No channel")
        val name = channel.getJSONObject("snippet").getString("title")
        val id = channel.getString("id")
        require(name.isNotBlank() && id.isNotBlank())
        if (expectedChannel != null && expectedChannel != id) throw ChannelChanged()
        val songs = linkedMapOf<String,Song>()
        var page = ""
        val pages = mutableSetOf<String>()
        while (songs.size < 60 && pages.size < 5 && pages.add(page)) {
            val suffix = if (page.isBlank()) "" else "&pageToken=" + URLEncoder.encode(page,"UTF-8")
            val response = get("videos?part=snippet&myRating=like&maxResults=50&fields=nextPageToken,items(id,snippet(title,channelTitle,categoryId))$suffix")
            val items = response.optJSONArray("items")
            for (index in 0 until (items?.length() ?: 0)) {
                val video = items?.optJSONObject(index) ?: continue
                val snippet = video.optJSONObject("snippet") ?: continue
                val videoId = video.optString("id")
                val title = snippet.optString("title")
                if (snippet.optString("categoryId") != "10" || !validId.matches(videoId) || title.isBlank()) continue
                songs.putIfAbsent(videoId,Song(videoId,title,snippet.optString("channelTitle").removeSuffix(" - Topic"),
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"))
            }
            page = response.optString("nextPageToken")
            if (page.isBlank()) break
        }
        return MusicProfile(id,name,songs.values.toList())
    }
}
