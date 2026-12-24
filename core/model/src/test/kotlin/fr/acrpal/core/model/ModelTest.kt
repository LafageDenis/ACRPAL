package fr.acrpal.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test

class ModelTest {

    @Test
    fun `initiales = premiere lettre du nom puis du prenom`() {
        assertEquals("MP", Bagueur(nom = "martin", prenom = "Paul").initiales)
    }

    @Test
    fun `bague proposee = derniere bague B + 1`() {
        val prec = listOf(
            Oiseau(releveId = 1, action = "B", bague = "FR0100", age = "1A"),
            Oiseau(releveId = 1, action = "C", bague = "XX5", age = "1A"),
        )
        assertEquals("FR0101", NumerotationBague.proposer("B", prec))
        assertNull(NumerotationBague.proposer("C", prec))
        assertNull(NumerotationBague.proposer("B", emptyList()))
    }

    @Test
    fun `series de bagues coexistant dans un releve`() {
        fun b(bague: String, espece: String? = null, action: String = "B") =
            Oiseau(releveId = 1, action = action, bague = bague, espece = espece, age = "1A")
        val prec = listOf(
            b("5D66699", "ERIRUB"), b("FR1566", "TURMER"), b("5D66700", "ERIRUB"),
            b("XX0042", "ACRSCI", action = "C"),       // contrôle : pas une série posée
            b("5D123", "PARMAJ"),                       // même préfixe, autre taille
            b("FR1567", "TURMER"),
        )
        assertEquals("5D", NumerotationBague.serie("5D66699")!!.substringBefore('|'))
        assertEquals(NumerotationBague.serie("5d 66699"), NumerotationBague.serie("5D66700"))
        assertFalse(NumerotationBague.serie("5D123") == NumerotationBague.serie("5D66700"))
        assertNull(NumerotationBague.serie("ABC"))

        // Bague proposée par défaut : FR1567 (dernière posée) + 1 ; on propose les AUTRES séries,
        // la plus récemment utilisée d'abord.
        val proposee = NumerotationBague.proposer("B", prec)
        assertEquals("FR1568", proposee)
        val suites = NumerotationBague.suitesDesSeries(prec, sauf = proposee)
        assertEquals(listOf("5D124", "5D66701"), suites.map { it.suivante })
        assertEquals("ERIRUB", suites[1].espece)
        // Suite d'une série = dernière bague saisie dans la série + 1 (comme la bague par défaut).
        val desordre = prec + b("FR1500", "TURMER") + b("5D66650", "ERIRUB")
        assertEquals(listOf("5D66651", "FR1501", "5D124"),
            NumerotationBague.suitesDesSeries(desordre).map { it.suivante })

        // Frappe : seulement les suites qui commencent par la saisie ; série inconnue → rien.
        assertEquals(listOf("5D124", "5D66701"), NumerotationBague.filtrerSuites(suites, "5").map { it.suivante })
        assertEquals(listOf("5D66701"), NumerotationBague.filtrerSuites(suites, "5d6").map { it.suivante })
        assertEquals(emptyList<String>(), NumerotationBague.filtrerSuites(suites, "Z").map { it.suivante })
    }

    @Test
    fun `increment des codes de bague alphanumeriques`() {
        assertEquals("FR123457", NumerotationBague.suivante("FR123456"))
        assertEquals("AB0100", NumerotationBague.suivante("AB0099"))
        assertEquals("12346X", NumerotationBague.suivante("12345X"))
        assertEquals("1000", NumerotationBague.suivante("999"))
        assertEquals("A2B10", NumerotationBague.suivante("A2B9"))
        assertNull(NumerotationBague.suivante("ABC"))
    }

    @Test
    fun `protocoles proposes`() {
        assertEquals(listOf("STOC ROZO", "VOIE", "STOC Capture"), Protocole.entries.map { it.libelle })
        assertTrue(Protocole.VOIE.actif)
        assertFalse(Protocole.STOC_CAPTURE.actif)
    }

    @Test
    fun `valeurs par defaut AD et ES presentes dans leurs listes`() {
        assertEquals(Referentiels.AD_DEFAUT, Referentiels.ADIPOSITE.parCode("1")!!.code)
        assertEquals("Bonne santé", Referentiels.ETAT_SANTE.parCode(Referentiels.ES_DEFAUT)!!.libelle)
        assertEquals("Pas de mue active (post-juvénile)", Referentiels.MUE.parCode(Referentiels.MU_DEFAUT)!!.libelle)
        assertNotNull(Referentiels.COND_REPR.parCode(Referentiels.COND_REPR_DEFAUT))
        assertNotNull(Referentiels.CIRC_REPR.parCode(Referentiels.CIRC_REPR_DEFAUT))
    }

    @Test
    fun `especes les plus capturees en tete puis ordre alphabetique`() {
        fun e(code: String) = Espece(code, code, "")
        val candidats = listOf("ERIRUB", "ACRSCI", "PARMAJ", "SYLATR", "TURMER").map(::e)
        // Sans capture : ordre alphabétique.
        assertEquals(listOf("ACRSCI", "ERIRUB", "PARMAJ", "SYLATR", "TURMER"),
            ClassementEspeces.classer(candidats, emptyMap()).map { it.code })
        // Avec captures : plus capturée d'abord, égalité départagée par le code.
        val captures = mapOf("TURMER" to 2, "SYLATR" to 9, "PARMAJ" to 2)
        assertEquals(listOf("SYLATR", "PARMAJ", "TURMER", "ACRSCI", "ERIRUB"),
            ClassementEspeces.classer(candidats, captures).map { it.code })
        // Au plus 10 favoris : la 11e espèce capturée retombe dans l'ordre alphabétique.
        val douze = (1..12).map { e("SP%02d".format(it)) }
        val c12 = douze.associate { it.code to it.code.takeLast(2).toInt() } // SP12 = la plus capturée
        val classe = ClassementEspeces.classer(douze, c12).map { it.code }
        assertEquals((12 downTo 3).map { "SP%02d".format(it) }, classe.take(10))
        assertEquals(listOf("SP01", "SP02"), classe.drop(10))
    }

    @Test
    fun `ages les plus saisis en tete sinon ordre par defaut`() {
        fun tete(c: Map<String, Int>) = ClassementAges.classer(c).take(6).map { it.code }
        // Aucune saisie : 1A, 2A, +1A, +2A, PUL, VOL.
        assertEquals(listOf("1A", "2A", "+1A", "+2A", "PUL", "VOL"), tete(emptyMap()))
        // Six âges saisis ou plus : les 6 plus fréquents (égalité : ordre du référentiel).
        val c = mapOf("3A" to 9, "VOL" to 7, "1A" to 7, "+3A" to 5, "PUL" to 4, "2A?" to 2, "5A" to 1)
        assertEquals(listOf("3A", "1A", "VOL", "+3A", "PUL", "2A?"), tete(c))
        // Moins de 6 : complété par les valeurs par défaut.
        assertEquals(listOf("3A", "1A", "2A", "+1A", "+2A", "PUL"), tete(mapOf("3A" to 2, "1A" to 1)))
        // Tous les codes restent proposés, sans doublon.
        val tous = ClassementAges.classer(c).map { it.code }
        assertEquals(Referentiels.AGES.map { it.code }.toSet(), tous.toSet())
        assertEquals(tous.size, tous.toSet().size)
    }

    @Test
    fun `role des bagueurs`() {
        val b = Bagueur(nom = "Martin", prenom = "Paul")
        assertEquals(RoleBagueur.BG, b.role)
        assertEquals("MP (BG)", b.initialesEtRole)
        assertEquals("MP (SG)", b.copy(role = b.role.autre()).initialesEtRole)
        assertEquals(RoleBagueur.BG, RoleBagueur.depuisCode(null))
        assertEquals(RoleBagueur.SG, RoleBagueur.depuisCode("SG"))
    }

    @Test
    fun `heures`() {
        assertEquals("06:05", Horloge.heure(6, 5))
        assertEquals(7 to 45, Horloge.decomposerHeure("07:45"))
    }

    @Test
    fun `liste des ages complete`() {
        val codes = Referentiels.AGES.map { it.code }
        listOf("PUL", "1A", "9A", "1A?", "9A?", "+1A", "+9A", "+1?", "+9?", "VOL")
            .forEach { assertTrue(it, it in codes) }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun `centres de baguage EURING`() {
        val codes = Referentiels.CENTRES.map { it.code }
        assertEquals(49, codes.size)
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(Referentiels.CENTRE_DEFAUT in codes)
        assertTrue(codes.all(Referentiels::codeCentreValide))
        assertEquals(codes.sorted(), codes)
        assertEquals("France – Paris", Referentiels.CENTRES.parCode("FRP")!!.libelle)
        // Saisie vide : toute la liste ; code puis nom du pays ou de la ville.
        assertEquals(49, Referentiels.filtrerCentres("").size)
        assertEquals(listOf("DEH", "DER", "DEW", "DKC"), Referentiels.filtrerCentres("d").map { it.code })
        assertEquals(listOf("FRP"), Referentiels.filtrerCentres("fra").map { it.code })
        assertEquals(listOf("DEH", "DER", "DEW"), Referentiels.filtrerCentres("allem").map { it.code })
        assertTrue(Referentiels.filtrerCentres("qq").isEmpty())
        // Code : 3 lettres majuscules.
        assertTrue(Referentiels.codeCentreValide("XXX"))
        assertFalse(Referentiels.codeCentreValide("FR"))
        assertFalse(Referentiels.codeCentreValide("FR1"))
    }

    @Test
    fun `valeur extreme`() {
        val l = LimitesBiometriques(lpMin = 60.0, lpMax = 70.0)
        assertTrue(ControleBiometrie.estExtreme(Mesure.LP, 71.0, l, actif = true))
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 65.0, l, actif = true))
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 71.0, l, actif = false))
        assertFalse(ControleBiometrie.estExtreme(Mesure.MA, 1.0, l, actif = true))
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 70.0, l, actif = true)) // borne incluse
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 71.0, null, actif = true)) // espèce non couverte
        assertEquals("LP = 71 mm : hors de la fourchette 60 – 70 mm.", ControleBiometrie.explication(Mesure.LP, 71.0, l))
        assertEquals(
            "MA = 8,5 g : inférieure au minimum 9,2 g.",
            ControleBiometrie.explication(Mesure.MA, 8.5, LimitesBiometriques(maMin = 9.2)),
        )
    }

    @Test
    fun `site le plus proche`() {
        val a = Site(1, "A", 47.0, -1.0)
        val b = Site(2, "B", 47.5, -1.5)
        val c = Site(3, "C")
        assertEquals(a, Geo.sitePlusProche(47.01, -1.01, listOf(c, b, a))!!.first)
        assertNull(Geo.sitePlusProche(47.0, -1.0, listOf(c)))
    }

    @Test
    fun `filtre des especes France - Monde et sous-especes`() {
        val fr = Espece("ERIRUB", "Erithacus rubecula", "Rougegorge familier", loc = ZoneEspece.FRANCE)
        val monde = Espece("ABEABE", "Abeillia abeillei", "Colibri d'Abeillé", loc = ZoneEspece.MONDE)
        val ssp = Espece("LARCACMIC", "Larus cachinnans michahellis", "", loc = ZoneEspece.FRANCE)
        val sousGenre = Espece("PUFMAU", "Puffinus (yelkouan) mauretanicus", "", loc = ZoneEspece.FRANCE)
        val sansLoc = Espece("XXX", "Genre espece", "")
        assertTrue(ssp.estSousEspece)
        assertFalse(sousGenre.estSousEspece) // sous-genre entre parenthèses : espèce
        assertFalse(fr.estSousEspece)

        val toutes = listOf(fr, monde, ssp, sousGenre, sansLoc)
        assertEquals(toutes, toutes.filter(FiltreEspeces()::accepte)) // défaut : tout
        assertEquals(listOf(fr, ssp, sousGenre, sansLoc), toutes.filter(FiltreEspeces(ZoneEspece.FRANCE)::accepte))
        assertEquals(listOf(fr, sousGenre, sansLoc),
            toutes.filter(FiltreEspeces(ZoneEspece.FRANCE, sousEspeces = false)::accepte))
        assertEquals(listOf(fr, monde, sousGenre, sansLoc),
            toutes.filter(FiltreEspeces(ZoneEspece.MONDE, sousEspeces = false)::accepte))
        assertEquals(ZoneEspece.FRANCE, ZoneEspece.depuisCode(" france "))
        assertNull(ZoneEspece.depuisCode("autre"))
    }

    @Test
    fun `reprise d'un oiseau mort - bague virtuelle et heure moins une minute`() {
        assertEquals("O7515215", NumerotationBague.virtuelle("7515215"))
        assertEquals("OSC545215", NumerotationBague.virtuelle("SC545215"))
        assertNull(NumerotationBague.virtuelle(null))
        assertTrue(NumerotationBague.estVirtuelle("OJA2851"))
        assertFalse(NumerotationBague.estVirtuelle("4201154"))
        assertFalse(NumerotationBague.estVirtuelle("O"))
        assertEquals("07:50", Horloge.moinsUneMinute("07:51"))
        assertEquals("08:59", Horloge.moinsUneMinute("09:00"))
        assertEquals("23:59", Horloge.moinsUneMinute("00:00"))
        assertNull(Horloge.moinsUneMinute(null))
        // Une reprise R ne consomme pas de bague : le baguage suivant reprend le même numéro.
        val precedents = listOf(
            Oiseau(releveId = 1, action = "B", bague = "7501045", age = "1A"),
            Oiseau(releveId = 1, action = "R", bague = "O7501046", age = "1A"),
        )
        assertEquals("7501046", NumerotationBague.proposer("B", precedents))
        assertTrue(Referentiels.avecReprise("R") && Referentiels.avecReprise("C") && !Referentiels.avecReprise("B"))
        assertNotNull(Referentiels.ETAT_SANTE.parCode(Referentiels.ES_MORT))
        assertNotNull(Referentiels.CIRC_REPR.parCode(Referentiels.CIRC_REPR_DEFAUT_MORT))
    }
}
