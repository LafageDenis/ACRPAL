package fr.acrpal.core.export

import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.RoleBagueur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ExportTest {

    private val releve = Releve(
        id = 1, date = "2026-05-12", siteId = 1, siteNom = "Marais; nord",
        protocole = Protocole.STOC_ROZO,
        bagueurs = listOf(
            Bagueur(nom = "Martin", prenom = "Paul"),
            Bagueur(nom = "Lafon", prenom = "Denise", role = RoleBagueur.SG),
        ),
        heureDebut = "06:05",
        heureFin = "11:40",
        lineaireFilets = 120.0,
    )
    private val oiseau = Oiseau(
        releveId = 1, heure = "07:15", action = "B", centre = "FRP", bague = "FR0012345", espece = "ERIRUB",
        age = "1A", lp = 72.5, ma = 16.0, pc = true, mu = "0",
        memo = "Bague usée; à vérifier",
    )

    @Test
    fun `reprise R sur bague virtuelle - baguage B genere a l'export`() {
        val mort = Oiseau(
            releveId = 1, heure = "07:51", action = "R", centre = "FRP", bague = "O7501046",
            espece = "SYLATR", age = "1A", condRepr = "8", circRepr = "08", es = "MORT", ma = 17.2,
        )
        val deja = Oiseau(releveId = 1, heure = "09:50", action = "R", centre = "FRP", bague = "4201154",
            espece = "PARCAE", age = "+1A", condRepr = "8", circRepr = "08", es = "MORT")
        val lignes = ConstructeurTableau.avecBaguagesVirtuels(releve, listOf(oiseau, mort, deja))
        assertEquals(listOf("B", "B", "R", "R"), lignes.map { it.action })
        val b = lignes[1]
        assertEquals(mort.copy(action = "B", heure = "07:50", es = "0", condRepr = null, circRepr = null), b)
        assertEquals(mort, lignes[2])
        // Dans le fichier : la ligne B virtuelle précède le R.
        val t = ConstructeurTableau.construire(releve, listOf(mort))
        val iAction = ConstructeurTableau.ENTETES.indexOf("ACTION")
        val iHeure = ConstructeurTableau.ENTETES.indexOf("HEURE")
        assertEquals(listOf(Cellule.Texte("B"), Cellule.Texte("R")), t.lignes.map { it[iAction] })
        assertEquals(listOf(Cellule.Texte("07:50"), Cellule.Texte("07:51")), t.lignes.map { it[iHeure] })
    }

    @Test
    fun `csv a la francaise`() {
        val out = ByteArrayOutputStream()
        Exporteur.exporter(releve, listOf(oiseau), FormatExport.CSV, out)
        val lignes = out.toString(Charsets.UTF_8).removePrefix("﻿").split("\r\n")
        assertEquals(ConstructeurTableau.ENTETES.joinToString(";"), lignes[0])
        val champs = lignes[1]
        assertTrue(champs, champs.startsWith("2026-05-12;\"Marais; nord\";STOC ROZO;MP (BG), LD (SG);06:05;11:40;120;07:15;;;B;FRP;FR0012345;ERIRUB;;1A;72,5;;16;"))
        // MEMO en dernière colonne, entre guillemets car il contient le séparateur.
        assertTrue(champs, champs.endsWith(";0;;\"Bague usée; à vérifier\""))
    }

    @Test
    fun `xlsx contient les parties attendues`() {
        val out = ByteArrayOutputStream()
        Exporteur.exporter(releve, listOf(oiseau), FormatExport.EXCEL, out)
        val noms = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z ->
            while (true) noms += (z.nextEntry ?: break).name
        }
        assertTrue(noms.containsAll(listOf("[Content_Types].xml", "xl/workbook.xml", "xl/worksheets/sheet1.xml")))
    }

    @Test
    fun `references de cellules`() {
        assertEquals("A1", EcrivainXlsx.reference(0, 1))
        assertEquals("Z3", EcrivainXlsx.reference(25, 3))
        assertEquals("AA2", EcrivainXlsx.reference(26, 2))
    }

    @Test
    fun `nom de fichier`() {
        assertEquals("baguage_2026-05-12_Marais_nord.xlsx", ConstructeurTableau.nomFichier(releve, FormatExport.EXCEL))
    }
}
