package fr.acrpal.core.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Calculs géographiques simples (WGS84, degrés décimaux). */
object Geo {

    private const val RAYON_TERRE_M = 6_371_000.0

    /** Distance orthodromique (formule de haversine), en mètres. */
    fun distanceMetres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * RAYON_TERRE_M * asin(sqrt(a))
    }

    /**
     * Site géolocalisé le plus proche de la position donnée, avec sa distance en mètres.
     * @return null si aucun site n'a de coordonnées.
     */
    fun sitePlusProche(lat: Double, lon: Double, sites: List<Site>): Pair<Site, Double>? =
        sites.asSequence()
            .filter { it.estGeolocalise }
            .map { it to distanceMetres(lat, lon, it.latitude!!, it.longitude!!) }
            .minByOrNull { it.second }

    /** Vrai si la latitude est valide (−90 à 90). */
    fun latitudeValide(lat: Double): Boolean = lat in -90.0..90.0

    /** Vrai si la longitude est valide (−180 à 180). */
    fun longitudeValide(lon: Double): Boolean = lon in -180.0..180.0
}
