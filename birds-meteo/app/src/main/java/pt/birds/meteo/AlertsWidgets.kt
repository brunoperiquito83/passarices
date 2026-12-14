package pt.birds.meteo

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import java.time.*

object AlertSettings {
    fun prefs(c:Context)=c.getSharedPreferences("alerts",Context.MODE_PRIVATE)
    fun enabled(c:Context,id:String,kind:String)=prefs(c).getBoolean("${kind}_$id",false)
    fun set(c:Context,id:String,kind:String,value:Boolean){prefs(c).edit().putBoolean("${kind}_$id",value).apply()}
    fun threshold(c:Context)=prefs(c).getInt("rain_threshold",70).coerceIn(10,100)
    fun threshold(c:Context,v:Int){prefs(c).edit().putInt("rain_threshold",v.coerceIn(10,100)).apply()}
    fun permitted(c:Context)= (Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) && c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    @Synchronized fun notify(c:Context,places:List<Place>,repo:Repo){
        if(!permitted(c))return
        val settings=prefs(c)
        val local=LocalDateTime.now()
        if(settings.getBoolean("quiet",false)&&quietHour(local.hour,settings.getInt("from",22),settings.getInt("until",7)))return
        val manager=c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("ipma_alerts","Avisos oficiais IPMA",NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel("rain_forecast","Previsão de chuva",NotificationManager.IMPORTANCE_DEFAULT))
        manager.createNotificationChannel(NotificationChannel("outlook","Previsões e resumo",NotificationManager.IMPORTANCE_DEFAULT))
        val now=Instant.now();val saved=prefs(c);val seen=saved.getStringSet("seen",emptySet()).orEmpty().toMutableSet()
        val date=LocalDate.now(ZoneId.of("Europe/Lisbon")).toString()
        val retained=seen.filter{it.substringBefore('|')>=LocalDate.parse(date).minusDays(2).toString()}.toMutableSet()
        val warnings=repo.read("warnings")?.takeUnless{expired(it.saved,now.toEpochMilli(),30)}?.array()
        fun send(key:String,channel:String,title:String,message:String){
            if(key in retained||manager.getNotificationChannel(channel)?.importance==NotificationManager.IMPORTANCE_NONE)return
            val intent=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n=Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(message).setStyle(Notification.BigTextStyle().bigText(message)).setContentIntent(intent).setAutoCancel(true).build()
            if(runCatching{manager.notify(key.hashCode(),n)}.isSuccess)retained.add(key)
        }
        for(p in places.filterNot{it.gps}){
            if(enabled(c,p.id,"official")&&p.district.isNotBlank()&&warnings!=null){
                for(i in 0 until warnings.length()){
                    val w=warnings.optJSONObject(i)?:continue
                    val level=w.optString("awarenessLevelID");val start=w.optString("startTime");val end=w.optString("endTime");val type=w.optString("awarenessTypeName")
                    if(w.optString("idAreaAviso")!=p.district||!alertEligible(level,start,end,now))continue
                    val label=mapOf("yellow" to "Amarelo","orange" to "Laranja","red" to "Vermelho")[level]?:continue
                    // Same alert is deduplicated across the three Lisbon pages.
                    val key="${end.take(10)}|official|${p.district}|$type|$level|$start|$end"
                    send(key,"ipma_alerts","IPMA · $label · ${p.name}","$type. ${w.optString("text")} Válido até $end UTC.")
                }
            }
            if(alertTypes.keys.any{enabled(c,p.id,it)}){
                val packet=repo.cached(p).weather?.takeUnless{expired(it.saved,now.toEpochMilli(),90)}
                val weather=packet?.obj()
                val current=weather?.optJSONObject("current")
                val daily=weather?.optJSONObject("daily")
                val temp=current.number("temperature_2m")
                val wind=current.number("wind_speed_10m")
                val uv=weather?.optJSONObject("hourly").at("uv_index",weather.hourIndex())
                fun inform(kind:String,msg:String){
                    if(enabled(c,p.id,kind))send("${local.toLocalDate()}|$kind|${p.id}","outlook","${alertTypes[kind]} · ${p.name}",msg)
                }
                if(temp!=null&&temp>=saved.getInt("hotLimit",35))inform("hot",formatValue(temp,"°C"))
                if(temp!=null&&temp<=saved.getInt("coldLimit",3))inform("cold",formatValue(temp,"°C"))
                if(wind!=null&&wind>=saved.getInt("windLimit",50))inform("wind",formatValue(wind,"km/h"))
                if(uv!=null&&uv>=saved.getInt("uvLimit",8))inform("uv",formatValue(uv,""))
                if(current.number("weather_code")?.toInt() in listOf(95,96,99))inform("storm","Trovoada prevista pelo modelo Open-Meteo.")
                if(local.hour>=saved.getInt("summaryHour",8)&&daily.strAt("time",0)==weather?.localNow()?.toLocalDate()?.toString()&&temp!=null)
                    inform("summary","${describeWeather(current.number("weather_code")?.toInt())} · ${formatValue(temp,"°C")} · Máx ${formatValue(daily.at("temperature_2m_max",0),"°C")} · Mín ${formatValue(daily.at("temperature_2m_min",0),"°C")}")
            }
            if(enabled(c,p.id,"rain")){
                val packet=repo.cached(p).weather?.takeUnless{expired(it.saved,now.toEpochMilli(),90)}?:continue
                val o=packet.obj()?:continue;val h=o.optJSONObject("hourly");val idx=o.hourIndex();if(idx<0)continue
                val hit=(idx until minOf(idx+3,h.times().size)).firstOrNull{rainEligible(h.at("precipitation_probability",it),h.at("precipitation",it),threshold(c))}?:continue
                val hour=h.strAt("time",hit)?:continue
                send("${hour.take(10)}|rain|${p.id}","rain_forecast","Possibilidade de chuva · ${p.name}","Previsão Open-Meteo para ${hour.replace('T',' ')}: ${formatValue(h.at("precipitation_probability",hit),"%")} · ${formatValue(h.at("precipitation",hit),"mm")}. Não é deteção por radar.")
            }
        }
        saved.edit().putStringSet("seen",retained).apply()
    }
}
class WeatherWidget:AppWidgetProvider(){
    override fun onDeleted(context:Context,ids:IntArray){
        val editor=context.getSharedPreferences("widgets",0).edit()
        ids.forEach{editor.remove("place$it").remove("size$it")}
        editor.apply()
    }
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){render(context,manager,ids)}
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:android.os.Bundle){render(context,manager,intArrayOf(id))}
    companion object {
        fun updateAll(c:Context){val m=AppWidgetManager.getInstance(c);render(c,m,m.getAppWidgetIds(ComponentName(c,WeatherWidget::class.java)))}
        private fun render(c:Context,m:AppWidgetManager,ids:IntArray){
            if(ids.isEmpty())return
            val repo=Repo(c);val places=repo.places();val primary=c.getSharedPreferences("options",Context.MODE_PRIVATE).getString("primary",null)
            val config=c.getSharedPreferences("widgets",0)
            for(id in ids){
                val p=widgetPlace(places,config.getString("place$id",null),primary)?:continue
                val packet=repo.cached(p).weather;val o=packet?.obj();val cur=o?.optJSONObject("current");val day=o?.optJSONObject("daily")
                val stale=packet==null||expired(packet.saved,System.currentTimeMillis(),60)
                val v=RemoteViews(c.packageName,R.layout.weather_widget)
                v.setTextViewText(R.id.widget_place,p.name)
                val f=c.getSharedPreferences("appearance",0).getBoolean("fahrenheit",false)
                fun degrees(t:Double?)=if(f)formatValue(t?.let{it*1.8+32},"°F") else formatValue(t,"°C")
                v.setTextViewText(R.id.widget_temp,degrees(cur.number("temperature_2m")))
                v.setTextViewText(R.id.widget_condition,describeWeather(cur.number("weather_code")?.toInt()))
                val bounds=m.getAppWidgetOptions(id)
                val size=config.getString("size$id","auto")
                val wide=size!="2×2"&&bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)>=180
                val tall=wide&&size!="4×2"&&bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)>=210
                v.setViewVisibility(R.id.widget_detail,if(wide)android.view.View.VISIBLE else android.view.View.GONE)
                val detail="Máx ${degrees(day.at("temperature_2m_max",0))} · Mín ${degrees(day.at("temperature_2m_min",0))}"
                val forecast=if(tall)(1..3).mapNotNull{index->day.strAt("time",index)?.let{date->
                    "\n${date.takeLast(5)}   ${degrees(day.at("temperature_2m_min",index))} / ${degrees(day.at("temperature_2m_max",index))}   ${formatValue(day.at("precipitation_probability_max",index),"%")}"
                }}.joinToString("") else ""
                v.setTextViewText(R.id.widget_detail,detail+forecast)
                v.setTextViewText(R.id.widget_status,if(packet==null||packet.saved<=0)"Abre a aplicação" else (if(stale)"Dados antigos · " else "")+Instant.ofEpochMilli(packet.saved).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm")))
                v.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,1,Intent(c,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                m.updateAppWidget(id,v)
            }
        }
    }
}
