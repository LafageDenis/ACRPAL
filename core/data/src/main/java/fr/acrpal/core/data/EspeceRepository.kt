package fr.acrpal.core.data

import android.content.Context
import fr.acrpal.core.model.ClassementEspeces
import fr.acrpal.core.model.Espece
import fr.acrpal.core.model.FiltreEspeces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Référentiel des espèces, chargé une seule fois depuis `assets/especes.csv`
 * (≈ 10 000 lignes, ≈ 500 Ko) puis gardé en mémoire : la recherche par préfixe est
 * alors instantanée, même sur un téléphone d'entrée de gamme.
 *
 * Pour mettre à jour la liste : remplacer le fichier `core/data/src/main/assets/especes.csv`.
 */
class EspeceRepository internal constructor(private val context: Context) {

    private val verrou = Mutex()
    @Volatile private var especes: List<Espece>? = null
    @Volatile private var index: Map<String, Espece> = emptyMap()

    /** Charge le fichier si nécessaire (idempotent, sûr en concurrence). */
    suspend fun charger(): List<Espece> = especes ?: verrou.withLock {
        especes ?: withContext(Dispatchers.IO) {
            val liste = context.assets.open(FICHIER).reader(Charsets.UTF_8).use { LecteurEspeces.lire(it) }
                .sortedBy { it.code } // ordre alphabétique garanti, quel que soit le fichier
            // Fourchettes biométriques (contrôle des valeurs extrêmes) ; fichier facultatif.
            val biometrie = runCatching {
                context.assets.open(FICHIER_BIOMETRIE).use { LecteurBiometrie.lire(LecteurBiometrie.decoder(it.readBytes())) }
            }.getOrDefault(emptyList())
            LecteurBiometrie.appliquer(liste, biometrie)
        }.also { liste ->
            index = liste.associateBy { it.code }
            especes = liste
        }
    }

    /** Espèce correspondant exactement au code (insensible à la casse), sinon null. */
    fun parCode(code: String?): Espece? =
        if (code.isNullOrBlank()) null else index[code.trim().uppercase()]

    /**
     * Suggestions pour la saisie du code espèce.
     *
     * Espèces retenues : celles dont le code commence par le texte saisi, et (à partir de
     * 3 caractères) celles dont le nom scientifique ou vernaculaire contient ce texte.
     * Ordre : les 10 espèces les plus capturées d'abord, puis l'ordre alphabétique
     * (cf. [ClassementEspeces]).
     *
     * Champ vide : seules les espèces déjà capturées sont proposées (les 10 plus
     * fréquentes) ; sans capture, rien n'est proposé.
     *
     * Seules les espèces acceptées par [filtre] sont proposées (réglage « France / Monde »
     * et « sous-espèces » des Paramètres). Le filtre ne limite que les SUGGESTIONS : un code
     * valide tapé en entier reste accepté (ex. espèce rare hors liste France).
     *
     * @param captures nombre de captures par code espèce (cf. ReleveRepository.capturesParEspece).
     */
    fun suggerer(
        saisie: String,
        captures: Map<String, Int> = emptyMap(),
        filtre: FiltreEspeces = FiltreEspeces(),
        limite: Int = 30,
    ): List<Espece> {
        val liste = especes ?: return emptyList()
        val t = saisie.trim()
        if (t.isEmpty()) {
            val dejaCapturees = captures.keys.mapNotNull { index[it] }.filter(filtre::accepte)
            return ClassementEspeces.classer(dejaCapturees, captures, limite = ClassementEspeces.NB_FAVORIS)
        }
        val haut = t.uppercase()
        val parNom = t.length >= 3
        // On parcourt TOUTE la liste (≈ 10 000 éléments, quelques millisecondes) pour ne pas
        // manquer une espèce très capturée située loin dans l'ordre alphabétique.
        val candidats = liste.filter { e ->
            filtre.accepte(e) && (
                e.code.startsWith(haut) ||
                    (parNom && (e.lbNom.contains(t, ignoreCase = true) || e.nomVern.contains(t, ignoreCase = true)))
                )
        }
        return ClassementEspeces.classer(candidats, captures, limite)
    }

    private companion object {
        const val FICHIER = "especes.csv"
        const val FICHIER_BIOMETRIE = "biometrie.csv"
    }
}
