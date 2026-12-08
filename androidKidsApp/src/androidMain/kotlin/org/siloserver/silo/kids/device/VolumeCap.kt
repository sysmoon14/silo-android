package org.siloserver.silo.kids.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import org.siloserver.silo.kids.data.KidsSettingsStore
import kotlin.math.roundToInt

/**
 * Keeps the tablet's media volume at or under the grown-up's "loudest volume"
 * while Silo Kids is on screen. The volume keys still work below the cap.
 */
class VolumeCap(
    private val context: Context,
    private val settings: KidsSettingsStore,
) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var receiver: BroadcastReceiver? = null

    /** Starts holding the cap. Call when the app comes to the front. */
    fun start() {
        enforce()
        if (receiver != null) return
        val created = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = enforce()
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                created,
                IntentFilter(VOLUME_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiver = created
        }
    }

    /** Stops holding it. Call when the app leaves the screen. */
    fun stop() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }

    /** True when the volume is already at the cap, so a volume-up press should do nothing. */
    fun atCap(): Boolean {
        val manager = audio ?: return false
        val cap = capIndex(manager) ?: return false
        return manager.getStreamVolume(AudioManager.STREAM_MUSIC) >= cap
    }

    /** Lowers the volume to the cap if it is above it. */
    fun enforce() {
        val manager = audio ?: return
        val cap = capIndex(manager) ?: return
        if (manager.getStreamVolume(AudioManager.STREAM_MUSIC) > cap) {
            runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, cap, 0) }
        }
    }

    /** The highest volume step allowed, or null when there is no cap. */
    private fun capIndex(manager: AudioManager): Int? {
        val percent = settings.settings.value.maxVolumePercent
        if (percent >= 100) return null
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return capIndex(max, percent)
    }

    companion object {
        // Sent by the system on every volume change; not a public constant.
        private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

        /** [percent] of [max] volume steps, never silent. */
        fun capIndex(max: Int, percent: Int): Int = (max * percent / 100f).roundToInt().coerceIn(1, max)
    }
}
