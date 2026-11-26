package fr.acrpal.core.model

/** Règle de pré-remplissage du numéro de bague. */
object NumerotationBague {

    /**
     * Numéro de bague proposé pour un nouvel oiseau.
     *
     * - ACTION = C (contrôle) : rien n'est proposé (l'oiseau porte déjà une bague).
     * - ACTION = B : numéro de la dernière bague posée (ACTION = B) du relevé + 1.
     *   On saute volontairement les éventuels contrôles intercalés : la série de
     *   bagues continue d'être déroulée.
     *
     * @param action action de l'oiseau en cours de saisie.
     * @param oiseauxPrecedents oiseaux déjà saisis, dans l'ordre de saisie.
     */
    fun proposer(action: String, oiseauxPrecedents: List<Oiseau>): Long? {
        if (action != Referentiels.ACTION_BAGUAGE) return null
        val derniereBague = oiseauxPrecedents
            .lastOrNull { it.action == Referentiels.ACTION_BAGUAGE && it.bague != null }
            ?.bague ?: return null
        return derniereBague + 1
    }
}
