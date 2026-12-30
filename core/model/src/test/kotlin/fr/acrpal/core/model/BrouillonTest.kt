package fr.acrpal.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrouillonTest {

    private val valides = listOf(Oiseau(releveId = 1, action = "B", bague = "FR0100", age = "1A"))

    @Test
    fun `deux oiseaux ouverts en meme temps ne recoivent pas la meme bague`() {
        val premier = Brouillon(id = 1, releveId = 1, bagueProposee = "FR0101")
        assertEquals("FR0101", NumerotationBague.proposer("B", NumerotationBague.avecReservations(valides, emptyList())))
        assertEquals("FR0102", NumerotationBague.proposer("B", NumerotationBague.avecReservations(valides, listOf(premier))))
    }

    @Test
    fun `bague tapee dans un brouillon reservee a la place de la bague proposee`() {
        val b = Brouillon(
            id = 1, releveId = 1, bagueProposee = "FR0101",
            champs = mapOf(ChampSaisie.ACTION to "B", ChampSaisie.BAGUE to "FR0500"),
        )
        assertEquals("FR0501", NumerotationBague.proposer("B", NumerotationBague.avecReservations(valides, listOf(b))))
    }

    @Test
    fun `controle, reprise, bague effacee ou modification ne reservent rien`() {
        val controle = Brouillon(id = 1, releveId = 1, bagueProposee = "FR0101", champs = mapOf(ChampSaisie.ACTION to "C"))
        val reprise = Brouillon(id = 2, releveId = 1, bagueProposee = "FR0101", champs = mapOf(ChampSaisie.ACTION to "R"))
        val efface = Brouillon(id = 3, releveId = 1, bagueProposee = "FR0101", champs = mapOf(ChampSaisie.ACTION to "B", ChampSaisie.BAGUE to ""))
        val modif = Brouillon(id = 4, releveId = 1, oiseauId = 9, champs = mapOf(ChampSaisie.ACTION to "B", ChampSaisie.BAGUE to "FR0900"))
        listOf(controle, reprise, efface, modif).forEach { assertNull(it.bagueReservee) }
        assertEquals(valides, NumerotationBague.avecReservations(valides, listOf(controle, reprise, efface, modif)))
    }

    @Test
    fun `champs en JSON aller-retour, lecture tolerante`() {
        val champs = mapOf(ChampSaisie.ESPECE to "ERIRUB", ChampSaisie.MEMO to "aile \"abîmée\"\nà revoir", ChampSaisie.PC to "1")
        val b = Brouillon(releveId = 1, champs = champs)
        assertEquals(champs, Brouillon.champsDepuisJson(b.champsEnJson()))
        assertTrue(Brouillon.champsDepuisJson("pas du json").isEmpty())
        assertEquals(mapOf(ChampSaisie.LP to "54"), Brouillon.champsDepuisJson("""{"LP":"54","INCONNU":"x","MA":3}"""))
    }
}
