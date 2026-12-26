package fr.acrpal.core.meteo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class ClientOpenWeatherTest {

    private val reponse = """{"coord":{"lon":-1.55,"lat":47.22},"weather":[{"id":500,"main":"Rain"}],
        "main":{"temp":12.4,"feels_like":11.8,"pressure":1012,"humidity":81},
        "wind":{"speed":2.5,"deg":225,"gust":5.1},"rain":{"1h":0.4},"dt":1766750000,"name":"Nantes"}"""

    @Test
    fun `lecture de la météo actuelle`() {
        var urlDemandee = ""
        val client = ClientOpenWeather("CLE 1", http = { url -> urlDemandee = url; 200 to reponse })
        val m = client.mesurer(47.2184, -1.5536, instant = 1000L)
        assertEquals(1000L, m.instant)
        assertEquals(12.4, m.temperature!!, 1e-9)
        assertEquals(81.0, m.humidite!!, 1e-9)
        assertEquals(9.0, m.ventKmh!!, 1e-9) // 2,5 m/s
        assertEquals(225.0, m.ventDegres!!, 1e-9)
        assertEquals(0.4, m.pluie1h, 1e-9)
        assertTrue(urlDemandee, urlDemandee.endsWith("?lat=47.21840&lon=-1.55360&units=metric&appid=CLE+1"))
    }

    @Test
    fun `sans pluie, vent calme`() {
        val m = ClientOpenWeather("k", http = { 200 to """{"main":{"temp":3,"humidity":95},"wind":{"speed":0,"deg":0},"snow":{"1h":0.2}}""" })
            .mesurer(0.0, 0.0)
        assertEquals(0.2, m.pluie1h, 1e-9) // la neige compte dans les précipitations
        assertNull(m.ventDegres)
    }

    @Test
    fun erreurs() {
        fun message(client: ClientOpenWeather): String = try {
            client.mesurer(0.0, 0.0); fail(); ""
        } catch (e: ErreurMeteo) { e.message.orEmpty() }
        assertTrue(message(ClientOpenWeather("", http = { fail(); 0 to "" })).contains("Paramètres"))
        assertTrue(message(ClientOpenWeather("k", http = { 401 to "{}" })).contains("refusée"))
        assertTrue(message(ClientOpenWeather("k", http = { 429 to "{}" })).contains("Quota"))
        assertTrue(message(ClientOpenWeather("k", http = { throw IOException("coupé") })).contains("injoignable"))
        assertTrue(message(ClientOpenWeather("k", http = { 200 to "<html>" })).contains("illisible"))
    }
}
