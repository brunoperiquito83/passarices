package pt.birds.meteo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real network integration checks; no mocked responses and no cached success. */
@RunWith(AndroidJUnit4::class)
class LiveSourcesTest {
    @Test fun forecastAndAirForNineLocations() = runBlocking {
        val repo = Repo(InstrumentationRegistry.getInstrumentation().targetContext)
        val places = repo.places()
        assertEquals(9, places.size)
        val results = places.map { place -> async { place.name to repo.refresh(place,true) } }.awaitAll()
        val failures = mutableListOf<String>()
        for ((name, data) in results) {
            val weather = data.weather
            val air = data.air
            val obj = weather?.obj()
            if (weather == null || weather.error != null || obj?.optJSONObject("current").number("temperature_2m") == null || obj?.optJSONObject("hourly").times().isEmpty()) failures.add("$name forecast: ${weather?.error ?: "invalid data"}")
            if (air == null || air.error != null || air.obj()?.optJSONObject("hourly").times().isEmpty()) failures.add("$name air: ${air?.error ?: "invalid data"}")
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun alternateIpmaForecast() = runBlocking {
        val repo=Repo(InstrumentationRegistry.getInstrumentation().targetContext)
        val p=repo.places().first()
        val raw=repo.request(IPMA_CITIES)
        val city=nearestIpmaCity(p,raw)
        assertNotNull("No IPMA city within coverage",city)
        val forecast=org.json.JSONObject(repo.request(ipmaDailyUrl(city!!.id)))
        val rows=forecast.optJSONArray("data")
        assertTrue("IPMA daily data missing",rows!=null&&rows.length()>0)
        val today=java.time.LocalDate.now(java.time.ZoneId.of("Europe/Lisbon"))
        assertTrue("IPMA forecast not current",(0 until rows!!.length()).any{i->
            val row=rows.getJSONObject(i)
            runCatching{!java.time.LocalDate.parse(row.optString("forecastDate")).isBefore(today)&&row.number("tMin")!=null&&row.number("tMax")!=null}.getOrDefault(false)
        })
    }

    @Test fun recentClimateMonth() = runBlocking {
        val repo=Repo(InstrumentationRegistry.getInstrumentation().targetContext)
        val p=repo.places().first()
        val month=java.time.YearMonth.now(java.time.ZoneId.of("Europe/Lisbon")).minusMonths(2)
        val daily=org.json.JSONObject(repo.request(recentClimateUrl(p,month))).optJSONObject("daily")
        val expected=(1..month.lengthOfMonth()).map{month.atDay(it).toString()}
        assertEquals(expected,daily.times())
        assertTrue(expected.indices.all{i->daily.at("temperature_2m_mean",i)!=null&&daily.at("precipitation_sum",i)?.let{it>=0}==true})
    }

    @Test fun satelliteAndLightningImages() = runBlocking {
        val p=Repo(InstrumentationRegistry.getInstrumentation().targetContext).places().first()
        for(lightning in listOf(false,true)){
            val interval=if(lightning)300L else 600L
            val time=java.time.Instant.ofEpochSecond((java.time.Instant.now().epochSecond-1800L)/interval*interval)
            val bitmap=fetchSatelliteImage(satelliteUrl(p,lightning,time))
            assertEquals(640,bitmap.width)
            assertEquals(512,bitmap.height)
            bitmap.recycle()
        }
    }

    @Test fun sharedLiveSources() = runBlocking {
        val repo = Repo(InstrumentationRegistry.getInstrumentation().targetContext)
        val checks = listOf(
            async { "IPMA avisos" to repo.warnings(true) },
            async { "IPMA estações" to repo.observations(true) },
            async { "IPMA sismos" to repo.seismic(true) },
            async { "IPMA risco hoje" to repo.fire(0,true) },
            async { "RainViewer" to repo.radar(true) },
            async { "NOAA Kp" to repo.geomagnetic(true) }
        ).awaitAll()
        val failures = checks.filter { (_,packet) -> packet.error != null || packet.saved <= 0 || packet.raw.isBlank() }
        assertTrue(failures.joinToString("\n") { (name,p) -> "$name: ${p.error ?: "invalid data"}" }, failures.isEmpty())
    }
}
