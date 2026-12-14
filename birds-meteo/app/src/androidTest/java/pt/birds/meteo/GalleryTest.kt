package pt.birds.meteo

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class GalleryTest {
    @get:Rule val rule=createComposeRule()
    @Test fun allLandmarkScreens(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val repo=Repo(context)
        val p=repo.places().first{it.id=="carnaxide"}
        val d=runBlocking{repo.refresh(p,false)}
        var selected by mutableStateOf("dragao")
        val dir=InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let{File(it)}?:context.filesDir
        dir.mkdirs()
        rule.setContent{
            MaterialTheme{
                Column(Modifier.fillMaxSize()){
                    Box(Modifier.weight(1f)){
                        LandmarkHome(selected,true,loadPhoto(selected),p,d,null,listOf(p),1,{},{},false,{},{})
                    }
                    SceneNav(selected,0){}
                }
            }
        }
        check(scenes.keys==landmarkThemes.keys)
        check(scenes.values.map{it.number}==listOf(1,2,3,4,5,6,7,22,23,26,27,29))
        for((id,scene) in scenes){
            rule.runOnIdle{selected=id}
            rule.waitUntil(10000){rule.onAllNodesWithTag("photo-$id").fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithTag("scene-${scene.number}").assertIsDisplayed()
            rule.onNodeWithText("Previsão horária").assertIsDisplayed()
            rule.onNodeWithText("Qualidade do ar").assertIsDisplayed()
            rule.onNodeWithText("Vento").assertIsDisplayed()
            rule.onNodeWithText("Próximos 7 dias").assertExists()
            val image=rule.onRoot().captureToImage().asAndroidBitmap()
            File(dir,"layout-${scene.number.toString().padStart(2,'0')}-$id.png").outputStream().use{
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
            }
        }
    }
}
