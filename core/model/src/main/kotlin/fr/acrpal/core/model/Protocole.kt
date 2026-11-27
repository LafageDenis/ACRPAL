package fr.acrpal.core.model

/**
 * Protocoles de baguage proposés sur l'écran d'accueil (et dans les paramètres).
 * L'ordre de déclaration est l'ordre d'affichage dans les menus déroulants.
 *
 * @property libelle texte affiché.
 * @property actif   false => le protocole est visible mais non sélectionnable
 *                   (cas de STOC Capture, non développé dans cette version).
 */
enum class Protocole(val libelle: String, val actif: Boolean) {
    STOC_ROZO("STOC ROZO", actif = true),
    /** VOIE : mêmes données saisies que STOC ROZO (formulaire identique). */
    VOIE("VOIE", actif = true),
    STOC_CAPTURE("STOC Capture", actif = false);

    companion object {
        /** Retrouve un protocole à partir de son nom d'enum (stocké en base / préférences). */
        fun depuisNom(nom: String?): Protocole? = entries.firstOrNull { it.name == nom }
    }
}
