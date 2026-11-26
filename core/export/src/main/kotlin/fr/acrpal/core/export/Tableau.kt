package fr.acrpal.core.export

/** Cellule d'un tableau d'export : texte, nombre ou vide. */
sealed interface Cellule {
    data class Texte(val valeur: String) : Cellule
    data class Nombre(val valeur: Double) : Cellule
    data object Vide : Cellule
}

/**
 * Tableau neutre (indépendant du format) : une ligne d'en-tête + des lignes de données.
 * Le même tableau alimente l'écrivain CSV et l'écrivain XLSX.
 */
data class Tableau(val entetes: List<String>, val lignes: List<List<Cellule>>)

/** Formats d'export proposés à l'utilisateur. */
enum class FormatExport(val libelle: String, val extension: String, val typeMime: String) {
    CSV("CSV", "csv", "text/csv"),
    EXCEL(
        "EXCEL", "xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
}
