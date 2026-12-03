package com.clearhome.launcher.mirror

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.util.Log
import com.github.serezhka.airplay.server.AirPlayConfig
import com.github.serezhka.airplay.server.AirPlayServer
import com.github.serezhka.airplay.server.discovery.MdnsAdvertiser
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Clear Home's built-in AirPlay receiver: the TV shows up in an iPhone's Screen Mirroring list
 * as "Clear Home", and mirroring opens [MirrorActivity] full screen. Runs in the background for as
 * long as Clear Home's process does (kept alive by the Input button service and the launcher).
 */
object MirrorReceiver {

    private const val TAG = "ClearHomeMirror"
    const val NAME = "Clear Home"

    private val worker = Executors.newSingleThreadExecutor()
    private var server: AirPlayServer? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    @Volatile private var appContext: Context? = null

    val playback = AndroidPlayback(
        onMirrorStart = { openMirrorScreen() },
        onMirrorStop = { MirrorActivity.closeAll() },
    )

    /** Starts the receiver if it isn't running yet. Safe to call often. */
    fun start(context: Context) {
        appContext = context.applicationContext
        if (!isEnabled(context)) return
        worker.execute {
            if (server != null) return@execute
            runCatching {
                val ctx = appContext ?: return@execute
                MdnsAdvertiser.deviceIdOverride = deviceId(ctx)
                multicastLock = (ctx.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                    ?.createMulticastLock("clearhome-airplay")
                    ?.apply { setReferenceCounted(false); acquire() }
                val config = AirPlayConfig().apply {
                    serverName = NAME
                    width = 1920
                    height = 1080
                    fps = 60
                    isHlsEnabled = false
                    isMdnsLoopback = false
                    isTrayEnabled = false
                }
                server = AirPlayServer(config, playback).also { it.start() }
                Log.i(TAG, "AirPlay receiver started")
            }.onFailure {
                Log.e(TAG, "AirPlay receiver failed to start", it)
                runCatching { server?.stop() }
                server = null
                multicastLock?.release()
            }
        }
    }

    fun stop() {
        worker.execute {
            runCatching { server?.stop() }
            server = null
            multicastLock?.release()
            multicastLock = null
            Log.i(TAG, "AirPlay receiver stopped")
        }
    }

    fun isEnabled(context: Context) =
        context.getSharedPreferences("mirror", Context.MODE_PRIVATE).getBoolean("enabled", true)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences("mirror", Context.MODE_PRIVATE).edit().putBoolean("enabled", on).apply()
        if (on) start(context) else stop()
    }

    private fun openMirrorScreen() {
        val ctx = appContext ?: return
        runCatching {
            ctx.startActivity(
                Intent(ctx, MirrorActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }.onFailure { Log.e(TAG, "Couldn't open the mirror screen", it) }
    }

    /**
     * Android hides the TV's real network address from apps, so AirPlay gets a made-up one that
     * stays the same (an iPhone uses it to recognise the TV).
     */
    private fun deviceId(context: Context): ByteArray {
        val prefs = context.getSharedPreferences("mirror", Context.MODE_PRIVATE)
        val saved = prefs.getString("device_id", null)
        if (saved != null) return saved.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val id = ByteArray(6).also { SecureRandom().nextBytes(it) }
        id[0] = ((id[0].toInt() and 0xFC) or 0x02).toByte() // locally administered, unicast
        // A first byte of exactly 2 would be mistaken for Android's hidden address, so avoid it.
        if (id[0].toInt() == 2) id[0] = 0x06
        prefs.edit().putString("device_id", id.joinToString("") { "%02x".format(it) }).apply()
        return id
    }
}
