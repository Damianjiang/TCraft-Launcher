package top.tcraft.launcher

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

object Haptics {
    private fun motor(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun available(context: Context): Boolean = motor(context)?.hasVibrator() == true

    fun click(context: Context, view: View? = null) {
        if (!LauncherPrefs.haptics) return
        val vibrator = motor(context)
        if (vibrator?.hasVibrator() == true) {
            tap(vibrator)
            return
        }
        // Devices without a vibrator fall back to the system click feedback
        @Suppress("DEPRECATION")
        view?.performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
    }

    fun tap(context: Context) {
        if (!LauncherPrefs.haptics) return
        motor(context)?.let { tap(it) }
    }

    private fun tap(vibrator: Vibrator) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(14L, 90))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(14L)
            }
        }
    }
}
