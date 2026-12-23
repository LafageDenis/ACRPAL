package fr.acrpal.core.geonature

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Réponse HTTP réduite à ce dont on a besoin. */
class ReponseHttp(
    val code: Int,
    val corps: String,
    /** En-têtes, noms en minuscules (ex. « set-cookie », « location »). */
    val entetes: Map<String, List<String>>,
)

/**
 * Accès réseau. Interface pour pouvoir tester [ClientGeoNature] sans serveur (faux transport
 * dans les tests JVM).
 */
fun interface Transport {
    /**
     * Exécute une requête ; ne suit JAMAIS les redirections (GeoNature répond à des identifiants
     * refusés par un 302 vers sa page de connexion, qui passerait sinon pour un succès).
     * @throws IOException si le serveur ne répond pas (réseau coupé, délai dépassé…).
     */
    fun executer(methode: String, url: String, corps: String?, entetes: Map<String, String>): ReponseHttp
}

/** Transport par HttpURLConnection : présent sous Android comme dans le JDK, sans dépendance. */
class TransportHttp(
    private val delaiConnexionMs: Int = 15_000,
    private val delaiLectureMs: Int = 60_000,
) : Transport {

    override fun executer(methode: String, url: String, corps: String?, entetes: Map<String, String>): ReponseHttp {
        val cnx = URL(url).openConnection() as HttpURLConnection
        try {
            cnx.requestMethod = methode
            cnx.instanceFollowRedirects = false
            cnx.connectTimeout = delaiConnexionMs
            cnx.readTimeout = delaiLectureMs
            cnx.useCaches = false
            // Écriture : connexion neuve, jamais rejouée en silence (sinon doublons possibles).
            if (methode != "GET") cnx.setRequestProperty("Connection", "close")
            entetes.forEach { (k, v) -> cnx.setRequestProperty(k, v) }
            if (corps != null) {
                cnx.doOutput = true
                val octets = corps.toByteArray(Charsets.UTF_8)
                cnx.setFixedLengthStreamingMode(octets.size)
                cnx.outputStream.use { it.write(octets) }
            }
            val code = cnx.responseCode
            val flux = if (code >= 400) cnx.errorStream else cnx.inputStream
            val texte = flux?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val tetes = cnx.headerFields
                .filterKeys { it != null }
                .mapKeys { it.key.lowercase() }
            return ReponseHttp(code, texte, tetes)
        } finally {
            cnx.disconnect()
        }
    }
}
