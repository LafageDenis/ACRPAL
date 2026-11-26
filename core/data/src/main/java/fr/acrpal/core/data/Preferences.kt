package fr.acrpal.core.data

import android.content.Context
import androidx.core.content.edit
import fr.acrpal.core.model.Protocole

/**
 * Paramètres utilisateur (bagueur, site et protocole par défaut), stockés dans les
 * SharedPreferences : suffisant pour quelques valeurs simples, sans dépendance.
 */
class Preferences internal constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("acrpal_parametres", Context.MODE_PRIVATE)

    /** Identifiant du bagueur par défaut (null si non défini). */
    var bagueurParDefautId: Long?
        get() = prefs.getLong(CLE_BAGUEUR, -1).takeIf { it > 0 }
        set(v) = prefs.edit { if (v == null) remove(CLE_BAGUEUR) else putLong(CLE_BAGUEUR, v) }

    /** Identifiant du site par défaut (null si non défini). */
    var siteParDefautId: Long?
        get() = prefs.getLong(CLE_SITE, -1).takeIf { it > 0 }
        set(v) = prefs.edit { if (v == null) remove(CLE_SITE) else putLong(CLE_SITE, v) }

    /** Protocole par défaut (STOC ROZO si non défini). */
    var protocoleParDefaut: Protocole
        get() = Protocole.depuisNom(prefs.getString(CLE_PROTOCOLE, null))
            ?.takeIf { it.actif } ?: Protocole.STOC_ROZO
        set(v) = prefs.edit { putString(CLE_PROTOCOLE, v.name) }

    private companion object {
        const val CLE_BAGUEUR = "bagueur_defaut"
        const val CLE_SITE = "site_defaut"
        const val CLE_PROTOCOLE = "protocole_defaut"
    }
}
