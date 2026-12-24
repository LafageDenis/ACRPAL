package fr.acrpal.core.export

import fr.acrpal.core.model.NumerotationBague
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Referentiels
import fr.acrpal.core.model.Releve

/** Une ligne du tableau de synthèse : une espèce et ses nombres de baguages / contrôles. */
data class LigneSynthese(
    /** Code espèce, ou null pour les oiseaux saisis sans espèce. */
    val code: String?,
    /**
     * Nom vernaculaire (nom_vern du référentiel ; à défaut, le nom latin, ex. pour une
     * sous-espèce sans nom français), ou null si le code est inconnu.
     */
    val nomVern: String?,
    val baguages: Int,
    val controles: Int,
)

/** Un tableau de la synthèse : un site, une date. */
data class BlocSynthese(
    val site: String,
    /** Date ISO « AAAA-MM-JJ ». */
    val date: String,
    /** Protocoles des relevés regroupés (souvent un seul). */
    val protocoles: List<String>,
    val lignes: List<LigneSynthese>,
) {
    val totalBaguages: Int get() = lignes.sumOf { it.baguages }
    val totalControles: Int get() = lignes.sumOf { it.controles }
}

/**
 * Calcul de la synthèse PDF (indépendant d'Android, donc testable).
 *
 * Un bloc par couple (site, date) sélectionné ayant au moins un relevé ; plusieurs
 * relevés du même site le même jour sont additionnés. Dans chaque bloc, une ligne par
 * espèce (ordre alphabétique des codes ; les oiseaux sans espèce en dernier) avec le
 * nombre de baguages (ACTION = B) et de contrôles (ACTION = C).
 * Blocs triés par date puis par site.
 */
object ConstructeurSynthese {

    /**
     * @param releves   relevés et leurs oiseaux (tous ; le filtre est appliqué ici).
     * @param sites     noms des sites retenus.
     * @param dates     dates ISO retenues.
     * @param nomVern   nom vernaculaire d'un code espèce (référentiel), null si inconnu.
     */
    fun construire(
        releves: List<Pair<Releve, List<Oiseau>>>,
        sites: Set<String>,
        dates: Set<String>,
        nomVern: (String) -> String?,
    ): List<BlocSynthese> =
        releves
            .filter { (r, _) -> r.siteNom in sites && r.date in dates }
            .groupBy { (r, _) -> r.date to r.siteNom }
            .toSortedMap(compareBy<Pair<String, String>> { it.first }.thenBy { it.second.lowercase() })
            .map { (cle, groupe) ->
                val oiseaux = groupe.flatMap { it.second }
                val lignes = oiseaux
                    .groupBy { it.espece }
                    .map { (code, liste) ->
                        LigneSynthese(
                            code = code,
                            nomVern = code?.let(nomVern),
                            // Reprise R d'un oiseau sans bague (bague virtuelle) : compte comme
                            // un baguage (B virtuel généré à l'export) ; R d'un oiseau déjà
                            // bagué : comme un contrôle.
                            baguages = liste.count {
                                it.action == Referentiels.ACTION_BAGUAGE ||
                                    (it.action == Referentiels.ACTION_REPRISE && NumerotationBague.estVirtuelle(it.bague))
                            },
                            controles = liste.count {
                                it.action == Referentiels.ACTION_CONTROLE ||
                                    (it.action == Referentiels.ACTION_REPRISE && !NumerotationBague.estVirtuelle(it.bague))
                            },
                        )
                    }
                    // Espèces par code ; « sans espèce » (null) à la fin.
                    .sortedWith(compareBy<LigneSynthese> { it.code == null }.thenBy { it.code })
                BlocSynthese(
                    site = cle.second,
                    date = cle.first,
                    protocoles = groupe.map { it.first.protocole.libelle }.distinct(),
                    lignes = lignes,
                )
            }

    /** Nom de fichier proposé : « synthese_baguage_AAAA-MM-JJ.pdf » (date du jour). */
    fun nomFichier(aujourdhui: String): String = "synthese_baguage_$aujourdhui.pdf"

    const val TYPE_MIME = "application/pdf"
}
