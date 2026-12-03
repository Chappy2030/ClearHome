package com.clearhome.launcher.mirror

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import java.lang.ref.WeakReference

/**
 * Full-screen picture of the mirrored iPhone. Opens by itself when an iPhone starts Screen
 * Mirroring to "Clear Home" and closes when it stops. Back closes it early (the iPhone keeps
 * mirroring until you stop it there).
 */
class MirrorActivity : Activity(), SurfaceHolder.Callback {

    private lateinit var surfaceView: SurfaceView
    private lateinit var root: FrameLayout
    private lateinit var hint: TextView
    private var videoW = 16
    private var videoH = 9

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        surfaceView = SurfaceView(this)
        root.addView(surfaceView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        hint = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.argb(220, 255, 255, 255))
            textSize = 22f
            setLineSpacing(0f, 1.3f)
            text = hintText()
        }
        root.addView(hint, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        setContentView(root)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        surfaceView.holder.addCallback(this)
        MirrorReceiver.playback.onVideoSize = { w, h -> runOnUiThread { fit(w, h) } }
    }

    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        if (hint.visibility == View.VISIBLE) hint.text = hintText()
    }

    private fun hintText(): CharSequence =
        if (MirrorReceiver.playback.isMirroring) "Connecting to your iPhone…"
        else "Screen Mirror\n\nOn your iPhone, open Control Center,\ntap Screen Mirroring, then choose \"${MirrorReceiver.NAME}\".\n\nPress Back to leave."

    /** Fits the picture on the screen without stretching it (black bars for a phone held upright). */
    private fun fit(w: Int, h: Int) {
        hint.visibility = View.GONE
        if (w <= 0 || h <= 0) return
        videoW = w
        videoH = h
        if (root.width == 0) {
            root.post { fit(w, h) }
            return
        }
        val sw = root.width
        val sh = root.height
        val scale = minOf(sw.toFloat() / w, sh.toFloat() / h)
        surfaceView.layoutParams = FrameLayout.LayoutParams((w * scale).toInt(), (h * scale).toInt(), Gravity.CENTER)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        MirrorReceiver.playback.setSurface(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        MirrorReceiver.playback.setSurface(null)
    }

    override fun onDestroy() {
        if (current?.get() == this) current = null
        MirrorReceiver.playback.onVideoSize = null
        super.onDestroy()
    }

    companion object {
        private var current: WeakReference<MirrorActivity>? = null

        /** Mirroring ended: close the screen if it's open. */
        fun closeAll() {
            val activity = current?.get() ?: return
            activity.runOnUiThread { activity.finish() }
        }
    }
}
