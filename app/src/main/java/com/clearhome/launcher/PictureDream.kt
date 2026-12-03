package com.clearhome.launcher

import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.service.dreams.DreamService
import android.widget.ImageView

/**
 * Clear Home's screensaver: just your background picture, without the apps. The TV starts it
 * when nothing has been pressed for a while (15 minutes, see README), and any button closes it
 * and goes straight back to what was on screen.
 */
class PictureDream : DreamService() {

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false   // any button wakes the TV back up
        isFullscreen = true
        val view = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0f
            val picture = loadPicture()
            if (picture != null) {
                setImageBitmap(picture)
            } else {
                // Same night-sky colours as the built-in Clear Home background.
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0xFF0B1026.toInt(), 0xFF05060D.toInt()),
                )
            }
        }
        setContentView(view)
        view.animate().alpha(1f).setDuration(1200).start()
    }

    /** Your background picture (see set-background.ps1), at most about screen-sized. */
    private fun loadPicture() = runCatching {
        val file = getExternalFilesDir(null)
            ?.listFiles { f -> f.isFile && f.nameWithoutExtension == "background" }
            ?.maxByOrNull { it.lastModified() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1920) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
