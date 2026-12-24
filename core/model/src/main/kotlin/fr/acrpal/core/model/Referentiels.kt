package fr.acrpal.core.model

/**
 * Listes de codes utilisées par le formulaire de saisie d'un oiseau.
 * Chaque liste reprend fidèlement le cahier des charges : `code` = texte du menu
 * déroulant, `libelle` = explication du code.
 */
object Referentiels {

    /**
     * ACTION : B = baguage, C = contrôle, R = reprise d'un oiseau MORT (guide de saisie
     * CRBPO 2024, § 2.27.2) : oiseau déjà bagué trouvé mort (cas 1), ou oiseau sans bague
     * mort au filet ou à la table (cas 2, bague « virtuelle » : cf. [NumerotationBague.virtuelle]).
     */
    const val ACTION_BAGUAGE = "B"
    const val ACTION_CONTROLE = "C"
    const val ACTION_REPRISE = "R"

    val ACTIONS = listOf(
        CodeLibelle(ACTION_BAGUAGE, "Baguage"),
        CodeLibelle(ACTION_CONTROLE, "Contrôle"),
        CodeLibelle(ACTION_REPRISE, "Reprise (oiseau mort)"),
    )

    /** Vrai si l'action porte des conditions et circonstances de reprise (C et R). */
    fun avecReprise(action: String?): Boolean = action == ACTION_CONTROLE || action == ACTION_REPRISE

    /**
     * CENTRE : centres de baguage (« ringing schemes ») EURING en activité, membres
     * d'EURING (https://app.bto.org/euringcodes/schemes.jsp, table mise à jour le
     * 24/11/2021). `libelle` = « pays – centre ». Un code hors liste reste accepté
     * (centre disparu ou non membre, ex. contrôle d'une bague étrangère ancienne).
     */
    val CENTRES = listOf(
        CodeLibelle("ABT", "Albanie – Tirana"),
        CodeLibelle("AUW", "Autriche – Vienne"),
        CodeLibelle("BGS", "Bulgarie – Sofia"),
        CodeLibelle("BHS", "Bosnie-Herzégovine – Sarajevo"),
        CodeLibelle("BLB", "Belgique – Bruxelles"),
        CodeLibelle("BYM", "Biélorussie – Minsk"),
        CodeLibelle("CIJ", "Îles Anglo-Normandes – Jersey"),
        CodeLibelle("CYC", "Chypre – Nicosie"),
        CodeLibelle("CYK", "Chypre du Nord – Kuskor"),
        CodeLibelle("CZP", "République tchèque – Prague"),
        CodeLibelle("DEH", "Allemagne – Hiddensee"),
        CodeLibelle("DER", "Allemagne – Radolfzell"),
        CodeLibelle("DEW", "Allemagne – Wilhelmshaven (Helgoland)"),
        CodeLibelle("DKC", "Danemark – Copenhague"),
        CodeLibelle("ESA", "Espagne – Aranzadi"),
        CodeLibelle("ESC", "Espagne – Institut catalan d'ornithologie (ICO)"),
        CodeLibelle("ESI", "Espagne – Madrid (ICONA)"),
        CodeLibelle("ESS", "Espagne – SEO/BirdLife"),
        CodeLibelle("ETM", "Estonie – Matsalu"),
        CodeLibelle("FRP", "France – Paris"),
        CodeLibelle("GBT", "Royaume-Uni et Irlande – Londres (British Museum ; Tring ; Thetford)"),
        CodeLibelle("GET", "Géorgie – Tbilissi"),
        CodeLibelle("GRA", "Grèce – Athènes"),
        CodeLibelle("HES", "Suisse – Sempach"),
        CodeLibelle("HGB", "Hongrie – Budapest"),
        CodeLibelle("HRZ", "Croatie – Zagreb (Institut d'ornithologie)"),
        CodeLibelle("IAB", "Italie – Bologne, Ozzano (BO)"),
        CodeLibelle("ILT", "Israël – Université de Tel-Aviv"),
        CodeLibelle("ISR", "Islande – Reykjavik"),
        CodeLibelle("LID", "Lituanie – Kaunas (bagues en double)"),
        CodeLibelle("LIK", "Lituanie – Kaunas (Musée zoologique)"),
        CodeLibelle("LVR", "Lettonie – Riga"),
        CodeLibelle("MEC", "Monténégro – Podgorica (bagues NHM)"),
        CodeLibelle("MEP", "Monténégro – Podgorica (bagues CZIP)"),
        CodeLibelle("MKS", "Macédoine du Nord – Skopje"),
        CodeLibelle("MLV", "Malte – La Valette"),
        CodeLibelle("NLA", "Pays-Bas – Arnhem"),
        CodeLibelle("NOS", "Norvège – Musée de Stavanger"),
        CodeLibelle("PLG", "Pologne – Gdańsk ; Varsovie"),
        CodeLibelle("POL", "Portugal – Lisbonne"),
        CodeLibelle("ROB", "Roumanie – Bucarest"),
        CodeLibelle("RSB", "Serbie – Belgrade"),
        CodeLibelle("RUM", "Russie – Moscou"),
        CodeLibelle("SFH", "Finlande – Musée d'Helsinki"),
        CodeLibelle("SKB", "Slovaquie – Bratislava"),
        CodeLibelle("SLL", "Slovénie – Ljubljana"),
        CodeLibelle("SVS", "Suède – Musée de Stockholm"),
        CodeLibelle("TUA", "Turquie – Ankara"),
        CodeLibelle("UKK", "Ukraine – Kiev"),
    )

    /** CENTRE par défaut : FRP (Centre de recherches sur la biologie des populations d'oiseaux, Paris). */
    const val CENTRE_DEFAUT = "FRP"

    /** Un code de centre EURING s'écrit avec 3 lettres. */
    fun codeCentreValide(code: String): Boolean = code.length == 3 && code.all { it in 'A'..'Z' }

    /**
     * Suggestions du champ CENTRE : saisie vide = toute la liste ; sinon les codes qui
     * commencent par la saisie, puis (à partir de 2 caractères) les centres dont le pays ou
     * la ville contient la saisie (« fra » → FRP, « allem » → DEH, DER, DEW).
     */
    fun filtrerCentres(saisie: String): List<CodeLibelle> {
        val t = saisie.trim()
        if (t.isEmpty()) return CENTRES
        val parCode = CENTRES.filter { it.code.startsWith(t, ignoreCase = true) }
        val parNom = if (t.length < 2) emptyList()
        else CENTRES.filter { it !in parCode && it.libelle.contains(t, ignoreCase = true) }
        return parCode + parNom
    }

    val SEXES = listOf(
        CodeLibelle("?", "Inconnu"),
        CodeLibelle("F", "Femelle sûre"),
        CodeLibelle("M", "Mâle sûr"),
        CodeLibelle("F?", "Femelle probable"),
        CodeLibelle("M?", "Mâle probable"),
    )

    /**
     * AGE : la liste est générée pour couvrir 2A…9A, 2A?…9A?, +1A…+9A et +1?…+9?
     * en suivant la logique demandée.
     */
    val AGES: List<CodeLibelle> = buildList {
        add(
            CodeLibelle(
                "PUL",
                "Oiseau né au cours de l'année civile, capturé au nid ou hors du nid mais " +
                    "dont la croissance des plumes de vol n'est pas terminée (restes de " +
                    "fourreaux encore présents à la base des rémiges primaires)."
            )
        )
        add(
            CodeLibelle(
                "1A",
                "Oiseau né au cours de l'année civile et dont la croissance des plumes de " +
                    "vol (rémiges primaires) est terminée (hors mue post-juvénile complète)."
            )
        )
        for (n in 2..9) add(CodeLibelle("${n}A", "${ordinal(n)} année civile"))
        add(CodeLibelle("1A?", "Première année civile probable"))
        for (n in 2..9) add(CodeLibelle("${n}A?", "${ordinal(n)} année civile probable"))
        for (n in 1..9) add(CodeLibelle("+${n}A", "Plus de ${enLettres(n)} an${pluriel(n)}"))
        for (n in 1..9) {
            add(CodeLibelle("+$n?", "Plus de ${enLettres(n)} an${pluriel(n)} probable"))
        }
        add(CodeLibelle("VOL", "Oiseau volant"))
    }

    /** SEXE par défaut : « ? » (inconnu). */
    const val SEXE_DEFAUT = "?"

    /** AGE par défaut : « VOL » (oiseau volant). */
    const val AGE_DEFAUT = "VOL"

    /** Valeur d'AD proposée par défaut pour un nouvel oiseau (pas de graisse). */
    const val AD_DEFAUT = "1"

    /** Valeur d'ES proposée par défaut pour un nouvel oiseau (bonne santé). */
    const val ES_DEFAUT = "0"

    /** Valeur de MU proposée par défaut pour un nouvel oiseau (pas de mue active). */
    const val MU_DEFAUT = "0"

    /** AD : adiposité (graisse dans la fosse interclaviculaire). */
    val ADIPOSITE = listOf(
        CodeLibelle("1", "Pas de graisse (0% de la fosse interclaviculaire)"),
        CodeLibelle("2", "Allant de un peu de graisse (1%) jusqu'à la moitié (≤50%) de la fosse remplie"),
        CodeLibelle("3", "Fosse remplie de graisse de plus de la moitié (≥50%) à pleine (100%)"),
        CodeLibelle("4", "La graisse déborde de la fosse (>100%)"),
    )

    /** COND REPR : conditions de reprise (si ACTION = C). */
    val COND_REPR = listOf(
        CodeLibelle("0", "Totalement inconnues"),
        CodeLibelle("1", "Mort sans informations sur la date de la mort"),
        CodeLibelle("2", "Mort récente (depuis moins d'une semaine) (à l'exclusion des morts lors des opérations de baguage, → code 8)"),
        CodeLibelle("3", "Mort ancienne (depuis plus d'une semaine)"),
        CodeLibelle("4", "Trouvé malade, blessé et relâché (à l'exclusion des blessés lors des opérations de baguage, → code 8)"),
        CodeLibelle("5", "Trouvé malade, blessé et non relâché ou sans information sur la remise en liberté"),
        CodeLibelle("6", "Vivant et probablement en bonne santé mais gardé en captivité"),
        CodeLibelle("7", "Vivant et en bonne santé et relâché en dehors d’une action de baguage, incluant tous les contrôles à distance"),
        CodeLibelle("8", "Contrôlé lors d'une action de baguage par un bagueur (quel que soit l'état de santé au relâcher : bonne santé, blessé ou mort)"),
        CodeLibelle("9", "Vivant et en bonne santé mais pas d'information sur son sort"),
    )

    /** COND REPR par défaut d'un contrôle : « 8 », contrôlé lors d'une action de baguage. */
    const val COND_REPR_DEFAUT = "8"

    /** CIRC REPR par défaut d'un contrôle : « 20 », capturé (y compris par les bagueurs). */
    const val CIRC_REPR_DEFAUT = "20"

    /**
     * CIRC REPR par défaut d'une reprise R : « 08 », tué lors de la capture ou de la
     * manipulation (exemple du guide : oiseau trouvé mort au filet sans cause connue). À
     * changer selon le cas (ex. « 64 » si tué par un épervier).
     */
    const val CIRC_REPR_DEFAUT_MORT = "08"

    /** ES d'un oiseau mort (obligatoire en reprise R). */
    const val ES_MORT = "MORT"

    /** CIRC REPR : circonstances de reprise (si ACTION = C). */
    val CIRC_REPR = listOf(
        CodeLibelle("99", "Aucune information, ni sur l'oiseau trouvé ou non, vivant ou mort"),
        CodeLibelle("00", "Trouvé, l'oiseau ou son corps non mentionné dans l'information de reprise"),
        CodeLibelle("01", "Trouvé, l'oiseau ou son corps mentionné dans l'information de reprise (incluant les jeunes tombés du nid)"),
        CodeLibelle("02", "Bague trouvée seule sans qu'a priori elle ait été déplacée"),
        CodeLibelle("03", "Bague et patte trouvées sur le terrain"),
        CodeLibelle("06", "Trouvé sur un bateau sans mention précise telle que pris dans les filets de pêche, ..."),
        CodeLibelle("07", "Attiré par des animaux domestiques"),
        CodeLibelle("08", "Tué ou très abîmé par un bagueur lors de la capture ou de la manipulation"),
        CodeLibelle("09", "Découverte due au marquage (emmêlé par la bague, infecté au niveau de la bague, ...)"),
        CodeLibelle("10", "Tiré mais pas pour les raisons → codes 12 à 16"),
        CodeLibelle("11", "Trouvé tiré"),
        CodeLibelle("12", "Tiré pour protéger des récoltes, des élevages, ..."),
        CodeLibelle("13", "Tiré dans le cadre d'opérations de protection de la nature (protection d'espèces sensibles, ...)"),
        CodeLibelle("14", "Tiré dans le cadre de protection d'activités humaines (aviation, réservoir d'eau potable, ...)"),
        CodeLibelle("15", "Tiré pour le commerce de plumes, d'animaux naturalisés ou dans le cadre de prélèvements scientifiques"),
        CodeLibelle("16", "Tiré pour lire la bague ou le marquage"),
        CodeLibelle("19", "Tiré, prélevé ou autres mentions indiquant que l'oiseau a été tué par le tir dans la majorité des cas Intentionnellement par l'homme (mais pas au fusil)"),
        CodeLibelle("20", "Capturé, piégé ni pour l'ornementation ni dans le cadre de protection, ... y compris les captures faites par les bagueurs"),
        CodeLibelle("21", "Capturé vivant pour être mis en cage"),
        CodeLibelle("22", "Capturé ou empoisonné pour protéger des récoltes, des élevages, ..."),
        CodeLibelle("23", "Capturé ou empoisonné dans le cadre de protection de la nature (autres espèces...)"),
        CodeLibelle("24", "Capturé ou empoisonné dans le cadre de protection humaine"),
        CodeLibelle("25", "Capturé ou empoisonné pour le commerce de plumes, d'animaux naturalisés ou dans le cadre de prélèvements scientifiques"),
        CodeLibelle("26", "Capturé ou empoisonné parce que bagué ou marqué"),
        CodeLibelle("27", "Trouvé dans un nichoir ou toute autre structure destinée aux oiseaux et d'origine humaine"),
        CodeLibelle("28", "Bague métal lue à distance (pour les autres types de marque, → code 80 et suivant)"),
        CodeLibelle("30", "Victime de produits pétroliers"),
        CodeLibelle("31", "Victime de déchets d'origine humaine (boîtes, vieilles lignes de pêche, substances collantes, ...)"),
        CodeLibelle("32", "Pris dans des structures d'origine humaine non destinées à capturer des animaux (fils barbelés, ...)"),
        CodeLibelle("33", "Pris dans des filets de protection de culture"),
        CodeLibelle("34", "Capturé accidentellement dans des pièges destinés à d'autres espèces (belettières, hameçons, filets de pêche, ...)"),
        CodeLibelle("35", "Electrocuté"),
        CodeLibelle("36", "Victime de radioactivité"),
        CodeLibelle("37", "Victime d'un empoisonnement chimique dont l'agent polluant a été identifié"),
        CodeLibelle("38", "Victime d'un empoisonnement chimique dont l'agent polluant n'a pas été identifié"),
        CodeLibelle("40", "Victime de trafic routier"),
        CodeLibelle("41", "Victime de trafic ferroviaire"),
        CodeLibelle("42", "Victime de trafic aérien"),
        CodeLibelle("43", "Collision contre un petit équipement humain (câbles, fils aériens, gréements, ...)"),
        CodeLibelle("44", "Collision contre une paroi vitrée ou transparente"),
        CodeLibelle("45", "Collision avec un gros équipement humain (pont, tour, immeuble, ...)"),
        CodeLibelle("46", "Pris dans un équipement humain non destiné à la capture (trouvé dans une maison, poulailler…)"),
        CodeLibelle("47", "Attiré par des sources lumineuses"),
        CodeLibelle("48", "Récupéré au cours d'activités humaines (industrielles, agricoles, forestières, sportives, militaires, ...)"),
        CodeLibelle("49", "Noyé dans un réservoir d'eau artificiel"),
        CodeLibelle("91", "Trouvé près d'une éolienne"),
        CodeLibelle("50", "Contusions, fractures, traumatisme"),
        CodeLibelle("51", "Malformations (congénitales, physiques ou tumorales)"),
        CodeLibelle("52", "Victime d'infections fongiques"),
        CodeLibelle("53", "Victime d'infections virales"),
        CodeLibelle("54", "Victime d'infections bactériennes"),
        CodeLibelle("55", "Victime d'endoparasites"),
        CodeLibelle("56", "Victime de botulisme"),
        CodeLibelle("57", "Victime d'empoisonnement par dinoflagellés"),
        CodeLibelle("58", "Infection virale, fongique, bactérienne ou botulisme, endoparasitisme sans indication précise de la cause du décès"),
        CodeLibelle("59", "Rapport vétérinaire établi sans conclusion catégorique concernant la ou les causes du décès"),
        CodeLibelle("60", "Victime d’un animal inconnu"),
        CodeLibelle("61", "Victime d’un chat"),
        CodeLibelle("62", "Victime d’un autre animal domestique ou par un animal en captivité"),
        CodeLibelle("63", "Victime d’un mammifère sauvage ou féral (y compris les furets retournés à l'état sauvage)"),
        CodeLibelle("64", "Victime d’un rapace diurne ou nocturne identifié"),
        CodeLibelle("65", "Victime d’un rapace diurne ou nocturne non identifié"),
        CodeLibelle("66", "Victime d’un oiseau d'espèce différente"),
        CodeLibelle("67", "Victime d’un oiseau de même espèce"),
        CodeLibelle("68", "Victime d’un reptile, un amphibien ou un poisson"),
        CodeLibelle("69", "Victime d’un arthropode"),
        CodeLibelle("70", "Trouvé noyé"),
        CodeLibelle("71", "Enchevêtré dans un objet naturel"),
        CodeLibelle("72", "Prisonnier dans une cavité naturelle"),
        CodeLibelle("73", "Collision avec un obstacle naturel"),
        CodeLibelle("74", "Conditions climatiques extrêmes : froid"),
        CodeLibelle("75", "Conditions climatiques extrêmes : chaleur"),
        CodeLibelle("76", "Mauvais état physiologique, torpeur, famine ou soif sans indication des causes ayant entraîné ces états"),
        CodeLibelle("77", "Pris dans la glace"),
        CodeLibelle("78", "Phénomène climatologique violent"),
        CodeLibelle("80", "Identifié grâce à autre chose que la bague métal"),
        CodeLibelle("81", "Identifié grâce à des bagues couleurs ou gravées"),
        CodeLibelle("82", "Identifié grâce à un collier"),
        CodeLibelle("83", "Identifié grâce à des marques alaires"),
        CodeLibelle("84", "Identifié grâce à un émetteur radio"),
        CodeLibelle("85", "Identifié grâce à un émetteur satellite"),
        CodeLibelle("86", "Identifié grâce à un transpondeur"),
        CodeLibelle("87", "Identifié grâce à une marque nasale"),
        CodeLibelle("88", "Identifié grâce au numéro de bague peint sur les plumes de vol"),
        CodeLibelle("89", "Identifié grâce à des colorations de plumes"),
    )

    /** ES : état de santé (« 0 » = bonne santé par défaut, cf. [ES_DEFAUT]). */
    val ETAT_SANTE = listOf(
        CodeLibelle("0", "Bonne santé"),
        CodeLibelle("BLESS_ANCIEN", "Blessure ancienne"),
        CodeLibelle("BLESS_MARQUE", "Blessure induite par marque"),
        CodeLibelle("PLUME_VOL", "Perte de rectrices ou rémiges"),
        CodeLibelle("ENVOL", "Envol prématuré"),
        CodeLibelle("BLESS_LEG", "Blessure légère"),
        CodeLibelle("LANGUE", "Blessure à la langue"),
        CodeLibelle("BLESS_MOD", "Blessure modérée"),
        CodeLibelle("STRESS", "Stress, chancelant"),
        CodeLibelle("BLESS_SEV", "Blessure sévère"),
        CodeLibelle("MORT", "Mort"),
    )

    /** MU : mue. */
    val MUE = listOf(
        CodeLibelle("J", "Pas de mue active (avant mue post-juvénile)"),
        CodeLibelle("0", "Pas de mue active (post-juvénile)"),
        CodeLibelle("C", "En mue (Contour)"),
        CodeLibelle("Q", "En mue (Queue)"),
        CodeLibelle("R", "En mue (Rémiges)"),
    )

    /** NF : entier de 1 à 10. */
    val NF = (1..10).map { CodeLibelle(it.toString()) }

    // --- Aides à la génération des libellés d'âge ------------------------------------

    private fun ordinal(n: Int): String = when (n) {
        2 -> "Deuxième"; 3 -> "Troisième"; 4 -> "Quatrième"; 5 -> "Cinquième"
        6 -> "Sixième"; 7 -> "Septième"; 8 -> "Huitième"; 9 -> "Neuvième"
        else -> "${n}e"
    }

    private fun enLettres(n: Int): String = when (n) {
        1 -> "un"; 2 -> "deux"; 3 -> "trois"; 4 -> "quatre"; 5 -> "cinq"
        6 -> "six"; 7 -> "sept"; 8 -> "huit"; 9 -> "neuf"
        else -> n.toString()
    }

    private fun pluriel(n: Int): String = if (n > 1) "s" else ""
}
