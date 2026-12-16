package dev.son.ytmmobile

import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

enum class QueueSource { WEB, RADIO, PLAYLIST }

val MediaItem.queueSource: QueueSource get() = when {
    requestMetadata.extras?.getBoolean("fromWeb") == true -> QueueSource.WEB
    requestMetadata.extras?.getBoolean("autoRadio") == true -> QueueSource.RADIO
    else -> QueueSource.PLAYLIST
}

fun Song.asMedia(source: QueueSource) = MediaItem.Builder().setMediaId(id).setUri("ytm://song/$id")
    .setRequestMetadata(MediaItem.RequestMetadata.Builder()
        .setExtras(android.os.Bundle().apply {
            putBoolean("autoRadio", source == QueueSource.RADIO)
            putBoolean("fromWeb", source == QueueSource.WEB)
        }).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist)
        .setArtworkUri(artwork.takeIf { it.startsWith("https://") }?.let(Uri::parse)).build()).build()

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private lateinit var session: MediaSession
    private lateinit var radio: AutoRadio

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setUserAgent(Music.UA)
        val source = DataSource.Factory { MusicSource(http.createDataSource()) }
        val player = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setWakeMode(androidx.media3.common.C.WAKE_MODE_LOCAL)
            .setAudioAttributes(AudioAttributes.DEFAULT, true).setHandleAudioBecomingNoisy(true).build()
        session = MediaSession.Builder(this,player).build()
        val network = getSystemService(ConnectivityManager::class.java)
        radio = AutoRadio(player, connected = {
            network.getNetworkCapabilities(network.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        })
        player.addListener(radio)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        radio.close()
        session.player.release()
        session.release()
        super.onDestroy()
    }
}
