package fr.acrpal.core.model

/**
 * Interrupteurs de fonctionnalités (« feature flags »).
 * Permet de livrer du code prêt mais désactivé, puis de l'activer sans refonte.
 */
object Fonctionnalites {
    /**
     * Contrôle des valeurs extrêmes de LP / LT / MA (version 2).
     * Le code est en place (cf. [ControleBiometrie] et le formulaire de saisie) ; il suffira
     * de passer ce drapeau à `true` et de fournir les colonnes LP_min…MA_max dans le CSV.
     */
    const val CONTROLE_VALEURS_EXTREMES: Boolean = false
}
