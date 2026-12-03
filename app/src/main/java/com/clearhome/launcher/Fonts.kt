package com.clearhome.launcher

import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File

/** Fonts that come with the TV, so nothing has to be bundled or downloaded. */
object Fonts {

    /**
     * Google Sans, the clean rounded font Google uses on its own products. Google TV ships it,
     * but not under a name apps can ask for, so it's loaded straight from the TV's font folder.
     * Falls back to the normal system font on TVs that don't have it.
     */
    val sans: FontFamily by lazy {
        val regular = File("/system/fonts/Google_Sans-400-100_0-0_0.ttf")
        val medium = File("/system/fonts/Google_Sans-500-100_0-0_0.ttf")
        runCatching {
            if (!regular.canRead()) error("no Google Sans")
            FontFamily(
                Font(regular, FontWeight.Normal),
                Font(if (medium.canRead()) medium else regular, FontWeight.Medium),
                Font(if (medium.canRead()) medium else regular, FontWeight.SemiBold),
                Font(if (medium.canRead()) medium else regular, FontWeight.Bold),
            )
        }.getOrElse { FontFamily.SansSerif }
    }

    /** Dancing Script, a flowing handwritten font that comes with Android. */
    val script: FontFamily = FontFamily(
        Font(DeviceFontFamilyName("cursive"), FontWeight.Normal),
        Font(DeviceFontFamilyName("cursive"), FontWeight.Bold),
    )
}
