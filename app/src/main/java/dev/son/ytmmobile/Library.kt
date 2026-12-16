package dev.son.ytmmobile

import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import android.app.Application
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.net.Uri
import androidx.core.net.toUri
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*

class Library(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("imports",0)
    var playlist by mutableStateOf<DesktopPlaylist?>(null)
        private set
    var importMessage by mutableStateOf("")
        private set
    var importing by mutableStateOf(false)
        private set

    init {
        prefs.getString("file",null)?.let { openPlaylist(it.toUri()) }
    }

    fun forget() {
        if (importing) return
        val file = prefs.getString("file",null)
        prefs.edit { remove("file") }
        if (file != null) runCatching {
            getApplication<Application>().contentResolver.releasePersistableUriPermission(file.toUri(),FLAG_GRANT_READ_URI_PERMISSION)
        }
        playlist = null
        importMessage = ""
    }

    fun openPlaylist(uri: Uri) {
        if (importing || uri.scheme != "content") return
        importing = true
        importMessage = ""
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            try {
                val parsed = withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openInputStream(uri)).use { DesktopPlaylist.read(it) }
                }
                val old = prefs.getString("file",null)
                val persisted = runCatching { resolver.takePersistableUriPermission(uri,FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
                if (persisted) {
                    prefs.edit { putString("file",uri.toString()) }
                    if (old != null && old != uri.toString()) runCatching {
                        resolver.releasePersistableUriPermission(old.toUri(),FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else importMessage = "Chỉ mở được tệp trong phiên này."
                playlist = parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                importMessage = "Không mở được tệp. Chọn playlist JSON do ytm-rs xuất, tối đa 4 MB."
            } finally { importing=false }
        }
    }

    fun mix(profile: MusicProfile? = null) {
        fromWeb = false
        searchResults = false
        val list = if (profile != null) DesktopPlaylist(profile.name,profile.likes) else playlist ?: return
        val seeds = list.songs.distinctBy { it.id }.shuffled().take(3)
        job?.cancel()
        job = viewModelScope.launch {
            heading = if (profile == null) "Khám phá từ ${list.name}" else "Dành cho ${profile.name}"
            loading = true
            status = ""
            songs = emptyList()
            try {
                val stations = seeds.map { seed ->
                    async(Dispatchers.IO) {
                        try { Music.radio(seed.id) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { emptyList() }
                    }
                }.awaitAll()
                songs = DesktopPlaylist.mix(stations,list.songs.map { it.id }.toSet())
                status = if (songs.isEmpty()) "Chưa lấy được gợi ý. Thử lại với danh sách khác."
                    else (if (profile == null) "Radio khách dựa trên " else "Từ nhạc đã thích · ") +
                        seeds.filterIndexed { i,_ -> stations[i].isNotEmpty() }.joinToString(" · ") { it.title }
            } finally { if (isActive) loading=false }
        }
    }
    var fromWeb by mutableStateOf(false)
        private set
    fun webList(raw: String) {
        val imported = MusicPage.songs(raw)
        if (imported.isEmpty()) return
        reset()
        fromWeb = true
        songs = imported
        heading = "Từ YouTube Music"
        status = "${songs.size} bài · Theo thứ tự trên trang web"
    }

    fun reset() {
        fromWeb = false
        job?.cancel()
        search = ""
        searchResults = false
        songs = emptyList()
        loading = false
        status = ""
        heading = "Tìm bài đầu tiên"
    }

    fun likes(profile: MusicProfile) {
        reset()
        songs = profile.likes
        heading = "Nhạc đã thích"
        status = "Kênh ${profile.name} · ${songs.size} bài"
    }

    var search by mutableStateOf("")
    var searchResults by mutableStateOf(false)
        private set
    var songs by mutableStateOf(emptyList<Song>())
        private set
    var status by mutableStateOf("")
        private set
    var loading by mutableStateOf(false)
        private set
    var heading by mutableStateOf("Tìm bài đầu tiên")
        private set
    private var job: Job? = null

    fun shared(text: String) {
        val id = Music.sharedId(text)
        if (id == null) {
            job?.cancel()
            loading = false
            status = "Hãy chia sẻ đường dẫn của một bài hát trên YouTube Music."
            return
        }
        search = "https://music.youtube.com/watch?v=$id"
        lookup()
    }

    fun lookup(seed: Song? = null) {
        val term = search.trim()
        if (seed == null && term.isEmpty()) return
        val sharedId = if (seed == null) Music.sharedId(term) else null
        fromWeb = false
        searchResults = sharedId == null && seed == null
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            heading = when {
                seed != null -> "Radio · ${seed.title}"
                sharedId != null -> "Radio từ liên kết"
                else -> "Kết quả cho “$term”"
            }
            status = ""
            songs = emptyList()
            try {
                songs = withContext(Dispatchers.IO) {
                    when {
                        seed != null -> listOf(seed) + YouTubeAccount.radio(seed.id)
                        sharedId != null -> Music.sharedRadio(sharedId)
                        else -> Music.search(term)
                    }
                }
                if (sharedId != null && songs.isNotEmpty()) {
                    heading = "Radio · ${songs.first().title}"
                    search = ""
                }
                if (songs.isEmpty()) status = "Chưa thấy bài nào. Thử tên ca sĩ hoặc từ khóa khác."
                if ((seed != null || sharedId != null) && songs.size == 1) status = "Không có gợi ý cho bài này."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Không tải được nhạc. Kiểm tra kết nối rồi thử lại."
            } finally {
                if (isActive) loading = false
            }
        }
    }
}
