package com.clearhome.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

/** One installed app, ready to draw. */
data class AppEntry(
    val packageName: String,
    val label: String,
    /** 16:9 TV banner, if the app has one. */
    val banner: ImageBitmap?,
    val icon: ImageBitmap,
    /** A dark colour taken from the artwork, used behind apps that have no banner. */
    val accent: Color,
)

/**
 * Finds installed apps and keeps the user's choices: which apps sit in the top row
 * (and in what order), which are hidden, and the background picture.
 */
class AppRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var loaded by mutableStateOf(false)
        private set

    /** Your background picture (see set-background.ps1), or null for the built-in one. */
    var background by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Packages in the top row, in order. Null until the first load picks defaults. */
    var pinned by mutableStateOf(
        prefs.getString(KEY_PINNED, null)?.split(',')?.filter { it.isNotBlank() }
    )
        private set

    var hidden by mutableStateOf(prefs.getStringSet(KEY_HIDDEN, emptySet())!!.toSet())
        private set

    /** Your own order for the app grid (keys from "Move Apps"), or null for the default order. */
    var gridOrder by mutableStateOf(
        prefs.getString(KEY_GRID, null)?.split(',')?.filter { it.isNotBlank() }
    )
        private set

    fun saveGridOrder(keys: List<String>) {
        gridOrder = keys
        prefs.edit { putString(KEY_GRID, keys.joinToString(",")) }
    }

    /** Your Inputs menu from Edit Inputs: what's in it, in order. Null until you change it. */
    var panelKeys by mutableStateOf(
        prefs.getString(KEY_PANEL, null)?.split(',')?.filter { it.isNotBlank() }
    )
        private set

    fun savePanelKeys(keys: List<String>) {
        panelKeys = keys
        prefs.edit { putString(KEY_PANEL, keys.joinToString(",")) }
    }

    /** The TV's own inputs (Live TV, HDMI ports, AV). */
    var inputs by mutableStateOf<List<InputEntry>>(emptyList())
        private set

    /** Bitmaps are slow to make, so reuse them until the app or picture changes. */
    private val cache = HashMap<String, AppEntry>()
    private var backgroundKey = ""

    suspend fun refresh() {
        val list = withContext(Dispatchers.IO) {
            loadBackground()
            inputs = TvInputs.load(context) + TvInputs.MIRROR
            loadApps()
        }
        apps = list
        // First run, or the layout defaults changed in an update: use the default top row.
        if (pinned == null || prefs.getInt(KEY_LAYOUT, 0) < LAYOUT_VERSION) {
            savePinned(defaultPins(list))
            prefs.edit { putInt(KEY_LAYOUT, LAYOUT_VERSION) }
        }
        // First time inputs show in the grid: Live TV, HDMI and Screen Mirror start there, the rest in Junk.
        if (!prefs.getBoolean(KEY_INPUTS_SEEDED, false) && inputs.isNotEmpty()) {
            val first = gridFirst(inputs)
            saveHidden(hidden + inputs.map { it.key }.filter { it !in first })
            prefs.edit { putBoolean(KEY_INPUTS_SEEDED, true) }
        }
        // Once: put the App Store at the start of the grid's second row in your saved order.
        if (!prefs.getBoolean(KEY_STORE_PLACED, false)) {
            gridOrder?.let { order -> saveGridOrder((order - PLAY_STORE).toMutableList().apply { add(minOf(5, size), PLAY_STORE) }) }
            prefs.edit { putBoolean(KEY_STORE_PLACED, true) }
        }
        // Once: put Screen Mirror right after the App Store, and in the Inputs menu.
        if (!prefs.getBoolean(KEY_MIRROR_PLACED, false)) {
            gridOrder?.let { order ->
                val list = (order - MIRROR_KEY).toMutableList()
                list.add((list.indexOf(PLAY_STORE) + 1).coerceIn(0, list.size), MIRROR_KEY)
                saveGridOrder(list)
            }
            panelKeys?.let { if (MIRROR_KEY !in it) savePanelKeys(it + MIRROR_KEY) }
            prefs.edit { putBoolean(KEY_MIRROR_PLACED, true) }
        }
        loaded = true
    }

    fun pin(pkg: String) = savePinned(pinned.orEmpty() - pkg + pkg)

    fun unpin(pkg: String) = savePinned(pinned.orEmpty() - pkg)

    /** Moves a pinned app [delta] places left (negative) or right (positive). */
    fun move(pkg: String, delta: Int) {
        val list = pinned.orEmpty().toMutableList()
        val from = list.indexOf(pkg)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return
        list.removeAt(from)
        list.add(to, pkg)
        savePinned(list)
    }

    fun hide(pkg: String) {
        unpin(pkg)
        saveHidden(hidden + pkg)
    }

    fun unhide(pkg: String) = saveHidden(hidden - pkg)

    private fun savePinned(list: List<String>) {
        pinned = list
        prefs.edit { putString(KEY_PINNED, list.joinToString(",")) }
    }

    private fun saveHidden(set: Set<String>) {
        hidden = set
        prefs.edit { putStringSet(KEY_HIDDEN, set) }
    }

    /** Looks for background.jpg / .png / .webp in the launcher's folder on the TV. */
    private fun loadBackground() {
        val file = context.getExternalFilesDir(null)
            ?.listFiles { f -> f.isFile && f.nameWithoutExtension == "background" }
            ?.maxByOrNull { it.lastModified() }
        val key = file?.let { "${it.name}:${it.lastModified()}" } ?: ""
        if (key == backgroundKey) return
        backgroundKey = key
        background = file?.let { decodeScaled(it, maxWidth = 1920) }?.asImageBitmap()
    }

    private suspend fun loadApps(): List<AppEntry> = coroutineScope {
        val pm = context.packageManager
        // TV apps first (they have proper banners), then any phone-style apps that are installed.
        val found = LinkedHashMap<String, ResolveInfo>()
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (info in pm.queryIntentActivities(query, 0)) {
                val pkg = info.activityInfo.packageName
                if (pkg != context.packageName && pkg !in found && pkg !in NEVER_SHOW) found[pkg] = info
            }
        }

        // Make the bitmaps for several apps at once.
        val results = found.values.map { info ->
            async(Dispatchers.Default) {
                val pkg = info.activityInfo.packageName
                val version = runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(0L)
                val key = "$pkg:$version"
                val entry = cache[key] ?: runCatching { buildEntry(pm, info) }.getOrNull()
                entry?.let { key to it }
            }
        }.awaitAll().filterNotNull()

        cache.clear()
        cache.putAll(results)
        results.map { it.second }.sortedBy { it.label.lowercase() }
    }

    private fun buildEntry(pm: PackageManager, info: ResolveInfo): AppEntry {
        val bannerDrawable: Drawable? = info.activityInfo.loadBanner(pm)
        val bannerBitmap = bannerDrawable?.toBitmap(336, 189)
        val iconBitmap = info.loadIcon(pm).toBitmap(192, 192)

        val palette = Palette.from(bannerBitmap ?: iconBitmap).maximumColorCount(12).generate()
        val fallback = 0xFF2C2C2E.toInt()
        val accent = palette.getDarkVibrantColor(palette.getDarkMutedColor(palette.getDominantColor(fallback)))

        return AppEntry(
            packageName = info.activityInfo.packageName,
            label = info.loadLabel(pm).toString(),
            banner = bannerBitmap?.asImageBitmap(),
            icon = iconBitmap.asImageBitmap(),
            accent = Color(accent),
        )
    }

    /** Loads a picture no wider than [maxWidth], so big photos don't use lots of memory. */
    private fun decodeScaled(file: File, maxWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun defaultPins(list: List<AppEntry>): List<String> {
        val installed = list.map { it.packageName }.toSet()
        // For each slot, the first of its package names that is installed.
        return TOP_ROW.mapNotNull { choices -> choices.firstOrNull { it in installed } }
    }

    companion object {
        private const val KEY_PINNED = "pinned"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_LAYOUT = "layout"
        private const val KEY_GRID = "grid_order"
        private const val KEY_PANEL = "panel_keys"
        private const val KEY_INPUTS_SEEDED = "inputs_seeded"
        private const val KEY_STORE_PLACED = "store_placed"
        private const val KEY_MIRROR_PLACED = "mirror_placed"
        const val MIRROR_KEY = "input:mirror"

        /** Raise this to make every TV switch to the new [TOP_ROW] on its next start. */
        private const val LAYOUT_VERSION = 2

        /** The default top row, in order. Each slot lists the package names that app can have. */
        private val TOP_ROW = listOf(
            listOf("com.netflix.ninja"),                                              // Netflix
            listOf("com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"), // Prime Video
            listOf("com.disney.disneyplus"),                                          // Disney+
            listOf("com.cbs.ott", "com.cbs.app", "com.paramountplus.ott"),            // Paramount+
            listOf("com.google.android.youtube.tv", "com.google.android.youtube.googletv"), // YouTube
        )

        /** Keys of the TV's Live TV inputs, then its HDMI inputs. */
        private fun tvAndHdmi(inputs: List<InputEntry>): List<String> =
            inputs.filter { it.kind == InputEntry.Kind.LIVE_TV }.map { it.key } +
                inputs.filter { it.kind == InputEntry.Kind.HDMI }.map { it.key }

        /** What comes first in the app grid, in order. Everything else follows alphabetically. */
        fun gridFirst(inputs: List<InputEntry>): List<String> = tvAndHdmi(inputs) + listOf(
            "com.hulu.livingroomplus",          // Hulu
            "com.aetn.history.watch.androidtv", // History
            "com.espn.score_center",            // ESPN
            PLAY_STORE,                         // App Store (Google Play)
            MIRROR_KEY,                         // Screen Mirror (AirPlay)
        )

        /** Apps left out of Clear Home entirely: TCL's "TV Settings" duplicates Settings in the Edit folder. */
        private val NEVER_SHOW = setOf("com.tcl.settings")

        const val PLAY_STORE = "com.android.vending"

        /** Apps that can be added to the Inputs menu alongside the TV's inputs. */
        val PANEL_APPS = listOf("com.tcl.ui_mediaCenter")

        /** What the Inputs menu shows, in order, until you change it with Edit Inputs. */
        fun defaultPanel(inputs: List<InputEntry>): List<String> = tvAndHdmi(inputs) + listOf(
            "com.tcl.ui_mediaCenter",  // USB player (TCL's Media Player app)
            MIRROR_KEY,                // Screen Mirror (AirPlay from an iPhone)
        )

        /** Names the Inputs panel uses for apps instead of their own. */
        val PANEL_NAMES = mapOf("com.tcl.ui_mediaCenter" to "USB")
    }
}
