package fr.acrpal.core.data

import android.content.Context
import androidx.core.content.edit
import fr.acrpal.core.model.ChampSaisie
import fr.acrpal.core.model.FiltreEspeces
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.ZoneEspece

/**
 * Paramètres utilisateur (bagueur, site et protocole par défaut, liste des espèces, champs du
 * formulaire de saisie), stockés dans les SharedPreferences : suffisant pour quelques valeurs simples, sans dépendance.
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

    /** Espèces proposées pendant la saisie : France seulement ou monde (MONDE par défaut). */
    var zoneEspeces: ZoneEspece
        get() = ZoneEspece.depuisCode(prefs.getString(CLE_ZONE_ESPECES, null)) ?: ZoneEspece.MONDE
        set(v) = prefs.edit { putString(CLE_ZONE_ESPECES, v.name) }

    /** Proposer aussi les sous-espèces (oui par défaut). */
    var sousEspecesVisibles: Boolean
        get() = prefs.getBoolean(CLE_SOUS_ESPECES, true)
        set(v) = prefs.edit { putBoolean(CLE_SOUS_ESPECES, v) }

    /** Filtre des suggestions d'espèces correspondant aux deux réglages ci-dessus. */
    val filtreEspeces: FiltreEspeces
        get() = FiltreEspeces(zoneEspeces, sousEspecesVisibles)

    /** Ordre des champs du formulaire de saisie (bouton « Personnaliser »). */
    var ordreChamps: List<ChampSaisie>
        get() = ChampSaisie.ordreDepuis(prefs.getString(CLE_ORDRE_CHAMPS, null)?.split(',')?.filter { it.isNotBlank() })
        set(v) = prefs.edit {
            if (v == ChampSaisie.ORDRE_DEFAUT) remove(CLE_ORDRE_CHAMPS)
            else putString(CLE_ORDRE_CHAMPS, v.joinToString(",") { it.name })
        }

    /** Champs facultatifs masqués dans le formulaire de saisie (Paramètres > Choix des champs). */
    var champsMasques: Set<ChampSaisie>
        get() = ChampSaisie.masquesDepuis(prefs.getStringSet(CLE_CHAMPS_MASQUES, null))
        set(v) = prefs.edit { putStringSet(CLE_CHAMPS_MASQUES, v.filterNot { it.obligatoire }.map { it.name }.toSet()) }

    private companion object {
        const val CLE_ORDRE_CHAMPS = "ordre_champs"
        const val CLE_CHAMPS_MASQUES = "champs_masques"
        const val CLE_BAGUEUR = "bagueur_defaut"
        const val CLE_SITE = "site_defaut"
        const val CLE_PROTOCOLE = "protocole_defaut"
        const val CLE_ZONE_ESPECES = "zone_especes"
        const val CLE_SOUS_ESPECES = "sous_especes"
    }
}
