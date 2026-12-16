package dev.son.ytmmobile

import java.io.InputStream
import org.json.JSONObject

data class DesktopPlaylist(val name: String, val songs: List<Song>) {
    companion object {
        private val allowed = Regex("[A-Za-z0-9_-]{11}")
        private const val MAX = 4 * 1024 * 1024
        fun read(input: InputStream): DesktopPlaylist {
            val data = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(data.size() + count <= MAX) { "size" }
                data.write(buffer, 0, count)
            }
            val root = JSONObject(data.toString("UTF-8").removePrefix("\uFEFF"))
            val list = root.getJSONArray("tracks")
            require(list.length() in 1..10000)
            val songs = List(list.length()) { index ->
                val row = list.getJSONObject(index)
                val id = row.getString("videoId")
                require(allowed.matches(id))
                val names = row.getJSONArray("artists")
                val artist = (0 until names.length()).joinToString(", ") { names.getString(it) }
                val title = row.getString("title")
                require(title.isNotBlank() && title.length <= 512 && artist.length <= 512)
                Song(id,title,artist,"https://i.ytimg.com/vi/$id/hqdefault.jpg")
            }
            return DesktopPlaylist(root.getString("name").take(140),songs)
        }

        // Round-robin keeps one long station from crowding out the other seeds.
        fun mix(stations: List<List<Song>>, exclude: Set<String>): List<Song> {
            val seen = exclude.toMutableSet()
            val result = mutableListOf<Song>()
            repeat(stations.maxOfOrNull { it.size } ?: 0) { i ->
                for (station in stations) {
                    val song = station.getOrNull(i) ?: continue
                    if (seen.add(song.id)) result.add(song)
                }
            }
            return result.take(60)
        }
    }
}
