package fr.acrpal.core.model

/**
 * Interrupteurs de fonctionnalités (« feature flags »).
 * Permet de livrer du code prêt mais désactivé, puis de l'activer sans refonte.
 */
object Fonctionnalites {
    /**
     * Contrôle des valeurs extrêmes de LP / LT / MA (cf. [ControleBiometrie]).
     * Actif : les fourchettes sont fournies par `core/data/src/main/assets/biometrie.csv`.
     */
    const val CONTROLE_VALEURS_EXTREMES: Boolean = true
}
