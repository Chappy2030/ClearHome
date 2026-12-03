package com.clearhome.launcher.mirror

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.util.Log
import com.github.serezhka.airplay.protocol.media.AudioStreamInfo
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Plays the iPhone's sound: AAC-ELD while mirroring, AAC for music, through the TV's speakers.
 * (ALAC, used by some music apps, has no decoder on this TV and is skipped.)
 */
class AudioPlayer {

    @Volatile var volume = 1f
        private set

    private val queue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = false
    private var thread: Thread? = null

    @Synchronized fun start(type: AudioStreamInfo.CompressionType, format: AudioStreamInfo.AudioFormat) {
        stop()
        val mime: String
        val csd: ByteArray?
        val adts: Boolean
        when (type) {
            AudioStreamInfo.CompressionType.AAC_ELD -> {
                mime = MediaFormat.MIMETYPE_AUDIO_AAC
                csd = byteArrayOf(0xF8.toByte(), 0xE8.toByte(), 0x50, 0x00) // AAC-ELD, 44.1 kHz, stereo, 480
                adts = false
            }
            AudioStreamInfo.CompressionType.AAC -> {
                mime = MediaFormat.MIMETYPE_AUDIO_AAC
                csd = null // AAC-LC arrives with ADTS headers
                adts = true
            }
            else -> {
                Log.w(TAG, "No decoder for $type ($format): sound skipped")
                return
            }
        }
        running = true
        queue.clear()
        thread = Thread({ run(mime, csd, adts) }, "mirror-audio").apply { start() }
    }

    @Synchronized fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    fun queue(bytes: ByteArray, offset: Int, length: Int) {
        if (!running || length <= 0) return
        if (queue.size > 100) queue.clear() // keep the delay short
        queue.offer(bytes.copyOfRange(offset, offset + length))
    }

    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        track?.setVolume(volume)
    }

    @Volatile private var track: AudioTrack? = null

    private fun run(mime: String, csd: ByteArray?, adts: Boolean) {
        var codec: MediaCodec? = null
        var out: AudioTrack? = null
        try {
            val format = MediaFormat.createAudioFormat(mime, 44100, 2).apply {
                if (csd != null) setByteBuffer("csd-0", ByteBuffer.wrap(csd))
                if (adts) setInteger(MediaFormat.KEY_IS_ADTS, 1)
                if (csd?.get(0) == 0xF8.toByte()) {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectELD)
                }
            }
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }
            val minBuf = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            out = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(44100)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            out.setVolume(volume)
            out.play()
            track = out
            Log.i(TAG, "Audio decoder ${codec.name} started")
            val info = MediaCodec.BufferInfo()
            while (running) {
                val packet = queue.poll(10, TimeUnit.MILLISECONDS)
                if (packet != null) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val buf = codec.getInputBuffer(index)!!
                        buf.clear()
                        if (packet.size <= buf.capacity()) {
                            buf.put(packet)
                            codec.queueInputBuffer(index, 0, packet.size, System.nanoTime() / 1000, 0)
                        } else {
                            codec.queueInputBuffer(index, 0, 0, 0, 0)
                        }
                    }
                }
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, 0)
                    if (o < 0) break
                    val pcm = codec.getOutputBuffer(o)
                    if (pcm != null && info.size > 0) {
                        pcm.position(info.offset)
                        pcm.limit(info.offset + info.size)
                        out.write(pcm, info.size, AudioTrack.WRITE_BLOCKING)
                    }
                    codec.releaseOutputBuffer(o, false)
                }
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            Log.e(TAG, "Audio stopped", e)
        } finally {
            track = null
            runCatching { out?.stop() }
            runCatching { out?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }
    }

    companion object {
        private const val TAG = "ClearHomeMirror"
    }
}
