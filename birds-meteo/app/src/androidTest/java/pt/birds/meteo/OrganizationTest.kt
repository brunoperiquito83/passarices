package pt.birds.meteo

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrganizationTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun searchAndBack(){
        rule.onNodeWithTag("nav-4").performClick()
        rule.onNodeWithTag("settings-search").performTextInput("silencio")
        rule.onNodeWithTag("setting-11").assertExists()
        rule.onNodeWithTag("setting-3").assertDoesNotExist()
        rule.onNodeWithText("Limpar").performClick()
        rule.onNodeWithTag("setting-11").performScrollTo().performClick()
        rule.onNodeWithText("Limites, silêncio e resumo diário").performScrollTo().performClick()
        rule.onNodeWithText("Probabilidade mínima de chuva").assertExists()
        rule.onNodeWithTag("page-back").performClick()
        rule.onNodeWithTag("settings-search").assertExists()
    }

    @Test fun openDataOnDemand(){
        rule.onNodeWithTag("nav-5").performClick()
        rule.onNodeWithText("Próximas 48 horas").assertDoesNotExist()
        rule.onNodeWithText("Previsão por hora e por dia").performScrollTo().performClick()
        rule.onNodeWithText("Próximas 48 horas").assertExists()
        rule.onNodeWithTag("nav-1").performClick()
        rule.onNodeWithTag("choice-Camada").performClick()
        rule.onNodeWithText("Satélite").performClick()
        rule.onNodeWithText("Satélite infravermelho").assertExists()
        rule.onNodeWithText("Radar de precipitação").assertDoesNotExist()
    }
}
