package fr.acrpal.core.geonature

// Accès commodes aux valeurs lues (null si absentes ou d'un autre type).
@Suppress("UNCHECKED_CAST")
internal fun Any?.objet(): Map<String, Any?>? = this as? Map<String, Any?>
@Suppress("UNCHECKED_CAST")
internal fun Any?.tableau(): List<Any?>? = this as? List<Any?>
internal fun Map<String, Any?>.texte(cle: String): String? = this[cle] as? String
internal fun Map<String, Any?>.entier(cle: String): Int? = when (val v = this[cle]) {
    is Number -> v.toInt()
    is String -> v.toIntOrNull()
    else -> null
}
