package fr.acrpal.core.model

/** Mesures biométriques contrôlables. */
enum class Mesure { LP, LT, MA }

/**
 * Contrôle des valeurs extrêmes (préparé pour la version 2, désactivé par défaut).
 *
 * Une valeur est « extrême » si elle est strictement inférieure au minimum ou strictement
 * supérieure au maximum connus pour l'espèce. Une borne absente n'est pas contrôlée.
 */
object ControleBiometrie {

    /** Message affiché à l'utilisateur. */
    const val MESSAGE_VALEUR_EXTREME = "Valeur extrême"

    /**
     * @return true si [valeur] sort des bornes de [limites] pour [mesure].
     *         Toujours false si la fonctionnalité est désactivée ou si une donnée manque.
     */
    fun estExtreme(
        mesure: Mesure,
        valeur: Double?,
        limites: LimitesBiometriques?,
        actif: Boolean = Fonctionnalites.CONTROLE_VALEURS_EXTREMES,
    ): Boolean {
        if (!actif || valeur == null || limites == null) return false
        val (min, max) = when (mesure) {
            Mesure.LP -> limites.lpMin to limites.lpMax
            Mesure.LT -> limites.ltMin to limites.ltMax
            Mesure.MA -> limites.maMin to limites.maMax
        }
        return (min != null && valeur < min) || (max != null && valeur > max)
    }
}
