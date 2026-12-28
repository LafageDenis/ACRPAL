package fr.acrpal.core.data

import android.content.ContentValues
import android.database.Cursor
import fr.acrpal.core.model.AgregationMeteo
import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.MesureMeteo
import fr.acrpal.core.model.Meteo
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.RoleBagueur
import fr.acrpal.core.model.StatutReleve
import fr.acrpal.core.model.SuiviGeoNature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Relevés (sessions de baguage) et oiseaux capturés.
 *
 * Chaque oiseau est écrit en base dès sa validation : en cas de batterie vide ou de
 * fermeture de l'application, aucune saisie validée n'est perdue.
 */
class ReleveRepository internal constructor(private val bd: BaseDeDonnees) {

    // ---------------------------------------------------------------- Relevés

    /** Crée un relevé (statut EN_COURS) et renvoie son identifiant. */
    suspend fun creer(releve: Releve): Long = withContext(Dispatchers.IO) {
        val db = bd.writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow("releve", null, ContentValues().apply {
                put("date", releve.date)
                putOuNull("site_id", releve.siteId)
                put("site_nom", releve.siteNom)
                put("protocole", releve.protocole.name)
                put("statut", StatutReleve.EN_COURS.name)
                put("cree_le", System.currentTimeMillis())
                putOuNull("heure_debut", releve.heureDebut)
                putOuNull("lineaire_filets", releve.lineaireFilets)
            })
            releve.bagueurs.forEachIndexed { ordre, b ->
                db.insertOrThrow("releve_bagueur", null, ContentValues().apply {
                    put("releve_id", id); put("ordre", ordre)
                    put("nom", b.nom); put("prenom", b.prenom); put("role", b.role.name)
                })
            }
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    /** Tous les relevés, du plus récent au plus ancien. */
    suspend fun tous(): List<Releve> = withContext(Dispatchers.IO) {
        bd.readableDatabase.query("releve", null, null, null, null, null, "date DESC, cree_le DESC")
            .lireTout { lireReleve(it) }
            .map { it.copy(bagueurs = bagueursDe(it.id)) }
    }

    suspend fun parId(id: Long): Releve? = withContext(Dispatchers.IO) {
        bd.readableDatabase.query("releve", null, "id = ?", arrayOf(id.toString()), null, null, null)
            .lireTout { lireReleve(it) }
            .firstOrNull()
            ?.let { it.copy(bagueurs = bagueursDe(it.id)) }
    }

    /**
     * Clôture le relevé (bouton « Terminer ») et enregistre l'heure de fin.
     * Si l'on termine à nouveau un relevé rouvert (ajout d'oiseaux après coup), l'heure
     * de fin est mise à jour.
     */
    suspend fun terminer(id: Long, heureFin: String) = withContext(Dispatchers.IO) {
        bd.writableDatabase.update(
            "releve",
            ContentValues().apply {
                put("statut", StatutReleve.TERMINE.name)
                put("heure_fin", heureFin)
            },
            "id = ?", arrayOf(id.toString())
        )
        Unit
    }

    /**
     * Identifiant stable du relevé côté GeoNature : celui déjà attribué, sinon un nouveau
     * (enregistré AVANT l'envoi, cf. [SuiviGeoNature.uuid]). [nouveau] = true force un nouvel
     * identifiant (renvoi volontaire d'un relevé déjà envoyé : un second relevé sera créé).
     */
    suspend fun uuidGeoNature(id: Long, nouveau: Boolean = false): String = withContext(Dispatchers.IO) {
        val db = bd.writableDatabase
        val existant = if (nouveau) null else db.rawQuery(
            "SELECT gn_uuid FROM releve WHERE id = ?", arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
        existant ?: java.util.UUID.randomUUID().toString().also { uuid ->
            // L'envoi précédent (id, date) reste affiché tant que le nouveau n'a pas réussi.
            db.update("releve", ContentValues().apply { put("gn_uuid", uuid) }, "id = ?", arrayOf(id.toString()))
        }
    }

    /** Mémorise l'envoi réussi vers GeoNature (relevé GeoNature [idReleve], à [quand]). */
    suspend fun marquerEnvoyeGeoNature(id: Long, idReleve: Int, quand: String) = withContext(Dispatchers.IO) {
        bd.writableDatabase.update("releve", ContentValues().apply {
            put("gn_id_releve", idReleve); put("gn_envoye_le", quand)
        }, "id = ?", arrayOf(id.toString()))
        Unit
    }

    /** Mesures météo déjà prises pendant la session (ordre chronologique). */
    suspend fun mesuresMeteo(id: Long): List<MesureMeteo> = withContext(Dispatchers.IO) {
        lireMesures(id)
    }

    /**
     * Ajoute une mesure météo à la session et recalcule son champ « Météo » (JSON clé-valeur,
     * cf. [Meteo.versJson]). Renvoie la nouvelle météo de la session.
     */
    suspend fun ajouterMesureMeteo(id: Long, mesure: MesureMeteo): Meteo? = withContext(Dispatchers.IO) {
        val db = bd.writableDatabase
        db.beginTransaction()
        try {
            val mesures = (lireMesures(id) + mesure).sortedBy { it.instant }
            val meteo = AgregationMeteo.agreger(mesures)
            db.update("releve", ContentValues().apply {
                put("meteo_mesures", mesures.joinToString("\n") { it.versLigne() })
                putOuNull("meteo", meteo?.versJson())
            }, "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
            meteo
        } finally {
            db.endTransaction()
        }
    }

    private fun lireMesures(id: Long): List<MesureMeteo> =
        bd.readableDatabase.rawQuery("SELECT meteo_mesures FROM releve WHERE id = ?", arrayOf(id.toString()))
            .use { c -> if (c.moveToFirst()) c.getString(0) else null }
            .orEmpty().lines().mapNotNull { MesureMeteo.depuisLigne(it) }

    /** Supprime un relevé et (par cascade) tous ses oiseaux. */
    suspend fun supprimer(id: Long) = withContext(Dispatchers.IO) {
        bd.writableDatabase.delete("releve", "id = ?", arrayOf(id.toString()))
        Unit
    }

    private fun bagueursDe(releveId: Long): List<Bagueur> =
        bd.readableDatabase.query(
            "releve_bagueur", null, "releve_id = ?", arrayOf(releveId.toString()),
            null, null, "ordre"
        ).lireTout { c ->
            Bagueur(
                nom = c.texte("nom")!!, prenom = c.texte("prenom")!!,
                role = RoleBagueur.depuisCode(c.texte("role")),
            )
        }

    private fun lireReleve(c: Cursor) = Releve(
        id = c.entierLong("id")!!,
        date = c.texte("date")!!,
        siteId = c.entierLong("site_id"),
        siteNom = c.texte("site_nom")!!,
        protocole = Protocole.depuisNom(c.texte("protocole")) ?: Protocole.STOC_ROZO,
        bagueurs = emptyList(),
        statut = runCatching { StatutReleve.valueOf(c.texte("statut")!!) }
            .getOrDefault(StatutReleve.EN_COURS),
        heureDebut = c.texte("heure_debut"),
        heureFin = c.texte("heure_fin"),
        lineaireFilets = c.reel("lineaire_filets"),
        geoNature = c.texte("gn_uuid")?.let { uuid ->
            SuiviGeoNature(uuid, c.entierLong("gn_id_releve")?.toInt(), c.texte("gn_envoye_le"))
        },
        meteo = Meteo.depuisJson(c.texte("meteo")),
    )

    // ---------------------------------------------------------------- Oiseaux

    /** Oiseaux d'un relevé, dans l'ordre de saisie. */
    suspend fun oiseaux(releveId: Long): List<Oiseau> = withContext(Dispatchers.IO) {
        bd.readableDatabase.query(
            "oiseau", null, "releve_id = ?", arrayOf(releveId.toString()), null, null, "id"
        ).lireTout { lireOiseau(it) }
    }

    suspend fun oiseau(id: Long): Oiseau? = withContext(Dispatchers.IO) {
        bd.readableDatabase.query("oiseau", null, "id = ?", arrayOf(id.toString()), null, null, null)
            .lireTout { lireOiseau(it) }.firstOrNull()
    }

    /** Insère (id = 0) ou met à jour un oiseau. Renvoie son identifiant. */
    suspend fun enregistrerOiseau(o: Oiseau): Long = withContext(Dispatchers.IO) {
        val v = ContentValues().apply {
            put("releve_id", o.releveId)
            putOuNull("heure", o.heure)
            putOuNull("latitude", o.latitude)
            putOuNull("longitude", o.longitude)
            put("action", o.action)
            putOuNull("centre", o.centre)
            putOuNull("bague", o.bague)
            putOuNull("espece", o.espece)
            putOuNull("sexe", o.sexe)
            put("age", o.age)
            putOuNull("lp", o.lp)
            putOuNull("lt", o.lt)
            putOuNull("ma", o.ma)
            putOuNull("ad", o.ad)
            putOuNull("bg", o.bg)
            putOuNull("cond_repr", o.condRepr)
            putOuNull("circ_repr", o.circRepr)
            put("pc", if (o.pc) 1 else 0)
            put("pi", if (o.pi) 1 else 0)
            putOuNull("es", o.es)
            putOuNull("mu", o.mu)
            putOuNull("nf", o.nf)
            putOuNull("memo", o.memo)
        }
        val db = bd.writableDatabase
        if (o.id == 0L) {
            db.insertOrThrow("oiseau", null, v)
        } else {
            db.update("oiseau", v, "id = ?", arrayOf(o.id.toString()))
            o.id
        }
    }

    /**
     * Nombre d'oiseaux capturés par code espèce, tous relevés confondus.
     * Sert à proposer en premier les espèces les plus fréquentes.
     */
    suspend fun capturesParEspece(): Map<String, Int> = compterPar("espece")

    /**
     * Nombre d'oiseaux saisis par code AGE, tous relevés confondus.
     * Sert à proposer en premier les âges les plus fréquents.
     */
    suspend fun capturesParAge(): Map<String, Int> = compterPar("age")

    /** Nombre d'oiseaux par valeur non nulle de [colonne] (nom de colonne interne, jamais saisi). */
    private suspend fun compterPar(colonne: String): Map<String, Int> = withContext(Dispatchers.IO) {
        bd.readableDatabase.rawQuery(
            "SELECT $colonne, COUNT(*) FROM oiseau WHERE $colonne IS NOT NULL GROUP BY $colonne", null
        ).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) }
        }
    }

    suspend fun supprimerOiseau(id: Long) = withContext(Dispatchers.IO) {
        bd.writableDatabase.delete("oiseau", "id = ?", arrayOf(id.toString()))
        Unit
    }

    private fun lireOiseau(c: Cursor) = Oiseau(
        id = c.entierLong("id")!!,
        releveId = c.entierLong("releve_id")!!,
        heure = c.texte("heure"),
        latitude = c.reel("latitude"),
        longitude = c.reel("longitude"),
        action = c.texte("action")!!,
        centre = c.texte("centre"),
        bague = c.texte("bague"),
        espece = c.texte("espece"),
        sexe = c.texte("sexe"),
        age = c.texte("age")!!,
        lp = c.reel("lp"),
        lt = c.reel("lt"),
        ma = c.reel("ma"),
        ad = c.texte("ad"),
        bg = c.texte("bg"),
        condRepr = c.texte("cond_repr"),
        circRepr = c.texte("circ_repr"),
        pc = c.entierLong("pc") == 1L,
        pi = c.entierLong("pi") == 1L,
        es = c.texte("es"),
        mu = c.texte("mu"),
        nf = c.entierLong("nf")?.toInt(),
        memo = c.texte("memo"),
    )
}
