package fr.acrpal.core.model

/**
 * Élément d'une liste de codes (menu déroulant).
 *
 * @property code    valeur affichée dans le menu déroulant ET écrite dans le fichier exporté
 *                   (texte avant les « : » dans le cahier des charges).
 * @property libelle explication du code (texte après les « : » ; non affichée dans
 *                   l'application). Peut être vide.
 */
data class CodeLibelle(val code: String, val libelle: String = "") {
    /** Le menu déroulant n'affiche que le code. */
    override fun toString(): String = code
}

/** Recherche un élément par son code dans une liste (null si absent ou code vide). */
fun List<CodeLibelle>.parCode(code: String?): CodeLibelle? =
    if (code.isNullOrEmpty()) null else firstOrNull { it.code == code }
