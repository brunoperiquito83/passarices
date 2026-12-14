package pt.birds.meteo

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SceneRefreshTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun rotationRules(){
        for(mode in listOf("manual","fixed")){
            val start=ThemeOptions(mode=mode)
            check(start.rotated()==start)
        }
        val single=ThemeOptions(mode="random",allowed=setOf("dragao"))
        check(single.rotated()==single)
        val subset=setOf("dragao","ponte","palmela")
        var state=single.copy(allowed=subset)
        repeat(150){
            val next=state.rotated()
            check(next.active!=state.active&&next.active in subset)
            state=next
        }
    }

    @Test fun refreshAndNavigate(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("appearance",0)
        val dir=InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let{File(it)}?:context.filesDir
        dir.mkdirs()
        fun show(page:Int,id:String){
            rule.waitUntil(15000){rule.onAllNodesWithTag("page-$page-$id").fetchSemanticsNodes().isNotEmpty()&&
                rule.onAllNodesWithTag("photo-$id",useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()}
            rule.waitForIdle()
        }
        fun capture(page:Int,id:String){
            show(page,id)
            val image=rule.onRoot().captureToImage().asAndroidBitmap()
            File(dir,"page-$page-$id.png").outputStream().use{
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
            }
        }
        fun nav(page:Int){rule.onNodeWithTag("nav-$page").performClick()}
        try{
            prefs.edit().putString("landmarkMode","random").putString("landmarkFrequency","24")
                .putString("landmarkActive","palmela").putLong("landmarkLast",System.currentTimeMillis())
                .putStringSet("landmarkAllowed",setOf("palmela","dragao")).apply()
            rule.activityRule.scenario.recreate()
            show(0,"palmela")
            rule.onNodeWithTag("page-refresh").performClick()
            rule.waitUntil(60000){rule.onAllNodesWithTag("page-updating").fetchSemanticsNodes().isEmpty()}
            rule.mainClock.advanceTimeBy(600)
            capture(0,"dragao")
            for(page in listOf(5,6,1,4)){
                nav(page)
                capture(page,"dragao")
                if(page==5){
                    rule.onNodeWithText("Comparar modelos").performScrollTo().performClick()
                    capture(2,"dragao")
                }
            }

            for((page,label) in listOf(3 to "Gerir localidades",7 to "Personalizar página inicial",8 to "Temas gráficos",9 to "Unidades meteorológicas",11 to "Notificações",12 to "Atualização e bateria",13 to "Widgets",14 to "Aspeto e cartões",15 to "Cópia de segurança",16 to "Sobre a aplicação",10 to "Diagnóstico")){
                if(page!=3)rule.onNodeWithTag("page-back").performClick()
                show(4,"dragao")
                rule.onNodeWithText(label).performScrollTo().performClick()
                capture(page,"dragao")
            }
            rule.onNodeWithTag("page-refresh").performClick()
            show(10,"palmela")
            nav(6)
            capture(6,"palmela")
            nav(0)
            show(0,"palmela")
            rule.waitUntil(60000){rule.onAllNodesWithTag("page-updating").fetchSemanticsNodes().isEmpty()}
            rule.onNodeWithTag("page-body").performTouchInput{swipeDown()}
            show(0,"dragao")
            check(prefs.getString("landmarkActive","")=="dragao")
        }finally{
            prefs.edit().remove("landmarkMode").remove("landmarkFrequency").remove("landmarkLast")
                .remove("landmarkAllowed").remove("landmarkActive").apply()
        }
    }
}
