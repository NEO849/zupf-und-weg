package com.f3datasolutions.zupfundweg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.f3datasolutions.zupfundweg.ansichten.WischBildschirm

/**
 * Einstiegspunkt der App. Zeigt im Prototyp den Wisch-Bildschirm mit der lebenden
 * Gummi-Membran. Die gesamte Build- und Signierkette bis zur lauffaehigen APK ist
 * damit weiter abgedeckt.
 */
class HauptAktivitaet : ComponentActivity() {
    override fun onCreate(zustand: Bundle?) {
        super.onCreate(zustand)
        setContent { WischBildschirm() }
    }
}
