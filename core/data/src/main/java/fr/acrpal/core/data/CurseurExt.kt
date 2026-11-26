package fr.acrpal.core.data

import android.content.ContentValues
import android.database.Cursor

/*
 * Petites extensions pour lire/écrire des valeurs nullables avec l'API SQLite native,
 * sans répéter getColumnIndexOrThrow / isNull partout.
 */

internal fun Cursor.texte(colonne: String): String? {
    val i = getColumnIndexOrThrow(colonne)
    return if (isNull(i)) null else getString(i)
}

internal fun Cursor.reel(colonne: String): Double? {
    val i = getColumnIndexOrThrow(colonne)
    return if (isNull(i)) null else getDouble(i)
}

internal fun Cursor.entierLong(colonne: String): Long? {
    val i = getColumnIndexOrThrow(colonne)
    return if (isNull(i)) null else getLong(i)
}

/** Parcourt toutes les lignes du curseur, le ferme, et renvoie la liste construite. */
internal inline fun <T> Cursor.lireTout(lecture: (Cursor) -> T): List<T> = use {
    buildList { while (it.moveToNext()) add(lecture(it)) }
}

/** Ajoute une valeur nullable (putNull si null). */
internal fun ContentValues.putOuNull(cle: String, valeur: Any?) {
    when (valeur) {
        null -> putNull(cle)
        is String -> put(cle, valeur)
        is Long -> put(cle, valeur)
        is Int -> put(cle, valeur)
        is Double -> put(cle, valeur)
        is Boolean -> put(cle, if (valeur) 1 else 0)
        else -> error("Type non géré : ${valeur::class}")
    }
}
