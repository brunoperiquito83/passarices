package pt.birds.meteo

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeNavigationTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    @Test fun previewWithoutChangingSelection(){
        rule.onNodeWithTag("nav-4").assertIsDisplayed().performClick()
        rule.onNodeWithText("Temas gráficos",useUnmergedTree=true).performScrollTo().performClick()
        rule.onNodeWithText("Castelo de Palmela").performScrollTo().performClick()
        rule.waitUntil(10000){
            rule.onAllNodesWithContentDescription("Castelo de Palmela").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Tema ativo: Estádio do Dragão").assertExists()
        rule.onNodeWithTag("nav-4").assertIsDisplayed().performClick()
        rule.onNodeWithText("Diagnóstico",useUnmergedTree=true).performScrollTo().performClick()
        rule.onNodeWithText("Última execução").assertExists()
    }
}
