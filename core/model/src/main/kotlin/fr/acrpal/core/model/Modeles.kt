package fr.acrpal.core.model

/**
 * Site de baguage. Les coordonnées (WGS84, degrés décimaux) sont facultatives ; elles
 * permettent de proposer automatiquement le site le plus proche de l'utilisateur.
 */
data class Site(
    val id: Long = 0,
    val nom: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    /** Vrai si le site est géolocalisé. */
    val estGeolocalise: Boolean get() = latitude != null && longitude != null

    override fun toString(): String = nom
}

/**
 * Rôle d'un bagueur dans l'équipe : BG ou SG. Il est reporté dans le fichier exporté
 * (colonne BAGUEURS, ex. « MP (BG), DL (SG) »).
 */
enum class RoleBagueur {
    BG, SG;

    /** L'autre rôle (bascule par simple appui sur la puce du bagueur). */
    fun autre(): RoleBagueur = if (this == BG) SG else BG

    companion object {
        /** Rôle attribué par défaut à un nouveau bagueur. */
        val DEFAUT = BG

        /** Lecture tolérante (valeur inconnue ou absente → [DEFAUT]). */
        fun depuisCode(code: String?): RoleBagueur = entries.firstOrNull { it.name == code } ?: DEFAUT
    }
}

/**
 * Bagueur. Les initiales reportées dans le fichier de capture sont, conformément au
 * cahier des charges, la première lettre du NOM suivie de la première lettre du PRÉNOM.
 */
data class Bagueur(
    val id: Long = 0,
    val nom: String,
    val prenom: String,
    /** Rôle (BG ou SG), mémorisé avec le bagueur et recopié dans chaque relevé. */
    val role: RoleBagueur = RoleBagueur.DEFAUT,
) {
    /** Ex. : nom = "Martin", prénom = "Paul" → "MP". */
    val initiales: String
        get() = (premiereLettre(nom) + premiereLettre(prenom)).uppercase()

    /** Initiales suivies du rôle, ex. « MP (BG) » (en-tête de liste, export). */
    val initialesEtRole: String get() = "$initiales (${role.name})"

    /** Libellé lisible : « Prénom NOM ». */
    val nomComplet: String get() = "$prenom ${nom.uppercase()}".trim()

    override fun toString(): String = nomComplet

    private fun premiereLettre(texte: String): String =
        texte.trim().firstOrNull()?.toString() ?: ""
}

/** État d'un relevé (session de baguage). */
enum class StatutReleve { EN_COURS, TERMINE }

/**
 * Relevé = une session de baguage (un site, une date, un protocole, une équipe).
 *
 * @property date date de la session au format ISO « AAAA-MM-JJ ».
 * @property siteNom nom du site recopié au moment de la création : le relevé reste
 *                   lisible même si le site est renommé ou supprimé ensuite.
 */
data class Releve(
    val id: Long = 0,
    val date: String,
    val siteId: Long?,
    val siteNom: String,
    val protocole: Protocole,
    val bagueurs: List<Bagueur>,
    val statut: StatutReleve = StatutReleve.EN_COURS,
    /** Heure de début de la session (HH:mm). */
    val heureDebut: String? = null,
    /** Heure de fin (HH:mm), relevée à l'appui sur « Terminer ». */
    val heureFin: String? = null,
    /** Linéaire de filets posés pour la session, en mètres (facultatif). */
    val lineaireFilets: Double? = null,
    /** Suivi de l'envoi vers GeoNature (null : jamais préparé). */
    val geoNature: SuiviGeoNature? = null,
    /**
     * Météo pendant la capture (champ « Météo », stocké en JSON clé-valeur), relevée
     * automatiquement auprès d'OpenWeather ; null tant qu'aucune mesure n'a abouti.
     */
    val meteo: Meteo? = null,
)

/**
 * Suivi de l'envoi d'un relevé vers GeoNature.
 * @property uuid       identifiant stable du relevé côté GeoNature (`unique_id_sinp_grp`),
 *                      créé AVANT le premier envoi : il permet de retrouver un relevé dont la
 *                      réponse s'est perdue (coupure réseau) au lieu d'en créer un second.
 * @property idReleve   identifiant du relevé créé dans GeoNature (`id_releve_occtax`), null
 *                      tant que l'envoi n'a pas réussi.
 * @property envoyeLe   date et heure de l'envoi réussi (« AAAA-MM-JJ HH:mm »).
 */
data class SuiviGeoNature(
    val uuid: String,
    val idReleve: Int? = null,
    val envoyeLe: String? = null,
) {
    val estEnvoye: Boolean get() = idReleve != null
}

/**
 * Un oiseau capturé = une ligne du fichier exporté.
 * Les champs facultatifs sont nullables ; une chaîne vide n'est jamais stockée.
 */
data class Oiseau(
    val id: Long = 0,
    val releveId: Long,
    /** Heure de début de saisie (HH:mm), relevée automatiquement. */
    val heure: String? = null,
    /** Position (WGS84, degrés décimaux) relevée automatiquement. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** B (baguage) ou C (contrôle). Obligatoire. */
    val action: String,
    /**
     * CENTRE : centre de baguage émetteur de la bague, code EURING à 3 lettres
     * (ex. « FRP » = France, Paris ; cf. Referentiels.CENTRES).
     */
    val centre: String? = null,
    /** Code de la bague (texte : contient souvent des lettres, ex. « FR123456 »). */
    val bague: String? = null,
    /** Code espèce (ex. « ERIRUB »). */
    val espece: String? = null,
    val sexe: String? = null,
    /** Obligatoire. */
    val age: String,
    /** Longueur de l'aile pliée (mm, 1 décimale). */
    val lp: Double? = null,
    /** Longueur du tarse (mm, 1 décimale). */
    val lt: Double? = null,
    /** Masse (g, 1 décimale). */
    val ma: Double? = null,
    /** Adiposité. */
    val ad: String? = null,
    /** Initiales du bagueur ayant manipulé l'oiseau. */
    val bg: String? = null,
    /** Conditions de reprise (uniquement si ACTION = C). */
    val condRepr: String? = null,
    /** Circonstances de reprise (uniquement si ACTION = C). */
    val circRepr: String? = null,
    /** PC (protubérance cloacale) : coché = 1, sinon 0. */
    val pc: Boolean = false,
    /** PI (plaque incubatrice) : coché = 1, sinon 0. */
    val pi: Boolean = false,
    /** État de santé. */
    val es: String? = null,
    /** Mue. */
    val mu: String? = null,
    /** NF : entier de 1 à 10. */
    val nf: Int? = null,
    /** MEMO : commentaire libre (facultatif). */
    val memo: String? = null,
)

/**
 * Bornes biométriques d'une espèce (version 2 : colonnes LP_min, LP_max, LT_min, LT_max,
 * MA_min, MA_max du fichier des espèces). Toutes les bornes sont facultatives.
 */
data class LimitesBiometriques(
    val lpMin: Double? = null, val lpMax: Double? = null,
    val ltMin: Double? = null, val ltMax: Double? = null,
    val maMin: Double? = null, val maMax: Double? = null,
)

/**
 * Espèce issue du référentiel CSV.
 * @property code   code (habituellement 6 lettres, jusqu'à 9 pour les sous-espèces).
 * @property lbNom  nom scientifique (affiché quand le code saisi est valide).
 * @property nomVern nom vernaculaire.
 * @property limites bornes biométriques (null tant que le fichier ne les fournit pas).
 * @property loc    colonne LOC : présente en France ou non (null si le fichier n'a pas
 *                  cette colonne).
 * @property cdRef  colonne CD_REF : identifiant du taxon de référence TAXREF (MNHN), attendu
 *                  par GeoNature ; null si l'espèce n'a pas été rapprochée de TAXREF
 *                  (cf. outils/ajouter_cdref.py).
 */
data class Espece(
    val code: String,
    val lbNom: String,
    val nomVern: String,
    val limites: LimitesBiometriques? = null,
    val loc: ZoneEspece? = null,
    val cdRef: Int? = null,
) {
    /**
     * Sous-espèce : nom scientifique de 3 mots (ex. « Larus cachinnans michahellis »).
     * Un mot entre parenthèses est un sous-genre, pas une sous-espèce :
     * « Puffinus (yelkouan) mauretanicus » est une espèce.
     */
    val estSousEspece: Boolean
        get() = lbNom.split(' ').filter { it.isNotBlank() && !it.startsWith("(") }.size == 3
}

/** Valeurs de la colonne LOC du référentiel des espèces. */
enum class ZoneEspece {
    /** Espèce de la liste des oiseaux de France (espèces valides présentes dans TAXREF). */
    FRANCE,
    /** Toutes les espèces du référentiel, françaises comprises. */
    MONDE;

    companion object {
        fun depuisCode(code: String?): ZoneEspece? =
            entries.firstOrNull { it.name.equals(code?.trim(), ignoreCase = true) }
    }
}

/**
 * Espèces proposées pendant la saisie (réglage de l'écran Paramètres).
 * @property zone        FRANCE : seulement les espèces françaises ; MONDE : toutes.
 * @property sousEspeces false : les sous-espèces ne sont pas proposées.
 */
data class FiltreEspeces(
    val zone: ZoneEspece = ZoneEspece.MONDE,
    val sousEspeces: Boolean = true,
) {
    /**
     * Vrai si [e] doit être proposée. Une espèce sans LOC (fichier sans cette colonne)
     * est toujours proposée : un référentiel ancien ne vide pas la liste.
     */
    fun accepte(e: Espece): Boolean =
        (zone == ZoneEspece.MONDE || e.loc == null || e.loc == ZoneEspece.FRANCE) &&
            (sousEspeces || !e.estSousEspece)
}
