package com.nendo.argosy.hardware

import android.content.Context
import android.media.AudioManager
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class DisplayVolume(
    val primary: Float,
    val secondary: Float?
)

@Singleton
class VolumeController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val maxVolume: Int
        get() = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    fun getVolume(): DisplayVolume {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return DisplayVolume(primary = current.toFloat() / max.toFloat(), secondary = null)
    }

    fun setPrimaryVolume(volume: Float): Boolean {
        val clamped = volume.coerceIn(0f, 1f)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val value = (clamped * max).roundToInt()
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
        return true
    }

    /**
     * The second screen's speaker level on AYN dual-screen firmware, 0 to 1, read through the root
     * route. Null without a root route or on firmware that does not keep the level. Blocks on a
     * shell call.
     */
    fun secondaryVolume(): Float? {
        if (!RootShell.isAvailable) return null
        val reply = RootShell.execute("settings get system $SECONDARY_VOLUME_KEY").getOrNull()
        return secondaryVolumeLevel(reply)?.let { it.toFloat() / SECONDARY_VOLUME_MAX }
    }

    /**
     * Writes the second screen's speaker level, 0 to 1, through the root route. False when the
     * firmware does not keep the level or the write did not run. Blocks on a shell call.
     */
    fun setSecondaryVolume(volume: Float): Boolean {
        if (secondaryVolume() == null) return false
        val level = secondaryVolumeStep(volume)
        return RootShell.execute("settings put system $SECONDARY_VOLUME_KEY $level").isSuccess
    }

    companion object {
        const val SECONDARY_VOLUME_MAX = 15
        private const val SECONDARY_VOLUME_KEY = "secondary_screen_volume_level"

        internal fun secondaryVolumeLevel(reply: String?): Int? =
            reply?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
                ?.toIntOrNull()?.takeIf { it in 0..SECONDARY_VOLUME_MAX }

        internal fun secondaryVolumeStep(volume: Float): Int =
            (volume.coerceIn(0f, 1f) * SECONDARY_VOLUME_MAX).roundToInt()
    }
}
