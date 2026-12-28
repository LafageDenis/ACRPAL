package fr.acrpal.core.data

import android.content.Context

/**
 * Conteneur unique des dépôts de données (injection de dépendances « manuelle »).
 *
 * Plutôt qu'un framework d'injection (Hilt/Dagger/Koin : génération de code ou réflexion,
 * plusieurs centaines de Ko), on expose un singleton paresseux, initialisé au premier
 * appel avec le contexte de l'application.
 *
 * Usage : `Donnees.de(context).releves.tous()`.
 */
class Donnees private constructor(context: Context) {

    private val bd = BaseDeDonnees(context)

    val sites = SiteRepository(bd)
    val bagueurs = BagueurRepository(bd)
    val releves = ReleveRepository(bd)
    val especes = EspeceRepository(context.applicationContext)
    val preferences = Preferences(context)
    val geoNature = PreferencesGeoNature(context)
    val meteo = PreferencesMeteo(context)
    val collecteMeteo = CollecteMeteo(releves, sites, meteo)

    companion object {
        @Volatile private var instance: Donnees? = null

        fun de(context: Context): Donnees =
            instance ?: synchronized(this) {
                instance ?: Donnees(context.applicationContext).also { instance = it }
            }
    }
}
