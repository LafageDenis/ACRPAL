package fr.acrpal.core.geonature

import fr.acrpal.core.model.Json
import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.Espece
import fr.acrpal.core.model.Meteo
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.RoleBagueur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class GeoNatureTest {

    private val especes = mapOf(
        "ERIRUB" to Espece("ERIRUB", "Erithacus rubecula", "Rougegorge familier", cdRef = 4001),
        "OTUSCOSCO" to Espece("OTUSCOSCO", "Otus scops scops", "Petit-duc scops", cdRef = 3489),
        "OTUSCO" to Espece("OTUSCO", "Otus scops", "Petit-duc scops", cdRef = 3489),
        "SANSREF" to Espece("SANSREF", "Aves inconnu", "?"),
    )

    private fun oiseau(espece: String?, age: String, sexe: String? = "?", bague: String? = null, action: String = "B", es: String? = null) =
        Oiseau(releveId = 1, action = action, centre = bague?.let { "FRP" }, bague = bague, espece = espece, sexe = sexe, age = age, es = es)

    // ---------------------------------------------------------------- JSON

    @Test
    fun `json aller-retour`() {
        val v = mapOf("a" to 1, "b" to listOf(true, null, 2.5, "é\"\n"), "c" to emptyMap<String, Any?>())
        val texte = Json.ecrire(v)
        assertEquals("""{"a":1,"b":[true,null,2.5,"é\"\n"],"c":{}}""", texte)
        assertEquals(mapOf("a" to 1L, "b" to listOf(true, null, 2.5, "é\"\n"), "c" to emptyMap<String, Any?>()), Json.lire(texte))
        assertEquals("A", Json.lire("\"\\u0041\""))
        assertEquals(listOf(-3L, 1.0E3), Json.lire(" [ -3 , 1e3 ] "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `json invalide`() { Json.lire("{\"a\":1,}") }

    // ---------------------------------------------------------------- Synthèse

    @Test
    fun `stades de vie et sexes`() {
        val s = ConstructeurSyntheseGeoNature
        assertEquals("3", s.stadeVie("PUL")); assertEquals("3", s.stadeVie("1A")); assertEquals("3", s.stadeVie("1A?"))
        assertEquals("2", s.stadeVie("2A")); assertEquals("2", s.stadeVie("5A?")); assertEquals("2", s.stadeVie("+1A"))
        assertEquals("2", s.stadeVie("+2?")); assertEquals("1", s.stadeVie("VOL")); assertEquals("0", s.stadeVie("X"))
        assertEquals("2", s.sexe("F")); assertEquals("2", s.sexe("F?")); assertEquals("3", s.sexe("M?"))
        assertEquals("0", s.sexe("?")); assertEquals("0", s.sexe(null))
    }

    @Test
    fun `oiseaux morts - occurrence distincte, comptes une seule fois`() {
        val oiseaux = listOf(
            oiseau("ERIRUB", "1A", bague = "1"),
            // Bagué puis repris mort dans la session : un seul individu, mort.
            oiseau("ERIRUB", "2A", "F", bague = "2"),
            oiseau("ERIRUB", "2A", "F", bague = "2", action = "R", es = "MORT"),
            // Oiseau sans bague mort au filet (bague virtuelle).
            oiseau("ERIRUB", "1A", bague = "O3", action = "R", es = "MORT"),
            // Contrôle d'un oiseau mort (ES = MORT).
            oiseau("OTUSCO", "+1A", bague = "4", action = "C", es = "MORT"),
        )
        val s = ConstructeurSyntheseGeoNature.construire(oiseaux, especes::get)
        assertEquals(4, s.nbIndividus)
        assertEquals(3, s.nbMorts)
        assertEquals(2, s.nbEspeces)
        assertEquals(listOf("Erithacus rubecula", "Erithacus rubecula (morts)", "Otus scops (morts)"), s.occurrences.map { it.libelle })
        val morts = s.occurrences[1]
        assertTrue(morts.mort)
        assertEquals(
            setOf(DenombrementGeoNature("2", "2", 1), DenombrementGeoNature("3", "0", 1)),
            morts.denombrements.toSet(),
        )
        assertTrue(morts.commentaire, morts.commentaire.startsWith("ACRPAL : oiseaux morts (2 reprises R"))
        assertEquals(1, s.occurrences[0].nombre)
        assertFalse(s.occurrences[0].mort)
    }

    @Test
    fun `occurrence des morts - etat biologique trouve mort`() {
        val occ = OccurrenceGeoNature(4001, "Erithacus rubecula", listOf(DenombrementGeoNature("3", "0", 1)), "x", mort = true)
        val ids = mapOf("ETA_BIO|3" to 63, "ETA_BIO|2" to 62, "STADE_VIE|3" to 12, "SEXE|0" to 20)
        val corps = ClientGeoNature(config, serveur()).corpsOccurrence(occ, { t, c -> ids["$t|$c"] })
        assertEquals(63, corps["id_nomenclature_bio_condition"])
        val vivant = ClientGeoNature(config, serveur()).corpsOccurrence(occ.copy(mort = false), { t, c -> ids["$t|$c"] })
        assertEquals(62, vivant["id_nomenclature_bio_condition"])
    }

    @Test
    fun `synthese par espece age et sexe`() {
        val oiseaux = listOf(
            oiseau("ERIRUB", "1A", "?", bague = "1"),
            oiseau("ERIRUB", "1A?", "?", bague = "2"),
            oiseau("ERIRUB", "2A", "M", bague = "3"),
            // Retrapé dans la session : même bague, compté une seule fois.
            oiseau("ERIRUB", "2A", "M", bague = "3", action = "C"),
            oiseau("OTUSCOSCO", "+1A", "F", bague = "4"),
            oiseau("OTUSCO", "PUL", null),
            oiseau("SANSREF", "VOL"),
            oiseau(null, "VOL"), oiseau(null, "VOL"),
        )
        val s = ConstructeurSyntheseGeoNature.construire(oiseaux) { especes[it] }
        assertEquals(mapOf("SANSREF" to 1, ConstructeurSyntheseGeoNature.SANS_ESPECE to 2), s.ignores)
        assertEquals(2, s.occurrences.size)
        assertEquals(5, s.nbIndividus)

        val rouge = s.occurrences.first { it.cdRef == 4001 }
        assertEquals(
            listOf(DenombrementGeoNature("3", "0", 2), DenombrementGeoNature("2", "3", 1)),
            rouge.denombrements,
        )
        assertEquals("ACRPAL : 3 baguages, 1 contrôle. Âge et sexe : 1A ? ×1, 1A? ? ×1, 2A M ×1.", rouge.commentaire)

        // Sous-espèce nominale et espèce : même cd_ref → une seule occurrence.
        val petitDuc = s.occurrences.first { it.cdRef == 3489 }
        assertEquals("Otus scops scops", petitDuc.nomCite)
        assertEquals(2, petitDuc.nombre)
    }

    // ---------------------------------------------------------------- Client

    private val config = ConfigGeoNature("https://gn.exemple.fr/geonature/#/", "moi", "secret")

    @Test
    fun `adresse de l'api`() {
        assertEquals("https://gn.exemple.fr/geonature/api", config.api)
        assertEquals("https://gn.exemple.fr/geonature/api", config.copy(url = " https://gn.exemple.fr/geonature/api/ ").api)
    }

    /** Faux serveur GeoNature : enregistre les requêtes et répond selon l'URL. */
    private class FauxServeur(val reponses: (String, String, String?) -> ReponseHttp) : Transport {
        val requetes = mutableListOf<Triple<String, String, String?>>()
        val entetes = mutableListOf<Map<String, String>>()
        override fun executer(methode: String, url: String, corps: String?, entetes: Map<String, String>): ReponseHttp {
            requetes += Triple(methode, url, corps); this.entetes += entetes
            return reponses(methode, url, corps)
        }
    }

    private fun ok(corps: String, entetes: Map<String, List<String>> = emptyMap()) = ReponseHttp(200, corps, entetes)

    private val nomenclatures = mapOf(
        "STADE_VIE" to """{"values":[{"id_nomenclature":11,"cd_nomenclature":"2"},{"id_nomenclature":12,"cd_nomenclature":"3"},{"id_nomenclature":10,"cd_nomenclature":"0"}]}""",
        "SEXE" to """{"values":[{"id_nomenclature":20,"cd_nomenclature":"0"},{"id_nomenclature":22,"cd_nomenclature":"2"},{"id_nomenclature":23,"cd_nomenclature":"3"}]}""",
        "OBJ_DENBR" to """{"values":[{"id_nomenclature":30,"cd_nomenclature":"IND"}]}""",
        "TYP_DENBR" to """{"values":[{"id_nomenclature":40,"cd_nomenclature":"Co"}]}""",
        "TECHNIQUE_OBS" to """{"values":[{"id_nomenclature":51,"cd_nomenclature":"11"}]}""",
        "ETA_BIO" to """{"values":[{"id_nomenclature":62,"cd_nomenclature":"2"},{"id_nomenclature":63,"cd_nomenclature":"3"}]}""",
    )

    /** [refuses] : cd_nom que le serveur refuse (400). */
    private fun serveur(refuses: Set<Int> = emptySet(), releveExistant: Boolean = false) = FauxServeur { m, url, corps ->
        when {
            url.endsWith("/auth/login") -> ok(
                """{"user":{"id_role":7,"nom_role":"DURAND","prenom_role":"Alex"},"token":"JETON"}""",
                mapOf("set-cookie" to listOf("token=JETON; Path=/; HttpOnly", "session=abc; Path=/")),
            )
            url.contains("/releves?unique_id_sinp_grp=") -> ok(
                if (releveExistant) """{"items":{"features":[{"id":99,"properties":{"id_releve_occtax":99,"unique_id_sinp_grp":"U-1"}}]}}"""
                else """{"items":{"type":"FeatureCollection","features":[]}}"""
            )
            url.contains("/nomenclatures/nomenclature/") -> ok(nomenclatures.getValue(url.substringAfterLast('/')))
            m == "POST" && url.endsWith("/only/releve") -> ok("""{"id":42,"properties":{"id_releve_occtax":42}}""")
            m == "POST" && url.endsWith("/releve/42/occurrence") ->
                if ((Json.lire(corps!!).objet()!!.entier("cd_nom")) in refuses)
                    ReponseHttp(400, """{"description":"cd_nom inconnu"}""", emptyMap())
                else ok("{}")
            m == "DELETE" && url.endsWith("/releve/42") -> ok("{}")
            else -> ReponseHttp(404, "", emptyMap())
        }
    }

    private val releve = Releve(
        id = 1, date = "2026-06-12", siteId = 1, siteNom = "Marais", protocole = Protocole.STOC_ROZO,
        bagueurs = listOf(
            Bagueur(nom = "Durand", prenom = "Alex", role = RoleBagueur.BG),
            Bagueur(nom = "Martin", prenom = "Paul", role = RoleBagueur.SG),
        ),
        heureDebut = "06:00", heureFin = "11:30",
    )

    private fun envoi() = ReleveAEnvoyer.depuis(
        releve, "U-1", 5, latitude = 47.2, longitude = -1.5,
        synthese = ConstructeurSyntheseGeoNature.construire(
            listOf(
                oiseau("ERIRUB", "1A", bague = "1"), oiseau("ERIRUB", "2A", "F", bague = "2"),
                oiseau("OTUSCO", "+1A", "M", bague = "3"),
            ),
        ) { especes[it] },
    )

    @Test
    fun `connexion jeton cookies et identite`() {
        val s = ClientGeoNature(config, serveur()).connecter()
        assertEquals("JETON", s.jeton); assertEquals(7, s.idRole)
        assertEquals("token=JETON; session=abc", s.cookies); assertEquals("DURAND Alex", s.nomComplet)
    }

    @Test
    fun `identifiants refuses par redirection`() {
        val t = FauxServeur { _, _, _ -> ReponseHttp(302, "", mapOf("location" to listOf("/#/login"))) }
        try { ClientGeoNature(config, t).connecter(); fail() } catch (e: ErreurGeoNature) {
            assertTrue(e.message!!.contains("refusé"))
        }
    }

    @Test
    fun `serveur injoignable`() {
        val t = Transport { _, _, _, _ -> throw IOException("timeout") }
        try { ClientGeoNature(config, t).connecter(); fail() } catch (e: ErreurGeoNature) {
            assertTrue(e.message!!.startsWith("Serveur injoignable"))
        }
    }

    @Test
    fun `jeux de donnees creables`() {
        val t = FauxServeur { _, url, _ ->
            if (url.endsWith("/auth/login")) ok("""{"user":{"id_role":7},"token":"J"}""")
            else ok("""[{"id_dataset":3,"dataset_name":"Zèbre"},{"id_dataset":1,"dataset_name":"Baguage"},{"id_dataset":1,"dataset_name":"Baguage"}]""")
        }
        val c = ClientGeoNature(config, t)
        assertEquals(listOf(JeuDeDonnees(1, "Baguage"), JeuDeDonnees(3, "Zèbre")), c.jeuxDeDonnees(c.connecter()))
        assertEquals(Triple("POST", "https://gn.exemple.fr/geonature/api/meta/datasets?active=true", """{"create":"OCCTAX"}"""), t.requetes[1])
        assertEquals("Bearer J", t.entetes[1]["Authorization"])
    }

    @Test
    fun `envoi d'un releve`() {
        val t = serveur()
        val r = ClientGeoNature(config, t).envoyer(envoi())
        assertEquals(ResultatEnvoi.Cree(42, 2, 3), r)

        val releveJson = Json.lire(t.requetes.first { it.second.endsWith("/only/releve") }.third!!).objet()!!
        assertEquals(mapOf("type" to "Point", "coordinates" to listOf(-1.5, 47.2)), releveJson["geometry"])
        val p = releveJson["properties"].objet()!!
        assertEquals("U-1", p["unique_id_sinp_grp"]); assertEquals(5L, p["id_dataset"])
        assertEquals("2026-06-12", p["date_min"]); assertEquals("06:00", p["hour_min"]); assertEquals("11:30", p["hour_max"])
        assertEquals(listOf(7L), p["observers"]); assertEquals(51L, p["id_nomenclature_tech_collect_campanule"])
        assertEquals("Session de baguage ACRPAL — protocole STOC ROZO — bagueurs : Alex DURAND (BG), Paul MARTIN (SG).", p["comment"])

        val occ = Json.lire(t.requetes.first { it.second.endsWith("/occurrence") }.third!!).objet()!!
        assertEquals(4001L, occ["cd_nom"]); assertEquals("Erithacus rubecula", occ["nom_cite"])
        assertEquals("Alex DURAND, Paul MARTIN", occ["determiner"])
        val cpt = occ["cor_counting_occtax"].tableau()!!.map { it.objet()!! }
        assertEquals(listOf(12L, 11L), cpt.map { it["id_nomenclature_life_stage"] })
        assertEquals(listOf(20L, 22L), cpt.map { it["id_nomenclature_sex"] })
        assertEquals(listOf(1L, 1L), cpt.map { it["count_min"] })
        assertTrue(cpt.all { it["id_nomenclature_obj_count"] == 30L && it["id_nomenclature_type_count"] == 40L })
    }

    @Test
    fun `meteo de la session dans le commentaire du releve`() {
        val meteo = Meteo(12.4, 0.3, 11.2, "SO", 81.0, 4)
        val e = ReleveAEnvoyer.depuis(releve.copy(meteo = meteo), "U-1", 5, 47.2, -1.5, envoi().synthese)
        assertEquals(
            "Session de baguage ACRPAL — protocole STOC ROZO — bagueurs : Alex DURAND (BG), Paul MARTIN (SG). " +
                "Météo : {\"temperature_c\":12.4,\"precipitations_mm\":0.3,\"vent_kmh\":11.2," +
                "\"direction_vent\":\"SO\",\"humidite_pct\":81,\"nb_mesures\":4}",
            e.commentaire,
        )
    }

    @Test
    fun `releve deja present - rien n est recree`() {
        val t = serveur(releveExistant = true)
        assertEquals(ResultatEnvoi.DejaPresent(99), ClientGeoNature(config, t).envoyer(envoi()))
        assertTrue(t.requetes.none { it.first == "POST" && it.second.endsWith("/only/releve") })
    }

    @Test
    fun `espece refusee - seule elle manque, le releve est garde`() {
        val t = serveur(refuses = setOf(3489))
        val r = ClientGeoNature(config, t).envoyer(envoi())
        assertEquals(
            ResultatEnvoi.Cree(42, 1, 2, listOf(EspeceRefusee("Otus scops", 1, "HTTP 400 — cd_nom inconnu"))),
            r,
        )
        assertTrue(t.requetes.none { it.first == "DELETE" })
    }

    @Test
    fun `toutes les especes refusees - le releve vide est supprime`() {
        val t = serveur(refuses = setOf(4001, 3489))
        try { ClientGeoNature(config, t).envoyer(envoi()); fail() } catch (e: ErreurGeoNature) {
            assertTrue(e.message!!, e.message!!.contains("cd_nom inconnu"))
            assertTrue(e.message!!.contains("supprimé"))
        }
        assertTrue(t.requetes.any { it.first == "DELETE" && it.second.endsWith("/releve/42") })
    }
}
