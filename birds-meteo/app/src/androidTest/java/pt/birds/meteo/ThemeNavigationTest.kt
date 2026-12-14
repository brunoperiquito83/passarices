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
        rule.onNodeWithText("Opções",useUnmergedTree=true).performClick()
        rule.onNodeWithText("Temas gráficos",useUnmergedTree=true).performClick()
        rule.onNodeWithText("Castelo de Palmela").performScrollTo().performClick()
        rule.waitUntil(10000){
            rule.onAllNodesWithContentDescription("Castelo de Palmela").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Tema ativo: Estádio do Dragão").assertExists()
        rule.onNodeWithText("Opções",useUnmergedTree=true).performClick()
        rule.onNodeWithText("Diagnóstico",useUnmergedTree=true).performClick()
        rule.onNodeWithText("Última execução").assertExists()
    }
}
