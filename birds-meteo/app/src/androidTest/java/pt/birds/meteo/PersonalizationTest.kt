package pt.birds.meteo

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersonalizationTest {
    private val c get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun offlinePhotos(){
        val names=c.assets.list("photos")!!.filter{it.endsWith(".webp")}
        assertEquals(12,names.size)
        for(file in names){
            val bitmap=c.assets.open("photos/$file").use{BitmapFactory.decodeStream(it)}!!
            assertTrue(bitmap.width>300&&bitmap.height>300)
            bitmap.recycle()
            assertTrue(c.assets.open("photos/"+file.replace(".webp",".txt")).bufferedReader().use{it.readText()}.contains("creativecommons.org"))
        }
    }
    @Test fun quietBoundaries(){
        assertTrue(quietHour(22,22,7))
        assertTrue(quietHour(0,22,7))
        assertFalse(quietHour(7,22,7))
        assertFalse(quietHour(12,12,12))
        assertTrue(quietHour(13,12,15))
    }
    @Test fun widgetSelections(){
        val places=Repo(c).places()
        assertEquals(places[1],widgetPlace(places,places[1].id,places[0].id))
        assertEquals(places[0],widgetPlace(places,"removed",places[0].id))
    }
    @Test fun settingsRoundTrip(){
        val data=JSONObject(exportSettings(c).toString())
        data.getJSONObject("options").put("refreshMinutes",30)
        assertEquals(30L,decodeSettings(data).getValue("options")["refreshMinutes"])
        data.getJSONArray("places").getJSONObject(0).put("latitude",91)
        assertTrue(runCatching{decodeSettings(data)}.isFailure)
        data.getJSONArray("places").getJSONObject(0).put("latitude",40).put("id","../bad")
        assertTrue(runCatching{decodeSettings(data)}.isFailure)
    }
}
