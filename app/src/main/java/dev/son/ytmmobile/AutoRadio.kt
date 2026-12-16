package dev.son.ytmmobile

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import kotlinx.coroutines.*

class AutoRadio(
    private val player: Player,
    private val connected: () -> Boolean,
    private val recommendations: (String) -> List<Song> = YouTubeAccount::radio,
) : Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Job? = null
    private var skipped = 0
    private var recovery: Job? = null

    private suspend fun load(seed: String): List<Song>? = try {
        withContext(Dispatchers.IO) { recommendations(seed) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun close() {
        player.removeListener(this)
        scope.cancel()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        recovery?.cancel()
        pending?.cancel()
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) skipped = 0
        if (mediaItem?.queueSource != QueueSource.RADIO) return
        if (player.mediaItemCount - player.currentMediaItemIndex > 3) return
        val seed = mediaItem.mediaId
        pending = scope.launch {
            // Audio can remain buffered through an outage while the queue request fails.
            // A successful audio retry alone does not trigger a new item transition.
            val songs = load(seed) ?: run {
                if (connected()) return@launch
                withTimeoutOrNull(60000L) {
                    while (!connected()) delay(2000)
                } ?: return@launch
                load(seed) ?: return@launch
            }
            if (player.currentMediaItem?.mediaId != seed ||
                player.currentMediaItem?.queueSource != QueueSource.RADIO) return@launch
            val count = player.mediaItemCount
            if (count - player.currentMediaItemIndex > 3) return@launch
            val already = List(count) { player.getMediaItemAt(it).mediaId }.toMutableSet()
            val add = songs.filter { already.add(it.id) }.take(40).map { it.asMedia(QueueSource.RADIO) }
            if (add.isEmpty()) return@launch
            val reachedEnd = player.playbackState == Player.STATE_ENDED &&
                player.currentMediaItemIndex == count - 1 && player.playWhenReady
            player.addMediaItems(add)
            if (reachedEnd && player.playWhenReady && player.currentMediaItemIndex == count - 1) {
                player.seekToDefaultPosition(count)
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) skipped = 0
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) recovery?.cancel()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onPlayerError(error: PlaybackException) {
        recovery?.cancel()
        // Retry once after a short outage, only if this exact failure is still current.
        if (!connected() && player.playWhenReady) {
            recovery = scope.launch {
                repeat(30) {
                    delay(2000)
                    if (player.playerError !== error || !player.playWhenReady) return@launch
                    if (connected()) {
                        player.prepare()
                        return@launch
                    }
                }
            }
            return
        }
        // Only guest refusals in Radio can advance. Leave network failures retryable.
        if (player.currentMediaItem?.queueSource != QueueSource.RADIO) return
        // MusicSource has already tried a fresh URL before a 403 reaches the player.
        val refused = generateSequence<Throwable>(error) { it.cause }.any {
            it is Unavailable || (it is HttpDataSource.InvalidResponseCodeException && it.responseCode == 403)
        }
        if (!refused) return
        if (!player.playWhenReady || !player.hasNextMediaItem() || skipped >= 2) return
        val failed = player.currentMediaItemIndex
        skipped++
        scope.launch {
            delay(1600)
            if (player.currentMediaItemIndex == failed && player.playerError === error &&
                player.playWhenReady && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }
}
