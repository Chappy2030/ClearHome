package com.clearhome.launcher.mirror

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import android.view.Surface
import com.github.serezhka.airplay.protocol.mirror.H264SpsDimensions
import com.github.serezhka.airplay.protocol.mirror.MirrorVideoFraming
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Decodes the mirrored H.264 picture with the TV's hardware decoder, straight onto the mirror
 * screen. Frames that arrive before the screen is ready are kept (from the last picture settings
 * on) so the first full picture isn't lost.
 */
class VideoDecoder {

    /** Told the picture's size whenever it changes, to fit it on screen. */
    @Volatile var onSize: ((Int, Int) -> Unit)? = null
    /** Told when the first picture is on screen. */
    @Volatile var onFirstFrame: (() -> Unit)? = null

    private val queue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = false
    @Volatile private var surface: Surface? = null
    @Volatile private var surfaceChanged = false
    private var thread: Thread? = null

    // Only touched on the decoding thread.
    private var codec: MediaCodec? = null
    private var codecSurface: Surface? = null
    private var sps: ByteArray? = null
    private var pps: ByteArray? = null
    private val waiting = ArrayList<ByteArray>()
    private var shownFirst = false
    private var fed = 0L
    private var shown = 0L

    @Synchronized fun start() {
        if (running) return
        running = true
        queue.clear()
        thread = Thread(::run, "mirror-video").apply { start() }
    }

    @Synchronized fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    fun setSurface(s: Surface?) {
        surface = s
        surfaceChanged = true
    }

    fun queue(frame: ByteArray) {
        // Never let a slow decoder build up seconds of delay: past ~2 s of video, start again
        // from the newest picture settings.
        if (queue.size > 120) queue.clear()
        queue.offer(frame)
    }

    private fun run() {
        try {
            while (running) {
                val frame = queue.poll(5, TimeUnit.MILLISECONDS)
                if (frame != null) handle(frame)
                if (surfaceChanged) applySurface()
                if (codec == null && surface != null && sps != null) openCodec()
                drain()
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            Log.e(TAG, "Video decoder stopped", e)
        } finally {
            closeCodec()
            waiting.clear()
            sps = null
            pps = null
        }
    }

    private fun handle(frame: ByteArray) {
        val nals = MirrorVideoFraming.splitAnnexB(frame)
        val newSps = nals.firstOrNull { it.type() == 7 }?.data()
        val newPps = nals.firstOrNull { it.type() == 8 }?.data()
        if (newSps != null && newPps != null) {
            if (!newSps.contentEquals(sps) || !newPps.contentEquals(pps)) {
                // New picture settings (first frame, rotation, size): start a fresh decoder.
                sps = newSps
                pps = newPps
                closeCodec()
                waiting.clear()
            }
            // The settings go in when the decoder is made, so this frame needs nothing more.
            if (nals.all { it.type() == 7 || it.type() == 8 }) return
        }
        val c = codec
        if (c == null) {
            if (sps != null && waiting.size < 600) waiting.add(frame)
            return
        }
        feed(c, frame)
    }

    private fun feed(c: MediaCodec, frame: ByteArray) {
        var index = -1
        for (attempt in 0 until 10) {
            index = c.dequeueInputBuffer(5_000)
            if (index >= 0) break
            drain()
        }
        if (index < 0) return // decoder is behind: drop this frame
        val buffer: ByteBuffer = c.getInputBuffer(index) ?: return
        buffer.clear()
        if (frame.size > buffer.capacity()) {
            c.queueInputBuffer(index, 0, 0, System.nanoTime() / 1000, 0)
            return
        }
        buffer.put(frame)
        c.queueInputBuffer(index, 0, frame.size, System.nanoTime() / 1000, 0)
        if (++fed % 300 == 0L) Log.i(TAG, "Video: $fed frames in, $shown shown")
    }

    private fun drain() {
        val c = codec ?: return
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = c.dequeueOutputBuffer(info, 0)
            when {
                index >= 0 -> {
                    c.releaseOutputBuffer(index, true)
                    shown++
                    if (!shownFirst) {
                        shownFirst = true
                        onFirstFrame?.invoke()
                    }
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> reportSize(c.outputFormat)
                else -> return
            }
        }
    }

    private fun reportSize(format: MediaFormat) {
        var w = format.getInteger(MediaFormat.KEY_WIDTH)
        var h = format.getInteger(MediaFormat.KEY_HEIGHT)
        if (format.containsKey("crop-right") && format.containsKey("crop-left")) {
            w = format.getInteger("crop-right") - format.getInteger("crop-left") + 1
        }
        if (format.containsKey("crop-bottom") && format.containsKey("crop-top")) {
            h = format.getInteger("crop-bottom") - format.getInteger("crop-top") + 1
        }
        Log.i(TAG, "Picture size ${w}x$h")
        onSize?.invoke(w, h)
    }

    private fun openCodec() {
        val s = surface ?: return
        val spsNal = sps ?: return
        val ppsNal = pps ?: return
        val size = H264SpsDimensions.parse(spsNal).orElse(null)
        val w = size?.width() ?: 1920
        val h = size?.height() ?: 1080
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setByteBuffer("csd-0", ByteBuffer.wrap(START + spsNal))
            setByteBuffer("csd-1", ByteBuffer.wrap(START + ppsNal))
            setInteger(MediaFormat.KEY_MAX_WIDTH, maxOf(w, h, 1920))
            setInteger(MediaFormat.KEY_MAX_HEIGHT, maxOf(w, h, 1920))
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 * 1024 * 1024)
            setInteger(MediaFormat.KEY_PRIORITY, 0) // real time
            if (Build.VERSION.SDK_INT >= 30) setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        }
        try {
            val forced = runCatching { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "debug.clearhome.decoder") as String }.getOrNull()
            val c = if (!forced.isNullOrEmpty()) MediaCodec.createByCodecName(forced) else MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            c.configure(format, s, null, 0)
            c.start()
            codec = c
            codecSurface = s
            shownFirst = false
            Log.i(TAG, "Decoder ${c.name} started at ${w}x$h")
            onSize?.invoke(w, h)
            val pending = ArrayList(waiting)
            waiting.clear()
            pending.forEach { feed(c, it) }
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't start the video decoder", e)
            closeCodec()
        }
    }

    private fun applySurface() {
        surfaceChanged = false
        val s = surface
        val c = codec ?: return
        if (s == codecSurface) return
        if (s == null) {
            closeCodec()
            return
        }
        try {
            c.setOutputSurface(s)
            codecSurface = s
        } catch (e: Exception) {
            closeCodec()
        }
    }

    private fun closeCodec() {
        codec?.let { runCatching { it.stop() }; runCatching { it.release() } }
        codec = null
        codecSurface = null
    }

    companion object {
        private const val TAG = "ClearHomeMirror"
        private val START = byteArrayOf(0, 0, 0, 1)
    }
}
