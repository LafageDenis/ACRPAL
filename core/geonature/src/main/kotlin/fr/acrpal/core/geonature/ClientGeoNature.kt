package fr.acrpal.core.geonature

import fr.acrpal.core.model.Json
import fr.acrpal.core.model.Releve
import java.io.IOException
import java.net.URLEncoder

/**
 * Paramètres de connexion à une instance GeoNature (écran Paramètres).
 * @property url adresse de GeoNature, telle qu'affichée dans le navigateur
 *               (ex. « https://geonature.mon-organisme.fr/geonature ») ; un « /api » final ou
 *               un fragment « /#/… » sont tolérés.
 */
data class ConfigGeoNature(val url: String, val login: String, val motDePasse: String) {
    val estComplete: Boolean get() = url.isNotBlank() && login.isNotBlank() && motDePasse.isNotEmpty()

    /** Adresse de l'API, sans « / » final (ex. « https://…/geonature/api »). */
    val api: String
        get() = url.trim().substringBefore('#').trimEnd('/').removeSuffix("/api").trimEnd('/') + "/api"
}

/** Session ouverte par [ClientGeoNature.connecter]. */
data class SessionGeoNature(
    val jeton: String?,
    /** Identifiant (id_role) de l'utilisateur connecté : observateur et saisisseur du relevé. */
    val idRole: Int?,
    /** Cookies de session à renvoyer (« nom=valeur; nom2=valeur2 »). */
    val cookies: String,
    val nomComplet: String?,
)

/** Un jeu de données dans lequel l'utilisateur peut créer des relevés Occtax. */
data class JeuDeDonnees(val id: Int, val nom: String)

/** Ce que l'on crée dans GeoNature pour un relevé ACRPAL. */
data class ReleveAEnvoyer(
    /** Identifiant stable (`unique_id_sinp_grp`), cf. SuiviGeoNature.uuid. */
    val uuid: String,
    val idJeuDonnees: Int,
    /** Date ISO « AAAA-MM-JJ ». */
    val date: String,
    val heureDebut: String?,
    val heureFin: String?,
    val latitude: Double,
    val longitude: Double,
    val lieu: String,
    val commentaire: String,
    /** Déterminateur des occurrences : les bagueurs de la session, séparés par des virgules. */
    val determinateur: String,
    val synthese: SyntheseGeoNature,
) {
    companion object {
        /** Construit l'envoi d'un [releve] localisé en ([latitude], [longitude]). */
        fun depuis(
            releve: Releve, uuid: String, idJeuDonnees: Int,
            latitude: Double, longitude: Double, synthese: SyntheseGeoNature,
        ): ReleveAEnvoyer {
            val equipe = releve.bagueurs.joinToString(", ") { "${it.nomComplet} (${it.role.name})" }
            val commentaire = buildString {
                append("Session de baguage ACRPAL — protocole ${releve.protocole.libelle}")
                if (equipe.isNotEmpty()) append(" — bagueurs : $equipe")
                releve.lineaireFilets?.let { append(" — filets : ${"%.0f".format(it)} m") }
                append(".")
                // Champ « Météo » de la session, tel quel (JSON clé-valeur).
                releve.meteo?.let { append(" Météo : ").append(it.versJson()) }
            }
            return ReleveAEnvoyer(
                uuid = uuid, idJeuDonnees = idJeuDonnees, date = releve.date,
                heureDebut = releve.heureDebut, heureFin = releve.heureFin,
                latitude = latitude, longitude = longitude, lieu = releve.siteNom,
                commentaire = commentaire,
                determinateur = releve.bagueurs.joinToString(", ") { it.nomComplet },
                synthese = synthese,
            )
        }
    }
}

/** Issue d'un envoi. */
sealed interface ResultatEnvoi {
    val idReleve: Int

    /**
     * Relevé créé avec [nbOccurrences] espèces ([nbIndividus] individus). Les espèces
     * refusées par le serveur sont dans [refusees] : seules elles manquent au relevé.
     */
    data class Cree(
        override val idReleve: Int,
        val nbOccurrences: Int,
        val nbIndividus: Int,
        val refusees: List<EspeceRefusee> = emptyList(),
    ) : ResultatEnvoi

    /**
     * Le relevé existait déjà dans GeoNature (même uuid) : un envoi précédent avait abouti
     * mais sa réponse s'est perdue. Rien n'a été recréé.
     */
    data class DejaPresent(override val idReleve: Int) : ResultatEnvoi
}

/** Une espèce que GeoNature a refusée ([nombre] individus non importés), et pourquoi. */
data class EspeceRefusee(val nomCite: String, val nombre: Int, val motif: String)

/** Erreur lisible par l'utilisateur (message en français). */
class ErreurGeoNature(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Client de l'API GeoNature, repris de GeoMys (ANA – CEN Ariège) et réduit au besoin
 * d'ACRPAL : connexion, jeux de données Occtax, nomenclatures, création d'un relevé et de
 * ses occurrences. Ni listes de taxons (les cd_ref viennent du référentiel des espèces), ni
 * protocoles de suivi, ni OccHab.
 *
 * Toutes les méthodes sont BLOQUANTES (réseau) : à appeler hors du thread principal.
 */
class ClientGeoNature(
    private val config: ConfigGeoNature,
    private val transport: Transport = TransportHttp(),
) {

    /** Ouvre une session (`POST /auth/login`). */
    fun connecter(): SessionGeoNature {
        val corps = Json.ecrire(mapOf("login" to config.login, "password" to config.motDePasse))
        val r = appel("POST", "${config.api}/auth/login", corps, session = null)
        // 302 vers la page de connexion (`/#/login`) : identifiants refusés.
        if (r.code in 300..399) throw ErreurGeoNature("Identifiant ou mot de passe refusé par GeoNature.")
        if (r.code == 401 || r.code == 403 || r.code == 400 || r.code == 490) {
            throw ErreurGeoNature("Identifiant ou mot de passe refusé par GeoNature.")
        }
        if (r.code == 404) throw ErreurGeoNature("Adresse incorrecte : aucune API GeoNature à ${config.api}.")
        if (r.code !in 200..299) throw ErreurGeoNature("Connexion refusée (HTTP ${r.code}).")
        val json = lireObjet(r.corps) ?: throw ErreurGeoNature(
            "Réponse inattendue : vérifiez l'adresse de GeoNature (${config.api})."
        )
        val user = json["user"].objet()
        val jeton = json.texte("access_token") ?: json.texte("token")
            ?: user?.texte("access_token") ?: user?.texte("token")
        val idRole = user?.entier("id_role") ?: json.entier("id_role")
        // Échec « doux » : HTTP 200 avec un message, sans jeton ni utilisateur.
        if (jeton == null && idRole == null) {
            throw ErreurGeoNature(json.texte("msg") ?: "Identifiant ou mot de passe refusé par GeoNature.")
        }
        val nom = user?.texte("nom_complet")
            ?: listOfNotNull(user?.texte("nom_role"), user?.texte("prenom_role")).joinToString(" ").ifBlank { null }
        return SessionGeoNature(jeton, idRole, cookies(r), nom)
    }

    /**
     * Jeux de données où l'utilisateur peut créer des relevés Occtax, triés par nom : filtre
     * `create=OCCTAX` (comme le formulaire web), à défaut les jeux actifs du module.
     */
    fun jeuxDeDonnees(session: SessionGeoNature): List<JeuDeDonnees> {
        var r = appel("POST", "${config.api}/meta/datasets?active=true", """{"create":"OCCTAX"}""", session)
        if (r.code !in 200..299) {
            r = appel("GET", "${config.api}/meta/datasets?active=true&module_code=OCCTAX", null, session)
        }
        verifier(r, "Lecture des jeux de données")
        val racine = lire(r.corps)
        val liste = racine.tableau() ?: racine.objet()?.let { o ->
            listOf("items", "data", "results").firstNotNullOfOrNull { o[it].tableau() }
        } ?: throw ErreurGeoNature("Jeux de données : réponse illisible.")
        return liste.mapNotNull { it.objet() }
            .mapNotNull { d ->
                val id = d.entier("id_dataset") ?: return@mapNotNull null
                JeuDeDonnees(id, d.texte("dataset_name") ?: "Jeu $id")
            }
            .distinctBy { it.id }
            // Ordre alphabétique français (« Écologie » parmi les E, pas après le Z).
            .sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.FRENCH)) { it.nom })
    }

    /** Nomenclature [type] du serveur : cd_nomenclature → id_nomenclature. */
    fun nomenclature(session: SessionGeoNature, type: String): Map<String, Int> {
        val r = appel("GET", "${config.api}/nomenclatures/nomenclature/$type", null, session)
        verifier(r, "Nomenclature $type")
        val racine = lire(r.corps)
        val valeurs = racine.objet()?.get("values").tableau()
            ?: racine.tableau()?.firstOrNull().objet()?.get("values").tableau()
            ?: racine.tableau()
            ?: emptyList()
        return valeurs.mapNotNull { it.objet() }.mapNotNull { v ->
            val cd = v.texte("cd_nomenclature") ?: return@mapNotNull null
            val id = v.entier("id_nomenclature") ?: return@mapNotNull null
            cd to id
        }.toMap()
    }

    /** Recherche d'un relevé par son uuid (`unique_id_sinp_grp`). */
    sealed interface Recherche {
        data class Trouve(val idReleve: Int) : Recherche
        data object Absent : Recherche
        /** Réponse illisible, ou serveur qui ignore le filtre : on ne peut pas conclure. */
        data object Indeterminable : Recherche
    }

    fun chercherReleve(session: SessionGeoNature, uuid: String): Recherche = try {
        val u = URLEncoder.encode(uuid, "UTF-8")
        val r = appel("GET", "${config.api}/occtax/OCCTAX/releves?unique_id_sinp_grp=$u&limit=1", null, session)
        if (r.code !in 200..299) Recherche.Indeterminable else {
            val racine = lireOuNull(r.corps)
            val features = racine.objet()?.get("items").objet()?.get("features").tableau()
                ?: racine.objet()?.get("items").tableau()
                ?: racine.objet()?.get("features").tableau()
                ?: racine.tableau()
            when {
                features == null -> Recherche.Indeterminable
                features.isEmpty() -> Recherche.Absent
                else -> features.mapNotNull { it.objet() }
                    .firstOrNull { it["properties"].objet()?.texte("unique_id_sinp_grp").equals(uuid, ignoreCase = true) }
                    ?.let { f -> (f["properties"].objet()?.entier("id_releve_occtax") ?: f.entier("id"))?.let { Recherche.Trouve(it) } }
                    // Des relevés, mais pas le nôtre : le filtre a été ignoré.
                    ?: Recherche.Indeterminable
            }
        }
    } catch (e: IOException) {
        Recherche.Indeterminable
    }

    /**
     * Envoie un relevé : création du relevé Occtax puis d'une occurrence par taxon.
     * Une espèce refusée par le serveur n'est pas importée, les autres le sont (cf.
     * [ResultatEnvoi.Cree.refusees]). Si TOUTES sont refusées, le relevé vide est supprimé.
     */
    fun envoyer(envoi: ReleveAEnvoyer): ResultatEnvoi {
        if (envoi.synthese.occurrences.isEmpty()) {
            throw ErreurGeoNature("Aucun oiseau à envoyer (espèces absentes de TAXREF ou non saisies).")
        }
        val session = connecter()
        // Anti-doublon : un envoi précédent a peut-être abouti sans que la réponse arrive.
        val existant = chercherReleve(session, envoi.uuid)
        if (existant is Recherche.Trouve) return ResultatEnvoi.DejaPresent(existant.idReleve)

        // STADE_VIE et SEXE sont indispensables ; les autres, facultatifs, sont omis si absents.
        val nomenclatures = TYPES.associateWith { type ->
            if (type == TYPE_STADE || type == TYPE_SEXE) nomenclature(session, type)
            else runCatching { nomenclature(session, type) }.getOrDefault(emptyMap())
        }
        fun id(type: String, cd: String): Int? = nomenclatures[type]?.get(cd)

        val corpsReleve = Json.ecrire(corpsReleve(envoi, session, id(TYPE_TECHNIQUE, TECHNIQUE_FILET_JAPONAIS)))
        val r = appel("POST", "${config.api}/occtax/OCCTAX/only/releve", corpsReleve, session)
        verifier(r, "Création du relevé")
        val rep = lireObjet(r.corps) ?: throw ErreurGeoNature("Création du relevé : réponse illisible.")
        val idReleve = rep.entier("id") ?: rep["properties"].objet()?.entier("id_releve_occtax")
            ?: rep.entier("id_releve_occtax")
            ?: throw ErreurGeoNature("Création du relevé : identifiant absent de la réponse.")

        val acceptees = mutableListOf<OccurrenceGeoNature>()
        val refusees = mutableListOf<EspeceRefusee>()
        for (occ in envoi.synthese.occurrences) {
            try {
                val corps = Json.ecrire(corpsOccurrence(occ, ::id, envoi.determinateur))
                val ro = appel("POST", "${config.api}/occtax/OCCTAX/releve/$idReleve/occurrence", corps, session)
                verifier(ro, occ.nomCite)
                acceptees += occ
            } catch (e: ErreurGeoNature) {
                // Refus du serveur (taxon inconnu de son TAXREF, contrôle…) : cette espèce seule
                // n'est pas importée, on passe à la suivante.
                refusees += EspeceRefusee(occ.libelle, occ.nombre, e.message.orEmpty().removePrefix("${occ.nomCite} : "))
            } catch (e: IOException) {
                // Coupure réseau : on ne sait pas si l'espèce en cours a été créée ; on s'arrête.
                val restantes = envoi.synthese.occurrences.drop(acceptees.size + refusees.size)
                throw ErreurGeoNature(
                    "Réseau interrompu pendant l'envoi des espèces. Le relevé GeoNature n° $idReleve " +
                        "a été créé mais est incomplet (${acceptees.size} espèce(s) envoyée(s) ; " +
                        "non confirmées : ${restantes.joinToString { it.libelle }}). Vérifiez-le dans GeoNature.", e
                )
            }
        }
        if (acceptees.isEmpty()) {
            // Aucune espèce acceptée : on ne laisse pas un relevé vide dans GeoNature.
            val supprime = runCatching {
                appel("DELETE", "${config.api}/occtax/OCCTAX/releve/$idReleve", null, session).code in 200..299
            }.getOrDefault(false)
            throw ErreurGeoNature(
                "Toutes les espèces ont été refusées par GeoNature :\n" +
                    refusees.joinToString("\n") { "• ${it.nomCite} : ${it.motif}" } +
                    if (supprime) "\nLe relevé vide a été supprimé." else "\nLe relevé GeoNature n° $idReleve est resté vide : supprimez-le dans GeoNature."
            )
        }
        return ResultatEnvoi.Cree(idReleve, acceptees.map { it.cdRef }.distinct().size, acceptees.sumOf { it.nombre }, refusees)
    }

    // ---------------------------------------------------------------- Corps des requêtes

    internal fun corpsReleve(envoi: ReleveAEnvoyer, session: SessionGeoNature, idTechnique: Int?): Map<String, Any?> {
        val proprietes = linkedMapOf<String, Any?>(
            "unique_id_sinp_grp" to envoi.uuid,
            "id_dataset" to envoi.idJeuDonnees,
            "date_min" to envoi.date,
            "date_max" to envoi.date,
        )
        envoi.heureDebut?.let { proprietes["hour_min"] = it }
        (envoi.heureFin ?: envoi.heureDebut)?.let { proprietes["hour_max"] = it }
        session.idRole?.let {
            proprietes["observers"] = listOf(it)
            proprietes["id_digitiser"] = it
        }
        proprietes["place_name"] = envoi.lieu
        proprietes["comment"] = envoi.commentaire
        idTechnique?.let { proprietes["id_nomenclature_tech_collect_campanule"] = it }
        proprietes["meta_device_entry"] = "mobile"
        proprietes["additional_fields"] = emptyMap<String, Any?>()
        proprietes["t_occurrences_occtax"] = emptyList<Any?>()
        return linkedMapOf(
            "geometry" to mapOf("type" to "Point", "coordinates" to listOf(envoi.longitude, envoi.latitude)),
            "status" to "to_sync",
            "properties" to proprietes,
        )
    }

    internal fun corpsOccurrence(
        occ: OccurrenceGeoNature,
        id: (String, String) -> Int?,
        determinateur: String = "",
    ): Map<String, Any?> {
        val denombrements = occ.denombrements.map { d ->
            linkedMapOf<String, Any?>("count_min" to d.nombre, "count_max" to d.nombre).apply {
                put("id_nomenclature_life_stage", id(TYPE_STADE, d.stadeVie)
                    ?: throw ErreurGeoNature("Stade de vie « ${d.stadeVie} » absent de la nomenclature du serveur."))
                put("id_nomenclature_sex", id(TYPE_SEXE, d.sexe)
                    ?: throw ErreurGeoNature("Sexe « ${d.sexe} » absent de la nomenclature du serveur."))
                id(TYPE_OBJET, OBJET_INDIVIDU)?.let { put("id_nomenclature_obj_count", it) }
                id(TYPE_DENOMBREMENT, DENOMBREMENT_COMPTE)?.let { put("id_nomenclature_type_count", it) }
                put("additional_fields", emptyMap<String, Any?>())
            }
        }
        return linkedMapOf<String, Any?>(
            "cd_nom" to occ.cdRef,
            "nom_cite" to occ.nomCite,
        ).apply {
            if (determinateur.isNotBlank()) put("determiner", determinateur)
            // État biologique (porté par l'occurrence dans Occtax) : vivant ou trouvé mort.
            id(TYPE_ETAT_BIO, if (occ.mort) ETAT_MORT else ETAT_VIVANT)?.let { put("id_nomenclature_bio_condition", it) }
            put("comment", occ.commentaire)
            put("additional_fields", emptyMap<String, Any?>())
            put("cor_counting_occtax", denombrements)
        }
    }

    // ---------------------------------------------------------------- Outils

    private fun appel(methode: String, url: String, corps: String?, session: SessionGeoNature?): ReponseHttp {
        val entetes = linkedMapOf("Accept" to "application/json")
        if (corps != null) entetes["Content-Type"] = "application/json; charset=utf-8"
        session?.jeton?.let { entetes["Authorization"] = "Bearer $it" }
        session?.cookies?.takeIf { it.isNotEmpty() }?.let { entetes["Cookie"] = it }
        return try {
            transport.executer(methode, url, corps, entetes)
        } catch (e: IOException) {
            if (e.message.orEmpty().contains("Cleartext", ignoreCase = true)) throw ErreurGeoNature(
                "Adresse non sécurisée (http://) refusée par Android : utilisez l'adresse en https://.", e
            )
            if (session == null) throw ErreurGeoNature("Serveur injoignable (${e.message ?: e::class.simpleName}). Vérifiez l'adresse et la connexion.", e)
            throw e
        }
    }

    private fun verifier(r: ReponseHttp, quoi: String) {
        if (r.code in 200..299) return
        val detail = lireOuNull(r.corps).objet()?.let { o ->
            o.texte("description") ?: o.texte("message") ?: o.texte("msg") ?: o["errors"]?.let(Json::ecrire)
        } ?: r.corps.take(200).takeIf { it.isNotBlank() && !it.trimStart().startsWith("<") }
        val sens = when (r.code) {
            401 -> "session refusée"
            403 -> "droits insuffisants dans GeoNature"
            404 -> "adresse introuvable"
            in 300..399 -> "redirection (session expirée ?)"
            else -> "HTTP ${r.code}"
        }
        throw ErreurGeoNature("$quoi : $sens" + (detail?.let { " — $it" } ?: ""))
    }

    private fun cookies(r: ReponseHttp): String =
        r.entetes["set-cookie"].orEmpty()
            .map { it.substringBefore(';').trim() }
            .filter { it.contains('=') }
            .joinToString("; ")

    private fun lire(texte: String): Any? = try {
        Json.lire(texte)
    } catch (e: IllegalArgumentException) {
        throw ErreurGeoNature("Réponse du serveur illisible (JSON attendu).", e)
    }

    private fun lireOuNull(texte: String): Any? = runCatching { Json.lire(texte) }.getOrNull()
    private fun lireObjet(texte: String): Map<String, Any?>? = lireOuNull(texte).objet()

    companion object {
        const val TYPE_STADE = "STADE_VIE"
        const val TYPE_SEXE = "SEXE"
        const val TYPE_OBJET = "OBJ_DENBR"
        const val TYPE_DENOMBREMENT = "TYP_DENBR"
        const val TYPE_TECHNIQUE = "TECHNIQUE_OBS"
        const val TYPE_ETAT_BIO = "ETA_BIO"
        val TYPES = listOf(TYPE_STADE, TYPE_SEXE, TYPE_OBJET, TYPE_DENOMBREMENT, TYPE_TECHNIQUE, TYPE_ETAT_BIO)

        /** ETA_BIO « 2 » : observé vivant. */
        const val ETAT_VIVANT = "2"
        /** ETA_BIO « 3 » : trouvé mort. */
        const val ETAT_MORT = "3"

        /** OBJ_DENBR « IND » : on dénombre des individus. */
        const val OBJET_INDIVIDU = "IND"
        /** TYP_DENBR « Co » : compté (énumération des individus capturés). */
        const val DENOMBREMENT_COMPTE = "Co"
        /** TECHNIQUE_OBS (CAMPANULE) « 11 » : capture au filet japonais. */
        const val TECHNIQUE_FILET_JAPONAIS = "11"
    }
}
