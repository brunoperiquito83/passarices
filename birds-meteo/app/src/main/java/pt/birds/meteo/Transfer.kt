package pt.birds.meteo

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.*

private val groups=listOf("appearance","options","alerts","widgets")
private val limits=mapOf("rain_threshold" to 10..100,"hotLimit" to 20..50,"coldLimit" to -20..15,"uvLimit" to 1..15,"windLimit" to 10..150,"summaryHour" to 0..23,"from" to 0..23,"until" to 0..23)
private val choices=mapOf(
    "theme" to listOf("light","dark","dynamic","system"),
    "landmarkMode" to listOf("manual","fixed","random"),
    "landmarkFrequency" to listOf("open","region","1","6","12","24"),
    "unit_wind" to listOf("km/h","m/s","kn","mph"),
    "unit_pressure" to listOf("hPa","mbar","mmHg","inHg"),
    "unit_rain" to listOf("mm","in"),"unit_distance" to listOf("km","mi"))
fun exportSettings(c:Context):JSONObject{
    val out=JSONObject().put("format","pt.birds.meteo/1")
    val places=JSONArray()
    Repo(c).places().forEach{p->places.put(JSONObject().put("id",p.id).put("name",p.name).put("reference",p.reference)
        .put("latitude",p.latitude).put("longitude",p.longitude).put("district",p.district))}
    out.put("places",places)
    for(group in groups){
        val obj=JSONObject()
        c.getSharedPreferences(group,0).all.forEach{(key,value)->
            if(key!="seen"&&key!="landmarkLast")obj.put(key,if(value is Set<*>)JSONArray(value.toList()) else value)
        }
        out.put(group,obj)
    }
    return out
}
fun decodeSettings(input:JSONObject):Map<String,Map<String,Any>>{
    require(input.getString("format")=="pt.birds.meteo/1")
    val places=input.getJSONArray("places")
    require(places.length() in 1..250)
    val ids=mutableSetOf<String>()
    for(i in 0 until places.length()){
        val p=places.getJSONObject(i)
        val id=p.getString("id")
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,100}"))&&id!="gps"&&id!="gps_pending"&&ids.add(id))
        require(p.getString("name").isNotBlank()&&p.getString("name").length<=256&&p.optString("reference").length<=512)
        require(p.getDouble("latitude") in -90.0..90.0&&p.getDouble("longitude") in -180.0..180.0)
        require(p.optString("district").matches(Regex("[A-Za-z0-9_-]{0,16}")))
    }
    return groups.associateWith{group->
        val o=input.getJSONObject(group)
        o.keys().asSequence().associateWith{k->
            val v=o.get(k)
            when(group){
                "options"->when(k){
                    "background","wifiOnly"->v as Boolean
                    "primary"->(v as String).also{require(it in ids)}
                    "refreshMinutes"->(v as Number).toLong().also{require(it in listOf(15L,30L,60L,120L))}
                    else->error("Opção desconhecida")
                }
                "appearance"->when(k){
                    "usAqi","fahrenheit","landmarkAdaptive"->v as Boolean
                    "homeOrder"->(v as String).also{require(it.length<512)}
                    "homeHours"->(v as Int).also{require(it in listOf(12,24,48,72))}
                    "homeDays"->(v as Int).also{require(it in listOf(5,7,10,14,16))}
                    "landmarkActive"->(v as String).also{require(it in landmarkThemes)}
                    "hiddenCards","homeHidden","landmarkAllowed"->{
                        val a=v as JSONArray
                        require(a.length()<=256)
                        val set=List(a.length()){a.get(it) as String}.toSet()
                        if(k=="landmarkAllowed")require(set.isNotEmpty()&&set.all{it in landmarkThemes})
                        set
                    }
                    else->(v as String).also{require(it in choices.getValue(k))}
                }
                "alerts"->if(k in limits)(v as Int).also{require(it in limits.getValue(k))}
                    else (v as Boolean).also{require(k=="quiet"||k.matches(Regex("(rain|official|hot|cold|wind|uv|storm|summary)_[a-zA-Z0-9_-]+")))}
                else->(v as String).also{require((k.matches(Regex("place[0-9]+"))&&it.length<=100)||
                    (k.matches(Regex("size[0-9]+"))&&it in listOf("auto","2×2","4×2","4×4")))}
            }
        }
    }
}
private fun restore(c:Context,input:JSONObject){
    val parsed=decodeSettings(input)
    val editors=parsed.map{(group,entries)->
        val prefs=c.getSharedPreferences(group,0)
        val editor=prefs.edit().clear()
        if(group=="alerts")editor.putStringSet("seen",prefs.getStringSet("seen",emptySet()))
        entries.forEach{(k,v)->when(v){
            is Boolean->editor.putBoolean(k,v)
            is Int->editor.putInt(k,v)
            is Long->editor.putLong(k,v)
            is String->editor.putString(k,v)
            is Set<*>->editor.putStringSet(k,v.filterIsInstance<String>().toSet())
            else->error("Tipo inválido")
        }}
        editor
    }
    editors.forEach{it.apply()}
    c.getSharedPreferences("places",0).edit().putString("list",input.getJSONArray("places").toString()).apply()
    WeatherWidget.updateAll(c)
}
@Composable internal fun TransferPanel(s:MeteoState){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var status by remember{mutableStateOf("")}
    var pending by remember{mutableStateOf<JSONObject?>(null)}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)scope.launch{
            status=withContext(Dispatchers.IO){runCatching{
                val data=exportSettings(c)
                decodeSettings(data)
                checkNotNull(c.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(data.toString(2))}
                "Definições exportadas."
            }.getOrDefault("Falha ao exportar definições.")}
        }
    }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            pending=withContext(Dispatchers.IO){runCatching{
                checkNotNull(c.contentResolver.openInputStream(uri)).bufferedReader().use{reader->
                    val data=StringBuilder()
                    val buffer=CharArray(4096)
                    while(true){
                        val n=reader.read(buffer)
                        if(n<0)break
                        require(data.length+n<=1048576)
                        data.append(buffer,0,n)
                    }
                    JSONObject(data.toString()).also{decodeSettings(it)}
                }
            }.getOrNull()}
            status=if(pending==null)"Ficheiro inválido ou incompatível. Definições preservadas." else ""
        }
    }
    Section("Cópia de segurança"){
        Text("Inclui localidades guardadas, coordenadas e preferências. Os widgets usam os identificadores deste dispositivo.")
        OutlinedButton(onClick={save.launch("Birds_Meteo.json")}){Text("Exportar definições")}
        OutlinedButton(onClick={open.launch(arrayOf("application/json","text/plain"))}){Text("Importar definições")}
        if(status.isNotEmpty())Text(status)
    }
    pending?.let{data->AlertDialog(onDismissRequest={pending=null},title={Text("Substituir definições e localidades?")},
        text={Text("A cópia contém ${data.getJSONArray("places").length()} localidades. Atualmente existem ${s.places.size}.")},
        dismissButton={TextButton(onClick={pending=null}){Text("Cancelar")}},
        confirmButton={Button(onClick={
            restore(c,data)
            pending=null
            c.startActivity(Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }){Text("Restaurar")}})}
}
