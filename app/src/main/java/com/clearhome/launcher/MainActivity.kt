package com.clearhome.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repo: AppRepository
    private lateinit var updater: Updater

    /** Goes up by one every time Home is pressed while the launcher is already showing. */
    private val homePresses = mutableIntStateOf(0)

    /** Goes up by one every time the remote's Input button is pressed (see InputKeyService). */
    private val inputPresses = mutableIntStateOf(0)

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            lifecycleScope.launch { repo.refresh() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = AppRepository(applicationContext)
        updater = Updater(applicationContext)
        com.clearhome.launcher.mirror.MirrorReceiver.start(this)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (intent?.getBooleanExtra(EXTRA_OPEN_INPUTS, false) == true) inputPresses.intValue++

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LauncherScreen(
                    repo = repo,
                    updater = updater,
                    homePresses = homePresses.intValue,
                    inputPresses = inputPresses.intValue,
                    onLaunch = ::launchApp,
                    onAppInfo = ::openAppInfo,
                    onSettings = ::openSettings,
                    onSwitchInput = ::switchInput,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { repo.refresh() }
        lifecycleScope.launch { updater.checkDaily() }
        // If the update's confirm screen closed by itself straight away, open it again.
        window.decorView.postDelayed({ Updater.reopenConfirmIfBounced(this) }, 400)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_INPUTS, false)) inputPresses.intValue++
        else if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.intValue++
    }

    companion object {
        const val EXTRA_OPEN_INPUTS = "open_inputs"
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }

    private fun launchApp(pkg: String) {
        val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
            ?: packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(this, "Can't open this app", Toast.LENGTH_SHORT).show()
            return
        }
        start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun openAppInfo(pkg: String) {
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)))
    }

    private fun switchInput(input: InputEntry) {
        if (input.kind == InputEntry.Kind.MIRROR) {
            com.clearhome.launcher.mirror.MirrorReceiver.start(this)
            start(Intent(this, com.clearhome.launcher.mirror.MirrorActivity::class.java))
            return
        }
        start(TvInputs.switchIntent(input))
    }

    private fun openSettings() {
        start(Intent(Settings.ACTION_SETTINGS))
    }

    private fun start(intent: Intent) {
        runCatching { startActivity(intent) }
            .onFailure { Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show() }
    }
}
