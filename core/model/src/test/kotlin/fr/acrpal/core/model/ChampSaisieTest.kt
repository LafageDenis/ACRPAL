package fr.acrpal.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChampSaisieTest {

    @Test
    fun `aucun ordre enregistre = ordre par defaut`() {
        assertEquals(ChampSaisie.ORDRE_DEFAUT, ChampSaisie.ordreDepuis(null))
        assertEquals(ChampSaisie.ORDRE_DEFAUT, ChampSaisie.ordreDepuis(emptyList()))
    }

    @Test
    fun `ordre enregistre complet conserve`() {
        val ordre = ChampSaisie.ORDRE_DEFAUT.reversed()
        assertEquals(ordre, ChampSaisie.ordreDepuis(ordre.map { it.name }))
    }

    @Test
    fun `champ absent insere apres son predecesseur par defaut, noms inconnus ignores`() {
        val noms = ChampSaisie.ORDRE_DEFAUT.filter { it != ChampSaisie.LT }.map { it.name }.reversed() + "INCONNU" + "MA"
        val ordre = ChampSaisie.ordreDepuis(noms)
        assertEquals(ChampSaisie.entries.size, ordre.size)
        assertEquals(ordre.indexOf(ChampSaisie.LP) + 1, ordre.indexOf(ChampSaisie.LT))
    }

    @Test
    fun `champs obligatoires et essentiels jamais masques`() {
        val masques = ChampSaisie.masquesDepuis(listOf("ACTION", "AGE", "CENTRE", "BAGUE", "ESPECE", "SEXE", "AD", "XX"))
        assertEquals(setOf(ChampSaisie.AD), masques)
    }

    @Test
    fun `les lignes par defaut tombent juste`() {
        val e = 0.001f
        assertTrue(ChampSaisie.ACTION.largeur + ChampSaisie.CENTRE.largeur + ChampSaisie.BAGUE.largeur <= 1f + e)
        assertTrue(ChampSaisie.LP.largeur * 3 <= 1f + e)
    }
}
