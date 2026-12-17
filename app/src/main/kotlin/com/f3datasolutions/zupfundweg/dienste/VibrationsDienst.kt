package com.f3datasolutions.zupfundweg.dienste

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Kapselt die Vibration. Nur Vibration, kein Ton (wie gefordert).
 * Behandelt die API-Unterschiede: ab Android 12 (API 31) VibratorManager,
 * darunter der aeltere Vibrator-Dienst.
 */
class VibrationsDienst(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    /** Kurzer Impuls fuer Rueckmeldung (z. B. Anfassen, Einrasten, Entscheidung). */
    fun tick(ms: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) { /* Vibration ist nice-to-have, nie kritisch */ }
    }
}
