package fr.acrpal.core.geonature

import fr.acrpal.core.model.Espece
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Referentiels

/**
 * Un dénombrement Occtax : [nombre] individus d'un même stade de vie et d'un même sexe.
 * Les codes sont les `cd_nomenclature` SINP (nomenclatures STADE_VIE et SEXE), traduits en
 * identifiants propres au serveur au moment de l'envoi.
 */
data class DenombrementGeoNature(val stadeVie: String, val sexe: String, val nombre: Int)

/** Une occurrence Occtax : un taxon TAXREF et ses dénombrements. */
data class OccurrenceGeoNature(
    val cdRef: Int,
    /** Nom cité : nom latin de l'espèce saisie. */
    val nomCite: String,
    val denombrements: List<DenombrementGeoNature>,
    /** Détail ACRPAL (baguages, contrôles, âges et sexes saisis), en commentaire. */
    val commentaire: String,
) {
    val nombre: Int get() = denombrements.sumOf { it.nombre }
}

/** Ce qui sera envoyé pour un relevé, et ce qui ne peut pas l'être. */
data class SyntheseGeoNature(
    val occurrences: List<OccurrenceGeoNature>,
    /** Oiseaux non envoyés, par code espèce saisi (« sans espèce » si aucun code). */
    val ignores: Map<String, Int>,
) {
    val nbIndividus: Int get() = occurrences.sumOf { it.nombre }
}

/**
 * Synthèse d'un relevé pour GeoNature : nombre d'individus par espèce, stade de vie (âge)
 * et sexe.
 *
 * Règles :
 *  - une occurrence par taxon de référence TAXREF (cd_ref) : deux codes ACRPAL rattachés au
 *    même taxon (ex. une sous-espèce nominale et l'espèce) sont additionnés ;
 *  - un individu = une bague (centre + numéro) : un oiseau bagué puis contrôlé dans la même
 *    session n'est compté qu'une fois (âge et sexe de sa première saisie). Les oiseaux sans
 *    bague sont comptés chacun ;
 *  - les oiseaux sans espèce, d'une espèce inconnue ou sans cd_ref ne sont pas envoyés
 *    (ils sont listés dans [SyntheseGeoNature.ignores]).
 */
object ConstructeurSyntheseGeoNature {

    fun construire(oiseaux: List<Oiseau>, espece: (String) -> Espece?): SyntheseGeoNature {
        // Un individu par bague ; les oiseaux sans bague restent distincts.
        val individus = oiseaux.withIndex()
            .groupBy { (i, o) ->
                o.bague?.takeIf { it.isNotBlank() }?.let { "${o.centre.orEmpty()}|${it.trim().uppercase()}" } ?: "sans-bague:$i"
            }
            .values.map { saisies -> saisies.first().value to saisies.map { it.value } }

        val ignores = LinkedHashMap<String, Int>()
        val parTaxon = LinkedHashMap<Int, MutableList<Pair<Oiseau, List<Oiseau>>>>()
        val especes = HashMap<Int, MutableList<Espece>>()
        for ((premier, saisies) in individus) {
            val e = premier.espece?.let(espece)
            val cdRef = e?.cdRef
            if (cdRef == null) {
                val cle = premier.espece ?: SANS_ESPECE
                ignores[cle] = (ignores[cle] ?: 0) + 1
                continue
            }
            parTaxon.getOrPut(cdRef) { mutableListOf() } += premier to saisies
            especes.getOrPut(cdRef) { mutableListOf() }.let { if (e !in it) it += e }
        }

        val occurrences = parTaxon.map { (cdRef, liste) ->
            val denombrements = liste
                .groupBy { (o, _) -> stadeVie(o.age) to sexe(o.sexe) }
                .map { (cle, l) -> DenombrementGeoNature(cle.first, cle.second, l.size) }
            OccurrenceGeoNature(
                cdRef = cdRef,
                nomCite = especes.getValue(cdRef).first().lbNom,
                denombrements = denombrements,
                commentaire = commentaire(liste),
            )
        }.sortedBy { it.nomCite }
        return SyntheseGeoNature(occurrences, ignores)
    }

    /**
     * STADE_VIE (cd_nomenclature) d'un âge ACRPAL :
     *  - PUL, 1A, 1A? (oiseau né dans l'année) → 3 « Juvénile » ;
     *  - 2A…9A, +1A…+9A et leurs variantes « probable » → 2 « Adulte » ;
     *  - VOL (oiseau volant, âge non déterminé) → 1 « Indéterminé » ;
     *  - autre valeur → 0 « Inconnu ».
     */
    fun stadeVie(age: String?): String {
        val a = age?.trim()?.uppercase().orEmpty()
        return when {
            a == "PUL" || a == "1A" || a == "1A?" -> STADE_JUVENILE
            a == Referentiels.AGE_DEFAUT -> STADE_INDETERMINE
            Regex("""\+?[1-9](A\??|\?)""").matches(a) -> STADE_ADULTE
            else -> STADE_INCONNU
        }
    }

    /**
     * SEXE (cd_nomenclature) d'un sexe ACRPAL : F et F? → 2 « Femelle » ; M et M? → 3
     * « Mâle » ; « ? » ou vide → 0 « Inconnu ». Occtax n'a pas de sexe « probable » : la
     * mention probable reste lisible dans le commentaire de l'occurrence.
     */
    fun sexe(sexe: String?): String = when (sexe?.trim()?.uppercase()?.removeSuffix("?")) {
        "F" -> SEXE_FEMELLE
        "M" -> SEXE_MALE
        else -> SEXE_INCONNU
    }

    /** Ex. « ACRPAL : 3 baguages, 1 contrôle. Âge et sexe : 1A ? ×2, 2A M ×1. » */
    private fun commentaire(liste: List<Pair<Oiseau, List<Oiseau>>>): String {
        val saisies = liste.flatMap { it.second }
        val b = saisies.count { it.action == Referentiels.ACTION_BAGUAGE }
        val c = saisies.count { it.action == Referentiels.ACTION_CONTROLE }
        val detail = liste
            .groupingBy { (o, _) -> "${o.age} ${o.sexe ?: Referentiels.SEXE_DEFAUT}" }
            .eachCount()
            .entries.sortedBy { it.key }
            .joinToString(", ") { "${it.key} ×${it.value}" }
        return "ACRPAL : ${pluriel(b, "baguage")}, ${pluriel(c, "contrôle")}. Âge et sexe : $detail."
    }

    private fun pluriel(n: Int, mot: String) = "$n $mot" + if (n > 1) "s" else ""

    const val SANS_ESPECE = "sans espèce"

    const val STADE_INCONNU = "0"
    const val STADE_INDETERMINE = "1"
    const val STADE_ADULTE = "2"
    const val STADE_JUVENILE = "3"

    const val SEXE_INCONNU = "0"
    const val SEXE_FEMELLE = "2"
    const val SEXE_MALE = "3"
}
