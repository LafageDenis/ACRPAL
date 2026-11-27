package fr.acrpal.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    }

    @Test
    fun `liste des ages complete`() {
        val codes = Referentiels.AGES.map { it.code }
        listOf("PUL", "1A", "9A", "1A?", "9A?", "+1A", "+9A", "+1?", "+9?", "VOL")
            .forEach { assertTrue(it, it in codes) }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun `valeur extreme`() {
        val l = LimitesBiometriques(lpMin = 60.0, lpMax = 70.0)
        assertTrue(ControleBiometrie.estExtreme(Mesure.LP, 71.0, l, actif = true))
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 65.0, l, actif = true))
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 71.0, l, actif = false))
        assertFalse(ControleBiometrie.estExtreme(Mesure.MA, 1.0, l, actif = true))
    }

    @Test
    fun `site le plus proche`() {
        val a = Site(1, "A", 47.0, -1.0)
        val b = Site(2, "B", 47.5, -1.5)
        val c = Site(3, "C")
        assertEquals(a, Geo.sitePlusProche(47.01, -1.01, listOf(c, b, a))!!.first)
        assertNull(Geo.sitePlusProche(47.0, -1.0, listOf(c)))
    }
}
