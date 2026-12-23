package fr.acrpal.core.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Paramètres de connexion à GeoNature (écran Paramètres).
 *
 * Fichier de préférences distinct (« acrpal_geonature »), volontairement EXCLU des
 * sauvegardes Android (cf. app/src/main/res/xml/regles_*.xml) : il contient un mot de passe.
 * Le mot de passe est de plus chiffré (AES-GCM) par une clé du Keystore Android, qui ne
 * quitte jamais le téléphone. Sans bibliothèque (androidx.security est abandonnée).
 */
class PreferencesGeoNature internal constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    /** Adresse de GeoNature (ex. « https://geonature.mon-organisme.fr/geonature »). */
    var url: String
        get() = prefs.getString(CLE_URL, "").orEmpty()
        set(v) = prefs.edit { putString(CLE_URL, v.trim()) }

    var login: String
        get() = prefs.getString(CLE_LOGIN, "").orEmpty()
        set(v) = prefs.edit { putString(CLE_LOGIN, v.trim()) }

    /** Mot de passe en clair (déchiffré à la lecture ; vide s'il est absent ou illisible). */
    var motDePasse: String
        get() = prefs.getString(CLE_MDP, null)?.let(Coffre::dechiffrer).orEmpty()
        set(v) = prefs.edit {
            if (v.isEmpty()) remove(CLE_MDP) else putString(CLE_MDP, Coffre.chiffrer(v))
        }

    /** Jeu de données où créer les relevés (null : non choisi). */
    var idJeuDonnees: Int?
        get() = prefs.getInt(CLE_JEU, -1).takeIf { it > 0 }
        set(v) = prefs.edit { if (v == null) remove(CLE_JEU) else putInt(CLE_JEU, v) }

    /** Nom du jeu de données choisi (affichage seulement). */
    var nomJeuDonnees: String
        get() = prefs.getString(CLE_NOM_JEU, "").orEmpty()
        set(v) = prefs.edit { putString(CLE_NOM_JEU, v) }

    /**
     * Derniers jeux de données chargés depuis le serveur (id, nom), gardés pour pouvoir les
     * rechercher sans se reconnecter. Vidés quand l'adresse ou l'identifiant change.
     */
    var jeuxDeDonnees: List<Pair<Int, String>>
        get() = prefs.getString(CLE_JEUX, "").orEmpty().lines().mapNotNull { l ->
            val id = l.substringBefore('\t').toIntOrNull() ?: return@mapNotNull null
            id to l.substringAfter('\t')
        }
        set(v) = prefs.edit {
            putString(CLE_JEUX, v.joinToString("\n") { (id, nom) -> "$id\t" + nom.replace('\n', ' ').replace('\t', ' ') })
        }

    /** Vrai si tout est renseigné pour envoyer un relevé. */
    val estComplet: Boolean
        get() = url.isNotBlank() && login.isNotBlank() && motDePasse.isNotEmpty() && idJeuDonnees != null

    private companion object {
        const val FICHIER = "acrpal_geonature"
        const val CLE_URL = "url"
        const val CLE_LOGIN = "login"
        const val CLE_MDP = "mot_de_passe"
        const val CLE_JEU = "id_jeu_donnees"
        const val CLE_NOM_JEU = "nom_jeu_donnees"
        const val CLE_JEUX = "jeux_donnees"
    }
}

/** Chiffrement d'un petit secret par une clé AES du Keystore Android. */
private object Coffre {
    private const val ALIAS = "acrpal_geonature"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun cle(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generateur = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generateur.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generateur.generateKey()
    }

    /** « iv:texte chiffré », en Base64. */
    fun chiffrer(texte: String): String {
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.ENCRYPT_MODE, cle())
        val chiffre = c.doFinal(texte.toByteArray(Charsets.UTF_8))
        return b64(c.iv) + ":" + b64(chiffre)
    }

    /** Null si la valeur est illisible (clé perdue : réinstallation, restauration…). */
    fun dechiffrer(valeur: String): String? = runCatching {
        val (iv, chiffre) = valeur.split(':', limit = 2).map { Base64.decode(it, Base64.NO_WRAP) }
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.DECRYPT_MODE, cle(), GCMParameterSpec(128, iv))
        String(c.doFinal(chiffre), Charsets.UTF_8)
    }.getOrNull()

    private fun b64(o: ByteArray) = Base64.encodeToString(o, Base64.NO_WRAP)
}
