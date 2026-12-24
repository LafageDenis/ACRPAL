package fr.acrpal.core.export

import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.NumerotationBague
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Referentiels
import fr.acrpal.core.model.Releve

/**
 * Transforme un relevé et ses oiseaux en [Tableau] : une ligne par oiseau capturé.
 * Les informations de la session (date, site, protocole, bagueurs, heures de début et de fin,
 * linéaire de filets) sont répétées sur
 * chaque ligne pour que le fichier soit autoportant (exploitable seul dans un tableur).
 */
object ConstructeurTableau {

    /** Ordre et intitulés des colonnes du fichier exporté. */
    val ENTETES = listOf(
        "DATE", "SITE", "PROTOCOLE", "BAGUEURS", "HEURE DEBUT", "HEURE FIN", "LINEAIRE FILETS (m)",
        "HEURE", "LAT", "LON",
        "ACTION", "CENTRE", "BAGUE", "ESPECE", "SEXE", "AGE", "LP", "LT", "MA", "AD", "BG",
        "COND REPR", "CIRC REPR", "PC", "PI", "ES", "MU", "NF", "MEMO",
    )

    fun construire(releve: Releve, oiseaux: List<Oiseau>): Tableau {
        // Bagueurs de la session avec leur rôle, ex. « MP (BG), DL (SG) ».
        val bagueurs = releve.bagueurs.joinToString(", ") { it.initialesEtRole }
        val lignes = avecBaguagesVirtuels(releve, oiseaux).map { o ->
            listOf(
                texte(releve.date),
                texte(releve.siteNom),
                texte(releve.protocole.libelle),
                texte(bagueurs),
                texte(releve.heureDebut),
                texte(releve.heureFin),
                nombre(releve.lineaireFilets),
                texte(o.heure),
                nombre(o.latitude),
                nombre(o.longitude),
                texte(o.action),
                texte(o.centre),
                texte(o.bague), // texte : conserve lettres et zéros de tête
                texte(o.espece),
                texte(o.sexe),
                texte(o.age),
                nombre(o.lp),
                nombre(o.lt),
                nombre(o.ma),
                texte(o.ad),
                texte(o.bg),
                texte(o.condRepr),
                texte(o.circRepr),
                nombre(if (o.pc) 1.0 else 0.0),
                nombre(if (o.pi) 1.0 else 0.0),
                texte(o.es),
                texte(o.mu),
                nombre(o.nf?.toDouble()),
                texte(o.memo),
            )
        }
        return Tableau(ENTETES, lignes)
    }

    /**
     * Oiseaux à exporter : ceux saisis, plus, juste avant chaque reprise R sur bague
     * virtuelle (oiseau sans bague mort au filet ou à la table, guide CRBPO § 2.27.2), le
     * baguage B virtuel que l'observateur n'a pas à saisir : ligne identique, sauf ACTION = B,
     * HEURE = heure du R moins une minute, ES = 0 (l'oiseau était vivant à la capture) et
     * COND / CIRC REPR vides. Seulement si le protocole le prévoit (pas en PP ni HORS THEME).
     */
    fun avecBaguagesVirtuels(releve: Releve, oiseaux: List<Oiseau>): List<Oiseau> {
        if (!releve.protocole.baguageVirtuelDesMorts) return oiseaux
        return oiseaux.flatMap { o ->
            if (o.action == Referentiels.ACTION_REPRISE && NumerotationBague.estVirtuelle(o.bague)) {
                listOf(
                    o.copy(
                        action = Referentiels.ACTION_BAGUAGE,
                        heure = Horloge.moinsUneMinute(o.heure),
                        es = Referentiels.ES_DEFAUT,
                        condRepr = null,
                        circRepr = null,
                    ),
                    o,
                )
            } else listOf(o)
        }
    }

    /**
     * Nom de fichier proposé : « baguage_AAAA-MM-JJ_site.ext ».
     * Les caractères problématiques pour un système de fichiers sont remplacés par « _ ».
     */
    fun nomFichier(releve: Releve, format: FormatExport): String {
        val site = releve.siteNom.trim()
            .replace(Regex("[^\\p{L}\\p{N}-]+"), "_")
            .trim('_')
            .ifEmpty { "site" }
        return "baguage_${releve.date}_$site.${format.extension}"
    }

    private fun texte(v: String?): Cellule =
        if (v.isNullOrEmpty()) Cellule.Vide else Cellule.Texte(v)

    private fun nombre(v: Double?): Cellule =
        if (v == null) Cellule.Vide else Cellule.Nombre(v)
}
