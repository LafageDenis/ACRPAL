package fr.acrpal.core.model

/**
 * Champs du formulaire de saisie d'un oiseau, dans l'ordre par défaut.
 *
 * L'utilisateur peut masquer les champs facultatifs (Paramètres > Choix des champs) et
 * réordonner les champs (bouton « Personnaliser » du formulaire). Les champs sont posés
 * ligne par ligne, de gauche à droite : un champ passe à la ligne suivante s'il ne tient
 * plus, et les champs d'une ligne se partagent toute la largeur.
 *
 * @property libelle texte affiché (case à cocher des Paramètres).
 * @property largeur fraction de la largeur d'une ligne occupée par le champ (1 = ligne entière).
 * @property obligatoire champ obligatoire à la validation (repéré par « * »).
 * @property masquable le champ peut être masqué dans les Paramètres (faux pour les champs
 *   obligatoires et pour CENTRE, BAGUE, ESPECE, SEXE, toujours affichés).
 */
enum class ChampSaisie(
    val libelle: String,
    val largeur: Float,
    val obligatoire: Boolean = false,
    val masquable: Boolean = !obligatoire,
) {
    ACTION("ACTION", 1f / 3.6f, obligatoire = true),
    CENTRE("CENTRE", 1f / 3.6f, masquable = false),
    BAGUE("BAGUE", 1.6f / 3.6f, masquable = false),
    ESPECE("ESPECE", 1f, masquable = false),
    SEXE("SEXE", 0.5f, masquable = false),
    AGE("AGE", 0.5f, obligatoire = true),
    LP("LP", 1f / 3f),
    LT("LT", 1f / 3f),
    MA("MA", 1f / 3f),
    AD("AD", 0.5f),
    BG("MANIPULATEUR", 0.5f),
    COND_REPR("COND REPR", 1f),
    CIRC_REPR("CIRC REPR", 1f),
    PC("PC", 0.5f),
    PI("PI", 0.5f),
    ES("ES", 1f),
    MU("MU", 0.5f),
    NF("NF", 0.5f),
    MEMO("MEMO", 1f);

    /** Champs visibles seulement pour une reprise (ACTION = C ou R). */
    val reprise: Boolean get() = this == COND_REPR || this == CIRC_REPR

    companion object {
        val ORDRE_DEFAUT: List<ChampSaisie> = entries

        /**
         * Ordre enregistré → ordre complet : noms inconnus et doublons ignorés ; un champ
         * absent (ajouté dans une version ultérieure) est inséré juste après le champ qui
         * le précède dans l'ordre par défaut.
         */
        fun ordreDepuis(noms: List<String>?): List<ChampSaisie> {
            if (noms.isNullOrEmpty()) return ORDRE_DEFAUT
            val ordre = noms.mapNotNull { n -> entries.firstOrNull { it.name == n } }.distinct().toMutableList()
            ORDRE_DEFAUT.forEachIndexed { i, champ ->
                if (champ !in ordre) {
                    val precedent = ORDRE_DEFAUT.subList(0, i).lastOrNull { it in ordre }
                    ordre.add(precedent?.let { ordre.indexOf(it) + 1 } ?: 0, champ)
                }
            }
            return ordre
        }

        /** Champs masqués enregistrés → ensemble (seuls les champs masquables le sont). */
        fun masquesDepuis(noms: Collection<String>?): Set<ChampSaisie> =
            noms.orEmpty().mapNotNull { n -> entries.firstOrNull { it.name == n } }
                .filter { it.masquable }.toSet()
    }
}
