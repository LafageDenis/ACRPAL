package fr.acrpal.core.model

/**
 * Oiseau en cours de saisie, pas encore validé (saisie de plusieurs oiseaux en parallèle).
 *
 * Quand plusieurs bagueurs travaillent en même temps, la personne qui saisit garde
 * plusieurs formulaires ouverts. Chacun est conservé en base sous forme de brouillon : une
 * fermeture de l'application (appel, batterie, Android qui libère la mémoire) ne perd rien.
 * Le brouillon disparaît à la validation de l'oiseau (qui rejoint alors la table des
 * oiseaux) ou à son abandon. Les brouillons ne sont jamais exportés.
 *
 * @property oiseauId     oiseau déjà enregistré qu'on modifie, ou null pour un nouvel oiseau.
 * @property heure        HEURE / LAT / LON : relevées à la création du brouillon (appui sur
 *                        « + »), comme pour la saisie d'un seul oiseau.
 * @property bagueProposee bague proposée à la création, figée : elle est RÉSERVÉE pour cet
 *                        oiseau, les oiseaux ouverts ensuite reçoivent les numéros suivants
 *                        (cf. [NumerotationBague.avecReservations]).
 * @property champs       valeurs du formulaire telles que saisies (codes ou texte), vide
 *                        tant que le formulaire n'a jamais été enregistré en brouillon.
 */
data class Brouillon(
    val id: Long = 0,
    val releveId: Long,
    val oiseauId: Long? = null,
    val heure: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val bagueProposee: String? = null,
    val champs: Map<ChampSaisie, String> = emptyMap(),
) {
    val estNouveau: Boolean get() = oiseauId == null

    /** Valeur d'un champ (null si vide ou jamais saisi). */
    fun valeur(champ: ChampSaisie): String? = champs[champ]?.takeIf { it.isNotBlank() }

    /**
     * Bague réservée par ce brouillon, pour la numérotation des oiseaux ouverts ensuite :
     * seulement un NOUVEL oiseau en baguage (B). Bague tapée, sinon bague proposée ; un
     * contrôle (C) ou une reprise (R, bague virtuelle) ne consomme pas de bague.
     */
    val bagueReservee: String?
        get() {
            if (!estNouveau) return null
            val action = valeur(ChampSaisie.ACTION) ?: Referentiels.ACTION_BAGUAGE
            if (action != Referentiels.ACTION_BAGUAGE) return null
            return if (champs.containsKey(ChampSaisie.BAGUE)) valeur(ChampSaisie.BAGUE) else bagueProposee
        }

    /** Champs en JSON (stockage en base). */
    fun champsEnJson(): String = Json.ecrire(champs.mapKeys { it.key.name })

    companion object {
        /** Lecture tolérante : JSON illisible ou champ inconnu → ignoré. */
        fun champsDepuisJson(texte: String?): Map<ChampSaisie, String> {
            if (texte.isNullOrBlank()) return emptyMap()
            val objet = runCatching { Json.lire(texte) }.getOrNull() as? Map<*, *> ?: return emptyMap()
            return buildMap {
                objet.forEach { (k, v) ->
                    val champ = ChampSaisie.entries.firstOrNull { it.name == k } ?: return@forEach
                    if (v is String) put(champ, v)
                }
            }
        }
    }
}
