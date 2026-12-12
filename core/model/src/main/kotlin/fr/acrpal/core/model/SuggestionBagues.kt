package fr.acrpal.core.model

/**
 * Une bague posée (ACTION = B) lors d'un relevé : candidate pour un contrôle.
 *
 * @property date date (ISO « yyyy-MM-dd ») du DERNIER baguage enregistré avec ce numéro.
 */
data class BaguePosee(
    val bague: String,
    val espece: String?,
    val date: String,
)

/**
 * Suggestions du champ BAGUE lors d'un contrôle (ACTION = C).
 *
 * Les contrôles portent le plus souvent sur des oiseaux bagués sur le même site : on
 * propose donc, au fur et à mesure de la frappe, les bagues posées sur le site du relevé.
 *
 * Règles :
 *  - si un code ESPECE valide est saisi, seules les bagues posées sur cette espèce sont
 *    proposées ;
 *  - correspondance sans tenir compte de la casse ni des espaces ; les numéros qui
 *    COMMENCENT par la saisie d'abord, puis ceux qui la CONTIENNENT (utile pour taper
 *    seulement la fin du numéro) ;
 *  - à correspondance égale, le baguage le plus récent d'abord, puis l'ordre du numéro ;
 *  - champ vide : les bagues posées le plus récemment.
 */
object SuggestionBagues {

    /** Nombre maximal de suggestions affichées. */
    const val LIMITE = 30

    /** Forme comparable d'un numéro de bague : majuscules, sans espaces. */
    fun normaliser(bague: String): String = bague.uppercase().replace(" ", "")

    /**
     * @param posees  bagues posées sur le site (une entrée par numéro et espèce).
     * @param saisie  texte tapé dans le champ BAGUE.
     * @param espece  code ESPECE valide saisi, ou null.
     */
    fun suggerer(
        posees: List<BaguePosee>,
        saisie: String,
        espece: String?,
        limite: Int = LIMITE,
    ): List<BaguePosee> {
        val texte = normaliser(saisie)
        val candidates = if (espece == null) posees else posees.filter { it.espece == espece }
        val recentes = compareByDescending<BaguePosee> { it.date }.thenBy { it.bague }
        if (texte.isEmpty()) return candidates.sortedWith(recentes).take(limite)

        val debut = mutableListOf<BaguePosee>()
        val dedans = mutableListOf<BaguePosee>()
        for (p in candidates) {
            val numero = normaliser(p.bague)
            when {
                numero.startsWith(texte) -> debut += p
                texte in numero -> dedans += p
            }
        }
        return (debut.sortedWith(recentes) + dedans.sortedWith(recentes)).take(limite)
    }
}
