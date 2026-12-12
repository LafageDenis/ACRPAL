package fr.acrpal.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestionBaguesTest {

    private val posees = listOf(
        BaguePosee("5D66699", "ERIRUB", "2026-05-12"),
        BaguePosee("5D66700", "ERIRUB", "2026-06-02"),
        BaguePosee("5D66701", "TURMER", "2026-06-02"),
        BaguePosee("FR1566", "SYLATR", "2025-07-20"),
        BaguePosee("8X1234", null, "2026-04-01"),
    )

    private fun numeros(saisie: String, espece: String? = null) =
        SuggestionBagues.suggerer(posees, saisie, espece).map { it.bague }

    @Test
    fun `champ vide - bagues les plus recentes d'abord`() {
        assertEquals(listOf("5D66700", "5D66701", "5D66699", "8X1234", "FR1566"), numeros(""))
    }

    @Test
    fun `debut du numero puis contenu, sans casse ni espaces`() {
        assertEquals(listOf("5D66700", "5D66701", "5D66699"), numeros("5d 66"))
        // « 66 » commence aucun numéro mais en contient plusieurs.
        assertEquals(listOf("5D66700", "5D66701", "5D66699", "FR1566"), numeros("66"))
        // Les numéros qui commencent par la saisie passent devant ceux qui la contiennent,
        // même plus récents.
        val avecX = posees + BaguePosee("XFR15", null, "2027-01-01")
        assertEquals(listOf("FR1566", "XFR15"), SuggestionBagues.suggerer(avecX, "FR15", null).map { it.bague })
        assertEquals(emptyList<String>(), numeros("ZZ"))
    }

    @Test
    fun `espece saisie - seulement les bagues posees sur cette espece`() {
        assertEquals(listOf("5D66700", "5D66699"), numeros("", "ERIRUB"))
        assertEquals(listOf("5D66701"), numeros("5D", "TURMER"))
        assertEquals(emptyList<String>(), numeros("FR", "ERIRUB"))
    }

    @Test
    fun `limite du nombre de suggestions`() {
        val beaucoup = (1..50).map { BaguePosee("A%03d".format(it), "ERIRUB", "2026-01-01") }
        assertEquals(SuggestionBagues.LIMITE, SuggestionBagues.suggerer(beaucoup, "A", null).size)
    }
}
