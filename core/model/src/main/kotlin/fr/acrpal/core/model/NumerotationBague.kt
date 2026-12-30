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
     *
     * @param action action de l'oiseau en cours de saisie.
     * @param oiseauxPrecedents oiseaux déjà saisis dans le relevé, dans l'ordre de saisie.
     */
    fun proposer(action: String, oiseauxPrecedents: List<Oiseau>): String? {
        if (action != Referentiels.ACTION_BAGUAGE) return null
        val derniere = oiseauxPrecedents
            .lastOrNull { it.action == Referentiels.ACTION_BAGUAGE && !it.bague.isNullOrBlank() }
            ?.bague ?: return null
        return suivante(derniere)
    }

    /**
     * Saisie de plusieurs oiseaux en parallèle : oiseaux à prendre en compte pour numéroter
     * un nouvel oiseau = oiseaux validés du relevé, PUIS les bagues réservées par les autres
     * oiseaux en cours (dans leur ordre d'ouverture, cf. [Brouillon.bagueReservee]). Deux
     * formulaires ouverts en même temps ne proposent donc jamais le même numéro.
     */
    fun avecReservations(valides: List<Oiseau>, autres: List<Brouillon>): List<Oiseau> =
        valides + autres.sortedBy { it.id }.mapNotNull { b ->
            b.bagueReservee?.let {
                Oiseau(
                    releveId = b.releveId, action = Referentiels.ACTION_BAGUAGE, age = "",
                    bague = it, espece = b.valeur(ChampSaisie.ESPECE),
                )
            }
        }

    /**
     * Préfixe d'une bague VIRTUELLE (guide CRBPO § 2.27.2) : un oiseau sans bague mort au
     * filet ou à la table reçoit la bague qu'il aurait eue, précédée de la LETTRE O
     * (7515215 → O7515215). La bague physique n'est pas consommée : l'oiseau bagué suivant
     * reçoit ce même numéro (les reprises R n'entrent pas dans la série, cf. [proposer]).
     */
    const val PREFIXE_VIRTUELLE = "O"

    /** Bague virtuelle correspondant à [bague] (null si aucune bague n'est proposée). */
    fun virtuelle(bague: String?): String? = bague?.takeIf { it.isNotBlank() }?.let { PREFIXE_VIRTUELLE + it }

    /** Vrai si [bague] est une bague virtuelle (commence par la lettre O). */
    fun estVirtuelle(bague: String?): Boolean =
        bague?.trim()?.uppercase()?.let { it.length > 1 && it.startsWith(PREFIXE_VIRTUELLE) } == true

    /** Forme comparable d'un numéro de bague : majuscules, sans espaces. */
    fun normaliser(bague: String): String = bague.uppercase().replace(" ", "")

    /** Préfixe, dernier groupe de chiffres et suffixe d'un code de bague. */
    private val DECOUPE = Regex("^(.*?)(\\d+)(\\D*)$")

    /** Une série de bagues du relevé et le numéro qui la continue. */
    data class SuiteSerie(
        /** Numéro suivant à poser dans cette série. */
        val suivante: String,
        /** Dernière bague posée (saisie en dernier) dans la série. */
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
        val m = DECOUPE.find(normaliser(code)) ?: return null
        val (prefixe, chiffres, suffixe) = m.destructured
        return "$prefixe|${chiffres.length}|$suffixe"
    }

    /**
     * Les bagues de tailles différentes (selon l'espèce) forment des séries qui coexistent
     * dans un même relevé. Renvoie, pour chaque série déjà posée (ACTION = B) dans le
     * relevé, le numéro qui la continue (dernière bague saisie dans la série « + 1 »,
     * même règle que la bague proposée par défaut), la série utilisée le plus récemment
     * d'abord.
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
            // oiseaux.first() : le plus récemment saisi de la série (parcours inversé).
            val derniere = normaliser(oiseaux.first().bague!!)
            suivante(derniere)?.let { SuiteSerie(it, derniere, oiseaux.first().espece) }
        }
    }

    /**
     * Suites de séries proposées pendant la frappe : celles qui commencent par la saisie
     * (sans casse ni espaces). Un premier caractère absent des séries → rien.
     */
    fun filtrerSuites(suites: List<SuiteSerie>, saisie: String): List<SuiteSerie> {
        val texte = normaliser(saisie)
        return suites.filter { it.suivante.startsWith(texte) }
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
