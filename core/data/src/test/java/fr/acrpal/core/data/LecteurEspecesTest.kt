package fr.acrpal.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    }

    @Test
    fun `colonnes de bornes v2 reconnues`() {
        val csv = "code,lb_nom,nom_vern,LP_min,LP_max\nERIRUB,Erithacus rubecula,Rougegorge,\"68,5\",76\n"
        val e = LecteurEspeces.lire(csv.reader()).single()
        assertEquals(68.5, e.limites!!.lpMin!!, 0.0)
        assertEquals(76.0, e.limites!!.lpMax!!, 0.0)
    }
}
