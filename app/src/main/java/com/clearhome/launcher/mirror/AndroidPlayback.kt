package com.clearhome.launcher.mirror

import android.util.Log
import android.view.Surface
import com.github.serezhka.airplay.protocol.media.AudioStreamInfo
import com.github.serezhka.airplay.protocol.media.VideoStreamInfo
import com.github.serezhka.airplay.server.Playback

/**
 * Takes the iPhone's mirrored picture and sound from the AirPlay server and plays them with the
 * TV's own hardware video decoder and speakers.
 */
class AndroidPlayback(
    private val onMirrorStart: () -> Unit,
    private val onMirrorStop: () -> Unit,
) : Playback {

    /** A fresh decoder for each mirroring session, so nothing carries over from the last one. */
    @Volatile private var video = VideoDecoder()
    private val audio = AudioPlayer()
    @Volatile private var observer: Playback.Observer = Playback.Observer.NONE
    @Volatile private var mirroring = false
    @Volatile private var surface: Surface? = null

    /** True while an iPhone is mirroring. */
    val isMirroring: Boolean get() = mirroring

    /** The mirror screen hands over where to draw, or null when it closes. */
    fun setSurface(surface: Surface?) {
        this.surface = surface
        video.setSurface(surface)
    }

    /** Told the picture's size, to fit it on screen. */
    @Volatile var onVideoSize: ((Int, Int) -> Unit)? = null

    override fun setObserver(observer: Playback.Observer) {
        this.observer = observer
    }

    @Synchronized override fun onVideoFormat(videoStreamInfo: VideoStreamInfo) {
        Log.i(TAG, "Mirroring started")
        video.stop()
        video = VideoDecoder().apply {
            onFirstFrame = { observer.onPresented() }
            onSize = { w, h -> onVideoSize?.invoke(w, h) }
            setSurface(surface)
            start()
        }
        mirroring = true
        onMirrorStart()
    }

    override fun onVideo(bytes: ByteArray) {
        if (mirroring) video.queue(bytes)
    }

    override fun onVideoSrcDisconnect() {
        Log.i(TAG, "Mirroring stopped")
        endMirror()
    }

    override fun onPresentationEnded() {
        endMirror()
    }

    @Synchronized private fun endMirror() {
        if (!mirroring) return
        mirroring = false
        video.stop()
        onMirrorStop()
    }

    override fun onAudioFormat(audioStreamInfo: AudioStreamInfo) {
        Log.i(TAG, "Audio ${audioStreamInfo.compressionType} ${audioStreamInfo.audioFormat}")
        audio.start(audioStreamInfo.compressionType, audioStreamInfo.audioFormat)
    }

    override fun onAudio(bytes: ByteArray) = audio.queue(bytes, 0, bytes.size)

    override fun onAudio(bytes: ByteArray, offset: Int, length: Int) = audio.queue(bytes, offset, length)

    override fun onAudioSrcDisconnect() = audio.stop()

    override fun onVolume(volumeLinear: Double) = audio.setVolume(volumeLinear.toFloat())

    override fun volume(): Double = audio.volume.toDouble()

    companion object {
        private const val TAG = "ClearHomeMirror"
    }
}
