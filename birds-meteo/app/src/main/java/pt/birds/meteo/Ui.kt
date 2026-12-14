package pt.birds.meteo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val bg:Color @Composable get()=MaterialTheme.colorScheme.background
private val LocalCardColors=compositionLocalOf<ColorScheme?>{null}
internal val accent:Color @Composable get()=MaterialTheme.colorScheme.primary
internal val subtle:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
private val LocalHiddenCards=compositionLocalOf<Set<String>>{emptySet()}
internal val LocalLightWeather=compositionLocalOf{false}
private val cardTitles=listOf("Observações reais · IPMA","Risco de incêndio rural · IPMA","Sismicidade · últimos 30 dias","Hidrologia · caudal fluvial","Previsão a cada 15 minutos","Sol e Lua","Astronomia avançada","Atividade geomagnética · global","Climatologia · 1991–2020","Qualidade do ar e pólen","Histórico meteorológico","Meteorologia marítima","Previsão alternativa · IPMA","Marés oficiais") + WeatherSpec.fields.map{it.group}.distinct()

private val pt=Locale.forLanguageTag("pt-PT")
private val clock=DateTimeFormatter.ofPattern("dd/MM HH:mm",pt)
internal fun stamp(p:Packet?)=p?.saved?.takeIf{it>0}?.let{Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(clock)}?:"—"
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun BirdsApp(s:MeteoState,requestNotifications:()->Unit,locate:()->Unit){
    val list=s.all;val count=list.size+if(s.gps==null)1 else 0;val pager=rememberPagerState(initialPage=list.indexOfFirst{it.id==s.primary}.coerceAtLeast(0),pageCount={count});val scope=rememberCoroutineScope();var tab by remember{mutableIntStateOf(0)};val place=list.getOrNull(pager.currentPage)
    val settingsScroll=rememberScrollState()
    var themeParent by remember{mutableIntStateOf(4)}
    val backTarget=when(tab){2->5;8->themeParent;in settingNames->4;else->0}
    val back:()->Unit={tab=backTarget}
    val shortcut:()->Unit={themeParent=tab;tab=8}
    androidx.activity.compose.BackHandler(enabled=tab!=0){back()}
    val ctx=LocalContext.current
    val prefs=remember{ctx.getSharedPreferences("appearance",android.content.Context.MODE_PRIVATE)}
    var mode by remember{mutableStateOf(prefs.getString("theme","system")?:"system")}
    var hidden by remember{mutableStateOf(prefs.getStringSet("hiddenCards",emptySet())?.toSet()?:emptySet())}
    var usAqi by remember{mutableStateOf(prefs.getBoolean("usAqi",false))}
    var units by remember{mutableStateOf(listOf("wind","pressure","rain","distance").associateWith{prefs.getString("unit_$it","")?:""})}
    var fahrenheit by remember{mutableStateOf(prefs.getBoolean("fahrenheit",false))}
    var home by remember{mutableStateOf(readHome(prefs))}
    val saveHome:(HomeOptions)->Unit={v->home=v;writeHome(prefs,v)}
    var themes by remember{mutableStateOf(readThemes(prefs))}
    val saveThemes:(ThemeOptions)->Unit={v->themes=v;writeThemes(prefs,v)}
    fun rotate(){
        val next=themes.rotated()
        if(next!=themes)saveThemes(next)
    }
    val refreshPage:()->Unit={rotate();s.refresh(true)}
    val region=if(themes.frequency=="region")place?.id else null
    LaunchedEffect(themes.mode,themes.frequency,region){
        if(themes.mode=="random"&&themes.frequency in listOf("region","open"))rotate()
    }
    LaunchedEffect(themes.mode,themes.frequency,themes.last,themes.allowed){
        if(themes.mode!="random"||themes.allowed.size<2)return@LaunchedEffect
        val interval=themes.frequency.toLongOrNull()?.times(3600000L)?:return@LaunchedEffect
        val remaining=interval-(System.currentTimeMillis()-themes.last)
        kotlinx.coroutines.delay(remaining.coerceIn(0L,interval))
        rotate()
    }
    val activePhoto=loadPhoto(themes.active)
    val scene=scenes.getValue(themes.active)
    val systemDark=isSystemInDarkTheme()
    val light=mode=="light" || ((mode=="system"||mode=="dynamic")&&!systemDark)
    val scheme=when{
        mode=="dynamic"&&android.os.Build.VERSION.SDK_INT>=31 -> if(light)dynamicLightColorScheme(ctx)else dynamicDarkColorScheme(ctx)
        light -> lightColorScheme(primary=Color(0xFF135C83),background=Color(0xFFF0F6FA),surface=Color(0xFFF0F6FA),onSurface=Color(0xFF10283C),surfaceVariant=Color(0xFFDCEBF3),onSurfaceVariant=Color(0xFF34566D))
        else -> darkColorScheme(primary=Color(0xFF81D3F3),background=Color(0xFF0A1726),surface=Color(0xFF0A1726),onSurface=Color.White,surfaceVariant=Color(0xFF1A344B),onSurfaceVariant=Color(0xFFB3CADB))
    }
    LaunchedEffect(count){if(pager.currentPage>=count&&count>0)pager.scrollToPage(count-1)}
    val ink=lerp(if(mode=="dynamic")lerp(scene.glow,scheme.primary,.30f) else scene.glow,Color.White,if(light).79f else .68f)
    val themed=darkColorScheme(
        background=scene.base,surface=lerp(scene.base,scene.glass,.46f),
        surfaceVariant=scene.glass,onSurface=Color.White,onBackground=Color.White,
        onSurfaceVariant=lerp(scene.glow,Color.White,.85f),
        primary=ink,onPrimary=scene.base,secondary=ink,onSecondary=scene.base,
        secondaryContainer=scene.glass,onSecondaryContainer=Color.White,
        primaryContainer=scene.glass,onPrimaryContainer=Color.White,
        outline=lerp(scene.glow,Color.White,.53f),outlineVariant=scene.glass)
    MaterialTheme(colorScheme=themed){
        CompositionLocalProvider(LocalCardColors provides (if(mode=="light")scheme.copy(primary=scene.glass,onSurface=scene.base,onSurfaceVariant=scene.glass) else null),localScene provides scene,LocalLightWeather provides light,LocalHome provides home,LocalFahrenheit provides fahrenheit,LocalUnits provides units,LocalUsAqi provides usAqi){
        Box(Modifier.fillMaxSize().background(scene.base).safeDrawingPadding().testTag("page-$tab-${themes.active}")){
            if(tab!=0||place==null){
                val packet=place?.let{s.data[it.id]?.weather}
                val w=remember(packet){packet?.obj()}
                val current=w?.optJSONObject("current")
                Landscape(themes.active,activePhoto,themes.adaptive,current.number("weather_code")?.toInt(),
                    current.number("is_day")==0.0,w?.localNow()?.hour?:LocalTime.now().hour)
                Box(Modifier.fillMaxWidth().height(306.dp).background(Brush.verticalGradient(listOf(scene.base.copy(.16f),scene.base.copy(.39f),Color.Transparent))))
            }
            Scaffold(containerColor=Color.Transparent,contentColor=Color.White,topBar={
                if(tab in settingNames||tab==2){
                    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                        TextButton(onClick=back,modifier=Modifier.testTag("page-back")){Text("‹  Voltar",color=Color.White,fontSize=16.sp)}
                        Spacer(Modifier.weight(1f))
                        if(tab==10||tab==2)TextButton(onClick=refreshPage,modifier=Modifier.testTag("page-refresh")){Text("Atualizar",color=Color.White)}
                    }
                }else if(tab!=0)SceneHeader(scene,if(tab in listOf(1,2,5,6))place else null,list,count,
                    {i->scope.launch{pager.scrollToPage(i)}},refreshPage,s.updating,if(tab==4)null else shortcut,
                    Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp))
            },bottomBar={SceneNav(themes.active,tab){if(it==4)themeParent=4;tab=it}}){pad->
            PullToRefreshBox(isRefreshing=s.updating,onRefresh=refreshPage,modifier=Modifier.fillMaxSize().padding(pad).testTag("page-body")) { when(tab){
                0->Column{HorizontalPager(state=pager,modifier=Modifier.weight(1f),key={i->list.getOrNull(i)?.id?:"gps_pending"}){i->val p=list.getOrNull(i);if(p==null){Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text("Localização atual",fontSize=24.sp);Text(s.gpsMessage,color=subtle);Button(onClick=locate){Text("Obter localização GPS")}}}else{CompositionLocalProvider(LocalHiddenCards provides hidden){LandmarkHome(themes.active,themes.adaptive,activePhoto,p,s.data[p.id],s.warnings,list,count,{j->scope.launch{pager.scrollToPage(j)}},refreshPage,s.updating,locate,shortcut)}}}}
                5->if(place!=null)CompositionLocalProvider(LocalHiddenCards provides hidden){WeatherPage(place,s.data[place.id],s.warnings,s,locate){tab=2}}else GpsPending(s,locate)
                10->DiagnosticsPage(s,refreshPage)
                9->UnitSettings(usAqi,{usAqi=it;prefs.edit().putBoolean("usAqi",it).apply()},fahrenheit,{fahrenheit=it;prefs.edit().putBoolean("fahrenheit",it).apply()},units){key,value->units=units+(key to value);prefs.edit().putString("unit_$key",value).apply()}
                8->ThemeSettings(themes,saveThemes,place?:s.places.first(),s,activePhoto)
                7->HomeSettings(home,saveHome)
                6->if(place!=null)AirPage(place,s.data[place.id])else GpsPending(s,locate)
                1->if(place!=null)MapPage(place,s)else GpsPending(s,locate)
                2->if(place!=null)ComparePage(list,place,s)else GpsPending(s,locate)
                3->PlacesPage(s,locate){id->tab=0;scope.launch{pager.scrollToPage(s.all.indexOfFirst{it.id==id}.coerceAtLeast(0))}}
                4->SettingsIndex(settingsScroll){themeParent=4;tab=it}
                in 11..16->OptionsPage(tab,s,requestNotifications,mode,{mode=it;prefs.edit().putString("theme",it).apply()},hidden,{hidden=it;prefs.edit().putStringSet("hiddenCards",it).apply()},refreshPage)
            }
            }}
        }
        }
    }
}
@Composable private fun GpsPending(s:MeteoState,locate:()->Unit){Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text("Localização atual");Text(s.gpsMessage,color=subtle);Button(onClick=locate){Text("Obter localização GPS")}}}
internal fun ThemeOptions.rotated():ThemeOptions{
    if(mode!="random")return this
    val next=allowed.filter{it!=active&&it in landmarkThemes}.randomOrNull()?:return this
    return copy(active=next,last=System.currentTimeMillis())
}

@Composable internal fun Section(title:String,content:@Composable ColumnScope.()->Unit){
    if(title in LocalHiddenCards.current)return
    val colors=LocalCardColors.current
    @Composable fun body(){
        Column(Modifier.padding(4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(title,fontSize=15.sp,fontWeight=FontWeight.Bold)
            content()
        }
    }
    if(colors==null)Glass(Modifier.fillMaxWidth()){body()}
    else MaterialTheme(colorScheme=colors){
        val s=localScene.current
        val shape=RoundedCornerShape(21.dp)
        CompositionLocalProvider(LocalContentColor provides s.base){
            Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color.White.copy(.97f),lerp(s.glow,Color.White,.85f).copy(.95f))),shape)
                .border(1.dp,s.glow.copy(.45f),shape).padding(horizontal=10.dp,vertical=9.dp)){body()}
        }
    }
}
@Composable internal fun Line(label:String,value:String){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){Text(label,color=subtle,fontSize=13.sp,modifier=Modifier.weight(1f));Text(value,fontSize=14.sp,fontWeight=FontWeight.Medium)}}
@Composable internal fun Source(p:Packet?,name:String,minutes:Long=60){Text("$name · Descarregado: ${stamp(p)}"+(if(p?.saved!=null&&expired(p.saved,System.currentTimeMillis(),minutes)) " · desatualizado" else ""),color=subtle,fontSize=11.sp);p?.error?.let{Text("Falha de atualização: $it",color=if(LocalCardColors.current==null)Color(0xFFFFCE8A) else Color(0xFF893900),fontSize=12.sp)}}
@Composable private fun WeatherPage(p:Place,d:LocalData?,warn:Packet?,s:MeteoState,locate:()->Unit,compare:()->Unit){val w=d?.weather?.obj();val h=w?.optJSONObject("hourly");val day=w?.optJSONObject("daily");val c=w?.optJSONObject("current");val i=w.hourIndex();val a=d?.air?.obj();val ah=a?.optJSONObject("hourly");val ai=a.hourIndex();val code=c.number("weather_code")?.toInt()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Detalhes",fontSize=27.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(displayTemperature(c.number("temperature_2m")),fontSize=43.sp,fontWeight=FontWeight.Medium)
                Text(describeWeather(code),fontWeight=FontWeight.Bold)
                Text(p.reference,color=subtle,fontSize=13.sp)
            }
            SkyIcon(code,c.number("is_day")==0.0,Modifier.size(77.dp))
        }
        Glass(Modifier.fillMaxWidth()){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                for((label,value) in listOf("Sensação" to c.number("apparent_temperature"),"Máxima" to day.at("temperature_2m_max",0),"Mínima" to day.at("temperature_2m_min",0))){
                    Column(Modifier.weight(1f)){
                        Text(label,fontSize=12.sp,color=subtle)
                        Text(displayTemperature(value).replace(' ','\u00A0'),fontSize=14.sp,fontWeight=FontWeight.Bold)
                    }
                }
            }
            Source(d?.weather,"Open-Meteo · modelo, não medição")
            Row{TextButton(onClick=compare){Text("Comparar modelos")};if(p.gps)TextButton(onClick=locate){Text("Atualizar posição")}}
        }
        Alerts(p,warn)
        Fold("Previsão por hora e por dia"){
        Section("Próximas 48 horas"){val indices=(i.coerceAtLeast(0) until minOf(i.coerceAtLeast(0)+48,h.times().size)).toList();if(indices.isEmpty())Text("Sem previsão disponível") else {Trend(indices.map{h.at("temperature_2m",it)});LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)){items(indices){j->Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.width(77.dp)){Text(h.strAt("time",j)?.replace('T',' ')?.takeLast(5)?:"—",color=subtle,fontSize=12.sp);Text(displayTemperature(h.at("temperature_2m",j)),fontSize=20.sp);Text(describeWeather(h.at("weather_code",j)?.toInt()),fontSize=10.sp,minLines=2);Text(displayValue(h.at("precipitation_probability",j),"%"),color=accent,fontSize=12.sp);Text(displayValue(h.at("wind_speed_10m",j),"km/h"),fontSize=11.sp)}}}}}
        Section("Previsão diária · até 16 dias"){val dates=day.times();if(dates.isEmpty())Text("Sem previsão disponível");dates.forEachIndexed{j,date->val label=runCatching{LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE dd/MM",pt))}.getOrDefault(date);Line(label,"${displayTemperature(day.at("temperature_2m_min",j))} / ${displayTemperature(day.at("temperature_2m_max",j))} · ${displayValue(day.at("precipitation_probability_max",j),"%")}");Text("${describeWeather(day.at("weather_code",j)?.toInt())} · ${displayValue(day.at("precipitation_sum",j),"mm")} · Rajadas ${displayValue(day.at("wind_gusts_10m_max",j),"km/h")}",color=subtle,fontSize=11.sp);if(j<dates.lastIndex)HorizontalDivider(color=Color.White.copy(alpha=.08f))}}
        Section("Previsão a cada 15 minutos"){Text("Valores de modelo; podem ser interpolados.",color=subtle,fontSize=12.sp);val q=w?.optJSONObject("minutely_15");val qi=w.hourIndex("minutely_15").coerceAtLeast(0);val indices=(qi until minOf(qi+24,q.times().size)).toList();if(indices.isEmpty())Text("Sem dados disponíveis") else LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp)){items(indices){j->Column{Text(q.strAt("time",j)?.takeLast(5)?:"—",color=subtle);Text(displayValue(q.at("temperature_2m",j),"°C"));Text(displayValue(q.at("precipitation",j),"mm"),color=accent)}}}}
        }
        Fold("Observações e previsão do IPMA"){
        StationSection(p,s.observations)
        AlternativeForecast(p,s,c.number("temperature_2m")==null||d?.weather?.error!=null)
        }
        Fold("Vento, chuva e atmosfera"){
        WeatherSpec.fields.groupBy{it.group}.forEach{(group,fields)->Section(group){fields.forEach{f->val v=c.number(f.key)?:h.at(f.key,i);Line(f.label,displayValue(v,f.unit)+(if(f.key=="wind_direction_10m"&&v!=null) " ${direction(v)}" else ""))};if(group=="Vento")Line("Escala de Beaufort",beaufort(c.number("wind_speed_10m")?:h.at("wind_speed_10m",i))?.toString()?:"—");Text("Valores atuais ou da hora em curso · — = indisponível",fontSize=11.sp,color=subtle)}}
        }
        Fold("Incêndios, sismos e rios"){RiskSections(p,s)}
        Fold("Sol, Lua e astronomia"){
        Section("Sol e Lua"){Line("Nascer do Sol",day.strAt("sunrise",0)?.takeLast(5)?:"—");Line("Pôr do Sol",day.strAt("sunset",0)?.takeLast(5)?:"—");Line("Duração do dia",day.at("daylight_duration",0)?.let{ "${it.toInt()/3600}h ${it.toInt()%3600/60}min"}?:"—");val phase=moonPhase(w?.localNow()?.toLocalDate()?:LocalDate.now());Line("Fase lunar (aprox.)",phase.first);Line("Iluminação (aprox.)","${phase.second}%")}
        AstronomySection(p,w,s)
        GeomagneticSection(s.kp)
        }
        Fold("Clima e histórico"){
        ClimateSection(p,s)
        Section("Histórico meteorológico"){var date by remember(p.id){mutableStateOf(LocalDate.now().minusDays(7).toString())};OutlinedTextField(value=date,onValueChange={date=it},label={Text("Data AAAA-MM-DD")},singleLine=true);val dt=runCatching{LocalDate.parse(date)}.getOrNull();Button(enabled=dt!=null&&dt.isBefore(LocalDate.now())&&dt.year>=1940,onClick={dt?.let{s.loadExtra(p,"history",it)}}){Text("Consultar histórico")};val packet=dt?.let{s.extras[s.extraKey(p,"history",it)]};if(packet!=null){Source(packet,"Open-Meteo Archive · reanálise");val obj=packet.obj()?.optJSONObject("daily");Line("Máxima",displayValue(obj.at("temperature_2m_max",0),"°C"));Line("Mínima",displayValue(obj.at("temperature_2m_min",0),"°C"));Line("Precipitação",displayValue(obj.at("precipitation_sum",0),"mm"));Line("Vento máximo",displayValue(obj.at("wind_speed_10m_max",0),"km/h"))}}
        }
        Fold("Mar e marés"){
        Section("Meteorologia marítima"){Text("Consulta da célula marítima disponível; pode ficar longe de localidades interiores.",fontSize=12.sp,color=subtle);Button(onClick={s.loadExtra(p,"marine")}){Text("Consultar mar")};s.extras[s.extraKey(p,"marine")]?.let{packet->Source(packet,"Open-Meteo Marine");val obj=packet.obj();val m=obj?.optJSONObject("hourly");val mi=obj.hourIndex();Line("Célula marítima","${displayValue(obj.number("latitude"))}, ${displayValue(obj.number("longitude"))}");listOf(Field("wave_height","Altura das ondas","m"),Field("wave_period","Período","s"),Field("wave_direction","Direção","°"),Field("swell_wave_height","Ondulação","m"),Field("swell_wave_period","Período da ondulação","s"),Field("sea_surface_temperature","Temperatura da água","°C"),Field("ocean_current_velocity","Corrente","km/h"),Field("sea_level_height_msl","Nível do mar estimado","m")).forEach{f->Line(f.label,displayValue(m.at(f.key,mi),f.unit))}}}
        OfficialTides()
        }
        Fold("Qualidade do ar e pólen"){
        Section("Qualidade do ar e pólen"){Source(d?.air,"CAMS / Open-Meteo");WeatherSpec.air.forEach{f->Line(f.label,displayValue(ah.at(f.key,ai),f.unit))};Text("Pólen pode estar indisponível fora da época.",fontSize=11.sp,color=subtle)}
        }
        Text("Dados: Open-Meteo, CAMS, IPMA. As previsões não são medições locais.",fontSize=11.sp,color=subtle);Spacer(Modifier.height(8.dp))
    }
}
@Composable private fun Trend(values:List<Double?>){val finite=values.filterNotNull();if(finite.size<2)return;val min=finite.min();val span=(finite.max()-min).coerceAtLeast(1.0);val lineColor=accent;Canvas(Modifier.fillMaxWidth().height(55.dp)){values.zipWithNext().forEachIndexed{i,(a,b)->if(a!=null&&b!=null)drawLine(lineColor,Offset(size.width*i/(values.size-1),size.height*(1-((a-min)/span).toFloat())),Offset(size.width*(i+1)/(values.size-1),size.height*(1-((b-min)/span).toFloat())),strokeWidth=3.dp.toPx())}}}
@Composable internal fun Alerts(p:Place,packet:Packet?){Section("Avisos oficiais IPMA"){Source(packet,"IPMA",15);val arr=packet?.array();val rows=if(arr==null)emptyList()else List(arr.length()){arr.optJSONObject(it)}.filterNotNull().filter{it.optString("idAreaAviso")==p.district&&it.optString("awarenessLevelID") in listOf("yellow","orange","red")&&runCatching{LocalDateTime.parse(it.optString("endTime")).toInstant(ZoneOffset.UTC).isAfter(Instant.now())}.getOrDefault(false)};when{p.district.isBlank()->Text("Distrito não identificado; consulta oficial necessária.");arr==null->Text("Avisos indisponíveis.");rows.isEmpty()->Text(if(packet?.error!=null||expired(packet?.saved?:0,System.currentTimeMillis(),15))"Sem avisos no último ficheiro disponível; confirmação necessária." else "Sem avisos ativos ou futuros no ficheiro consultado.");else->rows.forEach{r->val level=r.optString("awarenessLevelID");Text("${mapOf("yellow" to "Amarelo","orange" to "Laranja","red" to "Vermelho")[level]} · ${r.optString("awarenessTypeName")}",color=when(level){"red"->Color(0xFFFF9696);"orange"->Color(0xFFFFB36D);else->Color(0xFFFFDE79)},fontWeight=FontWeight.Bold);Text(r.optString("text"));Text("${r.optString("startTime")} → ${r.optString("endTime")} UTC",fontSize=11.sp,color=subtle)}}}}
@Composable private fun ComparePage(places:List<Place>,p:Place,s:MeteoState){Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Comparar",fontSize=28.sp,fontWeight=FontWeight.Bold);Section("Localidades · condições do modelo"){places.forEach{loc->val packet=s.data[loc.id]?.weather;val c=packet?.obj()?.optJSONObject("current");Line(loc.name,"${displayValue(c.number("temperature_2m"),"°C")} · ${displayValue(c.number("wind_speed_10m"),"km/h")}");Text("Dados: ${stamp(packet)}",color=subtle,fontSize=10.sp)}};Section("Modelos · ${p.name}"){val models=listOf("ecmwf_ifs025" to "ECMWF IFS 0,25°","gfs_seamless" to "GFS","icon_seamless" to "ICON");Button(onClick={models.forEach{s.loadExtra(p,it.first)}}){Text("Carregar modelos")};models.forEach{(id,label)->val packet=s.extras[s.extraKey(p,id)];val o=packet?.obj();val h=o?.optJSONObject("hourly");val i=o.hourIndex();Text(label,fontWeight=FontWeight.Bold);Line("Temperatura",displayValue(h.at("temperature_2m",i),"°C"));Line("Precipitação",displayValue(h.at("precipitation",i),"mm"));Line("Vento",displayValue(h.at("wind_speed_10m",i),"km/h"));if(packet!=null)Source(packet,"Open-Meteo");if(i>=0)Trend((i until minOf(i+24,h.times().size)).map{h.at("temperature_2m",it)})};Text("Divergências entre modelos não equivalem a probabilidades.",color=subtle,fontSize=12.sp)}}}
@Composable private fun MapPage(p:Place,s:MeteoState){val ctx=LocalContext.current;Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Mapas · ${p.name}",fontSize=26.sp,fontWeight=FontWeight.Bold)
 var layer by remember{mutableIntStateOf(0)}
 Choice("Camada",listOf("Radar","Satélite","Trovoada","Outros mapas"),layer){layer=it}
 when(layer){
    0->Section("Radar de precipitação"){RadarPanel(p,s)}
    1->Section("Satélite infravermelho"){SatellitePanel(p,false)}
    2->Section("Descargas elétricas observadas"){SatellitePanel(p,true);TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.ipma.pt/pt/otempo/obs.dea/")))}}){Text("Rede de deteção IPMA")}}
    3->Section("Mapas externos"){TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://view.eumetsat.int/")))}}){Text("Satélite EUMETView")};TextButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.ipma.pt/pt/otempo/obs.radar/")))}){Text("Radar oficial IPMA")};TextButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.windy.com/${p.latitude}/${p.longitude}")))}){Text("Abrir mapa Windy")}}
 }
 Fold("Coordenadas do local"){Section("Coordenadas"){Line("Latitude",p.latitude.toString());Line("Longitude",p.longitude.toString())}}
}}

@Composable private fun PlacesPage(s:MeteoState,locate:()->Unit,select:(String)->Unit){var name by remember{mutableStateOf("")};var lat by remember{mutableStateOf("")};var lon by remember{mutableStateOf("")};Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Localidades",fontSize=28.sp,fontWeight=FontWeight.Bold);var find by remember{mutableStateOf(false)}
    OutlinedButton(onClick={find=!find}){Text(if(find)"Fechar pesquisa" else "Adicionar localidade")}
    if(find)PlaceSearch(s)
    Section("Localidades guardadas"){s.places.forEachIndexed{i,p->Column{
    var editing by remember(p.id){mutableStateOf(false)}
    Row(verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f).clickable{select(p.id)}){
            Text(p.name,fontWeight=FontWeight.SemiBold)
            Text(p.reference,color=subtle,fontSize=12.sp)
        }
        if(s.primary==p.id)Text("Principal",color=accent,fontSize=11.sp)
        TextButton(onClick={editing=!editing}){Text(if(editing)"Fechar" else "Editar")}
    }
    if(editing)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
    IconButton(onClick={s.move(i,-1)},enabled=i>0){Text("↑",fontSize=20.sp)}
    IconButton(onClick={s.move(i,1)},enabled=i<s.places.lastIndex){Text("↓",fontSize=20.sp)}
    Spacer(Modifier.weight(1f))
    TextButton(onClick={s.setPrimary(p.id)},contentPadding=PaddingValues(horizontal=4.dp)){
        Text(if(s.primary==p.id)"Principal ✓" else "Principal",fontSize=13.sp)
    }
    TextButton(onClick={s.remove(p.id)},enabled=s.places.size>1,contentPadding=PaddingValues(horizontal=4.dp)){
        Text("Remover",fontSize=13.sp)
    }
};HorizontalDivider(color=Color.White.copy(alpha=.08f))}}};Section("Localização atual"){Text(s.gps?.name?:s.gpsMessage);Button(onClick=locate){Text("Obter GPS")};s.gps?.let{TextButton(onClick={select(it.id)}){Text("Abrir página GPS")}}};Fold("Adicionar por coordenadas"){Section("Coordenadas"){OutlinedTextField(name,{name=it},label={Text("Nome")},singleLine=true);OutlinedTextField(lat,{lat=it},label={Text("Latitude")},singleLine=true);OutlinedTextField(lon,{lon=it},label={Text("Longitude")},singleLine=true);val a=lat.replace(',','.').toDoubleOrNull();val b=lon.replace(',','.').toDoubleOrNull();Button(enabled=name.isNotBlank()&&a!=null&&b!=null&&a in -90.0..90.0&&b in -180.0..180.0,onClick={if(a!=null&&b!=null){s.add(name,a,b);name="";lat="";lon=""}}){Text("Adicionar")}}};RestorePlaces(s)}}
@Composable private fun RestorePlaces(s:MeteoState){
    var confirm by remember{mutableStateOf(false)}
    TextButton(onClick={confirm=true}){Text("Restaurar localidades originais")}
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Restaurar localidades?")},text={Text("As localidades personalizadas serão removidas.")},confirmButton={TextButton(onClick={s.reset();confirm=false;s.refresh(true)}){Text("Restaurar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})}
@Composable private fun OptionsPage(tab:Int,s:MeteoState,requestNotifications:()->Unit,mode:String,onMode:(String)->Unit,hidden:Set<String>,onHidden:(Set<String>)->Unit,refreshPage:()->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
    Text(settingNames.getValue(tab),fontSize=26.sp,fontWeight=FontWeight.Bold)
    when(tab){
        11->NotificationOptions(s,requestNotifications)
        12->{Section("Perfis de bateria"){listOf(Triple("Máximo",15L,true),Triple("Equilibrado",30L,true),Triple("Económico",120L,true),Triple("Ultra económico",120L,false)).forEach{(label,minutes,enabled)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=s.background==enabled && s.refreshMinutes==minutes,onClick={s.applyProfile(minutes,enabled)});Text(label)}};Text("A preferência de rede é mantida. Ultra económico desativa o segundo plano.",color=subtle,fontSize=12.sp)};Fold("Ajustes manuais"){Section("Atualização"){Row(verticalAlignment=Alignment.CenterVertically){Text("Segundo plano (${s.refreshMinutes} min, não garantido)",modifier=Modifier.weight(1f));Switch(checked=s.background,onCheckedChange=s::setBackground)};listOf(15L,30L,60L,120L).forEach{m->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=s.refreshMinutes==m,onClick={s.setRefreshPolicy(m,s.wifiOnly)},enabled=s.background);Text("$m minutos")}};Row(verticalAlignment=Alignment.CenterVertically){Text("Apenas rede não tarifada",modifier=Modifier.weight(1f));Switch(checked=s.wifiOnly,onCheckedChange={s.setRefreshPolicy(s.refreshMinutes,it)},enabled=s.background)};Text("Atualização ao abrir e ao puxar para baixo. Android pode adiar tarefas em segundo plano.",color=subtle,fontSize=12.sp)}};Button(onClick=refreshPage){Text("Atualizar todas")}}
        13->{
    Section("Widget Android"){
        Text("Adicionar Birds Meteo a partir do seletor de widgets do ecrã inicial. Escolhe a localidade e o formato de cada widget abaixo.")
        WidgetOptions(s)
        Text("Atualizado pela aplicação e pelas tarefas de segundo plano. Sem dados recentes, indica a antiguidade.",color=subtle,fontSize=12.sp)
    }
        }
        14->{Section("Aspeto"){listOf("system" to "Sistema","light" to "Claro","dark" to "Escuro","dynamic" to "Dinâmico (Android 12+)").forEach{(id,label)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=mode==id,onClick={onMode(id)});Text(label,modifier=Modifier.clickable{onMode(id)})}}}
            Fold("Cartões de Detalhes"){Section("Cartões meteorológicos"){Text("Escolhe os cartões opcionais. Avisos oficiais e previsão principal mantêm-se visíveis.",fontSize=12.sp,color=subtle);cardTitles.distinct().forEach{title->Row(verticalAlignment=Alignment.CenterVertically){Text(title,modifier=Modifier.weight(1f));Switch(checked=title !in hidden,onCheckedChange={onHidden(if(it)hidden-title else hidden+title)})}};TextButton(onClick={onHidden(emptySet())}){Text("Mostrar todos")}}}
        }
        15->TransferPanel(s)
        16->{Section("Versão"){Text("Birds Meteo 0.14 RC · versão de validação");Text("12 fotografias disponíveis offline. Créditos e licenças em Temas gráficos.",color=subtle);Text("Fontes: Open-Meteo / ECMWF / DWD / NOAA, CAMS ENSEMBLE, IPMA.",fontSize=12.sp,color=subtle)}}
    }
 }
}

@Composable private fun StationSection(p:Place,packet:Packet?){
    val station=remember(p,packet){nearestObservation(p,packet)}
    Section("Observações reais · IPMA"){
        Source(packet,"Estações automáticas IPMA")
        if(station==null)Text("Não há medições válidas de uma estação a menos de 50 km nas últimas 3 horas.")
        else {
            Line("Estação",station.name);Line("Distância",displayValue(station.distance,"km"));Line("Hora da medição",station.time.replace('T',' ')+" UTC")
            val o=station.values
            listOf(Field("temperatura","Temperatura (média horária)","°C"),Field("humidade","Humidade","%"),Field("pressao","Pressão ao nível do mar","hPa"),Field("intensidadeVentoKM","Vento","km/h"),Field("precAcumulada","Chuva acumulada na hora","mm"),Field("radiacao","Radiação solar","kJ/m²")).forEach{f->Line(f.label,displayValue(ipmaValue(o.number(f.key)),f.unit))}
            Line("Direção do vento",ipmaDirection(ipmaValue(o.number("idDireccVento"))?.toInt()))
            Text("Medições na estação indicada, não no ponto exato da localidade. Valores em falta não são substituídos.",fontSize=11.sp,color=subtle)
        }
    }
}

@Composable private fun RiskSections(p:Place,s:MeteoState){
    Section("Risco de incêndio rural · IPMA"){
        val code=municipalities[p.id]
        if(code==null)Text("Concelho não confirmado para esta posição. Risco indisponível, não é risco reduzido.")
        else {
            val today=LocalDate.now(ZoneId.of("Europe/Lisbon"))
            s.fire.forEachIndexed{index,packet->
                val root=packet?.obj();val date=root?.optString("dataPrev")?.take(10);val local=root?.optJSONObject("local")?.optJSONObject(code)
                val level=local?.optJSONObject("data")?.number("rcm")?.takeIf{it%1==0.0}?.toInt()
                val label=if(date==today.plusDays(index.toLong()).toString())fireRiskLabel(level) else null
                Line(listOf("Hoje","Amanhã","Depois de amanhã")[index],label?:"Indisponível")
                Source(packet,"IPMA · ${date?:"data desconhecida"}")
            }
            Text("Índice oficial por concelho; não é previsão de incêndios ativos.",color=subtle,fontSize=11.sp)
        }
    }
    Section("Sismicidade · últimos 30 dias"){
        Source(s.seismic,"IPMA · Continente e Madeira")
        val a=s.seismic?.obj()?.optJSONArray("data");val now=Instant.now()
        val events=if(a==null)emptyList() else (0 until a.length()).mapNotNull{i->
            val r=a.optJSONObject(i)?:return@mapNotNull null
            val d=quakeDistance(p,r.number("lat"),r.number("lon")?:r.number("long"))?:return@mapNotNull null
            val t=utcInstant(r.optString("time"))?:return@mapNotNull null
            if(d>200||t.isAfter(now)||t.isBefore(now.minusSeconds(30L*86400)))null else Triple(r,d,t)
        }.sortedByDescending{it.third}
        if(a==null)Text("Dados indisponíveis.") else if(events.isEmpty())Text("Nenhum evento elegível num raio de 200 km no ficheiro disponível.") else {
            Line("Eventos no raio de 200 km",events.size.toString())
            events.take(10).forEach{(r,d,t)->
                Text(r.optString("obsRegion").ifBlank{"Epicentro sem nome"},fontWeight=FontWeight.Medium)
                Line("Magnitude ${r.optString("magType")}",displayValue(ipmaValue(r.number("magnitud"))))
                Line("Distância ao epicentro",displayValue(d,"km"));Text(t.toString()+" · UTC",color=subtle,fontSize=11.sp)
                HorizontalDivider(color=Color.White.copy(alpha=.08f))
            }
        }
        Text("Registo de eventos, não previsão de sismos. Açores não incluídos nesta fonte.",color=subtle,fontSize=11.sp)
    }
    Section("Hidrologia · caudal fluvial"){
        Button(onClick={s.loadExtra(p,"flood")}){Text("Consultar caudal · 7 dias")}
        val packet=s.extras[s.extraKey(p,"flood")];val o=packet?.obj();val day=o?.optJSONObject("daily")
        if(packet!=null){Source(packet,"Copernicus GloFAS / Open-Meteo");if(day.times().isEmpty())Text("Sem dados de caudal disponíveis.") else day.times().forEachIndexed{i,date->Line(date,displayValue(day.at("river_discharge",i),"m³/s"));Line("Intervalo P25–P75","${displayValue(day.at("river_discharge_p25",i))} – ${displayValue(day.at("river_discharge_p75",i),"m³/s")}")}}
        Text("Modelo do curso de água selecionado pelo fornecedor numa área de 5 km. Pode não representar um rio específico. Caudal não equivale a aviso de inundação.",color=subtle,fontSize=11.sp)
    }
}
@Composable private fun NotificationOptions(s:MeteoState,requestNotifications:()->Unit){
    Section("Permissões"){
        Text("Os avisos são configurados por localidade. Os limites e horários aplicam-se a todas.",fontSize=13.sp,color=subtle)
        OutlinedButton(onClick=requestNotifications){Text("Permissões Android")}
    }
    var selected by remember{mutableStateOf(s.primary)}
    val idx=s.places.indexOfFirst{it.id==selected}.coerceAtLeast(0)
    Choice("Localidade",s.places.map{it.name},idx){selected=s.places[it].id}
    s.places.getOrNull(idx)?.let{p->
        Section("Avisos · ${p.name}"){
            Row(verticalAlignment=Alignment.CenterVertically){Text(if(p.district.isBlank())"IPMA · distrito desconhecido" else "Avisos oficiais IPMA",modifier=Modifier.weight(1f));Switch(checked=s.alertOn(p.id,"official"),enabled=p.district.isNotBlank(),onCheckedChange={s.setAlert(p.id,"official",it)})}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Previsão de chuva",modifier=Modifier.weight(1f));Switch(checked=s.alertOn(p.id,"rain"),onCheckedChange={s.setAlert(p.id,"rain",it)})}
            for((key,label) in alertTypes)Row(verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(checked=s.alertOn(p.id,key),onCheckedChange={s.setAlert(p.id,key,it)})}
        }
    }
    Fold("Limites, silêncio e resumo diário"){
        Section("Chuva nas próximas 3 horas"){
        Line("Probabilidade mínima de chuva","${s.rainThreshold}%")
        Slider(value=s.rainThreshold.toFloat(),onValueChange={s.setRainThreshold(it.toInt())},valueRange=10f..100f,steps=8)
        }
        Section("Horários e limites"){AlertControls()}
    }
        Text("GPS não recebe notificações em segundo plano nesta versão. Um aviso IPMA partilhado por várias localidades do mesmo distrito não é repetido.",fontSize=11.sp,color=subtle)
}

@Composable private fun AirPage(p:Place,d:LocalData?){
 val a=d?.air?.obj();val h=a?.optJSONObject("hourly");val i=a.hourIndex();val us=LocalUsAqi.current;val key=if(us)"us_aqi" else "european_aqi";val aqi=h.at(key,i)
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Ar",fontSize=27.sp,fontWeight=FontWeight.Bold)
 Section("Qualidade do ar"){Text(displayValue(aqi),fontSize=52.sp);Text(if(us)when{aqi==null->"Indisponível";aqi<=50->"Boa";aqi<=100->"Moderada";aqi<=150->"Insalubre para grupos sensíveis";aqi<=200->"Insalubre";aqi<=300->"Muito insalubre";else->"Perigosa"}else when{aqi==null->"Indisponível";aqi<=20->"Boa";aqi<=40->"Razoável";aqi<=60->"Moderada";aqi<=80->"Fraca";aqi<=100->"Muito fraca";else->"Extremamente fraca"});Source(d?.air,"CAMS / Open-Meteo")}
 Section("Evolução nas próximas 24 horas"){val indices=(i.coerceAtLeast(0) until minOf(i.coerceAtLeast(0)+24,h.times().size)).toList();if(indices.isEmpty())Text("Sem previsão disponível")else{Trend(indices.map{h.at(key,it)});LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)){items(indices){j->Column{Text(h.strAt("time",j)?.takeLast(5)?:"—");Text(displayValue(h.at(key,j)),color=accent)}}}}}
 Fold("Poluentes e pólen"){ Section("Medições e previsões"){WeatherSpec.air.forEach{f->Line(f.label,displayValue(h.at(f.key,i),f.unit))};Text("Pólen pode estar indisponível fora da época.",color=subtle,fontSize=11.sp)}}
 }
}

internal val homeLabels=linkedMapOf("air" to "Qualidade do ar","wind" to "Vento","hourly" to "Previsão horária","daily" to "Previsão diária","rain" to "Precipitação","humidity" to "Humidade","uv" to "Índice UV","sun" to "Nascer e pôr do Sol","alerts" to "Avisos oficiais")
internal data class HomeOptions(val order:List<String> = homeLabels.keys.toList(),val hidden:Set<String> = emptySet(),val hours:Int=24,val days:Int=7)
internal val LocalHome=compositionLocalOf{HomeOptions()}
private fun readHome(p:android.content.SharedPreferences):HomeOptions{
 val order=p.getString("homeOrder","").orEmpty().split(",").filter{it in homeLabels}.distinct()
 return HomeOptions(order+(homeLabels.keys-order.toSet()),p.getStringSet("homeHidden",emptySet())?.toSet()?:emptySet(),p.getInt("homeHours",24).takeIf{it in listOf(12,24,48,72)}?:24,p.getInt("homeDays",7).takeIf{it in listOf(5,7,10,14,16)}?:7)
}
private fun writeHome(p:android.content.SharedPreferences,v:HomeOptions){p.edit().putString("homeOrder",v.order.joinToString(",")).putStringSet("homeHidden",v.hidden).putInt("homeHours",v.hours).putInt("homeDays",v.days).apply()}
@Composable private fun HomeSettings(v:HomeOptions,save:(HomeOptions)->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Personalizar início",fontSize=26.sp)
 Section("Cartões e ordem"){v.order.forEachIndexed{i,id->Row(verticalAlignment=Alignment.CenterVertically){Text(homeLabels[id]?:id,modifier=Modifier.weight(1f));TextButton(enabled=i>0,onClick={val o=v.order.toMutableList();o.add(i-1,o.removeAt(i));save(v.copy(order=o))}){Text("↑")};TextButton(enabled=i<v.order.lastIndex,onClick={val o=v.order.toMutableList();o.add(i+1,o.removeAt(i));save(v.copy(order=o))}){Text("↓")};Switch(checked=id !in v.hidden,onCheckedChange={save(v.copy(hidden=if(it)v.hidden-id else v.hidden+id))})}}}
 Section("Previsão horária"){listOf(12,24,48,72).forEach{n->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=v.hours==n,onClick={save(v.copy(hours=n))});Text("$n horas")}}}
 Section("Previsão diária"){listOf(5,7,10,14,16).forEach{n->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=v.days==n,onClick={save(v.copy(days=n))});Text("$n dias")}};Text("Limitada aos dados disponíveis na fonte.",color=subtle,fontSize=12.sp)}
 Button(onClick={save(HomeOptions())}){Text("Restaurar configuração inicial")}
 }
}


internal val landmarkThemes=linkedMapOf("dragao" to "Estádio do Dragão","cristal" to "Jardins do Palácio de Cristal","camara" to "Câmara Municipal do Porto","gulbenkian" to "Fundação Calouste Gulbenkian","ponte" to "Ponte Luís I","ribeira" to "Ribeira do Porto","clerigos" to "Torre dos Clérigos","arrabida" to "Serra da Arrábida","palmela" to "Castelo de Palmela","padrao" to "Padrão dos Descobrimentos","belem" to "Torre de Belém","nacoes" to "Parque das Nações")
internal data class ThemeOptions(val mode:String="manual",val active:String="dragao",val allowed:Set<String> = landmarkThemes.keys.toSet(),val frequency:String="open",val last:Long=0,val adaptive:Boolean=true)
private fun readThemes(p:android.content.SharedPreferences)=ThemeOptions(p.getString("landmarkMode","manual")?:"manual",p.getString("landmarkActive","dragao")?.takeIf{it in landmarkThemes}?:"dragao",p.getStringSet("landmarkAllowed",landmarkThemes.keys)?.filter{it in landmarkThemes}?.toSet()?.takeIf{it.isNotEmpty()}?:landmarkThemes.keys.toSet(),p.getString("landmarkFrequency","open")?:"open",p.getLong("landmarkLast",0),p.getBoolean("landmarkAdaptive",true))
private fun writeThemes(p:android.content.SharedPreferences,v:ThemeOptions){p.edit().putString("landmarkMode",v.mode).putString("landmarkActive",v.active).putStringSet("landmarkAllowed",v.allowed).putString("landmarkFrequency",v.frequency).putLong("landmarkLast",v.last).putBoolean("landmarkAdaptive",v.adaptive).apply()}
@Composable private fun ThemeSettings(v:ThemeOptions,save:(ThemeOptions)->Unit,p:Place,s:MeteoState,activePhoto:ImageBitmap?){
 val scroll=rememberScrollState()
 val scope=rememberCoroutineScope()
 Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Temas gráficos",fontSize=26.sp)
 Text("Tema ativo: ${landmarkThemes[v.active]}",fontWeight=FontWeight.Medium);var preview by remember(v.active){mutableStateOf(v.active)}
 val photo=if(preview==v.active)activePhoto else loadPhoto(preview)
 val assets=LocalContext.current.assets
 photo?.let{bitmap->
    val density=androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.align(Alignment.CenterHorizontally).width(172.dp).height(310.dp).photoFrame().clearAndSetSemantics{contentDescription=landmarkThemes.getValue(preview)}){
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(density.density*.45f,1f)){
            Column{
                Box(Modifier.weight(1f)){LandmarkHome(preview,v.adaptive,bitmap,p,s.data[p.id],s.warnings,listOf(p),1,{},{},false,{},{})}
                SceneNav(preview,0,preview=true){}
            }
        }
        Box(Modifier.matchParentSize().clickable{preview=v.active})
    }
 }
 Text("${scenes.getValue(preview).number}. ${landmarkThemes[preview]}",fontWeight=FontWeight.Bold)
 Fold("Créditos da fotografia"){ androidx.compose.foundation.text.selection.SelectionContainer{Text(remember(preview){assets.open("photos/$preview.txt").bufferedReader().use{it.readText()}},fontSize=11.sp,color=subtle)}}
 Choice("Modo",listOf("Manual","Fixo","Aleatório"),listOf("manual","fixed","random").indexOf(v.mode)){index->val id=listOf("manual","fixed","random")[index];save(v.copy(mode=id,active=if(id=="random"&&v.active !in v.allowed)v.allowed.first() else v.active))}
 if(v.mode=="random"){
    val keys=listOf("open","region","1","6","12","24")
    Choice("Rotação",listOf("Ao abrir","Ao mudar de região","Cada hora","Cada 6 horas","Cada 12 horas","Diariamente"),keys.indexOf(v.frequency)){save(v.copy(frequency=keys[it],last=0))}
 }
 Section("Adaptação visual"){Row(verticalAlignment=Alignment.CenterVertically){Text("Adaptar à hora e meteorologia",modifier=Modifier.weight(1f));Switch(checked=v.adaptive,onCheckedChange={save(v.copy(adaptive=it))})}}
 Section("Temas"){landmarkThemes.forEach{(id,label)->Row(verticalAlignment=Alignment.CenterVertically){Text(scenes.getValue(id).number.toString(),color=accent);TextButton(onClick={preview=id;scope.launch{scroll.animateScrollTo(0)}},modifier=Modifier.weight(1f)){Text(label)};if(v.mode=="random")Switch(checked=id in v.allowed,enabled=id !in v.allowed||v.allowed.size>1,onCheckedChange={val allowed=if(it)v.allowed+id else v.allowed-id;save(v.copy(allowed=allowed,active=if(v.active in allowed)v.active else allowed.first()))})else RadioButton(selected=v.active==id,onClick={save(v.copy(active=id))})}}}

 }
}


internal val LocalUsAqi=compositionLocalOf{false}
private val LocalFahrenheit=compositionLocalOf{false}
private val LocalUnits=compositionLocalOf<Map<String,String>>{emptyMap()}
@Composable internal fun displayTemperature(value:Double?):String = displayValue(value,"°C")
@Composable internal fun displayValue(value:Double?,unit:String=""):String {
 val f=LocalFahrenheit.current
 val u=LocalUnits.current
 val target=when(unit){
 "°C"->if(f)"°F" else "°C"
 "°"->unit
 "km/h"->u["wind"].orEmpty().ifEmpty{unit}
 "hPa","mbar"->u["pressure"].orEmpty().ifEmpty{unit}
 "mm"->u["rain"].orEmpty().ifEmpty{unit}
 "km"->u["distance"].orEmpty().ifEmpty{unit}
 else->unit
 }
 val converted=value?.let{when(target){
 "°F"->it*1.8+32
 "m/s"->if(unit=="km/h")it/3.6 else it
 "mph"->it/1.609344
 "kn"->it/1.852
 "mmHg"->it*0.750061683
 "inHg"->it*0.029529983
 "in"->it/25.4
 "mi"->it/1.609344
 else->it
 }}
 return formatValue(converted,target)
}
@Composable private fun UnitSettings(us:Boolean,setUs:(Boolean)->Unit,f:Boolean,save:(Boolean)->Unit,units:Map<String,String>,set:(String,String)->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Unidades meteorológicas",fontSize=26.sp)
 Section("Qualidade do ar"){listOf(false to "AQI europeu",true to "AQI americano").forEach{(v,label)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=us==v,onClick={setUs(v)});Text(label)}}}
 Section("Temperatura"){listOf(false to "Celsius (°C)",true to "Fahrenheit (°F)").forEach{(v,label)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=f==v,onClick={save(v)});Text(label)}}}
 listOf(Triple("wind","Vento",listOf("km/h","m/s","kn","mph")),Triple("pressure","Pressão",listOf("hPa","mbar","mmHg","inHg")),Triple("rain","Precipitação",listOf("mm","in")),Triple("distance","Distância e visibilidade",listOf("km","mi"))).forEach{(key,title,choices)->Section(title){choices.forEach{v->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=units[key].orEmpty().ifEmpty{choices.first()}==v,onClick={set(key,v)});Text(v)}}}}
 }
}

@Composable private fun DiagnosticsPage(s:MeteoState,refreshPage:()->Unit){
 val ctx=LocalContext.current
 val power=ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
 val cache=java.io.File(ctx.filesDir,"meteorology")
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Diagnóstico",fontSize=28.sp)
 Section("Sistema"){Line("Android",android.os.Build.VERSION.RELEASE);Line("Equipamento",android.os.Build.MODEL);Line("Otimização de bateria",if(power.isIgnoringBatteryOptimizations(ctx.packageName))"Isenta" else "Ativa");Line("Poupança de energia",if(power.isPowerSaveMode)"Ativa" else "Inativa");Line("Segundo plano",if(s.background)"${s.refreshMinutes} min" else "Desativado");Line("Cache", "${(cache.listFiles()?.sumOf{it.length()}?:0L)/1024} KiB")}
 ExtraDiagnostics(s);Section("Estado das fontes"){s.all.forEach{p->Text(p.name,fontWeight=FontWeight.Bold);Source(s.data[p.id]?.weather,"Previsão");Source(s.data[p.id]?.air,"Qualidade do ar")};Source(s.warnings,"Avisos IPMA")}
 Button(onClick=refreshPage){Text("Atualizar fontes")}
 }
}
