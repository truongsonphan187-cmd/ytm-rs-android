package dev.son.ytmmobile

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.common.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private val mint = Color(0xFFB9FCD8)
private val ink = Color(0xFF111218)
private val muted = Color(0xFFC1BED1)
private val panel = Color(0xFF272836)
private val sunset = Brush.linearGradient(listOf(Color(0xFF342758),Color(0xFF7253B7),Color(0xFFED927D)))

class MainActivity : ComponentActivity() {
    private val google by viewModels<GoogleAccess>()
    private val approval = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        google.result(it.resultCode,it.data)
    }
    private val library by viewModels<Library>()
    private var shareNumber by mutableIntStateOf(0)

    private fun receive(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            library.shared(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
            shareNumber++
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }
    private var controller by mutableStateOf<MediaController?>(null)
    private var failed by mutableStateOf(false)
    private val connection by lazy {
        MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle=bars, navigationBarStyle=bars)
        if (savedInstanceState == null) receive(intent)
        if (BuildConfig.ENABLE_GOOGLE_API) google.restore()
        connection.addListener({
            if (!isDestroyed) runCatching { connection.get() }.onSuccess { controller = it }.onFailure { failed = true }
        }, mainExecutor)
        setContent {
            LaunchedEffect(google.prompt) {
                google.prompt?.let {
                    google.launching()
                    try { approval.launch(it) } catch (_: android.content.ActivityNotFoundException) {
                        google.result(RESULT_CANCELED,null)
                    }
                }
            }
            MaterialTheme(colorScheme = darkColorScheme(primary=mint,background=ink,surface=ink,onPrimary=ink)) {
                Surface(Modifier.fillMaxSize()) {
                    val player = controller
                    if (player != null) MusicScreen(player,library,shareNumber,google)
                    else Box(contentAlignment=Alignment.Center) {
                        if (failed) Text("Không mở được trình phát. Hãy mở lại ứng dụng.") else CircularProgressIndicator()
                    }
                }
            }
        }
    }
    override fun onDestroy() {
        MediaController.releaseFuture(connection)
        super.onDestroy()
    }
}

private fun MediaItem.song() = Song(mediaId, mediaMetadata.title?.toString().orEmpty(),
    mediaMetadata.artist?.toString().orEmpty(), mediaMetadata.artworkUri?.toString().orEmpty())

@Composable
private fun MusicScreen(player: Player, library: Library, shareNumber: Int, google: GoogleAccess) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var queue by rememberSaveable { mutableStateOf(false) }
    var mine by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(library::openPlaylist)
    }
    var items by remember { mutableStateOf(emptyList<Song>()) }
    var queueSource by remember { mutableStateOf<QueueSource?>(null) }
    var index by remember { mutableIntStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        fun refresh() {
            items = List(player.mediaItemCount) { player.getMediaItemAt(it).song() }
            queueSource = player.currentMediaItem?.queueSource
            index = player.currentMediaItemIndex
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            error = player.playerError != null
            loading = player.playbackState == Player.STATE_BUFFERING
        }
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = refresh()
        }
        player.addListener(listener)
        refresh()
        onDispose { player.removeListener(listener) }
    }
    val current = items.getOrNull(index)
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val web = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            library.webList(result.data?.getStringExtra("songs").orEmpty())
            queue = false
            mine = false
            expanded = false
        }
    }
    var accountOpen by rememberSaveable { mutableStateOf(false) }
    val profile = google.profile
    fun personalize(liked: Boolean) {
        if (profile == null) return
        accountOpen=false
        mine=false
        queue=false
        expanded=false
        focus.clearFocus()
        library.search=""
        if (liked) library.likes(profile) else library.mix(profile)
    }
    LaunchedEffect(profile) {
        if (profile != null && profile.likes.isNotEmpty() && shareNumber == 0 &&
            library.songs.isEmpty() && !library.loading && library.search.isBlank() && !mine && !queue) {
            personalize(false)
        }
    }
    fun clearLocal() {
        google.disconnect()
        library.reset()
        player.stop()
        player.clearMediaItems()
        accountOpen=false
        queue=false
    }
    if (accountOpen) {
        if (BuildConfig.ENABLE_GOOGLE_API) AccountPanel(google, { accountOpen=false }, ::personalize, ::clearLocal)
        else WebAccountPanel({accountOpen=false}, { login ->
            accountOpen=false
            web.launch(Intent(context,MusicWebActivity::class.java).putExtra("login",login))
        },::clearLocal)
    }
    LaunchedEffect(shareNumber) {
        if (shareNumber > 0) { expanded=false;queue=false;mine=false;focus.clearFocus() }
    }
    fun lookup(seed: Song? = null) {
        focus.clearFocus()
        expanded = false
        queue = false
        mine = false
        library.lookup(seed)
    }
    fun moveTrack(next: Boolean) {
        val failed = player.playerError != null
        if (next) player.seekToNextMediaItem()
        else if (failed) player.seekToPreviousMediaItem()
        else player.seekToPrevious()
        // A seek alone leaves a failed ExoPlayer idle. Keep the user's play/pause intent.
        if (failed) player.prepare()
    }
    fun toggle() {
        if (error) { player.prepare(); player.play() }
        else if (playing) player.pause()
        else {
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
            player.play()
        }
    }
    BackHandler(expanded || queue || mine) {
        if (expanded) expanded=false else { queue=false;mine=false }
    }
    Column(Modifier.safeDrawingPadding().imePadding().fillMaxSize().padding(horizontal=18.dp)) {
        if (expanded && current != null) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick={expanded=false}) { Icon(Icons.Default.KeyboardArrowDown,"Thu nhỏ") }
                Text("Đang phát",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                TextButton(onClick={queue=true;mine=false;expanded=false}) { Text("Hàng đợi") }
            }
            PlayerLayout(current) {
                Caption(current, true)
                key(current.id) { Timeline(player) }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={moveTrack(false)},enabled=index>0) { Icon(Icons.Default.KeyboardArrowLeft,"Bài trước") }
                    Play(playing,error,72,::toggle)
                    IconButton(onClick={moveTrack(true)},enabled=index<items.lastIndex) { Icon(Icons.Default.KeyboardArrowRight,"Bài sau") }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=16.dp))
                if (error) Text("Không phát được bài này. Thử lại hoặc chuyển bài.",color=MaterialTheme.colorScheme.error)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onClick={web.launch(Intent(context,MusicWebActivity::class.java).putExtra("seed",current.id))}) {
                        Text("Radio web")
                    }
                    TextButton(onClick={lookup(current)}) { Text(if (profile == null) "Radio khách" else "Tìm Radio từ bài này") }
                }
            }
        } else {
            val wide = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val discover = !queue && !mine
            fun openHome() {
                focus.clearFocus()
                web.launch(Intent(context,MusicWebActivity::class.java))
            }
            @Composable fun searchField(modifier: Modifier) {
                OutlinedTextField(library.search,{library.search=it},singleLine=true,
                    modifier=modifier,shape=RoundedCornerShape(20.dp),
                    placeholder={Text("Tìm nhạc hoặc dán liên kết",maxLines=1,overflow=TextOverflow.Ellipsis)},
                    trailingIcon={IconButton(onClick={lookup()}) { Icon(Icons.Default.Search,"Tìm") }},
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                    keyboardActions=KeyboardActions(onSearch={lookup()}))
            }
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(vertical=if (wide) 4.dp else 14.dp)) {
                if (wide && discover) {
                    searchField(Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Button(onClick=::openHome) { Text("Trang chủ web") }
                } else Text("ytm-rs",Modifier.weight(1f),fontSize=22.sp,fontWeight=FontWeight.Bold)
                TextButton(onClick={accountOpen=true},modifier=Modifier.widthIn(max=210.dp)) {
                    Text(profile?.name ?: if(!BuildConfig.ENABLE_GOOGLE_API) "Tài khoản web" else if(google.busy) "Đang kết nối…" else "Kết nối Google",
                        color=mint,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
            if (discover && !wide) searchField(Modifier.fillMaxWidth())
            val shown = when {
                queue -> items
                mine -> library.playlist?.songs.orEmpty()
                else -> library.songs
            }
            val source = when {
                queue -> queueSource ?: QueueSource.PLAYLIST
                mine -> QueueSource.PLAYLIST
                library.fromWeb -> QueueSource.WEB
                else -> QueueSource.RADIO
            }
            key(queue,mine,library.heading,library.playlist?.name) {
                LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(vertical=if (wide) 4.dp else 16.dp)) {
                    if (discover && !wide) item {
                        Button(onClick=::openHome,modifier=Modifier.fillMaxWidth()) { Text("Mở YouTube Music · Trang chủ") }
                    }
                    if (!mine && !queue && profile != null) item {
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(enabled=profile.likes.isNotEmpty(),onClick={personalize(false)}) { Text("Gợi ý mới") }
                            OutlinedButton(enabled=profile.likes.isNotEmpty(),onClick={personalize(true)}) { Text("Đã thích · ${profile.likes.size}") }
                        }
                        if (profile.likes.isEmpty()) Text("Chưa tìm thấy nhạc trong các video đã thích.",color=muted)
                    }
                    if (!mine && !queue && google.message.isNotEmpty() && !accountOpen) item {
                        Text(google.message,color=muted,modifier=Modifier.padding(bottom=12.dp))
                    }
                    if (mine) item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(panel).padding(18.dp)) {
                            Text(profile?.name ?: "Thư viện YouTube",fontSize=22.sp,fontWeight=FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            if (!BuildConfig.ENABLE_GOOGLE_API) {
                                Text("Mở YouTube Music, chọn đúng kênh rồi chuyển danh sách đang xem sang trình phát.",color=muted)
                                Button(onClick={accountOpen=true}) { Text("Tài khoản YouTube Music") }
                            } else if (profile == null) {
                                Text("Kết nối tài khoản Google để xem nhạc đã thích và tìm bài cùng gu.",color=muted)
                                Button(onClick={accountOpen=true},enabled=!google.busy) { Text("Kết nối Google") }
                            } else {
                                Text("Nhạc đã thích · ${profile.likes.size} bài",color=muted)
                                Button(onClick={personalize(true)},enabled=profile.likes.isNotEmpty()) { Text("Mở nhạc đã thích") }
                                TextButton(onClick={personalize(false)},enabled=profile.likes.isNotEmpty()) { Text("Gợi ý từ nhạc đã thích") }
                            }
                            HorizontalDivider(Modifier.padding(vertical=12.dp))
                            Text("Playlist trên điện thoại",fontWeight=FontWeight.Bold)
                            if (library.importing) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row {
                                TextButton(enabled=!library.importing,onClick={picker.launch(arrayOf("application/json","text/plain","application/octet-stream"))}) { Text("Mở tệp JSON") }
                                if (shown.isNotEmpty()) TextButton(enabled=!library.importing,onClick=library::forget) { Text("Quên tệp") }
                            }
                            if (library.importMessage.isNotBlank()) Text(library.importMessage)
                            if (shown.isNotEmpty()) {
                                Text("Tìm bài mới qua Radio khách từ tối đa 3 bài ngẫu nhiên. Ảnh bìa và gợi ý được tải từ YouTube.",color=muted,fontSize=13.sp)
                                Button(onClick={mine=false;library.mix()}) { Text("Gợi ý từ playlist") }
                            }
                        }
                    }
                    if (!mine && !queue && shown.isEmpty() && !library.loading && library.status.isEmpty()) item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(sunset).padding(22.dp)) {
                            Text("RADIO",letterSpacing=3.sp,fontSize=12.sp)
                            Spacer(Modifier.height(42.dp))
                            Text("Bắt đầu từ một bài\nbạn thích",fontWeight=FontWeight.Bold,fontSize=26.sp,lineHeight=32.sp)
                            Text("Mở Trang chủ để xem gợi ý của YouTube Music. Tìm kiếm ở đây dùng Radio khách.",Modifier.padding(top=8.dp))
                        }
                    }
                    item {
                        val heading = when {
                            mine -> library.playlist?.let { "${it.name} · ${shown.size} bài" }.orEmpty()
                            queue && source == QueueSource.WEB -> "Hàng đợi · YouTube Music"
                            queue && source == QueueSource.RADIO && profile == null -> "Hàng đợi · Radio khách"
                            queue -> "Hàng đợi"
                            else -> library.heading
                        }
                        Text(heading,Modifier.padding(vertical=if (wide) 4.dp else 14.dp),fontSize=20.sp,fontWeight=FontWeight.Bold)
                        if(queue && items.isEmpty()) Text("Chọn một bài để bắt đầu nghe.",color=muted)
                        if(!mine && !queue && library.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(!mine && !queue && library.status.isNotEmpty()) Text(library.status,color=muted)
                        if(!mine && !queue && library.searchResults && shown.isNotEmpty()) {
                            Text("Chọn một bài để phát và nghe tiếp Radio.",color=muted,fontSize=14.sp)
                        }
                    }
                    if(!mine && !queue && shown.isEmpty() && !library.loading) itemsIndexed(listOf("Nhạc Việt","Indie Việt","Lofi","Acoustic")) { _,s ->
                        TextButton(onClick={library.search=s;lookup()}) { Text(s) }
                    }
                    itemsIndexed(shown,key={i,s->"$i:${s.id}"}) { i,s ->
                        Row(Modifier.fillMaxWidth().clickable {
                            focus.clearFocus()
                            if(queue) player.seekToDefaultPosition(i)
                            else if (!mine && library.searchResults) player.setMediaItem(s.asMedia(source))
                            else player.setMediaItems(shown.map { it.asMedia(source) },i,0L)
                            player.prepare()
                            player.play()
                        }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                            Cover(s,Modifier.size(54.dp))
                            Column(Modifier.weight(1f).padding(horizontal=12.dp)) { Caption(s,active=if(queue) i==index else s.id==current?.id) }
                            TextButton(onClick={
                                if (source == QueueSource.WEB)
                                    web.launch(Intent(context,MusicWebActivity::class.java).putExtra("seed",s.id))
                                else lookup(s)
                            }) { Text(when {
                                source == QueueSource.WEB -> "Radio web"
                                profile == null -> "Radio khách"
                                else -> "Radio"
                            }) }
                        }
                    }
                }
            }
            if(current != null) {
                if(error) Text("Không phát được bài này. Nhấn thử lại hoặc chọn bài khác.",color=MaterialTheme.colorScheme.error,fontSize=13.sp)
                if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable{expanded=true},verticalAlignment=Alignment.CenterVertically) {
                        Cover(current,Modifier.size(46.dp))
                        Column(Modifier.padding(horizontal=10.dp)) { Caption(current) }
                    }
                    Play(playing,error,48,::toggle)
                    IconButton(onClick={moveTrack(true)},enabled=index<items.lastIndex) { Icon(Icons.Default.KeyboardArrowRight,"Bài sau") }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                TextButton(onClick={queue=false;mine=false}) { Text("Khám phá",color=if(queue||mine) muted else mint) }
                TextButton(onClick={focus.clearFocus();queue=false;mine=true}) { Text("Thư viện",color=if(mine) mint else muted) }
                TextButton(onClick={focus.clearFocus();queue=true;mine=false}) { Text("Hàng đợi · ${items.size}",color=if(queue) mint else muted) }
            }
        }
    }
}

@Composable private fun PlayerLayout(song: Song, controls: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && maxWidth >= 480.dp) {
            val side = minOf(maxHeight, maxWidth * 0.4f)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Cover(song, Modifier.size(side))
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
            }
        } else {
            val side = minOf(maxWidth, maxHeight * 0.54f)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Cover(song, Modifier.size(side).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(20.dp))
                controls()
            }
        }
    }
}

@Composable private fun Cover(s: Song, modifier: Modifier) {
    AsyncImage(s.artwork,null,modifier.clip(RoundedCornerShape(16.dp)).background(sunset),contentScale=ContentScale.Crop)
}

@Composable private fun Caption(s: Song, large: Boolean=false,active: Boolean=false) {
    Text(s.title,fontWeight=FontWeight.Bold,fontSize=if(large) 23.sp else 15.sp,maxLines=if(large) 2 else 1,overflow=TextOverflow.Ellipsis,color=if(active) mint else Color.White)
    Text(s.artist,color=muted,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
}

@Composable private fun Play(playing: Boolean,error:Boolean,size:Int,action:()->Unit) {
    FilledIconButton(onClick=action,modifier=Modifier.size(size.dp)) {
        when {
            error -> Icon(Icons.Default.Refresh,"Thử lại")
            playing -> Text("Ⅱ",fontSize=23.sp,fontWeight=FontWeight.Black,modifier=Modifier.semantics { contentDescription="Tạm dừng" })
            else -> Icon(Icons.Default.PlayArrow,"Phát")
        }
    }
}

@Composable private fun Timeline(player: Player) {
    var pos by remember { mutableLongStateOf(0) }
    var duration by remember { mutableLongStateOf(0) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player) {
        while(true) {
            duration=player.duration.coerceAtLeast(0)
            pos=player.currentPosition.coerceIn(0,duration)
            delay(500)
        }
    }
    fun time(ms:Long) = "%d:%02d".format(ms/60000,ms/1000%60)
    Slider(value=dragging ?: pos.toFloat(),onValueChange={dragging=it},enabled=duration>0,
        valueRange=0f..duration.coerceAtLeast(1).toFloat(),
        onValueChangeFinished={dragging?.let{pos=it.toLong();player.seekTo(pos)};dragging=null})
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(time(dragging?.toLong() ?: pos),color=muted)
        Text(time(duration),color=muted)
    }
}
