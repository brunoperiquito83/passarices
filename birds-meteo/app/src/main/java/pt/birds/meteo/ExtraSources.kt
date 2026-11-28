package pt.birds.meteo

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.time.*
import java.util.Locale
import kotlin.math.*

internal const val IPMA_CITIES="https://api.ipma.pt/open-data/distrits-islands.json"
internal data class IpmaCity(val id:Int,val name:String,val distance:Double)
internal fun nearestIpmaCity(p:Place,raw:String):IpmaCity?{
    val arr=JSONObject(raw).optJSONArray("data")?:return null
    return (0 until arr.length()).mapNotNull{i->
        val r=arr.optJSONObject(i)?:return@mapNotNull null
        val lat=r.number("latitude")?.takeIf{it in -90.0..90.0}?:return@mapNotNull null
        val lon=r.number("longitude")?.takeIf{it in -180.0..180.0}?:return@mapNotNull null
        val id=r.optInt("globalIdLocal");val name=r.optString("local")
        val d=distanceKm(p.latitude,p.longitude,lat,lon)
        if(id<=0||name.isBlank()||d>80.0)null else IpmaCity(id,name,d)
    }.minByOrNull{it.distance}
}
internal fun ipmaDailyUrl(id:Int)="https://api.ipma.pt/open-data/forecast/meteorology/cities/daily/$id.json"
internal fun recentClimateUrl(p:Place,month:YearMonth)="https://archive-api.open-meteo.com/v1/archive?latitude=${p.latitude}&longitude=${p.longitude}&start_date=${month.atDay(1)}&end_date=${month.atEndOfMonth()}&daily=temperature_2m_mean,precipitation_sum&models=era5&timezone=auto"

@Composable internal fun AlternativeForecast(p:Place,s:MeteoState,unavailable:Boolean){
    val key=s.extraKey(p,"ipma_alt")
    LaunchedEffect(p,unavailable){if(unavailable)s.loadIpmaAlternative(p)}
    Section("Previsão alternativa · IPMA"){
        Text("Previsão diária da localidade IPMA mais próxima, até 80 km; nunca substitui silenciosamente os dados do ponto.",color=subtle,fontSize=12.sp)
        Button(onClick={s.loadIpmaAlternative(p)}){Text("Consultar previsão IPMA")}
        val packet=s.extras[key]
        if(packet!=null){
            Source(packet,"IPMA",180)
            val root=packet.obj()
            val name=root?.optString("city").orEmpty()
            if(name.isNotBlank())Line("Local de previsão","$name · ${formatValue(root.number("distance"),"km")}")
            val arr=root?.optJSONArray("data")
            val today=LocalDate.now(ZoneId.of("Europe/Lisbon"))
            val rows=(0 until (arr?.length()?:0)).mapNotNull{i->arr?.optJSONObject(i)}.filter{r->runCatching{!LocalDate.parse(r.optString("forecastDate")).isBefore(today)}.getOrDefault(false)}
            if(rows.isEmpty())Text("Sem previsão atual disponível.")
            rows.forEach{r->Line(r.optString("forecastDate"),"${formatValue(r.number("tMin"),"°C")} / ${formatValue(r.number("tMax"),"°C")} · ${formatValue(r.number("precipitaProb"),"%")}") }
        }
    }
}

internal fun satelliteUrl(p:Place,lightning:Boolean,time:Instant):String{
    require(p.latitude in -70.0..70.0&&p.longitude in -70.0..70.0)
    val dx=5.0;val dy=4.0
    val bbox=listOf(p.longitude-dx,p.latitude-dy,p.longitude+dx,p.latitude+dy).joinToString(","){String.format(Locale.ROOT,"%.4f",it)}
    val layer=if(lightning)"mtg_fd:li_afa" else "mtg_fd:ir105_hrfi"
    return "https://view.eumetsat.int/geoserver/ows?service=WMS&version=1.1.1&request=GetMap&layers=$layer&styles=&srs=EPSG:4326&bbox=$bbox&width=640&height=512&format=image/png&transparent=TRUE&time=$time"
}
internal suspend fun fetchSatelliteImage(url:String):Bitmap=withContext(Dispatchers.IO){
    val c=URL(url).openConnection() as HttpsURLConnection
    try{
        c.connectTimeout=15000;c.readTimeout=25000;c.setRequestProperty("User-Agent","BirdsMeteo/0.9")
        if(c.responseCode !in 200..299)throw java.io.IOException("HTTP ${c.responseCode}")
        if(!c.contentType.orEmpty().startsWith("image/"))throw java.io.IOException("Resposta sem imagem")
        c.inputStream.use{BitmapFactory.decodeStream(it)?:throw java.io.IOException("Imagem inválida")}
    }finally{c.disconnect()}
}
@Composable internal fun SatellitePanel(p:Place,lightning:Boolean){
    var request by remember(p,lightning){mutableIntStateOf(0)}
    var image by remember(p,lightning){mutableStateOf<Bitmap?>(null)}
    var message by remember(p,lightning){mutableStateOf("Consulta manual.")}
    var busy by remember(p,lightning){mutableStateOf(false)}
    var requestedTime by remember(p,lightning){mutableStateOf<Instant?>(null)}
    LaunchedEffect(p,lightning,request){
        if(request==0)return@LaunchedEffect
        busy=true;image=null;requestedTime=null;message="A carregar…"
        try{
            val interval=if(lightning)300L else 600L
            val instant=Instant.ofEpochSecond((Instant.now().epochSecond-1800L)/interval*interval)
            requestedTime=instant
            image=fetchSatelliteImage(satelliteUrl(p,lightning,instant))
            message=if(lightning)"Acumulação ótica de relâmpagos em 5 minutos; imagem vazia não confirma ausência de raios." else "Imagem infravermelha de nuvens; não é radar de precipitação."
        }catch(e:CancellationException){throw e}catch(e:Exception){message="Imagem indisponível: ${e.message?:"erro de rede"}"}finally{busy=false}
    }
    Text(if(lightning)"Meteosat MTG · Lightning Imager (LI AFA)" else "Meteosat MTG · FCI IR 10,5 µm",color=subtle)
    Button(enabled=!busy,onClick={request++}){Text(if(busy)"A carregar…" else "Carregar imagem")}
    requestedTime?.let{Text("Instante pedido (UTC): $it · instante efetivo não verificado",fontSize=11.sp,color=subtle)}
    image?.let{Image(it.asImageBitmap(),contentDescription=if(lightning)"Imagem de atividade elétrica observada" else "Imagem infravermelha do satélite",modifier=Modifier.fillMaxWidth().aspectRatio(1.25f))}
    Text(message,fontSize=12.sp,color=subtle)
    Text("Fonte: EUMETSAT / EUMETView. Não usar como sistema de emergência.",fontSize=11.sp,color=subtle)
}
@Composable internal fun OfficialTides(){
    val context=LocalContext.current
    Section("Marés oficiais"){
        Text("Consulta de preia-mares e baixa-mares por porto. Não confundir a previsão oficial com o nível médio do mar do modelo.",color=subtle,fontSize=12.sp)
        TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.marinha.pt/pt/servicos/informacao-maritima/Paginas/PrevisaodasMares.aspx")))}}){Text("Previsão das marés · Marinha")}
        TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.hidrografico.pt/paginas-genericas/dt/doc/previsao-oceanografica/")))}}){Text("Tabelas oficiais · Instituto Hidrográfico")}
        Text("A consulta abre a fonte oficial. Não há extração automática de alturas e horários nesta versão.",color=subtle,fontSize=11.sp)
    }
}
