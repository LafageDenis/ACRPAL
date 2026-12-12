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

    /** Préfixe, dernier groupe de chiffres et suffixe d'un code de bague. */
    private val DECOUPE = Regex("^(.*?)(\\d+)(\\D*)$")

    /** Une série de bagues du relevé et le numéro qui la continue. */
    data class SuiteSerie(
        /** Numéro suivant à poser dans cette série. */
        val suivante: String,
        /** Plus grand numéro déjà posé dans la série. */
        val derniere: String,
        /** Espèce du dernier oiseau bagué dans la série (indication). */
        val espece: String?,
    )

    /**
     * Série d'un code de bague : tout sauf la valeur du dernier groupe de chiffres
     * (préfixe, NOMBRE de chiffres, suffixe). « 5D66699 » et « 5D66700 » sont de la même
     * série ; « FR1566 » ou « 5D123 » non (tailles de bague différentes). Null sans chiffre.
     */
    fun serie(code: String): String? {
        val m = DECOUPE.find(SuggestionBagues.normaliser(code)) ?: return null
        val (prefixe, chiffres, suffixe) = m.destructured
        return "$prefixe|${chiffres.length}|$suffixe"
    }

    /**
     * Les bagues de tailles différentes (selon l'espèce) forment des séries qui coexistent
     * dans un même relevé. Renvoie, pour chaque série déjà posée (ACTION = B) dans le
     * relevé, le numéro qui la continue (plus grand numéro posé « + 1 »), la série
     * utilisée le plus récemment d'abord.
     *
     * @param sauf numéro déjà proposé par défaut : sa série est exclue (on propose les
     *   AUTRES séries quand l'utilisateur efface la bague proposée).
     */
    fun suitesDesSeries(oiseauxPrecedents: List<Oiseau>, sauf: String? = null): List<SuiteSerie> {
        val serieExclue = sauf?.let(::serie)
        val parSerie = LinkedHashMap<String, MutableList<Oiseau>>()
        // Parcours du plus récent au plus ancien : l'ordre d'insertion = série la plus récente d'abord.
        for (o in oiseauxPrecedents.asReversed()) {
            if (o.action != Referentiels.ACTION_BAGUAGE) continue
            val s = o.bague?.let(::serie) ?: continue
            parSerie.getOrPut(s) { mutableListOf() } += o
        }
        return parSerie.filterKeys { it != serieExclue }.values.mapNotNull { oiseaux ->
            val plusGrand = oiseaux.maxBy { numero(it.bague!!) }
            val derniere = SuggestionBagues.normaliser(plusGrand.bague!!)
            suivante(derniere)?.let { SuiteSerie(it, derniere, oiseaux.first().espece) }
        }
    }

    /**
     * Suites de séries proposées pendant la frappe : celles qui commencent par la saisie
     * (sans casse ni espaces). Un premier caractère absent des séries → rien.
     */
    fun filtrerSuites(suites: List<SuiteSerie>, saisie: String): List<SuiteSerie> {
        val texte = SuggestionBagues.normaliser(saisie)
        return suites.filter { it.suivante.startsWith(texte) }
    }

    /** Valeur du dernier groupe de chiffres (comparaison au sein d'une série). */
    private fun numero(code: String): BigInteger =
        DECOUPE.find(SuggestionBagues.normaliser(code))?.groupValues?.get(2)?.let(::BigInteger)
            ?: BigInteger.ZERO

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
