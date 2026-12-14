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
private val panel:Color @Composable get()=MaterialTheme.colorScheme.surfaceVariant
internal val accent:Color @Composable get()=MaterialTheme.colorScheme.primary
internal val subtle:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
private val LocalHiddenCards=compositionLocalOf<Set<String>>{emptySet()}
internal val LocalLightWeather=compositionLocalOf{false}
private val cardTitles=listOf("Observações reais · IPMA","Risco de incêndio rural · IPMA","Sismicidade · últimos 30 dias","Hidrologia · caudal fluvial","Previsão a cada 15 minutos","Sol e Lua","Astronomia avançada","Atividade geomagnética · global","Climatologia · 1991–2020","Qualidade do ar e pólen","Histórico meteorológico","Meteorologia marítima","Previsão alternativa · IPMA","Marés oficiais") + WeatherSpec.fields.map{it.group}.distinct()

private val pt=Locale.forLanguageTag("pt-PT")
private val clock=DateTimeFormatter.ofPattern("dd/MM HH:mm",pt)
private fun stamp(p:Packet?)=p?.saved?.takeIf{it>0}?.let{Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(clock)}?:"—"
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun BirdsApp(s:MeteoState,requestNotifications:()->Unit,locate:()->Unit){
    val list=s.all;val count=list.size+if(s.gps==null)1 else 0;val pager=rememberPagerState(initialPage=list.indexOfFirst{it.id==s.primary}.coerceAtLeast(0),pageCount={count});val scope=rememberCoroutineScope();var tab by remember{mutableIntStateOf(0)};val place=list.getOrNull(pager.currentPage)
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
    LaunchedEffect(themes.mode,themes.frequency,themes.allowed,if(themes.frequency=="region")place?.id else null){
        if(themes.mode!="random")return@LaunchedEffect
        fun rotate(){
            val candidates=themes.allowed.filter{it!=readThemes(prefs).active}
            saveThemes(themes.copy(active=candidates.randomOrNull()?:themes.allowed.first(),last=System.currentTimeMillis()))
        }
        val interval=themes.frequency.toLongOrNull()?.times(3600000L)
        if(interval==null){rotate();return@LaunchedEffect}
        if(themes.allowed.size<2)return@LaunchedEffect
        if(System.currentTimeMillis()-themes.last>=interval)rotate()
        while(true){
            kotlinx.coroutines.delay((interval-(System.currentTimeMillis()-themes.last)).coerceIn(1000L,interval))
            rotate()
        }
    }
    val activePhoto=if(tab==0)loadPhoto(themes.active) else null
    val systemDark=isSystemInDarkTheme()
    val light=mode=="light" || ((mode=="system"||mode=="dynamic")&&!systemDark)
    val scheme=when{
        mode=="dynamic"&&android.os.Build.VERSION.SDK_INT>=31 -> if(light)dynamicLightColorScheme(ctx)else dynamicDarkColorScheme(ctx)
        light -> lightColorScheme(primary=Color(0xFF135C83),background=Color(0xFFF0F6FA),surface=Color(0xFFF0F6FA),onSurface=Color(0xFF10283C),surfaceVariant=Color(0xFFDCEBF3),onSurfaceVariant=Color(0xFF34566D))
        else -> darkColorScheme(primary=Color(0xFF81D3F3),background=Color(0xFF0A1726),surface=Color(0xFF0A1726),onSurface=Color.White,surfaceVariant=Color(0xFF1A344B),onSurfaceVariant=Color(0xFFB3CADB))
    }
    LaunchedEffect(count){if(pager.currentPage>=count&&count>0)pager.scrollToPage(count-1)}
    MaterialTheme(colorScheme=scheme){
        CompositionLocalProvider(LocalLightWeather provides light,LocalHome provides home,LocalPhoto provides activePhoto,LocalLandmark provides themes,LocalFahrenheit provides fahrenheit,LocalUnits provides units,LocalUsAqi provides usAqi){
        Scaffold(containerColor=bg,modifier=Modifier.safeDrawingPadding(),topBar={Column{Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){Text("BIRDS METEO",fontSize=15.sp,fontWeight=FontWeight.Bold,color=accent,modifier=Modifier.weight(1f));TextButton(onClick={s.refresh(true)}){Text(if(s.updating)"A atualizar" else "Atualizar")}}
                if(tab in 0..2||tab==5||tab==6) LocationDropdown(list,count,pager.currentPage){i->scope.launch{pager.scrollToPage(i)}}
            }},bottomBar={NavigationBar(containerColor=MaterialTheme.colorScheme.surfaceVariant){listOf(0 to "Início",5 to "Detalhes",6 to "Ar",1 to "Mapas",4 to "Opções").forEach{(i,t)->NavigationBarItem(selected=tab==i||(i==5&&tab==2)||(i==4&&tab in listOf(3,7,8,9,10)),onClick={tab=i},icon={Text(when(i){0->"◉";5->"☷";6->"≋";1->"▧";else->"⚙"},fontSize=20.sp)},label={Text(t,fontSize=10.sp)})}}}){pad->
            Box(Modifier.fillMaxSize().padding(pad)) { when(tab){
                0->Column{HorizontalPager(state=pager,modifier=Modifier.weight(1f),key={i->list.getOrNull(i)?.id?:"gps_pending"}){i->val p=list.getOrNull(i);if(p==null){Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text("Localização atual",fontSize=24.sp);Text(s.gpsMessage,color=subtle);Button(onClick=locate){Text("Obter localização GPS")}}}else{PullToRefreshBox(isRefreshing=s.updating,onRefresh={s.refresh(true)},modifier=Modifier.fillMaxSize()){CompositionLocalProvider(LocalHiddenCards provides hidden){WeatherPage(p,s.data[p.id],s.warnings,s,locate)}}}}}
                5->if(place!=null)Column{TextButton(onClick={tab=2},modifier=Modifier.align(Alignment.End)){Text("Comparar modelos")};Box(Modifier.weight(1f)){CompositionLocalProvider(LocalHiddenCards provides hidden){WeatherPage(place,s.data[place.id],s.warnings,s,locate,details=true)}}}else GpsPending(s,locate)
                10->DiagnosticsPage(s)
                9->UnitSettings(usAqi,{usAqi=it;prefs.edit().putBoolean("usAqi",it).apply()},fahrenheit,{fahrenheit=it;prefs.edit().putBoolean("fahrenheit",it).apply()},units){key,value->units=units+(key to value);prefs.edit().putString("unit_$key",value).apply()}
                8->ThemeSettings(themes,saveThemes)
                7->HomeSettings(home,saveHome)
                6->if(place!=null)AirPage(place,s.data[place.id])else GpsPending(s,locate)
                1->if(place!=null)MapPage(place,s)else GpsPending(s,locate)
                2->if(place!=null)ComparePage(list,place,s)else GpsPending(s,locate)
                3->PlacesPage(s,locate){id->tab=0;scope.launch{pager.scrollToPage(s.all.indexOfFirst{it.id==id}.coerceAtLeast(0))}}
                4->Column{TextButton(onClick={tab=3},modifier=Modifier.align(Alignment.End)){Text("Gerir localidades")};TextButton(onClick={tab=7},modifier=Modifier.align(Alignment.End)){Text("Personalizar página inicial")};TextButton(onClick={tab=8},modifier=Modifier.align(Alignment.End)){Text("Temas gráficos")};TextButton(onClick={tab=9},modifier=Modifier.align(Alignment.End)){Text("Unidades meteorológicas")};TextButton(onClick={tab=10},modifier=Modifier.align(Alignment.End)){Text("Diagnóstico")};Box(Modifier.weight(1f)){OptionsPage(s,requestNotifications,mode,{mode=it;prefs.edit().putString("theme",it).apply()},hidden,{hidden=it;prefs.edit().putStringSet("hiddenCards",it).apply()})}}
            }}
        }
        }
    }
}
@Composable private fun GpsPending(s:MeteoState,locate:()->Unit){Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text("Localização atual");Text(s.gpsMessage,color=subtle);Button(onClick=locate){Text("Obter localização GPS")}}}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun LocationDropdown(list:List<Place>,count:Int,selected:Int,onSelect:(Int)->Unit){
    var expanded by remember{mutableStateOf(false)}
    ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it},modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=5.dp)){
        OutlinedTextField(value=list.getOrNull(selected)?.let{if(it.gps) "GPS · ${it.name}" else it.name}?:"GPS · Localização atual",onValueChange={},readOnly=true,singleLine=true,label={Text("Localidade")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},modifier=Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("location-dropdown"))
        ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){repeat(count){i->val p=list.getOrNull(i);DropdownMenuItem(modifier=Modifier.testTag("location-option-$i"),text={Column{Text(if(p==null||p.gps)"GPS · Localização atual" else p.name);if(p!=null&&!p.gps)Text(p.reference,fontSize=11.sp,color=subtle)}},onClick={expanded=false;onSelect(i)})}}
    }
}
@Composable internal fun Section(title:String,content:@Composable ColumnScope.()->Unit){if(title in LocalHiddenCards.current)return;Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(title.uppercase(pt),fontSize=12.sp,color=accent,fontWeight=FontWeight.Bold);content()}}}
@Composable internal fun Line(label:String,value:String){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){Text(label,color=subtle,fontSize=13.sp,modifier=Modifier.weight(1f));Text(value,fontSize=14.sp,fontWeight=FontWeight.Medium)}}
@Composable internal fun Source(p:Packet?,name:String,minutes:Long=60){Text("$name · Descarregado: ${stamp(p)}"+(if(p?.saved!=null&&expired(p.saved,System.currentTimeMillis(),minutes)) " · desatualizado" else ""),color=subtle,fontSize=11.sp);p?.error?.let{Text("Falha de atualização: $it",color=Color(0xFFFFCE8A),fontSize=12.sp)}}
@Composable private fun WeatherPage(p:Place,d:LocalData?,warn:Packet?,s:MeteoState,locate:()->Unit,details:Boolean=false){val w=d?.weather?.obj();val h=w?.optJSONObject("hourly");val day=w?.optJSONObject("daily");val c=w?.optJSONObject("current");val i=w.hourIndex();val a=d?.air?.obj();val ah=a?.optJSONObject("hourly");val ai=a.hourIndex();val code=c.number("weather_code")?.toInt();val gradient=when{LocalLightWeather.current->listOf(Color(0xFFD5ECF7),bg);c.number("is_day")==0.0->listOf(Color(0xFF111C42),bg);code in listOf(61,63,65,80,81,82,95,96,99)->listOf(Color(0xFF435566),bg);else->listOf(Color(0xFF28618A),bg)}
    val landmark=LocalLandmark.current
    val palette=when(landmark.active){
        "dragao"->0xFF145BA0;"cristal"->0xFF376F54;"camara"->0xFF627C94;"gulbenkian"->0xFF486B53;"ponte"->0xFF435B87;"ribeira"->0xFF976345;"clerigos"->0xFF82705E;"arrabida"->0xFF287C85;"palmela"->0xFF8A7651;"padrao"->0xFF527F9B;"belem"->0xFF56858C;else->0xFF356D99
    }
    val tint=Color(palette)
    val themedGradient=if(details)gradient else if(!landmark.adaptive)listOf(tint,bg) else {
        val strength=if(landmark.adaptive&&c.number("is_day")==0.0)0.25f else if(landmark.adaptive&&(code?:-1) in 51..99)0.35f else 0.65f
        listOf(lerp(gradient.first(),tint,strength),bg)
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(themedGradient)).verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.fillMaxWidth().then(if(details)Modifier else Modifier.photoFrame())){
        if(!details)LocalPhoto.current?.let{photo->
            PhotoLayer(photo,Modifier.matchParentSize(),if(landmark.adaptive)code else null,
                if(landmark.adaptive)w?.localNow()?.hour else null,landmark.adaptive && c.number("is_day")==0.0)
        }
        Column(Modifier.fillMaxWidth().padding(vertical=18.dp,horizontal=8.dp),horizontalAlignment=Alignment.CenterHorizontally){if(details||landmark.adaptive)WeatherAtmosphere(code,c.number("is_day")?.let{it==1.0});Text(p.name,fontSize=29.sp,fontWeight=FontWeight.Medium);Text(p.reference,color=subtle,fontSize=13.sp);if(p.gps)TextButton(onClick=locate){Text("Atualizar posição")};Text(displayTemperature(c.number("temperature_2m")),fontSize=76.sp,fontWeight=FontWeight.Light);Text(describeWeather(code),fontSize=19.sp);Text("Sensação ${displayTemperature(c.number("apparent_temperature"))}  ·  Máx ${displayTemperature(day.at("temperature_2m_max",0))}  ·  Mín ${displayTemperature(day.at("temperature_2m_min",0))}",fontSize=13.sp);Spacer(Modifier.height(7.dp));Source(d?.weather,"Open-Meteo · modelo, não medição")}}
        if(!details){
        val home=LocalHome.current
        home.order.filterNot{it in home.hidden}.forEach{card->when(card){
        "air"->Section("Qualidade do ar"){Line(if(LocalUsAqi.current)"AQI americano" else "AQI europeu",displayValue(ah.at(if(LocalUsAqi.current)"us_aqi" else "european_aqi",ai)))}
        "wind"->Section("Vento"){Line("Velocidade",displayValue(c.number("wind_speed_10m")?:h.at("wind_speed_10m",i),"km/h"));Line("Direção",(c.number("wind_direction_10m")?:h.at("wind_direction_10m",i))?.let{direction(it)}?:"—")}
        "hourly"->{        Section("Próximas ${home.hours} horas"){val indices=(i.coerceAtLeast(0) until minOf(i.coerceAtLeast(0)+home.hours,h.times().size)).toList();if(indices.isEmpty())Text("Sem previsão disponível") else {Trend(indices.map{h.at("temperature_2m",it)});LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)){items(indices){j->Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.width(77.dp)){Text(h.strAt("time",j)?.replace('T',' ')?.takeLast(5)?:"—",color=subtle,fontSize=12.sp);Text(displayTemperature(h.at("temperature_2m",j)),fontSize=20.sp);Text(describeWeather(h.at("weather_code",j)?.toInt()),fontSize=10.sp,minLines=2);Text(displayValue(h.at("precipitation_probability",j),"%"),color=accent,fontSize=12.sp);Text(displayValue(h.at("wind_speed_10m",j),"km/h"),fontSize=11.sp)}}}}}
}
        "daily"->{        Section("Próximos ${home.days} dias"){val dates=day.times().take(home.days);if(dates.isEmpty())Text("Sem previsão disponível");dates.forEachIndexed{j,date->val label=runCatching{LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE dd/MM",pt))}.getOrDefault(date);Line(label,"${displayTemperature(day.at("temperature_2m_min",j))} / ${displayTemperature(day.at("temperature_2m_max",j))} · ${displayValue(day.at("precipitation_probability_max",j),"%")}");Text("${describeWeather(day.at("weather_code",j)?.toInt())} · ${displayValue(day.at("precipitation_sum",j),"mm")} · Rajadas ${displayValue(day.at("wind_gusts_10m_max",j),"km/h")}",color=subtle,fontSize=11.sp);if(j<dates.lastIndex)HorizontalDivider(color=Color.White.copy(alpha=.08f))}}

}
        "rain"->Section("Precipitação"){Line("Probabilidade",displayValue(h.at("precipitation_probability",i),"%"))}
        "humidity"->Section("Humidade"){Line("Humidade relativa",displayValue(c.number("relative_humidity_2m")?:h.at("relative_humidity_2m",i),"%"))}
        "uv"->Section("Índice UV"){Line("Atual",displayValue(h.at("uv_index",i)))}
        "sun"->Section("Sol"){Line("Nascer",day.strAt("sunrise",0)?.takeLast(5)?:"—");Line("Pôr",day.strAt("sunset",0)?.takeLast(5)?:"—")}
        "alerts"->Alerts(p,warn)
        }}
        }else{
        Alerts(p,warn)
        AlternativeForecast(p,s,c.number("temperature_2m")==null||d?.weather?.error!=null)
        StationSection(p,s.observations)
        RiskSections(p,s)
        Section("Próximas 48 horas"){val indices=(i.coerceAtLeast(0) until minOf(i.coerceAtLeast(0)+48,h.times().size)).toList();if(indices.isEmpty())Text("Sem previsão disponível") else {Trend(indices.map{h.at("temperature_2m",it)});LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)){items(indices){j->Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.width(77.dp)){Text(h.strAt("time",j)?.replace('T',' ')?.takeLast(5)?:"—",color=subtle,fontSize=12.sp);Text(displayTemperature(h.at("temperature_2m",j)),fontSize=20.sp);Text(describeWeather(h.at("weather_code",j)?.toInt()),fontSize=10.sp,minLines=2);Text(displayValue(h.at("precipitation_probability",j),"%"),color=accent,fontSize=12.sp);Text(displayValue(h.at("wind_speed_10m",j),"km/h"),fontSize=11.sp)}}}}}
        Section("Previsão diária · até 16 dias"){val dates=day.times();if(dates.isEmpty())Text("Sem previsão disponível");dates.forEachIndexed{j,date->val label=runCatching{LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE dd/MM",pt))}.getOrDefault(date);Line(label,"${displayTemperature(day.at("temperature_2m_min",j))} / ${displayTemperature(day.at("temperature_2m_max",j))} · ${displayValue(day.at("precipitation_probability_max",j),"%")}");Text("${describeWeather(day.at("weather_code",j)?.toInt())} · ${displayValue(day.at("precipitation_sum",j),"mm")} · Rajadas ${displayValue(day.at("wind_gusts_10m_max",j),"km/h")}",color=subtle,fontSize=11.sp);if(j<dates.lastIndex)HorizontalDivider(color=Color.White.copy(alpha=.08f))}}
        Section("Previsão a cada 15 minutos"){Text("Valores de modelo; podem ser interpolados.",color=subtle,fontSize=12.sp);val q=w?.optJSONObject("minutely_15");val qi=w.hourIndex("minutely_15").coerceAtLeast(0);val indices=(qi until minOf(qi+24,q.times().size)).toList();if(indices.isEmpty())Text("Sem dados disponíveis") else LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp)){items(indices){j->Column{Text(q.strAt("time",j)?.takeLast(5)?:"—",color=subtle);Text(displayValue(q.at("temperature_2m",j),"°C"));Text(displayValue(q.at("precipitation",j),"mm"),color=accent)}}}}
        WeatherSpec.fields.groupBy{it.group}.forEach{(group,fields)->Section(group){fields.forEach{f->val v=c.number(f.key)?:h.at(f.key,i);Line(f.label,displayValue(v,f.unit)+(if(f.key=="wind_direction_10m"&&v!=null) " ${direction(v)}" else ""))};if(group=="Vento")Line("Escala de Beaufort",beaufort(c.number("wind_speed_10m")?:h.at("wind_speed_10m",i))?.toString()?:"—");Text("Valores atuais ou da hora em curso · — = indisponível",fontSize=11.sp,color=subtle)}}
        Section("Sol e Lua"){Line("Nascer do Sol",day.strAt("sunrise",0)?.takeLast(5)?:"—");Line("Pôr do Sol",day.strAt("sunset",0)?.takeLast(5)?:"—");Line("Duração do dia",day.at("daylight_duration",0)?.let{ "${it.toInt()/3600}h ${it.toInt()%3600/60}min"}?:"—");val phase=moonPhase(w?.localNow()?.toLocalDate()?:LocalDate.now());Line("Fase lunar (aprox.)",phase.first);Line("Iluminação (aprox.)","${phase.second}%")}
        AstronomySection(p,w,s)
        GeomagneticSection(s.kp)
        ClimateSection(p,s)
        Section("Qualidade do ar e pólen"){Source(d?.air,"CAMS / Open-Meteo");WeatherSpec.air.forEach{f->Line(f.label,displayValue(ah.at(f.key,ai),f.unit))};Text("Pólen pode estar indisponível fora da época.",fontSize=11.sp,color=subtle)}
        Section("Histórico meteorológico"){var date by remember(p.id){mutableStateOf(LocalDate.now().minusDays(7).toString())};OutlinedTextField(value=date,onValueChange={date=it},label={Text("Data AAAA-MM-DD")},singleLine=true);val dt=runCatching{LocalDate.parse(date)}.getOrNull();Button(enabled=dt!=null&&dt.isBefore(LocalDate.now())&&dt.year>=1940,onClick={dt?.let{s.loadExtra(p,"history",it)}}){Text("Consultar histórico")};val packet=dt?.let{s.extras[s.extraKey(p,"history",it)]};if(packet!=null){Source(packet,"Open-Meteo Archive · reanálise");val obj=packet.obj()?.optJSONObject("daily");Line("Máxima",displayValue(obj.at("temperature_2m_max",0),"°C"));Line("Mínima",displayValue(obj.at("temperature_2m_min",0),"°C"));Line("Precipitação",displayValue(obj.at("precipitation_sum",0),"mm"));Line("Vento máximo",displayValue(obj.at("wind_speed_10m_max",0),"km/h"))}}
        Section("Meteorologia marítima"){Text("Consulta da célula marítima disponível; pode ficar longe de localidades interiores.",fontSize=12.sp,color=subtle);Button(onClick={s.loadExtra(p,"marine")}){Text("Consultar mar")};s.extras[s.extraKey(p,"marine")]?.let{packet->Source(packet,"Open-Meteo Marine");val obj=packet.obj();val m=obj?.optJSONObject("hourly");val mi=obj.hourIndex();Line("Célula marítima","${displayValue(obj.number("latitude"))}, ${displayValue(obj.number("longitude"))}");listOf(Field("wave_height","Altura das ondas","m"),Field("wave_period","Período","s"),Field("wave_direction","Direção","°"),Field("swell_wave_height","Ondulação","m"),Field("swell_wave_period","Período da ondulação","s"),Field("sea_surface_temperature","Temperatura da água","°C"),Field("ocean_current_velocity","Corrente","km/h"),Field("sea_level_height_msl","Nível do mar estimado","m")).forEach{f->Line(f.label,displayValue(m.at(f.key,mi),f.unit))}}}
        OfficialTides()
        }
        Text("Dados: Open-Meteo, CAMS, IPMA. As previsões não são medições locais.",fontSize=11.sp,color=subtle);Spacer(Modifier.height(8.dp))
    }
}
@Composable private fun Trend(values:List<Double?>){val finite=values.filterNotNull();if(finite.size<2)return;val min=finite.min();val span=(finite.max()-min).coerceAtLeast(1.0);val lineColor=accent;Canvas(Modifier.fillMaxWidth().height(55.dp)){values.zipWithNext().forEachIndexed{i,(a,b)->if(a!=null&&b!=null)drawLine(lineColor,Offset(size.width*i/(values.size-1),size.height*(1-((a-min)/span).toFloat())),Offset(size.width*(i+1)/(values.size-1),size.height*(1-((b-min)/span).toFloat())),strokeWidth=3.dp.toPx())}}}
@Composable private fun Alerts(p:Place,packet:Packet?){Section("Avisos oficiais IPMA"){Source(packet,"IPMA",15);val arr=packet?.array();val rows=if(arr==null)emptyList()else List(arr.length()){arr.optJSONObject(it)}.filterNotNull().filter{it.optString("idAreaAviso")==p.district&&it.optString("awarenessLevelID") in listOf("yellow","orange","red")&&runCatching{LocalDateTime.parse(it.optString("endTime")).toInstant(ZoneOffset.UTC).isAfter(Instant.now())}.getOrDefault(false)};when{p.district.isBlank()->Text("Distrito não identificado; consulta oficial necessária.");arr==null->Text("Avisos indisponíveis.");rows.isEmpty()->Text(if(packet?.error!=null||expired(packet?.saved?:0,System.currentTimeMillis(),15))"Sem avisos no último ficheiro disponível; confirmação necessária." else "Sem avisos ativos ou futuros no ficheiro consultado.");else->rows.forEach{r->val level=r.optString("awarenessLevelID");Text("${mapOf("yellow" to "Amarelo","orange" to "Laranja","red" to "Vermelho")[level]} · ${r.optString("awarenessTypeName")}",color=when(level){"red"->Color(0xFFFF9696);"orange"->Color(0xFFFFB36D);else->Color(0xFFFFDE79)},fontWeight=FontWeight.Bold);Text(r.optString("text"));Text("${r.optString("startTime")} → ${r.optString("endTime")} UTC",fontSize=11.sp,color=subtle)}}}}
@Composable private fun ComparePage(places:List<Place>,p:Place,s:MeteoState){Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Comparar",fontSize=28.sp);Section("Localidades · condições do modelo"){places.forEach{loc->val packet=s.data[loc.id]?.weather;val c=packet?.obj()?.optJSONObject("current");Line(loc.name,"${displayValue(c.number("temperature_2m"),"°C")} · ${displayValue(c.number("wind_speed_10m"),"km/h")}");Text("Dados: ${stamp(packet)}",color=subtle,fontSize=10.sp)}};Section("Modelos · ${p.name}"){val models=listOf("ecmwf_ifs025" to "ECMWF IFS 0,25°","gfs_seamless" to "GFS","icon_seamless" to "ICON");Button(onClick={models.forEach{s.loadExtra(p,it.first)}}){Text("Carregar modelos")};models.forEach{(id,label)->val packet=s.extras[s.extraKey(p,id)];val o=packet?.obj();val h=o?.optJSONObject("hourly");val i=o.hourIndex();Text(label,fontWeight=FontWeight.Bold);Line("Temperatura",displayValue(h.at("temperature_2m",i),"°C"));Line("Precipitação",displayValue(h.at("precipitation",i),"mm"));Line("Vento",displayValue(h.at("wind_speed_10m",i),"km/h"));if(packet!=null)Source(packet,"Open-Meteo");if(i>=0)Trend((i until minOf(i+24,h.times().size)).map{h.at("temperature_2m",it)})};Text("Divergências entre modelos não equivalem a probabilidades.",color=subtle,fontSize=12.sp)}}}
@Composable private fun MapPage(p:Place,s:MeteoState){val ctx=LocalContext.current;Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Mapas · ${p.name}",fontSize=26.sp);Section("Radar de precipitação"){RadarPanel(p,s)};Section("Satélite infravermelho"){SatellitePanel(p,false)};Section("Descargas elétricas observadas"){SatellitePanel(p,true);TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.ipma.pt/pt/otempo/obs.dea/")))}}){Text("Rede de deteção IPMA")}};Section("Mapas externos"){TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://view.eumetsat.int/")))}}){Text("Satélite EUMETView")};TextButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.ipma.pt/pt/otempo/obs.radar/")))}){Text("Radar oficial IPMA")};TextButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.windy.com/${p.latitude}/${p.longitude}")))}){Text("Abrir mapa Windy")}};Section("Coordenadas"){Line("Latitude",p.latitude.toString());Line("Longitude",p.longitude.toString())}}}
@Composable private fun PlacesPage(s:MeteoState,locate:()->Unit,select:(String)->Unit){var name by remember{mutableStateOf("")};var lat by remember{mutableStateOf("")};var lon by remember{mutableStateOf("")};Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Localidades",fontSize=28.sp);Section("Predefinidas e personalizadas"){s.places.forEachIndexed{i,p->Column{Text(p.name,modifier=Modifier.clickable{select(p.id)},fontSize=17.sp);Text(p.reference,color=subtle,fontSize=12.sp);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){TextButton(onClick={s.move(i,-1)},enabled=i>0){Text("↑")};TextButton(onClick={s.move(i,1)},enabled=i<s.places.lastIndex){Text("↓")};TextButton(onClick={s.setPrimary(p.id)}){Text(if(s.primary==p.id)"Principal ✓" else "Principal")};TextButton(onClick={s.remove(p.id)},enabled=s.places.size>1){Text("Remover")}};HorizontalDivider(color=Color.White.copy(alpha=.08f))}}};Section("Localização atual"){Text(s.gps?.name?:s.gpsMessage);Button(onClick=locate){Text("Obter GPS")};s.gps?.let{TextButton(onClick={select(it.id)}){Text("Abrir página GPS")}}};PlaceSearch(s);Section("Adicionar por coordenadas"){OutlinedTextField(name,{name=it},label={Text("Nome")},singleLine=true);OutlinedTextField(lat,{lat=it},label={Text("Latitude")},singleLine=true);OutlinedTextField(lon,{lon=it},label={Text("Longitude")},singleLine=true);val a=lat.replace(',','.').toDoubleOrNull();val b=lon.replace(',','.').toDoubleOrNull();Button(enabled=name.isNotBlank()&&a!=null&&b!=null&&a in -90.0..90.0&&b in -180.0..180.0,onClick={if(a!=null&&b!=null){s.add(name,a,b);name="";lat="";lon=""}}){Text("Adicionar")}}}}
@Composable private fun OptionsPage(s:MeteoState,requestNotifications:()->Unit,mode:String,onMode:(String)->Unit,hidden:Set<String>,onHidden:(Set<String>)->Unit){var confirm by remember{mutableStateOf(false)};Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("Opções",fontSize=28.sp);TransferPanel(s);Section("Perfis de bateria"){listOf(Triple("Máximo",15L,true),Triple("Equilibrado",30L,true),Triple("Económico",120L,true),Triple("Ultra económico",120L,false)).forEach{(label,minutes,enabled)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=s.background==enabled && s.refreshMinutes==minutes,onClick={s.applyProfile(minutes,enabled)});Text(label)}};Text("A preferência de rede é mantida. Ultra económico desativa o segundo plano.",color=subtle,fontSize=12.sp)};Section("Atualização"){Row(verticalAlignment=Alignment.CenterVertically){Text("Segundo plano (${s.refreshMinutes} min, não garantido)",modifier=Modifier.weight(1f));Switch(checked=s.background,onCheckedChange=s::setBackground)};listOf(15L,30L,60L,120L).forEach{m->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=s.refreshMinutes==m,onClick={s.setRefreshPolicy(m,s.wifiOnly)},enabled=s.background);Text("$m minutos")}};Row(verticalAlignment=Alignment.CenterVertically){Text("Apenas rede não tarifada",modifier=Modifier.weight(1f));Switch(checked=s.wifiOnly,onCheckedChange={s.setRefreshPolicy(s.refreshMinutes,it)},enabled=s.background)};Text("Atualização ao abrir e ao puxar para baixo. Android pode adiar tarefas em segundo plano.",color=subtle,fontSize=12.sp);Button(onClick={s.refresh(true)}){Text("Atualizar todas")}};NotificationOptions(s,requestNotifications);Section("Aspeto"){listOf("system" to "Sistema","light" to "Claro","dark" to "Escuro","dynamic" to "Dinâmico (Android 12+)").forEach{(id,label)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=mode==id,onClick={onMode(id)});Text(label,modifier=Modifier.clickable{onMode(id)})}}};Section("Cartões meteorológicos"){Text("Escolhe os cartões opcionais. Avisos oficiais e previsão principal mantêm-se visíveis.",fontSize=12.sp,color=subtle);cardTitles.distinct().forEach{title->Row(verticalAlignment=Alignment.CenterVertically){Text(title,modifier=Modifier.weight(1f));Switch(checked=title !in hidden,onCheckedChange={onHidden(if(it)hidden-title else hidden+title)})}};TextButton(onClick={onHidden(emptySet())}){Text("Mostrar todos")}};Section("Configuração"){Line("Idioma","Português (Portugal)");Line("Unidades","Configuráveis");TextButton(onClick={confirm=true}){Text("Restaurar localidades originais")}};Section("Versão de desenvolvimento"){Text("Birds Meteo 0.11 RC · versão de validação");Text("12 fotografias disponíveis offline. Créditos e licenças em Temas gráficos.",color=subtle);Text("Fontes: Open-Meteo / ECMWF / DWD / NOAA, CAMS ENSEMBLE, IPMA.",fontSize=12.sp,color=subtle)}};if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Restaurar localidades?")},text={Text("As localidades personalizadas serão removidas.")},confirmButton={TextButton(onClick={s.reset();confirm=false;s.refresh(true)}){Text("Restaurar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})}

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
    Section("Notificações meteorológicas"){
        Button(onClick=requestNotifications){Text("Permissões Android")}
        Text("Desativadas por defeito. Avisos IPMA por distrito e previsões por localidade. A chuva considera as próximas três horas. O Android pode atrasar a entrega.",color=subtle,fontSize=12.sp)
        AlertControls()
        Line("Probabilidade mínima de chuva","${s.rainThreshold}%")
        Slider(value=s.rainThreshold.toFloat(),onValueChange={s.setRainThreshold(it.toInt())},valueRange=10f..100f,steps=8)
        s.places.forEach{p->
            Text(p.name,fontWeight=FontWeight.Medium)
            Row(verticalAlignment=Alignment.CenterVertically){Text(if(p.district.isBlank())"IPMA · distrito desconhecido" else "Avisos oficiais IPMA",modifier=Modifier.weight(1f));Switch(checked=s.alertOn(p.id,"official"),enabled=p.district.isNotBlank(),onCheckedChange={s.setAlert(p.id,"official",it)})}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Previsão de chuva",modifier=Modifier.weight(1f));Switch(checked=s.alertOn(p.id,"rain"),onCheckedChange={s.setAlert(p.id,"rain",it)})}
            for((key,label) in alertTypes)Row(verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(checked=s.alertOn(p.id,key),onCheckedChange={s.setAlert(p.id,key,it)})}
            HorizontalDivider(color=Color.White.copy(alpha=.08f))
        }
        Text("GPS não recebe notificações em segundo plano nesta versão. Um aviso IPMA partilhado por várias localidades do mesmo distrito não é repetido.",fontSize=11.sp,color=subtle)
    }
    Section("Widget Android"){
        Text("Adicionar Birds Meteo a partir do seletor de widgets do ecrã inicial. Escolhe a localidade e o formato de cada widget abaixo.")
        WidgetOptions(s)
        Text("Atualizado pela aplicação e pelas tarefas de segundo plano. Sem dados recentes, indica a antiguidade.",color=subtle,fontSize=12.sp)
    }
}

@Composable private fun AirPage(p:Place,d:LocalData?){
 val a=d?.air?.obj();val h=a?.optJSONObject("hourly");val i=a.hourIndex();val us=LocalUsAqi.current;val key=if(us)"us_aqi" else "european_aqi";val aqi=h.at(key,i)
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text(p.name,fontSize=26.sp,fontWeight=FontWeight.Bold)
 Section("Qualidade do ar"){Text(displayValue(aqi),fontSize=52.sp);Text(if(us)when{aqi==null->"Indisponível";aqi<=50->"Boa";aqi<=100->"Moderada";aqi<=150->"Insalubre para grupos sensíveis";aqi<=200->"Insalubre";aqi<=300->"Muito insalubre";else->"Perigosa"}else when{aqi==null->"Indisponível";aqi<=20->"Boa";aqi<=40->"Razoável";aqi<=60->"Moderada";aqi<=80->"Fraca";aqi<=100->"Muito fraca";else->"Extremamente fraca"});Source(d?.air,"CAMS / Open-Meteo")}
 Section("Poluentes e pólen"){WeatherSpec.air.forEach{f->Line(f.label,displayValue(h.at(f.key,i),f.unit))};Text("Pólen pode estar indisponível fora da época.",color=subtle,fontSize=11.sp)}
 Section("Evolução nas próximas 24 horas"){val indices=(i.coerceAtLeast(0) until minOf(i.coerceAtLeast(0)+24,h.times().size)).toList();if(indices.isEmpty())Text("Sem previsão disponível")else{Trend(indices.map{h.at(key,it)});LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)){items(indices){j->Column{Text(h.strAt("time",j)?.takeLast(5)?:"—");Text(displayValue(h.at(key,j)),color=accent)}}}}}
 }
}

private val homeLabels=linkedMapOf("air" to "Qualidade do ar","wind" to "Vento","hourly" to "Previsão horária","daily" to "Previsão diária","rain" to "Precipitação","humidity" to "Humidade","uv" to "Índice UV","sun" to "Nascer e pôr do Sol","alerts" to "Avisos oficiais")
private data class HomeOptions(val order:List<String> = homeLabels.keys.toList(),val hidden:Set<String> = emptySet(),val hours:Int=24,val days:Int=7)
private val LocalHome=compositionLocalOf{HomeOptions()}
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

private val LocalLandmark=compositionLocalOf{ThemeOptions()}
internal val landmarkThemes=linkedMapOf("dragao" to "Estádio do Dragão","cristal" to "Jardins do Palácio de Cristal","camara" to "Câmara do Porto","gulbenkian" to "Fundação Gulbenkian","ponte" to "Ponte Luís I","ribeira" to "Ribeira do Porto","clerigos" to "Torre dos Clérigos","arrabida" to "Serra da Arrábida","palmela" to "Castelo de Palmela","padrao" to "Padrão dos Descobrimentos","belem" to "Torre de Belém","nacoes" to "Parque das Nações")
private data class ThemeOptions(val mode:String="manual",val active:String="dragao",val allowed:Set<String> = landmarkThemes.keys.toSet(),val frequency:String="open",val last:Long=0,val adaptive:Boolean=true)
private fun readThemes(p:android.content.SharedPreferences)=ThemeOptions(p.getString("landmarkMode","manual")?:"manual",p.getString("landmarkActive","dragao")?.takeIf{it in landmarkThemes}?:"dragao",p.getStringSet("landmarkAllowed",landmarkThemes.keys)?.filter{it in landmarkThemes}?.toSet()?.takeIf{it.isNotEmpty()}?:landmarkThemes.keys.toSet(),p.getString("landmarkFrequency","open")?:"open",p.getLong("landmarkLast",0),p.getBoolean("landmarkAdaptive",true))
private fun writeThemes(p:android.content.SharedPreferences,v:ThemeOptions){p.edit().putString("landmarkMode",v.mode).putString("landmarkActive",v.active).putStringSet("landmarkAllowed",v.allowed).putString("landmarkFrequency",v.frequency).putLong("landmarkLast",v.last).putBoolean("landmarkAdaptive",v.adaptive).apply()}
@Composable private fun ThemeSettings(v:ThemeOptions,save:(ThemeOptions)->Unit){
 val scroll=rememberScrollState()
 val scope=rememberCoroutineScope()
 Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Temas gráficos",fontSize=26.sp)
 Text("Tema ativo: ${landmarkThemes[v.active]}",fontWeight=FontWeight.Medium);var preview by remember(v.active){mutableStateOf(v.active)}
 val photo=loadPhoto(preview)
 val assets=LocalContext.current.assets
 photo?.let{Image(it,landmarkThemes[preview],Modifier.fillMaxWidth().height(210.dp).photoFrame(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)}
 Text(landmarkThemes[preview].orEmpty(),fontWeight=FontWeight.Bold)
 androidx.compose.foundation.text.selection.SelectionContainer{Text(remember(preview){assets.open("photos/$preview.txt").bufferedReader().use{it.readText()}},fontSize=11.sp,color=subtle)}
 Section("Modo"){listOf("manual" to "Manual","fixed" to "Fixo","random" to "Aleatório").forEach{(id,label)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=v.mode==id,onClick={save(v.copy(mode=id,active=if(id=="random"&&v.active !in v.allowed)v.allowed.first() else v.active))});Text(label)}}}
 Section("Temas"){landmarkThemes.forEach{(id,label)->Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={preview=id;scope.launch{scroll.animateScrollTo(0)}},modifier=Modifier.weight(1f)){Text(label)};if(v.mode=="random")Switch(checked=id in v.allowed,enabled=id !in v.allowed||v.allowed.size>1,onCheckedChange={val allowed=if(it)v.allowed+id else v.allowed-id;save(v.copy(allowed=allowed,active=if(v.active in allowed)v.active else allowed.first()))})else RadioButton(selected=v.active==id,onClick={save(v.copy(active=id))})}}}
 if(v.mode=="random")Section("Rotação"){listOf("open" to "Ao abrir","region" to "Ao mudar de região","1" to "Cada hora","6" to "Cada 6 horas","12" to "Cada 12 horas","24" to "Diariamente").forEach{(id,label)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=v.frequency==id,onClick={save(v.copy(frequency=id,last=0))});Text(label)}}}
 Section("Adaptação visual"){Row(verticalAlignment=Alignment.CenterVertically){Text("Adaptar à hora e meteorologia",modifier=Modifier.weight(1f));Switch(checked=v.adaptive,onCheckedChange={save(v.copy(adaptive=it))})}}
 }
}


private val LocalUsAqi=compositionLocalOf{false}
private val LocalFahrenheit=compositionLocalOf{false}
private val LocalUnits=compositionLocalOf<Map<String,String>>{emptyMap()}
@Composable private fun displayTemperature(value:Double?):String = displayValue(value,"°C")
@Composable private fun displayValue(value:Double?,unit:String=""):String {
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

@Composable private fun DiagnosticsPage(s:MeteoState){
 val ctx=LocalContext.current
 val power=ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
 val cache=java.io.File(ctx.filesDir,"meteorology")
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 Text("Diagnóstico",fontSize=28.sp)
 Section("Sistema"){Line("Android",android.os.Build.VERSION.RELEASE);Line("Equipamento",android.os.Build.MODEL);Line("Otimização de bateria",if(power.isIgnoringBatteryOptimizations(ctx.packageName))"Isenta" else "Ativa");Line("Poupança de energia",if(power.isPowerSaveMode)"Ativa" else "Inativa");Line("Segundo plano",if(s.background)"${s.refreshMinutes} min" else "Desativado");Line("Cache", "${(cache.listFiles()?.sumOf{it.length()}?:0L)/1024} KiB")}
 ExtraDiagnostics(s);Section("Estado das fontes"){s.all.forEach{p->Text(p.name,fontWeight=FontWeight.Bold);Source(s.data[p.id]?.weather,"Previsão");Source(s.data[p.id]?.air,"Qualidade do ar")};Source(s.warnings,"Avisos IPMA")}
 Button(onClick={s.refresh(true)}){Text("Atualizar fontes")}
 }
}
