package pt.birds.meteo

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// These tests exercise actual Android classes and Compose, not just the JVM core.
// Wait for the popup window to be laid out before selecting a location.
@RunWith(AndroidJUnit4::class)
class AndroidSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun launchAndNavigate() {
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("BIRDS METEO", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Opções", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Gerir localidades", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Localidades", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Vale de Touros", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Opções", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Atualização e bateria",useUnmergedTree=true).performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Atualizar todas", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Ar", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Poluentes e pólen", ignoreCase = true, useUnmergedTree = true).assertExists()
    }

    @Test fun chooseLocationFromDropdown(){
        rule.onNodeWithTag("location-dropdown").assertIsDisplayed().performClick()
        rule.waitUntil(10000){
            rule.onAllNodesWithTag("location-option-1").fetchSemanticsNodes().any { it.size.height>0 }
        }
        rule.onNodeWithTag("location-option-1").assertIsDisplayed().performClick()
        rule.waitUntil(10000){
            rule.onAllNodes(hasTestTag("location-dropdown") and hasText("Carnaxide")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("location-dropdown").assertTextContains("Carnaxide")
        rule.onNodeWithText("Mapas",useUnmergedTree=true).performClick()
        rule.onNodeWithText("Mapas · Carnaxide",useUnmergedTree=true).assertExists()
    }

    @Test fun actualAndroidJsonPreservesNullAndZero() {
        val json = JSONObject("""{"zero":0,"missing":null,"values":[0,null,2],"time":["2026-11-26T10:00","2026-11-26T11:00","2026-11-26T12:00"]}""")
        assertEquals(0.0, json.number("zero")!!, 0.0)
        assertNull(json.number("missing"))
        assertNull(json.number("absent"))
        assertEquals(0.0, json.at("values",0)!!, 0.0)
        assertNull(json.at("values",1))
        assertNull(json.at("values",9))
        assertEquals(3, json.times().size)
        assertNull(Packet("not json",0).obj())
    }

    @Test fun originalLocationAssetsAndRepository() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val places = Repo(context).places()
        assertEquals(listOf("palmela","carnaxide","oriente","centro","restelo","castro_verde","almeida","porto","setubal"), places.map { it.id })
        assertEquals(9, places.map { it.latitude to it.longitude }.distinct().size)
        assertEquals("STB", places.first().district)
    }
}

