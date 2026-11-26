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
 * Toutes les données restent sur le téléphone (aucun réseau) : l'application fonctionne
 * hors connexion, sur le terrain.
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
                cree_le INTEGER NOT NULL)"""
        )
        // Équipe d'un relevé : copie (nom, prénom) pour que le relevé ne dépende pas
        // de modifications ultérieures de la liste des bagueurs.
        db.execSQL(
            """CREATE TABLE releve_bagueur (
                releve_id INTEGER NOT NULL REFERENCES releve(id) ON DELETE CASCADE,
                ordre INTEGER NOT NULL,
                nom TEXT NOT NULL,
                prenom TEXT NOT NULL,
                PRIMARY KEY (releve_id, ordre))"""
        )
        db.execSQL(
            """CREATE TABLE oiseau (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                releve_id INTEGER NOT NULL REFERENCES releve(id) ON DELETE CASCADE,
                heure TEXT, latitude REAL, longitude REAL,
                action TEXT NOT NULL, bague INTEGER, espece TEXT, sexe TEXT,
                age TEXT NOT NULL, lp REAL, lt REAL, ma REAL, ad TEXT, bg TEXT,
                cond_repr TEXT, circ_repr TEXT,
                pc INTEGER NOT NULL DEFAULT 0, pi INTEGER NOT NULL DEFAULT 0,
                es TEXT, mu TEXT, nf INTEGER)"""
        )
        db.execSQL("CREATE INDEX idx_oiseau_releve ON oiseau(releve_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 : aucune migration. Les futures migrations s'ajouteront ici,
        // étape par étape (if (oldVersion < 2) { ... }), sans jamais perdre de données.
    }

    companion object {
        private const val NOM = "acrpal.db"
        private const val VERSION = 1
    }
}
