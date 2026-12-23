package fr.acrpal.core.data

import fr.acrpal.core.model.Espece
import fr.acrpal.core.model.LimitesBiometriques
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Lecture des fourchettes biométriques par espèce (`assets/biometrie.csv`).
 *
 * Format attendu (export tableur) : séparateur tabulation, « ; » ou « , » (détecté sur
 * l'en-tête), virgule ou point décimal, encodage UTF-8 ou Windows-1252 / Latin-1.
 * Colonnes repérées par leur nom (casse ignorée) : `CODE_CRBPO`, `ESPECE_FR`,
 * `MinLP`, `MaxLP`, `MinLT`, `MaxLT`, `MinMA`, `MaxMA`. Une cellule vide = borne absente.
 */
object LecteurBiometrie {

    /** Une ligne du fichier. */
    data class Ligne(val code: String, val nomFr: String, val limites: LimitesBiometriques)

    /** Décode le fichier : UTF-8 si valide, sinon Windows-1252 (export Excel courant). */
    fun decoder(octets: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(octets)).toString()
    } catch (_: CharacterCodingException) {
        String(octets, Charset.forName("windows-1252"))
    }

    fun lire(texte: String): List<Ligne> {
        val lignes = texte.removePrefix("﻿").lineSequence().map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }.toList()
        if (lignes.isEmpty()) return emptyList()
        val sep = listOf('\t', ';', ',').maxBy { s -> lignes[0].count { it == s } }
        val entete = LecteurEspeces.decouper(lignes[0], sep).map { it.trim() }
        fun index(nom: String) = entete.indexOfFirst { it.equals(nom, ignoreCase = true) }
        val iCode = index("CODE_CRBPO")
        require(iCode >= 0) { "Colonne « CODE_CRBPO » requise" }
        val iNom = index("ESPECE_FR")
        val iBornes = listOf("MinLP", "MaxLP", "MinLT", "MaxLT", "MinMA", "MaxMA").map(::index)

        return lignes.drop(1).mapNotNull { ligne ->
            val champs = LecteurEspeces.decouper(ligne, sep)
            val code = champs.getOrNull(iCode)?.trim()?.uppercase().orEmpty()
            if (code.isEmpty()) return@mapNotNull null
            val b = iBornes.map { i -> champs.getOrNull(i)?.trim()?.replace(',', '.')?.toDoubleOrNull() }
            Ligne(code, champs.getOrNull(iNom)?.trim().orEmpty(), LimitesBiometriques(b[0], b[1], b[2], b[3], b[4], b[5]))
        }
    }

    /**
     * Attache les fourchettes aux espèces du référentiel. Rapprochement par code, puis,
     * à défaut, par nom vernaculaire (ex. PTYRUP du fichier = HIRRUP du référentiel).
     * Les espèces absentes du fichier gardent leurs limites (null : pas de contrôle).
     */
    fun appliquer(especes: List<Espece>, lignes: List<Ligne>): List<Espece> {
        val codes = especes.mapTo(HashSet()) { it.code }
        val parCode = HashMap<String, LimitesBiometriques>()
        val parNom = HashMap<String, LimitesBiometriques>()
        lignes.forEach { l ->
            if (l.code in codes) parCode[l.code] = l.limites
            else if (l.nomFr.isNotEmpty()) parNom[l.nomFr.lowercase()] = l.limites
        }
        return especes.map { e ->
            val limites = parCode[e.code] ?: parNom[e.nomVern.lowercase()]
            if (limites != null) e.copy(limites = limites) else e
        }
    }
}
