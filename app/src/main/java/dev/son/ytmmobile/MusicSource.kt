// SPDX-License-Identifier: GPL-3.0-only
// Fixed-size media requests adapted from ytm-rs/src/stream.rs.
package dev.son.ytmmobile

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.*
import java.io.IOException
import java.io.EOFException

class StreamInfo(val url: String, val size: Long, val tag: Int) {
    fun block(position: Long, end: Long): LongRange {
        require(position >= 0 && position < end && end <= size)
        return position until (position + minOf(256L * 1024, end - position))
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
class MusicSource(private val http: HttpDataSource) : DataSource {
    private var logical: Uri? = null
    private lateinit var info: StreamInfo
    private var cursor = 0L
    private var end = 0L
    private var blockEnd = 0L
    private var refreshed = false

    override fun getUri(): Uri? = logical
    override fun addTransferListener(listener: TransferListener) = http.addTransferListener(listener)

    private fun resolve(tag: Int? = null): StreamInfo {
        try {
            return Music.stream(requireNotNull(logical?.lastPathSegment),tag)
        } catch (e: Exception) {
            throw IOException("Không lấy được nguồn âm thanh",e)
        }
    }

    override fun open(spec: DataSpec): Long {
        logical = spec.uri
        info = resolve()
        cursor = spec.position
        if (cursor > info.size) throw EOFException()
        val remaining = info.size - cursor
        end = cursor + if (spec.length == C.LENGTH_UNSET.toLong()) remaining else minOf(remaining,spec.length)
        blockEnd = cursor
        refreshed = false
        return end - cursor
    }

    private fun startBlock() {
        http.close()
        val range = info.block(cursor,end)
        val expected = range.last - cursor + 1
        val separator = if ('?' in info.url) "&" else "?"
        val request = DataSpec("${info.url}${separator}range=$cursor-${range.last}".toUri())
        try {
            val actual = http.open(request)
            if (actual != expected && actual != C.LENGTH_UNSET.toLong()) throw IOException("Sai kích thước đoạn âm thanh")
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode != 403 || refreshed) throw e
            refreshed = true
            http.close()
            val next = resolve(info.tag)
            if (info.size != next.size) throw IOException("Nguồn âm thanh đã thay đổi")
            info = next
            return startBlock()
        }
        blockEnd = range.last + 1
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (cursor >= end) return C.RESULT_END_OF_INPUT
        if (cursor == blockEnd) startBlock()
        val count = http.read(buffer,offset,minOf(length.toLong(),blockEnd-cursor).toInt())
        if (count == C.RESULT_END_OF_INPUT) throw EOFException("Đoạn âm thanh bị ngắt")
        cursor += count
        return count
    }

    override fun close() {
        logical = null
        http.close()
    }
}
