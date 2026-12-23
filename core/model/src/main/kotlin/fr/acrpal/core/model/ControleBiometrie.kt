package fr.acrpal.core.model

/** Mesures biométriques contrôlables, avec leur unité. */
enum class Mesure(val unite: String) { LP("mm"), LT("mm"), MA("g") }

/**
 * Contrôle des valeurs extrêmes de LP / LT / MA.
 *
 * Les fourchettes Min – Max par espèce viennent du fichier `assets/biometrie.csv`
 * (cf. LecteurBiometrie). Une valeur est « extrême » si elle est strictement inférieure
 * au minimum ou strictement supérieure au maximum de l'espèce. Les espèces absentes du
 * fichier (limites null) et les bornes vides ne sont pas contrôlées : la fonction est
 * alors simplement désactivée.
 */
object ControleBiometrie {

    /** Titre de l'alerte affichée à l'utilisateur. */
    const val MESSAGE_VALEUR_EXTREME = "Valeur extrême"

    /** Fourchette (min, max) de [mesure] ; chaque borne peut manquer. */
    fun fourchette(mesure: Mesure, limites: LimitesBiometriques): Pair<Double?, Double?> = when (mesure) {
        Mesure.LP -> limites.lpMin to limites.lpMax
        Mesure.LT -> limites.ltMin to limites.ltMax
        Mesure.MA -> limites.maMin to limites.maMax
    }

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
        val (min, max) = fourchette(mesure, limites)
        return (min != null && valeur < min) || (max != null && valeur > max)
    }

    /** Explication lisible, ex. « LP = 75 mm : hors de la fourchette 60 – 69 mm. » */
    fun explication(mesure: Mesure, valeur: Double, limites: LimitesBiometriques): String {
        val (min, max) = fourchette(mesure, limites)
        val u = mesure.unite
        val bornes = when {
            min != null && max != null -> "hors de la fourchette ${texte(min)} – ${texte(max)} $u"
            min != null -> "inférieure au minimum ${texte(min)} $u"
            else -> "supérieure au maximum ${texte(max!!)} $u"
        }
        return "${mesure.name} = ${texte(valeur)} $u : $bornes."
    }

    /** 1 décimale au plus, virgule décimale (« 25,6 », « 60 »). */
    private fun texte(v: Double): String {
        val arrondi = Math.round(v * 10) / 10.0
        return if (arrondi % 1.0 == 0.0) arrondi.toLong().toString()
        else arrondi.toString().replace('.', ',')
    }
}
