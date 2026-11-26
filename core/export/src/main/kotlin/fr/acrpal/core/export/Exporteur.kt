package fr.acrpal.core.export

import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Releve
import java.io.OutputStream

/** Point d'entrée unique du module : exporte un relevé dans le format demandé. */
object Exporteur {
    fun exporter(releve: Releve, oiseaux: List<Oiseau>, format: FormatExport, sortie: OutputStream) {
        val tableau = ConstructeurTableau.construire(releve, oiseaux)
        when (format) {
            FormatExport.CSV -> EcrivainCsv.ecrire(tableau, sortie)
            FormatExport.EXCEL -> EcrivainXlsx.ecrire(tableau, sortie)
        }
    }
}
