package pt.birds.meteo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.text.Normalizer

private data class Entry(val tab:Int,val title:String,val terms:String)
private val groups=listOf(
    "O meu tempo" to listOf(
        Entry(3,"Gerir localidades","gps principal coordenadas posição adicionar remover repor"),
        Entry(7,"Personalizar página inicial","início cartões ordem horas dias"),
        Entry(8,"Temas gráficos","fotografias fundo aleatório rotação manual fixo"),
        Entry(9,"Unidades meteorológicas","vento pressão precipitação distância temperatura celsius fahrenheit AQI")),
    "Preferências" to listOf(
        Entry(11,"Notificações","avisos alertas silêncio chuva limites resumo diário"),
        Entry(12,"Atualização e bateria","energia perfis intervalo rede wifi segundo plano"),
        Entry(13,"Widgets","ecrã android tamanho"),
        Entry(14,"Aspeto e cartões","claro escuro dinâmico detalhes visibilidade")),
    "Dados e suporte" to listOf(
        Entry(15,"Cópia de segurança","exportar importar ficheiro definições restaurar"),
        Entry(10,"Diagnóstico","fontes cache sistema erros ligação"),
        Entry(16,"Sobre a aplicação","versão créditos idioma")))
internal val settingNames=groups.flatMap{it.second}.associate{it.tab to it.title}
private fun normalized(s:String)=Normalizer.normalize(s.lowercase(),Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"")
@Composable internal fun SettingsIndex(scroll:ScrollState,navigate:(Int)->Unit){
    var query by rememberSaveable{mutableStateOf("")}
    val matches=remember(query){
        val words=normalized(query.trim()).split(" ")
        groups.map{(group,entries)->group to entries.filter{e->
            val searchable=normalized(e.title+" "+e.terms)
            words.all{it in searchable}
        }}.filter{it.second.isNotEmpty()}
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Opções",fontSize=28.sp,fontWeight=FontWeight.Bold)
        OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth().testTag("settings-search"),
            singleLine=true,shape=RoundedCornerShape(18.dp),placeholder={Text("Pesquisar definições",color=subtle)},
            colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=bg.copy(.71f),focusedContainerColor=bg),
            trailingIcon={if(query.isNotEmpty())TextButton(onClick={query=""}){Text("Limpar")}})
        if(matches.isEmpty())Text("Nenhuma definição encontrada.")
        for((group,entries) in matches){
            Text(group,fontWeight=FontWeight.SemiBold,fontSize=14.sp,color=accent)
            Glass(Modifier.fillMaxWidth()){
                entries.forEachIndexed{i,e->
                    if(i!=0)HorizontalDivider(color=accent.copy(.16f))
                    Row(Modifier.fillMaxWidth().testTag("setting-${e.tab}").clickable{navigate(e.tab)}
                        .heightIn(min=48.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(e.title,Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.Medium)
                        Text("›",fontSize=22.sp,color=accent)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
@Composable internal fun Fold(label:String,openInitially:Boolean=false,body:@Composable ColumnScope.()->Unit){
    var expanded by rememberSaveable(label){mutableStateOf(openInitially)}
    Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
        Glass(Modifier.fillMaxWidth().clickable{expanded=!expanded}){
            Row(Modifier.fillMaxWidth().heightIn(min=36.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
                Text(label,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,fontSize=15.sp)
                Text(if(expanded)"−" else "+",fontSize=20.sp,color=accent)
            }
        }
        if(expanded)body()
    }
}
@Composable internal fun Choice(label:String,choices:List<String>,selected:Int,select:(Int)->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth().testTag("choice-$label"),shape=RoundedCornerShape(16.dp),
            colors=ButtonDefaults.outlinedButtonColors(containerColor=MaterialTheme.colorScheme.surface.copy(.92f))){
            Text(label,Modifier.weight(1f),fontSize=13.sp)
            Text(choices.getOrNull(selected).orEmpty(),fontWeight=FontWeight.Bold)
            Text("  ▾")
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            choices.forEachIndexed{i,t->DropdownMenuItem(text={Text(t)},onClick={open=false;select(i)})}
        }
    }
}
