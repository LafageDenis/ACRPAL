package fr.acrpal.core.data

import android.content.Context
import fr.acrpal.core.model.Espece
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
            context.assets.open(FICHIER).reader(Charsets.UTF_8).use { LecteurEspeces.lire(it) }
        }.also { liste ->
            index = liste.associateBy { it.code }
            especes = liste
        }
    }

    /** Espèce correspondant exactement au code (insensible à la casse), sinon null. */
    fun parCode(code: String?): Espece? =
        if (code.isNullOrBlank()) null else index[code.trim().uppercase()]

    /**
     * Suggestions pour un début de saisie : d'abord les codes commençant par le texte
     * saisi, puis (si la place le permet) les espèces dont le nom scientifique ou
     * vernaculaire contient ce texte.
     */
    fun suggerer(saisie: String, limite: Int = 30): List<Espece> {
        val liste = especes ?: return emptyList()
        val t = saisie.trim()
        if (t.isEmpty()) return emptyList()
        val haut = t.uppercase()
        val resultat = ArrayList<Espece>(limite)
        for (e in liste) {
            if (e.code.startsWith(haut)) {
                resultat += e
                if (resultat.size >= limite) return resultat
            }
        }
        if (t.length >= 3) {
            for (e in liste) {
                if (!e.code.startsWith(haut) &&
                    (e.lbNom.contains(t, ignoreCase = true) || e.nomVern.contains(t, ignoreCase = true))
                ) {
                    resultat += e
                    if (resultat.size >= limite) break
                }
            }
        }
        return resultat
    }

    private companion object {
        const val FICHIER = "especes.csv"
    }
}
