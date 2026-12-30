package fr.acrpal.core.ui

import androidx.fragment.app.Fragment

/**
 * Contrat de navigation entre écrans.
 *
 * Les modules « feature » ne se connaissent pas entre eux : ils demandent une navigation
 * via cette interface, implémentée par l'activité unique du module `app`. On évite ainsi
 * les dépendances croisées et la bibliothèque Navigation (graphe XML + code généré).
 */
interface Navigateur {
    /** Écran d'accueil (choix du site, du protocole, des bagueurs, de la date). */
    fun versAccueil()

    /** Table 1 : liste des oiseaux d'un relevé. */
    fun versListeOiseaux(releveId: Long)

    /**
     * Saisie des oiseaux : ouvre un nouvel oiseau (oiseauId = 0) ou la modification d'un
     * oiseau, en plus des oiseaux déjà en cours de saisie dans le relevé.
     */
    fun versSaisieOiseau(releveId: Long, oiseauId: Long = 0)

    /** Reprend les oiseaux en cours de saisie du relevé (sans en ouvrir de nouveau). */
    fun reprendreSaisie(releveId: Long)

    /** Table 2 : « Mes relevés ». */
    fun versMesReleves()

    /** Écran des paramètres. */
    fun versParametres()

    /** Revient à l'écran précédent. */
    fun retour()
}

/** Accès au navigateur depuis n'importe quel fragment. */
val Fragment.navigateur: Navigateur
    get() = requireActivity() as Navigateur

/** Définit le titre affiché dans la barre du haut. */
fun Fragment.definirTitre(titre: CharSequence) {
    requireActivity().title = titre
}
