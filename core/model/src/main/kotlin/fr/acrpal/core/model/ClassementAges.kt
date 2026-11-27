package fr.acrpal.core.model

/**
 * Ordre des codes AGE dans le menu déroulant du formulaire (même principe que
 * [ClassementEspeces]).
 *
 * Règle :
 *  1. en tête, les [NB_FAVORIS] âges les PLUS SAISIS (tous relevés confondus), du plus
 *     fréquent au moins fréquent (égalité : ordre du référentiel) ;
 *  2. sans aucune saisie, la tête de liste est [PAR_DEFAUT] : 1A, 2A, +1A, +2A, PUL, VOL ;
 *     s'il y a moins de [NB_FAVORIS] âges déjà saisis, la tête est complétée avec ces
 *     valeurs par défaut, pour toujours proposer 6 codes usuels en premier ;
 *  3. viennent ensuite tous les autres âges, dans l'ordre du référentiel
 *     ([Referentiels.AGES]) : aucun code n'est retiré de la liste.
 */
object ClassementAges {

    /** Nombre d'âges « favoris » placés en tête de liste. */
    const val NB_FAVORIS = 6

    /** Tête de liste lorsqu'aucun âge n'a encore été saisi. */
    val PAR_DEFAUT = listOf("1A", "2A", "+1A", "+2A", "PUL", "VOL")

    /**
     * @param captures nombre d'oiseaux saisis par code AGE (codes absents = 0).
     * @param ages     référentiel complet (paramétrable pour les tests).
     */
    fun classer(
        captures: Map<String, Int>,
        ages: List<CodeLibelle> = Referentiels.AGES,
    ): List<CodeLibelle> {
        val rang = ages.withIndex().associate { (i, a) -> a.code to i }
        val parCode = ages.associateBy { it.code }

        val plusSaisis = captures
            .filter { (code, n) -> n > 0 && code in parCode }
            .keys
            .sortedWith(compareByDescending<String> { captures[it] }.thenBy { rang[it] })
            .take(NB_FAVORIS)
        val tete = (plusSaisis + PAR_DEFAUT.filter { it in parCode })
            .distinct()
            .take(NB_FAVORIS)
            .map { parCode.getValue(it) }

        val codesTete = tete.mapTo(HashSet()) { it.code }
        return tete + ages.filter { it.code !in codesTete }
    }
}
