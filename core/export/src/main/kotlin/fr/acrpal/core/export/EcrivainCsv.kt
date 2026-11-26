package fr.acrpal.core.export

import java.io.OutputStream
import java.math.BigDecimal

/**
 * Écriture d'un [Tableau] au format CSV « à la française » :
 * - séparateur de colonnes « ; » et séparateur décimal « , » (ouverture directe dans
 *   Excel / LibreOffice configurés en français, lecture par `read.csv2` sous R) ;
 * - encodage UTF-8 précédé d'un BOM (sinon Excel affiche mal les accents) ;
 * - fins de ligne CRLF (norme RFC 4180) ;
 * - champs entourés de guillemets uniquement si nécessaire.
 */
object EcrivainCsv {

    private const val SEPARATEUR = ';'
    private const val FIN_LIGNE = "\r\n"
    private val BOM_UTF8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun ecrire(tableau: Tableau, sortie: OutputStream) {
        sortie.write(BOM_UTF8)
        val writer = sortie.bufferedWriter(Charsets.UTF_8)
        writer.write(tableau.entetes.joinToString(SEPARATEUR.toString()) { echapper(it) })
        writer.write(FIN_LIGNE)
        for (ligne in tableau.lignes) {
            writer.write(ligne.joinToString(SEPARATEUR.toString()) { formater(it) })
            writer.write(FIN_LIGNE)
        }
        writer.flush()
    }

    /** Représentation textuelle d'une cellule. */
    internal fun formater(cellule: Cellule): String = when (cellule) {
        is Cellule.Vide -> ""
        is Cellule.Texte -> echapper(cellule.valeur)
        // toPlainString évite la notation scientifique ; on remplace le point décimal.
        is Cellule.Nombre -> BigDecimal.valueOf(cellule.valeur).stripTrailingZeros()
            .toPlainString().replace('.', ',')
    }

    /** Ajoute des guillemets si le texte contient un séparateur, un guillemet ou un saut de ligne. */
    internal fun echapper(texte: String): String =
        if (texte.any { it == SEPARATEUR || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + texte.replace("\"", "\"\"") + "\""
        } else {
            texte
        }
}
