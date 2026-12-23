package fr.acrpal.core.data

import fr.acrpal.core.model.Espece
import fr.acrpal.core.model.LimitesBiometriques
import fr.acrpal.core.model.ZoneEspece
import java.io.Reader

/**
 * Lecture du référentiel des espèces (fichier CSV, séparateur « , », UTF-8).
 *
 * Colonnes obligatoires : `code`, `lb_nom`. Colonnes facultatives : `nom_vern`, `LOC`
 * (FRANCE ou MONDE, cf. outils/ajouter_loc.py), `CD_REF` (identifiant TAXREF, cf.
 * outils/ajouter_cdref.py).
 * Colonnes facultatives (version 2) : `LP_min`, `LP_max`, `LT_min`, `LT_max`,
 * `MA_min`, `MA_max`. Les colonnes sont repérées par leur NOM (l'ordre importe peu),
 * ce qui permettra d'ajouter les bornes biométriques sans modifier le code.
 *
 * Les doublons de code (même taxon, nom vernaculaire différent) sont fusionnés : la
 * première occurrence est conservée.
 */
object LecteurEspeces {

    fun lire(reader: Reader): List<Espece> {
        val lignes = reader.buffered().lineSequence().iterator()
        if (!lignes.hasNext()) return emptyList()
        val entete = decouper(lignes.next().removePrefix("﻿")).map { it.trim() }
        // Recherche des colonnes sans tenir compte de la casse.
        fun index(nom: String) = entete.indexOfFirst { it.equals(nom, ignoreCase = true) }
        val iCode = index("code")
        val iNom = index("lb_nom")
        val iVern = index("nom_vern")
        val iLoc = index("LOC")
        val iCdRef = index("CD_REF")
        require(iCode >= 0 && iNom >= 0) { "Colonnes « code » et « lb_nom » requises" }
        val iBornes = listOf("LP_min", "LP_max", "LT_min", "LT_max", "MA_min", "MA_max").map(::index)
        val avecBornes = iBornes.any { it >= 0 }

        val parCode = LinkedHashMap<String, Espece>()
        while (lignes.hasNext()) {
            val ligne = lignes.next()
            if (ligne.isBlank()) continue
            val champs = decouper(ligne)
            val code = champs.getOrNull(iCode)?.trim()?.uppercase().orEmpty()
            if (code.isEmpty() || code in parCode) continue
            val limites = if (avecBornes) {
                val b = iBornes.map { i -> champs.getOrNull(i)?.let(::nombre) }
                LimitesBiometriques(b[0], b[1], b[2], b[3], b[4], b[5])
            } else null
            parCode[code] = Espece(
                code = code,
                lbNom = champs.getOrNull(iNom)?.trim().orEmpty(),
                nomVern = champs.getOrNull(iVern)?.trim().orEmpty(),
                limites = limites,
                loc = if (iLoc >= 0) ZoneEspece.depuisCode(champs.getOrNull(iLoc)) else null,
                cdRef = if (iCdRef >= 0) champs.getOrNull(iCdRef)?.trim()?.toIntOrNull()?.takeIf { it > 0 } else null,
            )
        }
        return parCode.values.toList()
    }

    /** Convertit un texte en nombre (accepte « , » ou « . » comme séparateur décimal). */
    private fun nombre(texte: String): Double? = texte.trim().replace(',', '.').toDoubleOrNull()

    /**
     * Découpe une ligne CSV en respectant les guillemets (un champ entre guillemets peut
     * contenir des virgules ; « "" » représente un guillemet).
     */
    internal fun decouper(ligne: String, separateur: Char = ','): List<String> {
        val champs = mutableListOf<String>()
        val courant = StringBuilder()
        var entreGuillemets = false
        var i = 0
        while (i < ligne.length) {
            val c = ligne[i]
            when {
                c == '"' && entreGuillemets && i + 1 < ligne.length && ligne[i + 1] == '"' -> {
                    courant.append('"'); i++
                }
                c == '"' -> entreGuillemets = !entreGuillemets
                c == separateur && !entreGuillemets -> {
                    champs += courant.toString(); courant.clear()
                }
                else -> courant.append(c)
            }
            i++
        }
        champs += courant.toString()
        return champs
    }
}
