package fr.acrpal.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeteoTest {

    private val min = 60_000L

    private fun m(minute: Long, t: Double, vent: Double, deg: Double?, pluie: Double = 0.0, hum: Double = 80.0) =
        MesureMeteo(minute * min, t, hum, vent, deg, pluie)

    @Test
    fun `directions de la rose à 8`() {
        assertEquals("N", AgregationMeteo.direction(0.0))
        assertEquals("N", AgregationMeteo.direction(350.0))
        assertEquals("NE", AgregationMeteo.direction(22.5))
        assertEquals("SO", AgregationMeteo.direction(225.0))
        assertEquals("O", AgregationMeteo.direction(270.0))
        assertEquals("NO", AgregationMeteo.direction(-45.0))
    }

    @Test
    fun agregation() {
        val meteo = AgregationMeteo.agreger(
            listOf(
                m(30, 14.0, 12.0, 270.0, pluie = 0.5), // dans le désordre
                m(0, 10.0, 6.0, 225.0, pluie = 3.0),   // pluie d'avant la session : non comptée
                m(120, 12.0, 9.0, 230.0, pluie = 1.2), // intervalle de 90 min plafonné à 1 h
            )
        )!!
        assertEquals(12.0, meteo.temperature!!, 1e-9)
        assertEquals(9.0, meteo.vent!!, 1e-9)
        assertEquals("SO", meteo.directionVent)
        assertEquals(80.0, meteo.humidite!!, 1e-9)
        assertEquals(0.5 * 0.5 + 1.2, meteo.precipitations!!, 1e-9)
        assertEquals(3, meteo.nbMesures)
    }

    @Test
    fun `direction dominante à égalité, le vent le plus fort`() {
        assertEquals("E", AgregationMeteo.directionDominante(listOf(m(0, 0.0, 5.0, 0.0), m(1, 0.0, 20.0, 90.0))))
        assertNull(AgregationMeteo.directionDominante(listOf(m(0, 0.0, 0.0, null))))
        assertNull(AgregationMeteo.agreger(emptyList()))
    }

    @Test
    fun `json clé-valeur aller-retour`() {
        val meteo = Meteo(12.44, 0.25, 11.18, "SO", 80.6, 4)
        val json = meteo.versJson()
        assertEquals(
            """{"temperature_c":12.4,"precipitations_mm":0.3,"vent_kmh":11.2,"direction_vent":"SO","humidite_pct":81,"nb_mesures":4}""",
            json,
        )
        assertEquals(Meteo(12.4, 0.3, 11.2, "SO", 81.0, 4), Meteo.depuisJson(json))
        assertNull(Meteo.depuisJson("pas du json"))
        assertNull(Meteo.depuisJson(null))
        assertEquals("12,4 °C · pluie 0,3 mm · vent 11 km/h SO · humidité 81 %", Meteo.depuisJson(json)!!.resume())
    }

    @Test
    fun `mesure en ligne aller-retour`() {
        val mesure = MesureMeteo(123L, 12.5, null, 9.0, null, 0.4)
        assertEquals(mesure, MesureMeteo.depuisLigne(mesure.versLigne()))
        assertNull(MesureMeteo.depuisLigne("abc"))
    }
}
