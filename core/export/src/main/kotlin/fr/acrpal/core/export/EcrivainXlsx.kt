package fr.acrpal.core.export

import java.io.OutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Écriture d'un [Tableau] au format Excel (.xlsx), SANS bibliothèque externe.
 *
 * Un fichier .xlsx est une archive ZIP contenant quelques fichiers XML (norme Office
 * Open XML / ECMA-376). On n'écrit que le strict minimum lisible par Excel, LibreOffice
 * et Google Sheets :
 *  - [Content_Types].xml, _rels/.rels            : déclaration du paquet ;
 *  - xl/workbook.xml, xl/_rels/workbook.xml.rels : classeur à une feuille ;
 *  - xl/styles.xml                                : 2 styles (normal, en-tête en gras) ;
 *  - xl/worksheets/sheet1.xml                     : les données.
 * Les textes sont écrits « en ligne » (inlineStr) : pas de table de chaînes partagées.
 * Les nombres restent de vrais nombres (calculs possibles dans le tableur).
 */
object EcrivainXlsx {

    private const val NOM_FEUILLE = "Captures"

    fun ecrire(tableau: Tableau, sortie: OutputStream) {
        val zip = ZipOutputStream(sortie)
        ajouter(zip, "[Content_Types].xml", CONTENT_TYPES)
        ajouter(zip, "_rels/.rels", RELS)
        ajouter(zip, "xl/workbook.xml", WORKBOOK)
        ajouter(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
        ajouter(zip, "xl/styles.xml", STYLES)
        ajouter(zip, "xl/worksheets/sheet1.xml", feuille(tableau))
        // finish() et non close() : c'est l'appelant qui possède le flux de sortie.
        zip.finish()
        zip.flush()
    }

    private fun ajouter(zip: ZipOutputStream, chemin: String, contenu: String) {
        zip.putNextEntry(ZipEntry(chemin))
        zip.write(contenu.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    /** Construit le XML de la feuille. */
    internal fun feuille(tableau: Tableau): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        // Fige la ligne d'en-tête pour qu'elle reste visible au défilement.
        append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        append("<sheetData>")
        // Ligne 1 : en-têtes en gras (style n°1).
        append("""<row r="1">""")
        tableau.entetes.forEachIndexed { col, titre ->
            append(celluleTexte(reference(col, 1), titre, style = 1))
        }
        append("</row>")
        // Lignes de données.
        tableau.lignes.forEachIndexed { i, ligne ->
            val numLigne = i + 2
            append("""<row r="$numLigne">""")
            ligne.forEachIndexed { col, cellule ->
                val ref = reference(col, numLigne)
                when (cellule) {
                    is Cellule.Vide -> Unit // cellule absente = vide
                    is Cellule.Texte -> append(celluleTexte(ref, cellule.valeur, style = 0))
                    is Cellule.Nombre -> append(
                        """<c r="$ref"><v>${
                            BigDecimal.valueOf(cellule.valeur).stripTrailingZeros().toPlainString()
                        }</v></c>"""
                    )
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun celluleTexte(ref: String, texte: String, style: Int): String {
        val s = if (style != 0) """ s="$style"""" else ""
        return """<c r="$ref" t="inlineStr"$s><is><t xml:space="preserve">${xml(texte)}</t></is></c>"""
    }

    /** Référence de cellule Excel : colonne 0 → « A », 25 → « Z », 26 → « AA »… */
    internal fun reference(colonne: Int, ligne: Int): String {
        var n = colonne + 1
        val lettres = StringBuilder()
        while (n > 0) {
            val reste = (n - 1) % 26
            lettres.insert(0, 'A' + reste)
            n = (n - 1) / 26
        }
        return "$lettres$ligne"
    }

    /** Échappe les caractères spéciaux XML et retire les caractères de contrôle interdits. */
    internal fun xml(texte: String): String = buildString(texte.length) {
        for (c in texte) {
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c < ' ' && c != '\t' && c != '\n' && c != '\r' -> Unit
                else -> append(c)
            }
        }
    }

    // --- Parties fixes du paquet -------------------------------------------------------

    private const val CONTENT_TYPES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
            """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
            """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            """</Types>"""

    private const val RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private const val WORKBOOK =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""" +
            """<sheets><sheet name="$NOM_FEUILLE" sheetId="1" r:id="rId1"/></sheets>""" +
            """</workbook>"""

    private const val WORKBOOK_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
            """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
            """</Relationships>"""

    /** Style 0 = normal ; style 1 = police en gras (en-têtes). */
    private const val STYLES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>""" +
            """</styleSheet>"""
}
