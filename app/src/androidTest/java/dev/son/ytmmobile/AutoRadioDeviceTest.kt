package dev.son.ytmmobile

import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** Exercise ExoPlayer with local silence. Only the connection and radio server are simulated. */
@androidx.annotation.OptIn(UnstableApi::class)
class AutoRadioDeviceTest {
    private val connected = AtomicBoolean(false)
    private val requests = AtomicInteger()
    private val seed = Song("aaaaaaaaaaa","Seed","","")
    private val next = Song("bbbbbbbbbbb","Next","","")

    private fun silence(): ByteArray {
        // 0.75 seconds of mono PCM at 8 kHz
        val size = 12000
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(8000); putInt(16000)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(size)
        }.array()
    }

    private fun exercise(refused: Boolean = false, httpStatus: Int? = null,
                         test: suspend ExoPlayer.() -> Unit) = runBlocking(Dispatchers.Main) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val factory = DataSource.Factory {
            val data = ByteArrayDataSource(silence())
            object : DataSource by data {
                override fun open(dataSpec: DataSpec): Long {
                    if (refused) throw Unavailable()
                    if (httpStatus != null && dataSpec.uri.lastPathSegment == seed.id) {
                        throw HttpDataSource.InvalidResponseCodeException(
                            httpStatus, null, null, emptyMap(), dataSpec, byteArrayOf()
                        )
                    }
                    return data.open(dataSpec)
                }
            }
        }
        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory)
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(0))).build()
        val radio = AutoRadio(player, connected::get) { id ->
            requests.incrementAndGet()
            if (!connected.get()) throw IOException("Offline")
            if (id == seed.id) listOf(seed, next, next) else emptyList()
        }
        player.addListener(radio)
        try {
            withTimeout(15000) { player.test() }
        } finally {
            radio.close()
            player.release()
        }
    }

    private suspend fun ExoPlayer.until(predicate: () -> Boolean) {
        while (!predicate()) {
            playerError?.let { throw it }
            delay(25)
        }
    }

    @Test fun finishOfflineThenPlayNextOnlyOnce() = exercise {
        setMediaItem(seed.asMedia(QueueSource.RADIO))
        prepare()
        play()
        until { playbackState == Player.STATE_ENDED }
        assertEquals(1, requests.get())
        connected.set(true)
        until { currentMediaItemIndex == 1 && isPlaying }
        assertEquals(2, mediaItemCount)
        assertEquals(next.id, currentMediaItem?.mediaId)
        assertEquals(QueueSource.RADIO, currentMediaItem?.queueSource)
    }

    @Test fun reconnectWhilePausedDoesNotStartPlayback() = exercise {
        setMediaItem(seed.asMedia(QueueSource.RADIO))
        prepare()
        play()
        until { isPlaying && requests.get() == 1 }
        pause()
        connected.set(true)
        until { mediaItemCount == 2 }
        assertFalse(playWhenReady)
        assertEquals(0, currentMediaItemIndex)
    }

    @Test fun sameSongInWebQueueCancelsPendingGuestRetry() = exercise {
        setMediaItem(seed.asMedia(QueueSource.RADIO))
        until { requests.get() == 1 }
        delay(100)
        setMediaItem(seed.asMedia(QueueSource.WEB))
        connected.set(true)
        delay(2300)
        assertEquals(1, requests.get())
        assertEquals(1, mediaItemCount)
        assertEquals(QueueSource.WEB, currentMediaItem?.queueSource)
    }

    @Test fun webAndLocalListsNeverRequestGuestRadio() = exercise {
        connected.set(true)
        for (source in listOf(QueueSource.WEB, QueueSource.PLAYLIST)) {
            setMediaItem(seed.asMedia(source))
            prepare()
            play()
            until { playbackState == Player.STATE_ENDED }
            assertEquals(0, requests.get())
            assertEquals(source, currentMediaItem?.queueSource)
            assertEquals(1, mediaItemCount)
        }
    }

    @Test fun radioStopsAfterTwoConsecutiveSkips() = exercise(refused = true) {
        connected.set(true)
        setMediaItems(List(4) { seed.copy(id = "aaaaaaaaaa$it").asMedia(QueueSource.RADIO) })
        prepare()
        play()
        while (currentMediaItemIndex < 2 || playerError == null) delay(25)
        delay(2100)
        assertEquals(2, currentMediaItemIndex)
        assertNotNull(playerError)
    }

    @Test fun webRefusalKeepsTheSelectedTrack() = exercise(refused = true) {
        connected.set(true)
        setMediaItems(listOf(seed, next).map { it.asMedia(QueueSource.WEB) })
        prepare()
        play()
        while (playerError == null) delay(25)
        delay(2100)
        assertEquals(0, currentMediaItemIndex)
        assertEquals(0, requests.get())
    }

    @Test fun permanent403AdvancesGuestRadio() = exercise(httpStatus = 403) {
        connected.set(true)
        setMediaItems(listOf(seed, next).map { it.asMedia(QueueSource.RADIO) })
        prepare()
        play()
        while (currentMediaItemIndex != 1 || !isPlaying) delay(25)
        assertEquals(next.id, currentMediaItem?.mediaId)
    }

    @Test fun temporary503DoesNotSkip() = exercise(httpStatus = 503) {
        connected.set(true)
        setMediaItems(listOf(seed, next).map { it.asMedia(QueueSource.RADIO) })
        prepare()
        play()
        while (playerError == null) delay(25)
        delay(2100)
        assertEquals(0, currentMediaItemIndex)
        assertNotNull(playerError)
    }
}
