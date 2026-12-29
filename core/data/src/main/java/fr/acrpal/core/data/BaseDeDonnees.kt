package fr.acrpal.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Base SQLite locale, gérée avec l'API native d'Android (SQLiteOpenHelper).
 *
 * Pourquoi pas Room ? Room impose un processeur d'annotations (KSP) et ajoute du code
 * généré + une dépendance d'exécution. Le schéma ici est petit et stable : quelques
 * requêtes écrites à la main suffisent et gardent l'APK léger.
 *
 * Toutes les données restent sur le téléphone : l'application fonctionne hors connexion,
 * sur le terrain. Seul l'envoi vers GeoNature, déclenché par l'utilisateur, utilise le réseau.
 */
internal class BaseDeDonnees(context: Context) :
    SQLiteOpenHelper(context.applicationContext, NOM, null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        // Active les clés étrangères : supprimer un relevé supprime ses oiseaux.
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE site (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nom TEXT NOT NULL UNIQUE COLLATE NOCASE,
                latitude REAL,
                longitude REAL)"""
        )
        db.execSQL(
            """CREATE TABLE bagueur (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nom TEXT NOT NULL,
                prenom TEXT NOT NULL,
                role TEXT NOT NULL DEFAULT 'BG',
                UNIQUE (nom, prenom) ON CONFLICT IGNORE)"""
        )
        db.execSQL(
            """CREATE TABLE releve (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date TEXT NOT NULL,
                site_id INTEGER,
                site_nom TEXT NOT NULL,
                protocole TEXT NOT NULL,
                statut TEXT NOT NULL,
                cree_le INTEGER NOT NULL,
                heure_debut TEXT,
                heure_fin TEXT,
                lineaire_filets REAL,
                gn_uuid TEXT,
                gn_id_releve INTEGER,
                gn_envoye_le TEXT,
                meteo TEXT,
                meteo_mesures TEXT)"""
        )
        // Équipe d'un relevé : copie (nom, prénom) pour que le relevé ne dépende pas
        // de modifications ultérieures de la liste des bagueurs.
        db.execSQL(
            """CREATE TABLE releve_bagueur (
                releve_id INTEGER NOT NULL REFERENCES releve(id) ON DELETE CASCADE,
                ordre INTEGER NOT NULL,
                nom TEXT NOT NULL,
                prenom TEXT NOT NULL,
                role TEXT NOT NULL DEFAULT 'BG',
                PRIMARY KEY (releve_id, ordre))"""
        )
        creerTableOiseau(db)
        creerTableBrouillon(db)
    }

    /** Table des oiseaux (une ligne = un oiseau capturé). La bague est un TEXTE (v2). */
    private fun creerTableOiseau(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE oiseau (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                releve_id INTEGER NOT NULL REFERENCES releve(id) ON DELETE CASCADE,
                heure TEXT, latitude REAL, longitude REAL,
                action TEXT NOT NULL, centre TEXT, bague TEXT, espece TEXT, sexe TEXT,
                age TEXT NOT NULL, lp REAL, lt REAL, ma REAL, ad TEXT, bg TEXT,
                cond_repr TEXT, circ_repr TEXT,
                pc INTEGER NOT NULL DEFAULT 0, pi INTEGER NOT NULL DEFAULT 0,
                es TEXT, mu TEXT, nf INTEGER, memo TEXT)"""
        )
        db.execSQL("CREATE INDEX idx_oiseau_releve ON oiseau(releve_id)")
    }

    /**
     * Oiseaux en cours de saisie (saisie de plusieurs oiseaux en parallèle, v12). Les
     * valeurs du formulaire sont stockées telles que saisies, en JSON (`champs`). Supprimer
     * le relevé, ou l'oiseau modifié, supprime le brouillon.
     */
    private fun creerTableBrouillon(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE brouillon (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                releve_id INTEGER NOT NULL REFERENCES releve(id) ON DELETE CASCADE,
                oiseau_id INTEGER REFERENCES oiseau(id) ON DELETE CASCADE,
                heure TEXT, latitude REAL, longitude REAL,
                bague_proposee TEXT,
                champs TEXT)"""
        )
    }

    /**
     * Migrations successives : chaque étape fait passer la base d'une version à la
     * suivante, sans jamais perdre de données.
     */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) migrerVersV2(db)
        // v2 → v3 : heure de début de session.
        if (oldVersion < 3) db.execSQL("ALTER TABLE releve ADD COLUMN heure_debut TEXT")
        // v3 → v4 : heure de fin de session (bouton « Terminer »).
        if (oldVersion < 4) db.execSQL("ALTER TABLE releve ADD COLUMN heure_fin TEXT")
        // v4 → v5 : rôle des bagueurs (BG ou SG) ; les bagueurs existants deviennent BG.
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE bagueur ADD COLUMN role TEXT NOT NULL DEFAULT 'BG'")
            db.execSQL("ALTER TABLE releve_bagueur ADD COLUMN role TEXT NOT NULL DEFAULT 'BG'")
        }
        // v5 → v6 : (version de test) colonne oiseau.role, abandonnée ensuite : le rôle
        // est porté par les bagueurs de la session. Rien à faire ; une base déjà en v6
        // garde simplement cette colonne inutilisée.
        // v6 → v7 : commentaire libre MEMO. La table a pu être recréée avec la colonne
        // par migrerVersV2 (base v1) : on ne l'ajoute que si elle manque.
        if (oldVersion < 7 && !aLaColonne(db, "oiseau", "memo")) {
            db.execSQL("ALTER TABLE oiseau ADD COLUMN memo TEXT")
        }
        // v7 → v8 : linéaire de filets de la session (m).
        if (oldVersion < 8) db.execSQL("ALTER TABLE releve ADD COLUMN lineaire_filets REAL")
        // v8 → v9 : CENTRE (centre de baguage émetteur, code EURING). Les oiseaux déjà
        // saisis avec une bague reçoivent FRP (valeur par défaut). La table a pu être
        // recréée avec la colonne par migrerVersV2 (base v1) : on ne l'ajoute que si elle manque.
        if (oldVersion < 9) {
            if (!aLaColonne(db, "oiseau", "centre")) db.execSQL("ALTER TABLE oiseau ADD COLUMN centre TEXT")
            db.execSQL("UPDATE oiseau SET centre = 'FRP' WHERE centre IS NULL AND bague IS NOT NULL")
        }
        // v9 → v10 : suivi de l'envoi vers GeoNature (uuid du relevé, id GeoNature, date).
        if (oldVersion < 10) {
            db.execSQL("ALTER TABLE releve ADD COLUMN gn_uuid TEXT")
            db.execSQL("ALTER TABLE releve ADD COLUMN gn_id_releve INTEGER")
            db.execSQL("ALTER TABLE releve ADD COLUMN gn_envoye_le TEXT")
        }
        // v10 → v11 : météo de la session (JSON clé-valeur) et mesures OpenWeather brutes.
        if (oldVersion < 11) {
            db.execSQL("ALTER TABLE releve ADD COLUMN meteo TEXT")
            db.execSQL("ALTER TABLE releve ADD COLUMN meteo_mesures TEXT")
        }
        // v11 → v12 : oiseaux en cours de saisie (plusieurs oiseaux en parallèle).
        if (oldVersion < 12) creerTableBrouillon(db)
    }

    /** Vrai si [table] possède déjà la colonne [colonne]. */
    private fun aLaColonne(db: SQLiteDatabase, table: String, colonne: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val i = c.getColumnIndexOrThrow("name")
            generateSequence { if (c.moveToNext()) c.getString(i) else null }.any { it == colonne }
        }

    /**
     * v1 → v2 : la colonne `bague` passe d'entier à texte (codes avec lettres).
     * SQLite ne sait pas changer le type d'une colonne : on recrée la table et on y
     * recopie les données (les anciens numéros deviennent du texte, ex. 1234 → « 1234 »).
     */
    private fun migrerVersV2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE oiseau RENAME TO oiseau_v1")
        db.execSQL("DROP INDEX IF EXISTS idx_oiseau_releve")
        creerTableOiseau(db)
        db.execSQL(
            """INSERT INTO oiseau (id, releve_id, heure, latitude, longitude, action, bague,
                espece, sexe, age, lp, lt, ma, ad, bg, cond_repr, circ_repr, pc, pi, es, mu, nf)
               SELECT id, releve_id, heure, latitude, longitude, action, CAST(bague AS TEXT),
                espece, sexe, age, lp, lt, ma, ad, bg, cond_repr, circ_repr, pc, pi, es, mu, nf
               FROM oiseau_v1"""
        )
        db.execSQL("DROP TABLE oiseau_v1")
    }

    companion object {
        private const val NOM = "acrpal.db"
        private const val VERSION = 12
    }
}
