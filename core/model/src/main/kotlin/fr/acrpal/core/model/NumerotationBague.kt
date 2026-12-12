package fr.acrpal.core.model

import java.math.BigInteger

/** Règle de pré-remplissage du code de bague. */
object NumerotationBague {

    /** Dernier groupe de chiffres du code (+ ce qui le suit éventuellement). */
    private val DERNIERS_CHIFFRES = Regex("(\\d+)(\\D*)$")

    /**
     * Code de bague proposé pour un nouvel oiseau.
     *
     * - ACTION = C (contrôle) : rien n'est proposé (l'oiseau porte déjà une bague).
     * - ACTION = B : code de la dernière bague posée (ACTION = B) du relevé, « + 1 ».
     *   On saute volontairement les éventuels contrôles intercalés : la série de
     *   bagues continue d'être déroulée.
     * - Aucune bague encore posée dans le relevé (1er oiseau) : la dernière bague posée
     *   lors des relevés précédents, tous sites et toutes dates confondus, « + 1 » (le
     *   bagueur reprend son chapelet de bagues là où il l'a laissé).
     *
     * @param action action de l'oiseau en cours de saisie.
     * @param oiseauxPrecedents oiseaux déjà saisis dans le relevé, dans l'ordre de saisie.
     * @param derniereAilleurs dernière bague posée lors des autres relevés, ou null.
     */
    fun proposer(action: String, oiseauxPrecedents: List<Oiseau>, derniereAilleurs: String? = null): String? {
        if (action != Referentiels.ACTION_BAGUAGE) return null
        val derniere = oiseauxPrecedents
            .lastOrNull { it.action == Referentiels.ACTION_BAGUAGE && !it.bague.isNullOrBlank() }
            ?.bague ?: derniereAilleurs?.takeIf { it.isNotBlank() } ?: return null
        return suivante(derniere)
    }

    /**
     * Incrémente le DERNIER groupe de chiffres d'un code de bague, en conservant les
     * lettres et les zéros de tête :
     *  - « FR123456 » → « FR123457 »
     *  - « AB0099 »   → « AB0100 »
     *  - « 12345X »   → « 12346X »
     *  - « 999 »      → « 1000 »
     * @return null si le code ne contient aucun chiffre (rien à incrémenter).
     */
    fun suivante(code: String): String? {
        val c = code.trim()
        val m = DERNIERS_CHIFFRES.find(c) ?: return null
        val chiffres = m.groupValues[1]
        // BigInteger : aucun risque de dépassement, même avec un très long numéro.
        val incremente = (BigInteger(chiffres) + BigInteger.ONE).toString()
            .padStart(chiffres.length, '0')
        return c.substring(0, m.range.first) + incremente + m.groupValues[2]
    }
}
