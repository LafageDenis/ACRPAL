package fr.acrpal.core.data

import android.content.Context
import androidx.core.content.edit

/**
 * Réglages de la collecte météo (écran Paramètres) : clé d'API OpenWeather.
 *
 * Fichier de préférences distinct (« acrpal_meteo »), absent des sauvegardes Android
 * (cf. app/src/main/res/xml/regles_*.xml, qui n'incluent que acrpal_parametres) : la clé est
 * personnelle et liée au compte OpenWeather de l'utilisateur.
 */
class PreferencesMeteo internal constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("acrpal_meteo", Context.MODE_PRIVATE)

    /** Clé d'API OpenWeather (vide : collecte météo désactivée). */
    var cleOpenWeather: String
        get() = prefs.getString(CLE, "").orEmpty()
        set(v) = prefs.edit { putString(CLE, v.trim()) }

    /** Vrai si la collecte météo est possible (clé renseignée). */
    val estActive: Boolean get() = cleOpenWeather.isNotBlank()

    private companion object {
        const val CLE = "cle_openweather"
    }
}
