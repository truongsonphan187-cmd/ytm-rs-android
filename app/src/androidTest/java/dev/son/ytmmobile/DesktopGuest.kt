// SPDX-License-Identifier: GPL-3.0-only
// Test reference for ytm-rs 6a6d49b: ytm::radio, panel_page and ytmapi::call.
// First guest page; no account authentication, server history or cached PC responses.
package dev.son.ytmmobile

import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.TimeZone
import org.json.JSONObject

object DesktopGuest {
    private const val ORIGIN = "https://music.youtube.com"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    private fun connect(path: String) = (URL(ORIGIN + path).openConnection() as HttpsURLConnection).apply {
        setRequestProperty("User-Agent",UA)
        connectTimeout=10000
        readTimeout=15000
    }
    fun next(seed: String): List<String> {
        val start = connect("/")
        val html = try { start.inputStream.bufferedReader().use { it.readText() } } finally { start.disconnect() }
        fun field(name: String) = html.substringAfter("\"$name\":\"", "").substringBefore('"')
        val version = field("INNERTUBE_CLIENT_VERSION")
        val visitor = field("VISITOR_DATA")
        check(version.isNotBlank())
        val tz = TimeZone.getDefault()
        val client = JSONObject().put("clientName","WEB_REMIX").put("clientVersion",version)
            .put("platform","DESKTOP").put("originalUrl",ORIGIN).put("visitorData",visitor)
            .put("hl","vi").put("gl","VN").put("timeZone",tz.id)
            .put("utcOffsetMinutes",tz.getOffset(System.currentTimeMillis())/60000)
        val context = JSONObject().put("client",client).put("request",JSONObject().put("useSsl",true))
            .put("user",JSONObject().put("lockedSafetyMode",false))
        val body = JSONObject().put("playlistId","RDAMVM$seed").put("params","wAEB8gECeAE%3D")
            .put("enablePersistentPlaylistPanel",true).put("isAudioOnly",true)
            .put("tunerSettingValue","AUTOMIX_SETTING_NORMAL").put("context",context)
        val c = connect("/youtubei/v1/next?prettyPrint=false")
        val json = try {
            c.doOutput=true
            c.setRequestProperty("Content-Type","application/json")
            for (header in listOf("Origin","X-Origin","Referer")) c.setRequestProperty(header,ORIGIN)
            c.setRequestProperty("X-YouTube-Client-Name","67")
            c.setRequestProperty("X-YouTube-Client-Version",version)
            if (visitor.isNotBlank()) c.setRequestProperty("X-Goog-Visitor-Id",visitor)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
        val content = json.getJSONObject("contents").getJSONObject("singleColumnMusicWatchNextResultsRenderer")
            .getJSONObject("tabbedRenderer").getJSONObject("watchNextTabbedResultsRenderer")
            .getJSONArray("tabs").getJSONObject(0).getJSONObject("tabRenderer").getJSONObject("content")
            .getJSONObject("musicQueueRenderer").getJSONObject("content").getJSONObject("playlistPanelRenderer")
            .getJSONArray("contents")
        val tracks = (0 until content.length()).mapNotNull { i ->
            val row = content.getJSONObject(i)
            val item = (row.optJSONObject("playlistPanelVideoWrapperRenderer")?.optJSONObject("primaryRenderer")
                ?: row).optJSONObject("playlistPanelVideoRenderer") ?: return@mapNotNull null
            val endpoint = item.optJSONObject("navigationEndpoint").toString()
            item.getString("videoId") to listOf("MUSIC_VIDEO_TYPE_OMV","MUSIC_VIDEO_TYPE_UGC","MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC").any { endpoint.contains(it) }
        }
        return tracks.filterNot { it.second }.ifEmpty { tracks }.map { it.first }
    }
}
