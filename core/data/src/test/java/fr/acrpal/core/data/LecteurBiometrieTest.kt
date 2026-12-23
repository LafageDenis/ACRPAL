package fr.acrpal.core.data

import fr.acrpal.core.model.ControleBiometrie
import fr.acrpal.core.model.Mesure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LecteurBiometrieTest {

    private val especes = File("src/main/assets/especes.csv").reader().use { LecteurEspeces.lire(it) }
    private val lignes = LecteurBiometrie.lire(LecteurBiometrie.decoder(File("src/main/assets/biometrie.csv").readBytes()))
    private val avecBornes = LecteurBiometrie.appliquer(especes, lignes).associateBy { it.code }

    @Test
    fun `fichier fourni lu entierement`() {
        assertEquals(145, lignes.size)
        val acrsch = lignes.first { it.code == "ACRSCH" }
        assertEquals("Phragmite des joncs", acrsch.nomFr) // accents décodés (Windows-1252)
        assertEquals(60.0, acrsch.limites.lpMin!!, 0.0)
        assertEquals(22.5, acrsch.limites.ltMax!!, 0.0) // virgule décimale
        assertEquals(17.5, acrsch.limites.maMax!!, 0.0)
        assertTrue(lignes.first { it.code == "AEGCAU" }.nomFr.startsWith("Mésange"))
    }

    @Test
    fun `fourchettes attachees aux especes, rapprochement par nom a defaut de code`() {
        assertEquals(69.0, avecBornes.getValue("ACRSCH").limites!!.lpMax!!, 0.0)
        // PTYRUP (fichier) = HIRRUP (référentiel), Hirondelle de rochers.
        assertEquals(121.0, avecBornes.getValue("HIRRUP").limites!!.lpMin!!, 0.0)
        // Espèce non couverte : pas de limites, donc pas de contrôle.
        assertNull(avecBornes.getValue("ABEABE").limites)
        assertFalse(ControleBiometrie.estExtreme(Mesure.LP, 999.0, avecBornes.getValue("ABEABE").limites, actif = true))
        // Toutes les lignes du fichier trouvent une espèce.
        assertEquals(lignes.size, avecBornes.values.count { it.limites != null })
    }

    @Test
    fun `utf8 et point-virgule acceptes`() {
        val texte = "CODE_CRBPO;ESPECE_FR;MinLP;MaxLP;MinLT;MaxLT;MinMA;MaxMA\r\nERIRUB;Rougegorge;68;76;;;14,5;\r\n"
        val l = LecteurBiometrie.lire(LecteurBiometrie.decoder(texte.toByteArray())).single()
        assertEquals("ERIRUB", l.code)
        assertNull(l.limites.ltMin)
        assertEquals(14.5, l.limites.maMin!!, 0.0)
        assertNull(l.limites.maMax)
    }
}
