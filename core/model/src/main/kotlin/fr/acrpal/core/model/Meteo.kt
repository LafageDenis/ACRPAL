package fr.acrpal.core.model

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Une observation météo ponctuelle (conditions « actuelles » fournies par OpenWeather),
 * prise pendant la session de baguage.
 *
 * @property instant      moment de la mesure (ms depuis 1970).
 * @property temperature  température de l'air, en °C.
 * @property humidite     humidité relative, en %.
 * @property ventKmh      vitesse moyenne du vent, en km/h.
 * @property ventDegres   direction d'où vient le vent, en degrés (0 = nord, 90 = est) ;
 *                        null par vent calme ou si le service ne la donne pas.
 * @property pluie1h      précipitations (pluie + neige) tombées dans l'heure précédant la
 *                        mesure, en mm : sert d'intensité en mm/h.
 */
data class MesureMeteo(
    val instant: Long,
    val temperature: Double?,
    val humidite: Double?,
    val ventKmh: Double?,
    val ventDegres: Double?,
    val pluie1h: Double = 0.0,
) {
    /** Une ligne de texte, pour le stockage en base (cf. [depuisLigne]). */
    fun versLigne(): String =
        listOf(instant, temperature, humidite, ventKmh, ventDegres, pluie1h).joinToString(";") { it?.toString() ?: "" }

    companion object {
        /** Relit une ligne écrite par [versLigne] (null si elle est illisible). */
        fun depuisLigne(ligne: String): MesureMeteo? {
            val v = ligne.split(';')
            if (v.size < 6) return null
            return MesureMeteo(
                instant = v[0].toLongOrNull() ?: return null,
                temperature = v[1].toDoubleOrNull(),
                humidite = v[2].toDoubleOrNull(),
                ventKmh = v[3].toDoubleOrNull(),
                ventDegres = v[4].toDoubleOrNull(),
                pluie1h = v[5].toDoubleOrNull() ?: 0.0,
            )
        }
    }
}

/**
 * Météo d'une session de baguage, résumée à partir des [MesureMeteo] prises pendant la
 * capture. Stockée dans le relevé (champ « Météo ») sous forme d'un objet JSON clé-valeur
 * (cf. [versJson]) et reportée dans le commentaire du relevé GeoNature.
 *
 * @property temperature     température moyenne (°C).
 * @property precipitations  cumul des précipitations pendant la session (mm).
 * @property vent            vitesse moyenne du vent (km/h).
 * @property directionVent   direction dominante du vent (rose à 8 directions : N, NE, E…).
 * @property humidite        humidité relative moyenne (%).
 * @property nbMesures       nombre de mesures résumées.
 */
data class Meteo(
    val temperature: Double?,
    val precipitations: Double?,
    val vent: Double?,
    val directionVent: String?,
    val humidite: Double?,
    val nbMesures: Int,
) {
    /**
     * Objet JSON, ex. `{"temperature_c":12.4,"precipitations_mm":0.3,"vent_kmh":11.2,
     * "direction_vent":"SO","humidite_pct":81,"nb_mesures":4}`. Une valeur inconnue est `null`.
     */
    fun versJson(): String = Json.ecrire(
        linkedMapOf(
            CLE_TEMPERATURE to temperature?.arrondi(1),
            CLE_PRECIPITATIONS to precipitations?.arrondi(1),
            CLE_VENT to vent?.arrondi(1),
            CLE_DIRECTION to directionVent,
            CLE_HUMIDITE to humidite?.arrondi(0),
            CLE_NB_MESURES to nbMesures,
        )
    )

    /** Résumé lisible, ex. « 12,4 °C · pluie 0,3 mm · vent 11 km/h SO · humidité 81 % ». */
    fun resume(): String = listOfNotNull(
        temperature?.let { "${dec(it)} °C" },
        precipitations?.let { "pluie ${dec(it)} mm" },
        vent?.let { "vent ${it.roundToInt()} km/h" + (directionVent?.let { d -> " $d" } ?: "") },
        humidite?.let { "humidité ${it.roundToInt()} %" },
    ).joinToString(" · ")

    companion object {
        const val CLE_TEMPERATURE = "temperature_c"
        const val CLE_PRECIPITATIONS = "precipitations_mm"
        const val CLE_VENT = "vent_kmh"
        const val CLE_DIRECTION = "direction_vent"
        const val CLE_HUMIDITE = "humidite_pct"
        const val CLE_NB_MESURES = "nb_mesures"

        /** Relit l'objet écrit par [versJson] (null si le texte est absent ou illisible). */
        fun depuisJson(texte: String?): Meteo? {
            if (texte.isNullOrBlank()) return null
            val o = runCatching { Json.lire(texte) }.getOrNull() as? Map<*, *> ?: return null
            fun nombre(cle: String) = (o[cle] as? Number)?.toDouble()
            return Meteo(
                temperature = nombre(CLE_TEMPERATURE),
                precipitations = nombre(CLE_PRECIPITATIONS),
                vent = nombre(CLE_VENT),
                directionVent = o[CLE_DIRECTION] as? String,
                humidite = nombre(CLE_HUMIDITE),
                nbMesures = nombre(CLE_NB_MESURES)?.toInt() ?: 0,
            )
        }

        private fun Double.arrondi(decimales: Int): Double {
            val f = Math.pow(10.0, decimales.toDouble())
            return Math.round(this * f) / f
        }

        private fun dec(v: Double) = String.format(Locale.FRANCE, "%.1f", v)
    }
}

/**
 * Calcul de la [Meteo] d'une session à partir de ses mesures.
 *
 * OpenWeather (offre gratuite) ne donne que les conditions actuelles : l'application prend
 * donc plusieurs mesures pendant la capture (au démarrage, au fil de la saisie, à la fin)
 * et les résume ici.
 */
object AgregationMeteo {

    /** Rose des vents à 8 directions, en français (O = ouest). */
    val DIRECTIONS = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")

    /** Intervalle maximal couvert par une mesure de pluie (OpenWeather : cumul sur 1 h). */
    private const val UNE_HEURE_MS = 3_600_000L

    /** Résumé de [mesures] (dans n'importe quel ordre) ; null s'il n'y en a aucune. */
    fun agreger(mesures: List<MesureMeteo>): Meteo? {
        if (mesures.isEmpty()) return null
        val triees = mesures.sortedBy { it.instant }
        return Meteo(
            temperature = triees.mapNotNull { it.temperature }.moyenne(),
            precipitations = cumulPrecipitations(triees),
            vent = triees.mapNotNull { it.ventKmh }.moyenne(),
            directionVent = directionDominante(triees),
            humidite = triees.mapNotNull { it.humidite }.moyenne(),
            nbMesures = triees.size,
        )
    }

    /**
     * Cumul des précipitations (mm). Chaque mesure donne la pluie de l'heure écoulée, prise
     * comme intensité (mm/h) sur l'intervalle depuis la mesure précédente (au plus 1 h) : on
     * ne compte ainsi que la pluie tombée pendant la session, sans doublon entre mesures
     * rapprochées. La première mesure (pluie d'avant le début) n'est pas comptée.
     */
    fun cumulPrecipitations(triees: List<MesureMeteo>): Double =
        triees.zipWithNext { avant, apres ->
            val duree = (apres.instant - avant.instant).coerceIn(0L, UNE_HEURE_MS)
            apres.pluie1h * duree / UNE_HEURE_MS
        }.sum()

    /**
     * Direction dominante : la direction (rose à 8) la plus souvent mesurée ; à égalité, celle
     * dont le vent est le plus fort au total. Null si aucune mesure n'a de direction.
     */
    fun directionDominante(mesures: List<MesureMeteo>): String? =
        mesures.filter { it.ventDegres != null }
            .groupBy { direction(it.ventDegres!!) }
            .maxWithOrNull(compareBy({ it.value.size }, { e -> e.value.sumOf { it.ventKmh ?: 0.0 } }))
            ?.key

    /** Direction (rose à 8) de [degres] : N de 337,5° à 22,5°, NE de 22,5° à 67,5°, etc. */
    fun direction(degres: Double): String {
        val d = ((degres % 360) + 360) % 360
        return DIRECTIONS[((d + 22.5) / 45).toInt() % 8]
    }

    private fun List<Double>.moyenne(): Double? = if (isEmpty()) null else average()
}
