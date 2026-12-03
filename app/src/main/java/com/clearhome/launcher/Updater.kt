package com.clearhome.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Keeps Clear Home up to date from the GitHub repository it is built from: each release there
 * carries a ClearHome.apk tagged "v<versionCode>". Checks once a day on its own, or when you pick
 * "Check for Updates" in the Edit folder, and installs with the TV's own install prompt.
 */
class Updater(private val context: Context) {

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        /** No GitHub repository is set (see README: Updates). */
        data object NotSetUp : State
        data class Available(val version: Int, val title: String, val apkUrl: String) : State
        data class Downloading(val percent: Int) : State
        data object Installing : State
        data class Failed(val message: String) : State
    }

    var state by mutableStateOf<State>(if (REPO.isBlank()) State.NotSetUp else State.Idle)
        private set

    private val prefs = context.getSharedPreferences("updater", Context.MODE_PRIVATE)

    /** Quiet check, at most once a day. */
    suspend fun checkDaily() {
        if (REPO.isBlank() || state !is State.Idle && state !is State.UpToDate) return
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (System.currentTimeMillis() - last < DAY) return
        check()
    }

    suspend fun check() {
        if (REPO.isBlank()) { state = State.NotSetUp; return }
        state = State.Checking
        state = withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject(get("https://api.github.com/repos/$REPO/releases/latest"))
                val version = Regex("\\d+").find(json.getString("tag_name"))?.value?.toIntOrNull() ?: 0
                val assets = json.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") }
                prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }
                if (apk == null || version <= BuildConfig.VERSION_CODE) State.UpToDate
                else State.Available(version, json.optString("name", "Update"), apk.getString("browser_download_url"))
            }.getOrElse { State.Failed(if (it is NotFound) "No releases yet" else "Couldn't reach GitHub") }
        }
    }

    /** Downloads the update and hands it to the TV's installer, which asks you to confirm. */
    /** The update last found, kept so you can try installing again if you cancel the prompt. */
    private var found: State.Available? = null

    suspend fun install() {
        val update = (state as? State.Available) ?: found?.takeIf { state is State.Installing || state is State.Failed } ?: return
        found = update
        state = State.Downloading(0)
        val file = File(context.cacheDir, "update.apk")
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val conn = open(update.apkUrl)
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) state = State.Downloading((done * 100 / total).toInt())
                        }
                    }
                }
                commit(file)
            }.isSuccess
        }
        state = if (ok) State.Installing else State.Failed("Download failed")
    }

    private fun commit(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("ClearHome.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val result = Intent(context, UpdateResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, result, flags).intentSender)
        }
    }

    private class NotFound : Exception()

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ClearHome-Updater")
            setRequestProperty("Accept", "application/vnd.github+json")
            if (responseCode == 404) throw NotFound()
            if (responseCode !in 200..299) error("HTTP $responseCode")
        }

    private fun get(url: String): String = open(url).inputStream.bufferedReader().use { it.readText() }

    companion object {
        /** "owner/name" of the GitHub repository releases come from (BuildConfig, see build.gradle.kts). */
        val REPO: String = BuildConfig.UPDATE_REPO
        private const val KEY_LAST_CHECK = "last_check"
        private const val DAY = 24 * 60 * 60 * 1000L

        /** The installer's confirm screen for the update waiting to be installed, if any. */
        @Volatile private var pendingConfirm: Intent? = null
        private var confirmShownAt = 0L
        private var confirmRetried = false

        fun showConfirm(context: Context, intent: Intent) {
            pendingConfirm = intent
            confirmRetried = false
            confirmShownAt = System.currentTimeMillis()
            context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun confirmFinished() { pendingConfirm = null }

        /**
         * TCL TVs freeze the installer app when it hasn't been used for a while, and the first
         * confirm screen after that closes at once. Clear Home then comes straight back to the
         * front, so when that happens within a moment of opening it, open it once more.
         */
        fun reopenConfirmIfBounced(context: Context) {
            val intent = pendingConfirm ?: return
            if (confirmRetried || System.currentTimeMillis() - confirmShownAt > 1500) return
            confirmRetried = true
            confirmShownAt = System.currentTimeMillis()
            runCatching { context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

/** Hears back from the TV's installer: shows its confirm screen, or says why it failed. */
class UpdateResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { Updater.showConfirm(context, it) }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.confirmFinished() // Android restarts Clear Home on the new version.
            else -> Updater.confirmFinished().also { Toast.makeText(
                context,
                "Update didn't install: " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "cancelled"),
                Toast.LENGTH_LONG,
            ).show() }
        }
    }
}
