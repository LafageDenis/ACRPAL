package fr.acrpal.core.data

import fr.acrpal.core.meteo.ClientOpenWeather
import fr.acrpal.core.meteo.ErreurMeteo
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.StatutReleve
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Collecte automatique de la météo pendant la capture.
 *
 * OpenWeather (clé gratuite) ne donne que les conditions actuelles : on prend donc une mesure
 * au début de la session, puis au fil de la saisie (au plus une toutes les
 * [INTERVALLE_SAISIE_MS]) et une dernière à la fin (« Terminer »). Le champ « Météo » du relevé
 * (moyennes, cumul, direction dominante) est recalculé à chaque mesure.
 *
 * La collecte est silencieuse et « au mieux » : sans clé, sans réseau ou sans position, aucune
 * mesure n'est prise et la saisie n'est jamais gênée. Elle tourne dans sa propre portée de
 * coroutines : une mesure lancée juste avant de quitter un écran va à son terme.
 */
class CollecteMeteo internal constructor(
    private val releves: ReleveRepository,
    private val sites: SiteRepository,
    private val preferences: PreferencesMeteo,
) {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Une seule mesure à la fois (évite deux mesures simultanées pour la même session). */
    private val verrou = Mutex()

    /** Dernière erreur rencontrée (affichable dans les Paramètres), null après une réussite. */
    @Volatile var derniereErreur: String? = null
        private set

    /**
     * Prend une mesure pour [releve] si elle est utile : session du jour, en cours (ou qui
     * vient d'être terminée si [fin]), et dernière mesure assez ancienne.
     *
     * @param fin       vrai à l'appui sur « Terminer » : la mesure est prise dès que la
     *                  précédente date de plus de [INTERVALLE_FIN_MS].
     * @param position  position GPS actuelle (latitude, longitude), utilisée si le site
     *                  n'est pas géolocalisé.
     * @return la tâche de mesure (pour recharger l'affichage à son terme), ou null si aucune
     *         mesure n'est tentée.
     */
    fun mesurerSiUtile(releve: Releve, fin: Boolean, position: Pair<Double, Double>?): Job? {
        if (!preferences.estActive) return null
        if (releve.date != Horloge.aujourdhui()) return null // saisie après coup : météo inconnue
        if (!fin && releve.statut != StatutReleve.EN_COURS) return null
        return portee.launch {
            verrou.withLock {
                val maintenant = System.currentTimeMillis()
                val derniere = releves.mesuresMeteo(releve.id).maxOfOrNull { it.instant }
                val intervalle = if (fin) INTERVALLE_FIN_MS else INTERVALLE_SAISIE_MS
                if (derniere != null && maintenant - derniere < intervalle) return@withLock
                val site = sites.tous().firstOrNull { it.id == releve.siteId }?.takeIf { it.estGeolocalise }
                val (lat, lon) = site?.let { it.latitude!! to it.longitude!! } ?: position ?: return@withLock
                try {
                    val mesure = ClientOpenWeather(preferences.cleOpenWeather).mesurer(lat, lon, maintenant)
                    releves.ajouterMesureMeteo(releve.id, mesure)
                    derniereErreur = null
                } catch (e: ErreurMeteo) {
                    derniereErreur = e.message
                }
            }
        }
    }

    companion object {
        /** Écart minimal entre deux mesures prises pendant la saisie : 30 min. */
        const val INTERVALLE_SAISIE_MS = 30 * 60_000L

        /** Écart minimal avant la mesure de fin : 5 min. */
        const val INTERVALLE_FIN_MS = 5 * 60_000L
    }
}
