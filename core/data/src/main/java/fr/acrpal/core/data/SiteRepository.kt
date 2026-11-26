package fr.acrpal.core.data

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import fr.acrpal.core.model.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Accès aux sites de baguage mémorisés. Toutes les opérations s'exécutent hors thread UI. */
class SiteRepository internal constructor(private val bd: BaseDeDonnees) {

    /** Tous les sites, par ordre alphabétique. */
    suspend fun tous(): List<Site> = withContext(Dispatchers.IO) {
        bd.readableDatabase.query("site", null, null, null, null, null, "nom COLLATE NOCASE")
            .lireTout { c ->
                Site(
                    id = c.entierLong("id")!!,
                    nom = c.texte("nom")!!,
                    latitude = c.reel("latitude"),
                    longitude = c.reel("longitude"),
                )
            }
    }

    /**
     * Ajoute un site, ou le met à jour s'il a déjà un identifiant.
     * @return l'identifiant du site.
     * @throws SiteExistantException si un autre site porte déjà ce nom.
     */
    suspend fun enregistrer(site: Site): Long = withContext(Dispatchers.IO) {
        val valeurs = ContentValues().apply {
            put("nom", site.nom.trim())
            putOuNull("latitude", site.latitude)
            putOuNull("longitude", site.longitude)
        }
        try {
            if (site.id == 0L) {
                bd.writableDatabase.insertOrThrow("site", null, valeurs)
            } else {
                bd.writableDatabase.update("site", valeurs, "id = ?", arrayOf(site.id.toString()))
                site.id
            }
        } catch (e: SQLiteConstraintException) {
            throw SiteExistantException(site.nom)
        }
    }

    suspend fun supprimer(id: Long) = withContext(Dispatchers.IO) {
        bd.writableDatabase.delete("site", "id = ?", arrayOf(id.toString()))
        Unit
    }
}

/** Levée lorsqu'on tente de créer deux sites de même nom. */
class SiteExistantException(nom: String) : Exception("Le site « $nom » existe déjà")
