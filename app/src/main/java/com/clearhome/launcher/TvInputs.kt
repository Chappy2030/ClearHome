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
    /** For HDMI: the port number on the back of the TV. */
    val hdmiNumber: Int?,
    /** False when the TV reports nothing plugged in. */
    val connected: Boolean,
) {
    enum class Kind { LIVE_TV, HDMI, USB, STORE, MIRROR, OTHER }

    /** Stable name used to place inputs in the app grid, e.g. "input:live", "input:hdmi2". */
    val key: String
        get() = when (kind) {
            Kind.LIVE_TV -> "input:live"
            Kind.HDMI -> "input:hdmi${hdmiNumber ?: 0}"
            Kind.USB, Kind.STORE, Kind.MIRROR, Kind.OTHER -> "input:$id"
        }
}

object TvInputs {

    /** Your own names for inputs, used everywhere in Clear Home (the TV's settings aren't changed). */
    private val RENAMES = mapOf("input:hdmi3" to "Hub")

    /**
     * Lists the TV's built-in inputs. Streaming apps also register "inputs" for their previews,
     * so only inputs from the same app as the HDMI ports (the TV maker's own) are kept.
     */
    fun load(context: Context): List<InputEntry> {
        val manager = context.getSystemService(TvInputManager::class.java) ?: return emptyList()
        val all = runCatching { manager.tvInputList }.getOrDefault(emptyList())
        val hardwarePackages = all.filter { it.isPassthroughInput }.map { it.serviceInfo.packageName }.toSet()

        val inputs = all.filter { it.serviceInfo.packageName in hardwarePackages }
        var nextHdmi = 1
        return inputs
            .sortedWith(compareBy({ order(it) }, { it.loadLabel(context).toString() }))
            .map { info ->
                val portName = info.loadLabel(context).toString()
                val custom = runCatching { info.loadCustomLabel(context)?.toString() }.getOrNull()
                val kind = when (info.type) {
                    TvInputInfo.TYPE_TUNER -> InputEntry.Kind.LIVE_TV
                    TvInputInfo.TYPE_HDMI -> InputEntry.Kind.HDMI
                    else -> InputEntry.Kind.OTHER
                }
                val hdmiNumber = if (kind == InputEntry.Kind.HDMI) {
                    Regex("(\\d+)").find(portName)?.value?.toIntOrNull() ?: nextHdmi
                } else null
                if (hdmiNumber != null) nextHdmi = hdmiNumber + 1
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
                    hdmiNumber = hdmiNumber,
                    connected = state != TvInputManager.INPUT_STATE_DISCONNECTED,
                )
            }
            .map { entry -> RENAMES[entry.key]?.let { entry.copy(label = it) } ?: entry }
    }

    /** Clear Home's own Screen Mirror "input": opens the mirror screen, which iPhones can mirror to. */
    val MIRROR = InputEntry(
        id = "mirror",
        label = "Screen Mirror",
        portName = "AirPlay",
        kind = InputEntry.Kind.MIRROR,
        hdmiNumber = null,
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
