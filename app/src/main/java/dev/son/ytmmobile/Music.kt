// SPDX-License-Identifier: GPL-3.0-only
// Guest request formats adapted from grapedjuice/ytm-rs 6a6d49b, ytm.rs and innertube.rs.
package dev.son.ytmmobile

import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject

data class Song(val id: String, val title: String, val artist: String, val artwork: String = "")

private fun JSONArray?.objects() = (0 until (this?.length() ?: 0)).mapNotNull { this?.optJSONObject(it) }
private fun JSONObject.child(name: String) = optJSONObject(name) ?: JSONObject()
private fun JSONObject.runs() = optJSONArray("runs").objects().joinToString("") { it.optString("text") }

class Unavailable : IOException("Bài này chưa phát được ở chế độ khách")

object Music {
    const val UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
    private const val HOST = "https://music.youtube.com"
    private val idPattern = Regex("[a-zA-Z0-9_-]{11}")
    private val config by lazy {
        val home = runCatching { request(HOST) }.getOrDefault("")
        fun field(key: String) = home.substringAfter("\"$key\":\"", "").substringBefore('"')
        field("INNERTUBE_CLIENT_VERSION").ifBlank { "1.20261006.10.00" } to field("VISITOR_DATA")
    }

    private fun request(url: String, body: JSONObject? = null, player: Boolean = false): String {
        val c = URL(url).openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", UA)
            if (body != null) {
                val (version, visitor) = config
                val client = JSONObject().put("clientName", if (player) "VISIONOS" else "WEB_REMIX")
                    .put("clientVersion", if (player) "1.02" else version)
                    .put("hl", "vi").put("gl", "VN").put("visitorData", visitor)
                if (player) client.put("deviceMake","Apple").put("deviceModel","RealityDevice17,1")
                    .put("osName","visionOS").put("osVersion","26.5.23O471").put("userAgent",UA)
                body.put("context", JSONObject().put("client", client))
                c.doOutput = true
                c.setRequestProperty("Content-Type","application/json")
                c.setRequestProperty("Origin",if (player) "https://www.youtube.com" else HOST)
                c.setRequestProperty("X-YouTube-Client-Name", if (player) "101" else "67")
                c.setRequestProperty("X-YouTube-Client-Version", client.getString("clientVersion"))
                if (visitor.isNotBlank()) c.setRequestProperty("X-Goog-Visitor-Id", visitor)
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    fun search(query: String) = parse(JSONObject(request("$HOST/youtubei/v1/search?prettyPrint=false",
        JSONObject().put("query",query).put("params","EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"))))

    fun sharedId(text: String): String? {
        val pattern = Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)
        for (match in pattern.findAll(text.take(8192))) {
            val uri = runCatching { java.net.URI(match.value.trimEnd('.', ',', ')', '>')) }.getOrNull() ?: continue
            if (uri.userInfo != null || uri.port != -1) continue
            val id = when (uri.host?.lowercase()) {
                "youtu.be" -> uri.path.removePrefix("/")
                "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com" -> {
                    if (uri.path != "/watch") continue
                    uri.rawQuery?.split("&")?.firstOrNull { it.startsWith("v=") }?.drop(2)
                }
                else -> null
            }
            if (id != null && idPattern.matches(id)) return id
        }
        return null
    }

    fun radio(seed: String) = parse(JSONObject(request("$HOST/youtubei/v1/next?prettyPrint=false",
        JSONObject().put("playlistId","RDAMVM$seed").put("params","wAEB8gECeAE%3D")
            .put("enablePersistentPlaylistPanel",true).put("isAudioOnly",true)
            .put("tunerSettingValue","AUTOMIX_SETTING_NORMAL"))))

    fun sharedRadio(id: String): List<Song> {
        require(idPattern.matches(id))
        val songs = radio(id)
        val seed = songs.firstOrNull { it.id == id } ?: run {
            val meta = JSONObject(request("https://www.youtube.com/oembed?url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3D$id&format=json"))
            Song(id,meta.getString("title"),meta.optString("author_name"),meta.optString("thumbnail_url"))
        }
        return listOf(seed) + songs.filter { it.id != id }
    }

    fun parse(root: JSONObject): List<Song> {
        val songs = linkedMapOf<String,Song>()
        fun visit(node: Any?) {
            when (node) {
                is JSONArray -> node.objects().forEach { visit(it) }
                is JSONObject -> {
                    val row = node.optJSONObject("musicResponsiveListItemRenderer")
                    val panel = node.optJSONObject("playlistPanelVideoRenderer")
                    if (row == null && panel == null) {
                        node.keys().forEach { visit(node.opt(it)) }
                        return
                    }
                    val columns = row?.optJSONArray("flexColumns").objects().map {
                        it.child("musicResponsiveListItemFlexColumnRenderer").child("text").runs()
                    }
                    val id = panel?.optString("videoId") ?: row!!.child("playlistItemData").optString("videoId")
                    val title = panel?.child("title")?.runs() ?: columns.getOrNull(0).orEmpty()
                    val artist = panel?.child("shortBylineText")?.runs() ?: columns.getOrNull(1).orEmpty().substringBefore(" • ")
                    val picture = panel?.child("thumbnail") ?: row!!.child("thumbnail").child("musicThumbnailRenderer").child("thumbnail")
                    val art = picture.optJSONArray("thumbnails").objects().lastOrNull()?.optString("url").orEmpty()
                    if (idPattern.matches(id) && title.isNotBlank()) songs.putIfAbsent(id, Song(id,title,artist,art))
                }
            }
        }
        visit(root.opt("contents"))
        return songs.values.toList()
    }

    fun stream(id: String, tag: Int? = null): StreamInfo {
        require(idPattern.matches(id))
        val result = JSONObject(request("https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            JSONObject().put("videoId",id),true))
        return audio(result,tag)
    }

    fun audio(result: JSONObject, requiredTag: Int? = null): StreamInfo {
        if (result.child("playabilityStatus").optString("status") != "OK") throw Unavailable()
        val formats = result.child("streamingData").optJSONArray("adaptiveFormats").objects()
        for (tag in listOf(251,140,139)) {
            if (requiredTag != null && tag != requiredTag) continue
            val choices = formats.filter { it.optInt("itag") == tag }
                .sortedByDescending { it.child("audioTrack").optBoolean("audioIsDefault") }
            for (format in choices) {
                val url = format.optString("url")
                val size = format.optLong("contentLength")
                if (size > 0 && url.startsWith("https://") && URL(url).host.endsWith(".googlevideo.com")) return StreamInfo(url,size,tag)
            }
        }
        throw IOException("Không tìm thấy luồng âm thanh trực tiếp")
    }
}
