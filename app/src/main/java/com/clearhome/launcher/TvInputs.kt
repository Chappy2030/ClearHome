package com.clearhome.launcher

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** One of the TV's own inputs: the aerial/Live TV, an HDMI port or AV. */
data class InputEntry(
    val id: String,
    /** What to show: your own name for it if you gave it one in TV settings, else "HDMI 2" etc. */
    val label: String,
    /** The plain port name, e.g. "HDMI 2". Same as [label] unless you renamed it. */
    val portName: String,
    val kind: Kind,
    /** False when the TV reports nothing plugged in. */
    val connected: Boolean,
) {
    enum class Kind { LIVE_TV, HDMI, USB, STORE, MIRROR, OTHER }

    /**
     * Name used to place inputs in the grid and menus. Built from the TV's own input id, which is
     * unique: several inputs can share an HDMI port number (e.g. a receiver and the devices behind it).
     */
    val key: String
        get() = "input:$id"
}

object TvInputs {

    /**
     * Lists the TV's built-in inputs. Streaming apps also register "inputs" for their previews,
     * so only inputs from the same app as the HDMI ports (the TV maker's own) are kept.
     */
    fun load(context: Context): List<InputEntry> {
        val manager = context.getSystemService(TvInputManager::class.java) ?: return emptyList()
        val all = runCatching { manager.tvInputList }.getOrDefault(emptyList())
        val hardwarePackages = all.filter { it.isPassthroughInput }.map { it.serviceInfo.packageName }.toSet()

        val inputs = all.filter { it.serviceInfo.packageName in hardwarePackages }
        return inputs
            .distinctBy { it.id }
            .sortedWith(compareBy({ order(it) }, { it.loadLabel(context).toString() }))
            .map { info ->
                val portName = info.loadLabel(context).toString()
                val custom = runCatching { info.loadCustomLabel(context)?.toString() }.getOrNull()
                val kind = when (info.type) {
                    TvInputInfo.TYPE_TUNER -> InputEntry.Kind.LIVE_TV
                    TvInputInfo.TYPE_HDMI -> InputEntry.Kind.HDMI
                    else -> InputEntry.Kind.OTHER
                }
                val state = runCatching { manager.getInputState(info.id) }
                    .getOrDefault(TvInputManager.INPUT_STATE_CONNECTED)
                InputEntry(
                    id = info.id,
                    label = when {
                        kind == InputEntry.Kind.LIVE_TV -> "Live TV"
                        !custom.isNullOrBlank() -> custom
                        else -> portName
                    },
                    portName = if (kind == InputEntry.Kind.LIVE_TV) "Antenna" else portName,
                    kind = kind,
                    connected = state != TvInputManager.INPUT_STATE_DISCONNECTED,
                )
            }
    }

    /** Clear Home's own Screen Mirror "input": opens the mirror screen, which iPhones can mirror to. */
    val MIRROR = InputEntry(
        id = "mirror",
        label = "Screen Mirror",
        portName = "AirPlay",
        kind = InputEntry.Kind.MIRROR,
        connected = true,
    )

    /** The request that makes the TV's own Live TV app switch to [input]. */
    fun switchIntent(input: InputEntry): Intent {
        val uri = if (input.kind == InputEntry.Kind.LIVE_TV) {
            TvContract.buildChannelsUriForInput(input.id)
        } else {
            TvContract.buildChannelUriForPassthroughInput(input.id)
        }
        return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Live TV first, then HDMI, then the rest. */
    private fun order(info: TvInputInfo) = when (info.type) {
        TvInputInfo.TYPE_TUNER -> 0
        TvInputInfo.TYPE_HDMI -> 1
        else -> 2
    }
}
