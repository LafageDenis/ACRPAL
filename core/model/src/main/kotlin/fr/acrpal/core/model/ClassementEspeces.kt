package fr.acrpal.core.model

/**
 * Ordre des espèces proposées pendant la saisie du code ESPECE.
 *
 * Règle : les [NB_FAVORIS] premières suggestions sont les espèces les PLUS CAPTURÉES
 * (nombre d'oiseaux saisis, tous relevés confondus), de la plus fréquente à la moins
 * fréquente. Viennent ensuite les autres espèces correspondantes, dans l'ordre
 * alphabétique des codes. Sans aucune capture, l'ordre reste donc alphabétique.
 */
object ClassementEspeces {

    /** Nombre d'espèces « favorites » placées en tête de liste. */
    const val NB_FAVORIS = 10

    /**
     * @param candidats  espèces correspondant à la saisie (ordre quelconque).
     * @param captures   nombre de captures par code espèce (codes absents = 0).
     * @param limite     nombre maximal de suggestions renvoyées.
     */
    fun classer(
        candidats: List<Espece>,
        captures: Map<String, Int>,
        limite: Int = Int.MAX_VALUE,
        nbFavoris: Int = NB_FAVORIS,
    ): List<Espece> {
        val favoris = candidats
            .filter { (captures[it.code] ?: 0) > 0 }
            // Plus capturée d'abord ; à égalité, ordre alphabétique (résultat stable).
            .sortedWith(compareByDescending<Espece> { captures[it.code] ?: 0 }.thenBy { it.code })
            .take(nbFavoris)
        val codesFavoris = favoris.mapTo(HashSet()) { it.code }
        val autres = candidats.filter { it.code !in codesFavoris }.sortedBy { it.code }
        return (favoris + autres).take(limite)
    }
}
