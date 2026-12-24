package fr.acrpal.core.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Dates et heures.
 * java.time n'est disponible qu'à partir d'Android 8 (API 26) sans « desugaring » ; pour
 * rester compatible Android 7 sans alourdir l'APK, on utilise Calendar/SimpleDateFormat.
 */
object Horloge {

    /** Date du jour au format ISO « AAAA-MM-JJ » (fuseau du téléphone). */
    fun aujourdhui(): String = formatIso().format(Date())

    /**
     * Heure locale « HH:mm » de l'instant donné.
     * Le fuseau horaire du téléphone est réglé automatiquement par le réseau / la
     * position : c'est donc l'heure légale du lieu de capture.
     */
    fun heure(instantMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(instantMs))

    /** « 2026-05-12 » → « 12/05/2026 » (affichage). Renvoie l'entrée telle quelle si invalide. */
    fun isoVersAffichage(iso: String): String = runCatching {
        SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(formatIso().parse(iso)!!)
    }.getOrDefault(iso)

    /** Construit une heure « HH:mm » à partir des heures et minutes. */
    fun heure(heures: Int, minutes: Int): String =
        String.format(Locale.ROOT, "%02d:%02d", heures, minutes)

    /**
     * Heure « HH:mm » moins une minute (« 07:51 » → « 07:50 », « 00:00 » → « 23:59 »).
     * Heure absente ou invalide : renvoyée telle quelle.
     */
    fun moinsUneMinute(hhmm: String?): String? {
        val p = hhmm?.split(":")?.mapNotNull { it.toIntOrNull() }
        if (p == null || p.size != 2 || p[0] !in 0..23 || p[1] !in 0..59) return hhmm
        val total = (p[0] * 60 + p[1] - 1 + 24 * 60) % (24 * 60)
        return heure(total / 60, total % 60)
    }

    /** Décompose « HH:mm » en (heures, minutes) ; heure actuelle si invalide. */
    fun decomposerHeure(hhmm: String?): Pair<Int, Int> {
        val parties = hhmm?.split(":")?.mapNotNull { it.toIntOrNull() }
        if (parties != null && parties.size == 2 && parties[0] in 0..23 && parties[1] in 0..59) {
            return parties[0] to parties[1]
        }
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    }

    /** Construit une date ISO à partir d'année, mois (1-12) et jour. */
    fun iso(annee: Int, mois: Int, jour: Int): String =
        String.format(Locale.ROOT, "%04d-%02d-%02d", annee, mois, jour)

    /** Décompose une date ISO en (année, mois 1-12, jour) ; date du jour si invalide. */
    fun decomposer(iso: String): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance()
        runCatching { cal.time = formatIso().parse(iso)!! }
        return Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    // SimpleDateFormat n'est pas thread-safe : une instance par appel.
    private fun formatIso() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
}
