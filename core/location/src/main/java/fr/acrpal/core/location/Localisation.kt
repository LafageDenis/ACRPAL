package fr.acrpal.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Position connue de l'utilisateur (WGS84, degrés décimaux). */
data class Position(
    val latitude: Double,
    val longitude: Double,
    /** Précision horizontale estimée, en mètres (null si inconnue). */
    val precisionMetres: Float?,
    /** Instant de la mesure (ms depuis 1970). */
    val instant: Long,
)

/**
 * Suivi de la position de l'appareil avec l'API native [LocationManager].
 *
 * Choix : pas de « Fused Location Provider » (Google Play Services) — dépendance lourde,
 * absente de certains téléphones (sans services Google). Le GPS natif suffit pour un
 * usage en extérieur ; le fournisseur « réseau » est aussi écouté s'il existe, pour une
 * première position rapide.
 *
 * L'écoute est démarrée quand l'application est au premier plan et arrêtée en arrière-plan
 * (cf. MainActivity.onStart/onStop) pour préserver la batterie.
 */
object Localisation {

    /** Intervalle minimal entre deux mises à jour (ms). */
    private const val INTERVALLE_MS = 5_000L

    private val _position = MutableStateFlow<Position?>(null)

    /** Dernière position connue, observable (null tant qu'aucune position n'est connue). */
    val position: StateFlow<Position?> = _position.asStateFlow()

    private var manager: LocationManager? = null

    private val ecouteur = object : LocationListener {
        override fun onLocationChanged(location: Location) = publier(location)
        // Méthodes abstraites sur Android < 11 : il faut les implémenter explicitement
        // pour éviter un plantage (AbstractMethodError) sur les anciens téléphones.
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Déprécié dans l'API Android, requis avant Android 11")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    /** Vrai si l'utilisateur a accordé au moins la localisation approximative. */
    fun permissionAccordee(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Démarre l'écoute (sans effet si la permission manque ou si déjà démarrée). */
    @SuppressLint("MissingPermission") // permission vérifiée juste avant
    fun demarrer(context: Context) {
        if (manager != null || !permissionAccordee(context)) return
        val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager ?: return
        manager = lm
        val fournisseurs = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        // Position immédiate : la dernière connue du système (peut être un peu ancienne).
        fournisseurs.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let(::publier)
        fournisseurs.forEach {
            runCatching {
                lm.requestLocationUpdates(it, INTERVALLE_MS, 0f, ecouteur, Looper.getMainLooper())
            }
        }
    }

    /** Arrête l'écoute (la dernière position reste disponible). */
    fun arreter() {
        manager?.removeUpdates(ecouteur)
        manager = null
    }

    /**
     * Ne remplace la position courante que par une mesure plus récente et, si les deux
     * mesures sont proches dans le temps, plus précise (évite qu'une position « réseau »
     * imprécise n'écrase une bonne position GPS).
     */
    private fun publier(location: Location) {
        val actuelle = _position.value
        val nouvelle = Position(
            latitude = location.latitude,
            longitude = location.longitude,
            precisionMetres = if (location.hasAccuracy()) location.accuracy else null,
            instant = location.time,
        )
        val remplacer = actuelle == null ||
            nouvelle.instant - actuelle.instant > 30_000 ||
            (nouvelle.precisionMetres ?: Float.MAX_VALUE) <= (actuelle.precisionMetres ?: Float.MAX_VALUE)
        if (remplacer) _position.value = nouvelle
    }
}
