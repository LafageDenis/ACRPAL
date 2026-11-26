package fr.acrpal.core.data

import android.content.ContentValues
import fr.acrpal.core.model.Bagueur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bagueurs connus (mémorisés dès qu'ils sont saisis une première fois). Permet de les
 * reproposer et de définir un bagueur par défaut dans les paramètres.
 */
class BagueurRepository internal constructor(private val bd: BaseDeDonnees) {

    suspend fun tous(): List<Bagueur> = withContext(Dispatchers.IO) {
        bd.readableDatabase.query(
            "bagueur", null, null, null, null, null,
            "nom COLLATE NOCASE, prenom COLLATE NOCASE"
        ).lireTout { c ->
            Bagueur(id = c.entierLong("id")!!, nom = c.texte("nom")!!, prenom = c.texte("prenom")!!)
        }
    }

    /**
     * Enregistre un bagueur s'il n'existe pas déjà (même nom et prénom).
     * @return le bagueur avec son identifiant.
     */
    suspend fun ajouter(nom: String, prenom: String): Bagueur = withContext(Dispatchers.IO) {
        val n = nom.trim()
        val p = prenom.trim()
        val db = bd.writableDatabase
        // ON CONFLICT IGNORE (cf. schéma) : pas de doublon, pas d'exception.
        db.insert("bagueur", null, ContentValues().apply { put("nom", n); put("prenom", p) })
        db.query("bagueur", arrayOf("id"), "nom = ? AND prenom = ?", arrayOf(n, p), null, null, null)
            .use { c -> c.moveToFirst(); Bagueur(id = c.getLong(0), nom = n, prenom = p) }
    }

    suspend fun supprimer(id: Long) = withContext(Dispatchers.IO) {
        bd.writableDatabase.delete("bagueur", "id = ?", arrayOf(id.toString()))
        Unit
    }
}
