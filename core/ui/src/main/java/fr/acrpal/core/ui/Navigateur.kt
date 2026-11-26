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

    /** Formulaire de saisie d'un oiseau (oiseauId = 0 pour un nouvel oiseau). */
    fun versSaisieOiseau(releveId: Long, oiseauId: Long = 0)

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
