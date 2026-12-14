package pt.birds.meteo

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal val LocalPhoto=compositionLocalOf<ImageBitmap?>{null}
internal fun Modifier.photoFrame()=clip(RoundedCornerShape(22.dp))
@Composable internal fun loadPhoto(id:String):ImageBitmap?{
    val assets=LocalContext.current.assets
    var photo by remember(id){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(id){
        photo=withContext(Dispatchers.IO){
            runCatching{assets.open("photos/$id.webp").use{BitmapFactory.decodeStream(it)?.asImageBitmap()}}.getOrNull()
        }
    }
    return photo
}
@Composable internal fun PhotoLayer(photo:ImageBitmap,modifier:Modifier,code:Int?,hour:Int?,night:Boolean){
    Image(photo,null,modifier,contentScale=ContentScale.Crop)
    val hue=when(code?:-1){
        in 95..99->Color(0xFF49386A)
        in 71..77,85,86->Color(0xFFB7D7EF)
        45,48->Color(0xFF97A6AE)
        in 51..82->Color(0xFF154C70)
        2,3->Color(0xFF526879)
        else->Color.Transparent
    }
    val sky=when{
        night->Color(0xFF081C42)
        hour in listOf(6,7,18,19,20)->Color(0xFFE78342)
        else->Color.Transparent
    }
    val veil=if(LocalLightWeather.current)Color.White else Color(0xFF051327)
    Box(modifier.background(sky.copy(alpha=sky.alpha*.36f)).background(hue.copy(alpha=hue.alpha*.33f))
        .background(Brush.verticalGradient(listOf(veil.copy(alpha=.28f),veil.copy(alpha=.74f),veil.copy(alpha=.61f),veil.copy(alpha=.88f)))))
}
internal val alertTypes=linkedMapOf("hot" to "Calor","cold" to "Frio","wind" to "Vento forte","uv" to "UV elevado","storm" to "Trovoada","summary" to "Resumo diário")
fun quietHour(hour:Int,start:Int,end:Int)=if(start<=end)hour in start until end else hour>=start||hour<end
fun widgetPlace(places:List<Place>,choice:String?,primary:String?)=places.find{it.id==choice}?:places.find{it.id==primary}?:places.firstOrNull()

@Composable internal fun AlertControls(){
    val prefs=AlertSettings.prefs(LocalContext.current)
    var quiet by remember{mutableStateOf(prefs.getBoolean("quiet",false))}
    Row{Text("Silenciar todas as notificações",Modifier.weight(1f));Switch(quiet,{quiet=it;prefs.edit().putBoolean("quiet",it).apply()})}
    @Composable fun limit(key:String,label:String,default:Int,min:Int,max:Int){
        var n by remember(key){mutableIntStateOf(prefs.getInt(key,default))}
        Line(label,n.toString())
        Slider(n.toFloat(),{n=kotlin.math.round(it).toInt();prefs.edit().putInt(key,n).apply()},valueRange=min.toFloat()..max.toFloat(),steps=max-min-1)
    }
    if(quiet){
        limit("from","Início do silêncio (h)",22,0,23)
        limit("until","Fim do silêncio (h)",7,0,23)
        Text("Horas iguais desativam o silêncio.")
    }
    limit("summaryHour","Resumo a partir das (h)",8,0,23)
    limit("hotLimit","Calor a partir de (°C)",35,20,50)
    limit("coldLimit","Frio até (°C)",3,-20,15)
    limit("windLimit","Vento a partir de (km/h)",50,10,150)
    limit("uvLimit","UV a partir de",8,1,15)
    Text("Horas do dispositivo. O resumo é enviado na primeira atualização permitida. Cada previsão gera no máximo um aviso diário por local e tipo.")
}
@Composable internal fun WidgetOptions(s:MeteoState){
    val c=LocalContext.current
    val prefs=c.getSharedPreferences("widgets",0)
    val ids=AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,WeatherWidget::class.java))
    for(id in ids)key(id){
        Text("Widget $id")
        @Composable fun choose(name:String,values:Map<String,String>){
            var open by remember{mutableStateOf(false)}
            var value by remember{mutableStateOf(prefs.getString(name,null))}
            Box{
                OutlinedButton(onClick={open=true}){Text(values[value]?:values.values.first())}
                DropdownMenu(expanded=open,onDismissRequest={open=false}){
                    values.forEach{(k,v)->DropdownMenuItem(text={Text(v)},onClick={
                        prefs.edit().putString(name,k).apply()
                        value=k;open=false;WeatherWidget.updateAll(c)
                    })}
                }
            }
        }
        choose("place$id",mapOf("" to "Localidade principal")+s.places.associate{it.id to it.name})
        choose("size$id",mapOf("auto" to "Automático","2×2" to "2×2 · Atual","4×2" to "4×2 · Hoje","4×4" to "4×4 · Próximos dias"))
    }
}
@Composable internal fun ExtraDiagnostics(s:MeteoState){
    val ctx=LocalContext.current
    val log=ctx.getSharedPreferences("health",0)
    val net=ctx.getSystemService(android.net.ConnectivityManager::class.java)
    fun time(k:String)=log.getLong(k,0).takeIf{it>0}?.let{java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}?:"Sem registo"
    Section("Atualizações"){
        Line("Rede",if(net.activeNetwork==null)"Sem ligação" else if(net.isActiveNetworkMetered)"Tarifada" else "Não tarifada")
        Line("Notificações",if(AlertSettings.permitted(ctx))"Permitidas" else "Bloqueadas")
        Line("Última execução",time("attempt"))
        Line("Última conclusão",time("finished"))
        Source(s.observations,"Observações IPMA")
        Source(s.seismic,"Sismos IPMA")
        Source(s.kp,"Atividade geomagnética NOAA")
        s.fire.forEachIndexed{i,p->Source(p,"Incêndio IPMA D+$i")}
        Source(s.radar,"Radar RainViewer",10)
    }
}
