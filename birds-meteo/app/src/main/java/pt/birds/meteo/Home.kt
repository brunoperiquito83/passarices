package pt.birds.meteo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

internal data class Scene(val number:Int,val base:Color,val glass:Color,val glow:Color,val focus:Float)
private fun scene(n:Int,b:Long,g:Long,a:Long,x:Float=0f)=Scene(n,Color(b),Color(g),Color(a),x)
internal val scenes=mapOf(
 "dragao" to scene(1,0xFF020E28,0xFF073F92,0xFF007BFF,-.36f),
 "cristal" to scene(2,0xFF061907,0xFF21512A,0xFF50AB11,-1f),
 "camara" to scene(3,0xFF050F26,0xFF1E4278,0xFF1677E9),
 "gulbenkian" to scene(4,0xFF181307,0xFF614924,0xFFCF942D,-1f),
 "ponte" to scene(5,0xFF180F14,0xFF67371F,0xFFFF7922),
 "ribeira" to scene(6,0xFF020D24,0xFF103C79,0xFF1178FF),
 "clerigos" to scene(7,0xFF1C0E09,0xFF70381C,0xFFEF7419,1f),
 "arrabida" to scene(22,0xFF001822,0xFF005169,0xFF00B8CF,.35f),
 "palmela" to scene(23,0xFF160824,0xFF4A225D,0xFFA024D9),
 "padrao" to scene(26,0xFF1C1108,0xFF644228,0xFFEC8D18),
 "belem" to scene(27,0xFF001929,0xFF0B4B64,0xFF00B0CD,-1f),
 "nacoes" to scene(29,0xFF100721,0xFF39205F,0xFF9324F4,-1f)
)
private val white=Color.White
private val mist=Color(0xFFDCEBFF)
private val portugal=Locale.forLanguageTag("pt-PT")
internal val localScene=compositionLocalOf{scenes.getValue("dragao")}

@Composable private fun Symbol(kind:String,modifier:Modifier,color:Color=white){
 Canvas(modifier){
    val k=size.minDimension/24f
    scale(k,k,Offset.Zero){
        val pen=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round)
        fun path(vararg points:Int,fill:Boolean=false){
            val p=Path()
            p.moveTo(points[0].toFloat(),points[1].toFloat())
            for(i in 2 until points.size step 2)p.lineTo(points[i].toFloat(),points[i+1].toFloat())
            drawPath(p,color,style=if(fill)Fill else pen)
        }
        when(kind){
            "Início"->path(1,11,12,2,23,11,20,11,20,22,14,22,14,15,10,15,10,22,4,22,4,11,fill=true)
            "Detalhes"->{drawRoundRect(color,Offset(4f,3f),Size(16f,18f),CornerRadius(3f),style=pen);for(i in 7..17 step 5)path(8,i,16,i)}
            "Ar","wind"->{path(2,9,13,9);drawArc(color,90f,-270f,false,Offset(10f,3f),Size(6f,6f),style=pen);path(1,13,19,13);drawArc(color,90f,-270f,false,Offset(16f,7f),Size(6f,6f),style=pen);path(4,17,14,17);drawArc(color,270f,270f,false,Offset(11.5f,17f),Size(5f,5f),style=pen)}
            "Mapas"->{path(2,5,8,2,16,5,22,2,22,19,16,22,8,19,2,22,2,5);path(8,2,8,19);path(16,5,16,22)}
            "Opções"->{for(i in 0..7)rotate(i*45f,Offset(12f,12f)){path(12,1,12,4)};for(r in listOf(8f,3f))drawCircle(color,r,Offset(12f,12f),style=pen)}
            "pin"->{drawCircle(color,7f,Offset(12f,9f));path(6,13,12,23,18,13,fill=true);drawCircle(Color(0xFF142341),2.6f,Offset(12f,9f))}
            "leaf"->{val p=Path();p.moveTo(21f,2f);p.cubicTo(18f,9f,0f,2f,4f,18f);p.cubicTo(18f,24f,23f,11f,21f,2f);drawPath(p,color,style=pen);path(2,22,15,10)}
            "refresh"->{drawArc(color,-35f,298f,false,Offset(3f,3f),Size(18f,18f),style=pen);path(20,2,20,8,14,8)}
            "chevron"->path(6,9,12,15,18,9)
            else->for(i in 5..19 step 7)drawCircle(color,1.8f,Offset(12f,i.toFloat()))
        }
    }
 }
}

@Composable internal fun SkyIcon(code:Int?,night:Boolean,modifier:Modifier){
 if(code==null){Box(modifier,contentAlignment=Alignment.Center){Text("—",color=mist)};return}
 Canvas(modifier.semantics{contentDescription=describeWeather(code)}){
    val k=size.minDimension/100f
    scale(k,k,Offset.Zero){
        val sky=if(code==0)Offset(50f,50f) else Offset(66f,32f)
        val r=if(code==0)30f else 21f
        if(code<=2||code in 80..82){
            if(night){
                val moon=Path.combine(PathOperation.Difference,Path().apply{addOval(Rect(sky,r))},Path().apply{addOval(Rect(sky+Offset(r*.45f,-r*.42f),r*.91f))})
                drawPath(moon,Color(0xFFFFF1BD))
            }else{
                drawCircle(Brush.radialGradient(listOf(Color(0xBFFFAD00),Color.Transparent),sky,r*1.6f),r*1.6f,sky)
                for(i in 0..11)rotate(30f*i,sky){drawLine(Color(0xFFFFD122),sky-Offset(0f,r+4),sky-Offset(0f,r+9),3.3f,StrokeCap.Round)}
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFE91),Color(0xFFFFBB00),Color(0xFFFF8700)),sky-Offset(4f,7f),r*1.45f),r,sky)
            }
        }
        if(code!=0){
            val cloud=Path().apply{
                moveTo(20f,73f);cubicTo(0f,72f,0f,43f,21f,42f)
                cubicTo(24f,13f,63f,12f,68f,42f);cubicTo(94f,35f,102f,72f,77f,73f);close()
            }
            translate(0f,4f){drawPath(cloud,Color(0x44020C25))}
            drawPath(cloud,Brush.verticalGradient(listOf(white,Color(0xFFE0EEFF),if(code>=3)Color(0xFF809BBC) else Color(0xFFACCCF3)),27f,73f))
            when(code){
                45,48->for(y in listOf(79f,90f))drawLine(mist,Offset(20f,y),Offset(80f,y),5f,StrokeCap.Round)
                in 95..99->drawPath(Path().apply{moveTo(48f,58f);lineTo(35f,81f);lineTo(49f,81f);lineTo(42f,100f);lineTo(67f,72f);lineTo(54f,72f);lineTo(63f,58f);close()},Color(0xFFFFCA1F))
                in 71..77,85,86->for(x in listOf(24f,49f,74f))drawCircle(white,5f,Offset(x,86f))
                in 51..82->for(x in listOf(26f,50f,74f))drawLine(Color(0xFF66C9FF),Offset(x,80f),Offset(x-6f,94f),6f,StrokeCap.Round)
            }
        }
    }
 }
}

@Composable internal fun SceneNav(id:String,tab:Int,preview:Boolean=false,change:(Int)->Unit){
 val s=scenes.getValue(id)
 Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(lerp(s.base,s.glass,.32f),s.base))).padding(horizontal=5.dp,vertical=5.dp)){
    for((i,label) in listOf(0 to "Início",5 to "Detalhes",6 to "Ar",1 to "Mapas",4 to "Opções")){
        val active=tab==i||(i==5&&tab==2)||(i==4&&tab in listOf(3,7,8,9,10))
        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).then(if(preview)Modifier else Modifier.testTag("nav-$i").clickable{change(i)}),contentAlignment=Alignment.Center){
            Column(Modifier.fillMaxWidth().then(if(active)Modifier.background(Brush.verticalGradient(listOf(s.glow.copy(alpha=.85f),s.glass))) else Modifier).padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Symbol(label,Modifier.size(22.dp))
                Text(label,color=white,fontSize=11.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
 }
}

@Composable internal fun Glass(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
 val s=localScene.current
 val shape=RoundedCornerShape(21.dp)
 Column(modifier.clip(shape).background(Brush.linearGradient(listOf(lerp(s.glass,white,.1f).copy(alpha=.86f),lerp(s.base,s.glass,.43f).copy(alpha=.94f))))
    .border(1.dp,Brush.linearGradient(listOf(white.copy(alpha=.32f),s.glow.copy(alpha=.31f),white.copy(alpha=.13f))),shape)
    .padding(horizontal=10.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(4.dp),content=content)
}
@Composable private fun Label(t:String)=Text(t,color=white,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
@Composable private fun degrees(t:Double?)=displayTemperature(t).replace(" °C","°").replace(" °F","°F")

@Composable internal fun LandmarkHome(id:String,adaptive:Boolean,photo:ImageBitmap?,p:Place,d:LocalData?,warnings:Packet?,
    places:List<Place>,count:Int,select:(Int)->Unit,refresh:()->Unit,updating:Boolean,locate:()->Unit,options:()->Unit){
 val s=scenes.getValue(id)
 val w=remember(d?.weather){d?.weather?.obj()}
 val a=remember(d?.air){d?.air?.obj()}
 val h=w?.optJSONObject("hourly")
 val c=w?.optJSONObject("current")
 val day=w?.optJSONObject("daily")
 val code=c.number("weather_code")?.toInt()
 val now=w?.localNow()?:LocalDateTime.now()
 val night=c.number("is_day")==0.0
 val hour=w.hourIndex().coerceAtLeast(0)
 val home=LocalHome.current
 val cards=home.order.filterNot{it in home.hidden}
 CompositionLocalProvider(localScene provides s,LocalContentColor provides white){
 Box(Modifier.fillMaxSize().background(s.base).testTag("scene-${s.number}")){
    Landscape(id,photo,adaptive,code,night,now.hour)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=13.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.fillMaxWidth().padding(horizontal=5.dp)){
            SceneHeader(s,p,places,count,select,refresh,updating,options)
            Text(now.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM",portugal)).replaceFirstChar{it.uppercase()},color=white,fontSize=13.sp)
            Row(Modifier.fillMaxWidth().heightIn(min=145.dp),verticalAlignment=Alignment.Bottom){
                Column(Modifier.weight(1f)){
                    Text(degrees(c.number("temperature_2m")),fontWeight=FontWeight.Medium,fontSize=66.sp,lineHeight=72.sp,letterSpacing=(-3).sp,color=white)
                    Text(describeWeather(code),fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=white)
                    Text("Sensação térmica  ${degrees(c.number("apparent_temperature"))}",fontSize=13.sp,lineHeight=18.sp,color=white)
                    Text("Máx. ${degrees(day.at("temperature_2m_max",0))}  ·  Mín. ${degrees(day.at("temperature_2m_min",0))}",fontSize=13.sp,lineHeight=18.sp,color=white)
                }
                SkyIcon(code,night,Modifier.offset(y=12.dp).fillMaxWidth(.26f).aspectRatio(1f))
            }
            if(p.gps)TextButton(onClick=locate){Text("Atualizar posição",color=white)}
            if(d?.weather?.error!=null||d?.weather?.saved?.let{expired(it,System.currentTimeMillis(),120)}==true)
                Text("Dados desatualizados · ${stamp(d?.weather)}",color=Color(0xFFFFDC9A),fontSize=12.sp)
        }
        var index=0
        while(index<cards.size){
            val item=cards[index]
            when(item){
                "hourly"->Glass(Modifier.fillMaxWidth()){
                    Label("Previsão horária")
                    val n=(h.times().size-hour).coerceIn(0,home.hours)
                    if(n==0)Text("Sem previsão disponível",color=mist)
                    else BoxWithConstraints(Modifier.fillMaxWidth()){
                        val cell=(maxWidth/5).coerceAtLeast(52.dp)
                        LazyRow{items(n){step->
                            val j=hour+step
                            val time=h.strAt("time",j).orEmpty()
                            val dark=h.at("is_day",j)?.let{it==0.0}?:run{
                                val delta=day.times().indexOf(time.take(10))
                                val rise=day.strAt("sunrise",delta)
                                val set=day.strAt("sunset",delta)
                                if(rise!=null&&set!=null)time<rise||time>=set else night
                            }
                            Column(Modifier.width(cell),horizontalAlignment=Alignment.CenterHorizontally){
                                Text(if(step==0)"Agora" else time.takeLast(5).take(2)+"h",fontSize=13.sp,lineHeight=18.sp,color=white)
                                SkyIcon(h.at("weather_code",j)?.toInt(),dark,Modifier.size(32.dp))
                                Text(degrees(h.at("temperature_2m",j)),fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.Bold,color=white)
                                val pop=h.at("precipitation_probability",j)
                                if(pop!=null&&pop>0)Text("${pop.toInt()}%",fontSize=11.sp,color=mist)
                            }
                        }}
                    }
                }
                "daily"->Glass(Modifier.fillMaxWidth()){
                    Label("Próximos ${home.days} dias")
                    val dates=day.times().take(home.days)
                    if(dates.isEmpty())Text("Sem previsão disponível",color=mist)
                    dates.forEachIndexed{j,date->
                        val parsed=runCatching{LocalDate.parse(date)}.getOrNull()
                        val label=if(parsed==now.toLocalDate())"Hoje" else parsed?.format(DateTimeFormatter.ofPattern("EEE dd",portugal))?.replaceFirstChar{it.uppercase()}?:date
                        if(j>0)HorizontalDivider(color=white.copy(alpha=.13f))
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Text(label,Modifier.weight(1.3f),fontSize=14.sp,color=white)
                            SkyIcon(day.at("weather_code",j)?.toInt(),false,Modifier.size(32.dp))
                            Text(displayValue(day.at("precipitation_probability_max",j),"%"),Modifier.weight(1.1f),fontSize=12.sp,color=mist)
                            Text(degrees(day.at("temperature_2m_min",j)),Modifier.weight(.8f),fontSize=14.sp,color=mist)
                            Text(degrees(day.at("temperature_2m_max",j)),fontWeight=FontWeight.Bold,color=white)
                        }
                    }
                }
                "alerts"->Alerts(p,warnings)
                else->{
                    val pair=cards.getOrNull(index+1)?.takeIf{it !in listOf("daily","hourly","alerts")}
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        for(card in listOfNotNull(item,pair)){
                            Glass(Modifier.weight(1f).fillMaxHeight()){
                                val us=LocalUsAqi.current
                                val aq=a?.optJSONObject("hourly").at(if(us)"us_aqi" else "european_aqi",a.hourIndex())
                                val dir=c.number("wind_direction_10m")?:h.at("wind_direction_10m",hour)
                                val grade=aq?.let{q->(if(us)listOf(50,100,150,200,300) else listOf(20,40,60,80,100)).count{q>it}}
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    if(card=="air")Symbol("leaf",Modifier.size(23.dp),when(grade){0,1->Color(0xFFAEF536);2->Color.Yellow;3->Color(0xFFFFA752);null->mist;else->Color(0xFFFF7777)})
                                    if(card=="wind")Symbol("wind",Modifier.size(23.dp),Color(0xFFBDEFFF))
                                    Column{
                                        Text(if(card=="sun")"Sol" else homeLabels[card].orEmpty(),fontSize=11.sp,lineHeight=14.sp,fontWeight=FontWeight.SemiBold,color=white)
                                        val value=when(card){
                                            "air"->if(grade==null)"—" else (if(us)listOf("Boa","Moderada","Sensíveis em risco","Má","Muito má","Perigosa") else listOf("Boa","Razoável","Moderada","Má","Muito má","Extrema"))[grade]
                                            "wind"->displayValue(c.number("wind_speed_10m")?:h.at("wind_speed_10m",hour),"km/h")
                                            "rain"->displayValue(h.at("precipitation_probability",hour),"%")
                                            "humidity"->displayValue(c.number("relative_humidity_2m")?:h.at("relative_humidity_2m",hour),"%")
                                            "uv"->displayValue(h.at("uv_index",hour))
                                            else->"↑ "+(day.strAt("sunrise",0)?.takeLast(5)?:"—")
                                        }
                                        Text(value,fontSize=17.sp,lineHeight=22.sp,fontWeight=FontWeight.Bold,color=white)
                                        val line=when(card){
                                            "air"->"AQI: "+displayValue(aq)
                                            "wind"->mapOf("N" to "Norte","NE" to "Nordeste","E" to "Este","SE" to "Sudeste","S" to "Sul","SO" to "Sudoeste","O" to "Oeste","NO" to "Noroeste")[direction(dir)]?:direction(dir)
                                            "sun"->"↓ "+(day.strAt("sunset",0)?.takeLast(5)?:"—")
                                            else->null
                                        }
                                        if(line!=null)Text(line,fontSize=12.sp,lineHeight=16.sp,color=mist)
                                    }
                                }
                            }
                        }
                    }
                    if(pair!=null)index++
                }
            }
            index++
        }
        Text("BIRDS METEO",fontSize=12.sp,fontWeight=FontWeight.Bold,color=mist)
        Text("${p.reference} · Open-Meteo · ${stamp(d?.weather)}",color=mist,fontSize=11.sp)
        if("air" in cards)Text("CAMS · ${stamp(d?.air)}",color=mist,fontSize=11.sp)
    }
 }
 }
}


@Composable internal fun Landscape(id:String,photo:ImageBitmap?,adaptive:Boolean,code:Int?,night:Boolean,hour:Int){
 val s=scenes.getValue(id)
 val sky=when{
    !adaptive->Color.Transparent
    night->Color(0x68041442)
    (code?:0)>=95->Color(0x66523875)
    code in listOf(45,48,71,73,75,77,85,86)->Color(0x5587A5BE)
    (code?:0)>=51->Color(0x55306492)
    hour in listOf(6,7,18,19,20)->Color(0x45FF813B)
    else->Color.Transparent
 }
    Box(Modifier.fillMaxWidth().height(306.dp)){
        val vertical=id=="camara"||id=="padrao"
        val frame=if(vertical)Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(.65f) else Modifier.fillMaxSize()
        if(photo!=null)Image(photo,null,frame.testTag("photo-$id"),contentScale=ContentScale.Crop,alignment=BiasAlignment(s.focus,if(vertical)-1f else .3f))
        val tint=when(id){
            "dragao","ribeira","camara"->Color(0x60004DFD)
            "ponte","clerigos","padrao"->Color(0x55F47814)
            "palmela","nacoes"->Color(0x55870EB9)
            else->s.glow.copy(alpha=.18f)
        }
        Box(Modifier.fillMaxSize().background(tint).background(sky)
            .background(Brush.horizontalGradient(0f to s.base.copy(alpha=.97f),.35f to s.base.copy(alpha=if(vertical)1f else .65f),.64f to s.base.copy(alpha=.11f),1f to Color.Transparent))
            .background(Brush.verticalGradient(0f to s.base.copy(alpha=.73f),.31f to Color.Transparent,.67f to s.base.copy(alpha=.02f),1f to s.base)))
    }
}

@Composable internal fun SceneHeader(s:Scene,p:Place?,places:List<Place>,count:Int,select:(Int)->Unit,refresh:()->Unit,
    updating:Boolean,options:(()->Unit)?,modifier:Modifier=Modifier){
            Row(modifier,verticalAlignment=Alignment.CenterVertically){
                var expanded by remember{mutableStateOf(false)}
                if(p==null)Text("BIRDS METEO",Modifier.weight(1f),fontSize=16.sp,fontWeight=FontWeight.Bold,color=white)
                else Box(Modifier.weight(1f)){
                    Row(Modifier.testTag("location-dropdown").clickable{expanded=true}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
                        Symbol("pin",Modifier.size(20.dp))
                        Text(p.name,Modifier.weight(1f,false).padding(horizontal=4.dp),fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Symbol("chevron",Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},containerColor=s.base){
                        repeat(count){j->
                            val place=places.getOrNull(j)
                            DropdownMenuItem(modifier=Modifier.testTag("location-option-$j"),text={
                                Column{Text(if(place==null||place.gps)"GPS · Localização atual" else place.name,color=white)
                                if(place!=null&&!place.gps)Text(place.reference,color=mist,fontSize=11.sp)}
                            },onClick={expanded=false;select(j)})
                        }
                    }
                }
                IconButton(onClick=refresh,modifier=Modifier.testTag("page-refresh").semantics{contentDescription="Atualizar"}){if(updating)CircularProgressIndicator(Modifier.testTag("page-updating").size(19.dp),color=white,strokeWidth=2.dp) else Symbol("refresh",Modifier.size(21.dp))}
                if(options!=null)IconButton(onClick=options){Symbol("more",Modifier.size(20.dp).semantics{contentDescription="Temas gráficos"})}
            }
}
