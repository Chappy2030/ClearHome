package com.clearhome.launcher

import android.graphics.BitmapFactory
import android.service.dreams.DreamService
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Clear Home's screensaver: the home page without the apps (your picture, name, the time and
 * "ClearHome V1"). The TV starts it when nothing has been pressed for a while (15 minutes, see
 * README), and any button closes it and goes straight back to what was on screen.
 */
class PictureDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {

    // A screensaver isn't an activity, so it has to give Compose its own lifecycle.
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false   // any button wakes the TV back up
        isFullscreen = true
        val picture = loadPicture()?.asImageBitmap()
        val view = ComposeView(this).apply {
            alpha = 0f
            setContent { ScreensaverScreen(picture) }
        }
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        setContentView(view)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        view.animate().alpha(1f).setDuration(1200).start()
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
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
