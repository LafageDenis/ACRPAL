package fr.acrpal.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import fr.acrpal.core.model.ZoneEspece
import org.junit.Test
import java.io.File

class LecteurEspecesTest {

    @Test
    fun `lecture du fichier fourni, doublons fusionnes`() {
        val f = File("src/main/assets/especes.csv")
        val especes = f.reader().use { LecteurEspeces.lire(it) }
        assertEquals(especes.size, especes.map { it.code }.toSet().size)
        val erirub = especes.first { it.code == "ERIRUB" }
        assertEquals("Erithacus rubecula", erirub.lbNom)
        assertNull(erirub.limites)
        // Colonne LOC : espèces françaises, y compris sous une autre taxonomie.
        assertEquals(ZoneEspece.FRANCE, erirub.loc)
        assertEquals(ZoneEspece.FRANCE, especes.first { it.code == "ACTHYP" }.loc) // Tringa / Actitis hypoleucos
        assertEquals(ZoneEspece.MONDE, especes.first { it.code == "ABEABE" }.loc)
        assertTrue(especes.all { it.loc != null })
    }

    @Test
    fun `fichier sans colonne LOC`() {
        val e = LecteurEspeces.lire("code,lb_nom\nERIRUB,Erithacus rubecula\n".reader()).single()
        assertNull(e.loc)
    }

    @Test
    fun `colonnes de bornes v2 reconnues`() {
        val csv = "code,lb_nom,nom_vern,LP_min,LP_max\nERIRUB,Erithacus rubecula,Rougegorge,\"68,5\",76\n"
        val e = LecteurEspeces.lire(csv.reader()).single()
        assertEquals(68.5, e.limites!!.lpMin!!, 0.0)
        assertEquals(76.0, e.limites!!.lpMax!!, 0.0)
    }
}
