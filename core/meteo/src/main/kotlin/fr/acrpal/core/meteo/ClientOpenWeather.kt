package fr.acrpal.core.meteo

import fr.acrpal.core.model.Json
import fr.acrpal.core.model.MesureMeteo
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Erreur lisible par l'utilisateur (message en français). */
class ErreurMeteo(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Accès réseau en lecture (GET) : interface pour tester [ClientOpenWeather] sans serveur.
 * Renvoie le code HTTP et le corps de la réponse ; lève [IOException] si le serveur ne
 * répond pas (réseau coupé, délai dépassé…).
 */
fun interface LecteurHttp {
    fun lire(url: String): Pair<Int, String>
}

/** [LecteurHttp] par HttpURLConnection : présent sous Android comme dans le JDK. */
class LecteurHttpNatif(
    private val delaiConnexionMs: Int = 10_000,
    private val delaiLectureMs: Int = 15_000,
) : LecteurHttp {
    override fun lire(url: String): Pair<Int, String> {
        val cnx = URL(url).openConnection() as HttpURLConnection
        try {
            cnx.connectTimeout = delaiConnexionMs
            cnx.readTimeout = delaiLectureMs
            cnx.useCaches = false
            val code = cnx.responseCode
            val flux = if (code >= 400) cnx.errorStream else cnx.inputStream
            return code to flux?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        } finally {
            cnx.disconnect()
        }
    }
}

/**
 * Météo actuelle à une position, auprès d'OpenWeather (API « Current weather data »,
 * disponible avec une clé gratuite : https://openweathermap.org/current).
 *
 * Toutes les méthodes sont BLOQUANTES (réseau) : à appeler hors du thread principal.
 *
 * @param cle clé d'API OpenWeather (« appid »), saisie dans les Paramètres.
 */
class ClientOpenWeather(
    private val cle: String,
    private val http: LecteurHttp = LecteurHttpNatif(),
    private val adresse: String = "https://api.openweathermap.org/data/2.5/weather",
) {

    /**
     * Conditions actuelles en ([latitude], [longitude]), datées de [instant] (ms) : l'heure du
     * téléphone, pas celle de l'observation OpenWeather (souvent vieille de quelques minutes),
     * pour que le découpage de la session suive celui de la saisie.
     * @throws ErreurMeteo clé refusée, quota dépassé, réponse illisible ou réseau absent.
     */
    fun mesurer(latitude: Double, longitude: Double, instant: Long = System.currentTimeMillis()): MesureMeteo {
        if (cle.isBlank()) throw ErreurMeteo("Aucune clé OpenWeather : renseignez-la dans les Paramètres.")
        val url = String.format(Locale.ROOT, "%s?lat=%.5f&lon=%.5f&units=metric&appid=%s",
            adresse, latitude, longitude, URLEncoder.encode(cle.trim(), "UTF-8"))
        val (code, corps) = try {
            http.lire(url)
        } catch (e: IOException) {
            throw ErreurMeteo("OpenWeather injoignable (pas de réseau ?).", e)
        }
        when {
            code == 401 -> throw ErreurMeteo("Clé OpenWeather refusée (une clé neuve peut demander quelques heures d'activation).")
            code == 429 -> throw ErreurMeteo("Quota OpenWeather dépassé : réessayez plus tard.")
            code !in 200..299 -> throw ErreurMeteo("OpenWeather a refusé la demande (HTTP $code).")
        }
        return lireReponse(corps, instant)
    }

    internal fun lireReponse(corps: String, instant: Long): MesureMeteo {
        val racine = runCatching { Json.lire(corps) }.getOrNull() as? Map<*, *>
            ?: throw ErreurMeteo("Réponse OpenWeather illisible.")
        val main = racine["main"] as? Map<*, *>
        val vent = racine["wind"] as? Map<*, *>
        fun Map<*, *>?.nombre(cle: String) = (this?.get(cle) as? Number)?.toDouble()
        val temperature = main.nombre("temp")
        val humidite = main.nombre("humidity")
        val ventMs = vent.nombre("speed")
        if (temperature == null && humidite == null && ventMs == null) {
            throw ErreurMeteo("Réponse OpenWeather sans données météo.")
        }
        // Pluie et neige sur la dernière heure (mm), absentes s'il n'a pas précipité.
        val pluie = (racine["rain"] as? Map<*, *>).nombre("1h") ?: 0.0
        val neige = (racine["snow"] as? Map<*, *>).nombre("1h") ?: 0.0
        return MesureMeteo(
            instant = instant,
            temperature = temperature,
            humidite = humidite,
            // units=metric : vitesse en m/s, convertie en km/h.
            ventKmh = ventMs?.let { it * 3.6 },
            // Vent calme : la direction n'a pas de sens.
            ventDegres = vent.nombre("deg")?.takeIf { (ventMs ?: 0.0) > 0.0 },
            pluie1h = pluie + neige,
        )
    }
}
