package fr.acrpal.core.export

import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Releve
import org.junit.Assert.assertEquals
import org.junit.Test

class SyntheseTest {

    private fun releve(id: Long, site: String, date: String, p: Protocole = Protocole.STOC_ROZO) =
        Releve(id = id, date = date, siteId = null, siteNom = site, protocole = p, bagueurs = emptyList())

    private fun o(rid: Long, action: String, espece: String?) =
        Oiseau(releveId = rid, action = action, espece = espece, age = "1A")

    private val donnees = listOf(
        releve(1, "Marais", "2026-05-12") to listOf(
            o(1, "B", "TURMER"), o(1, "B", "ERIRUB"), o(1, "C", "ERIRUB"), o(1, "B", null),
        ),
        // Même site, même jour, autre relevé : additionné au premier.
        releve(2, "Marais", "2026-05-12", Protocole.VOIE) to listOf(o(2, "C", "ERIRUB")),
        releve(3, "Bois", "2026-05-12") to listOf(o(3, "B", "PARMAJ")),
        releve(4, "Marais", "2026-06-01") to listOf(o(4, "B", "SYLATR")),
    )
    private val noms = mapOf("ERIRUB" to "Erithacus rubecula", "TURMER" to "Turdus merula")

    @Test
    fun `un bloc par site et date avec baguages et controles par espece`() {
        val blocs = ConstructeurSynthese.construire(
            donnees, sites = setOf("Marais", "Bois"), dates = setOf("2026-05-12"), nomLatin = noms::get,
        )
        // Tri par date puis site ; le 01/06 n'est pas sélectionné.
        assertEquals(listOf("Bois", "Marais"), blocs.map { it.site })
        val marais = blocs[1]
        assertEquals(listOf("STOC ROZO", "VOIE"), marais.protocoles)
        assertEquals(
            listOf(
                LigneSynthese("ERIRUB", "Erithacus rubecula", baguages = 1, controles = 2),
                LigneSynthese("TURMER", "Turdus merula", baguages = 1, controles = 0),
                LigneSynthese(null, null, baguages = 1, controles = 0), // sans espèce, en dernier
            ),
            marais.lignes,
        )
        assertEquals(3, marais.totalBaguages)
        assertEquals(2, marais.totalControles)
    }

    @Test
    fun `filtre sur les sites`() {
        val blocs = ConstructeurSynthese.construire(
            donnees, sites = setOf("Marais"), dates = setOf("2026-05-12", "2026-06-01"), nomLatin = noms::get,
        )
        assertEquals(listOf("2026-05-12", "2026-06-01"), blocs.map { it.date })
        assertEquals(null, blocs[1].lignes.single().nomLatin) // code absent du référentiel
    }
}
