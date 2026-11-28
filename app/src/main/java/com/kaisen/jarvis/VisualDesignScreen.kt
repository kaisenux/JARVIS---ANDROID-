package com.kaisen.jarvis
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt
private data class CanvasItem(val id:String,val type:String,val text:String,val x:Float,val y:Float,val color:Long)
@Composable
fun VisualDesignScreen(modifier:Modifier=Modifier,projectKey:String?=null,projectName:String?=null){
 val context=LocalContext.current
 val prefs=remember(context,projectKey){context.getSharedPreferences("jarvis_canvas_"+(projectKey?:"default"),Context.MODE_PRIVATE)}
 fun load():List<CanvasItem> = runCatching{val a=JSONArray(prefs.getString("canvas","[]")?:"[]");(0 until a.length()).map{i->val o=a.getJSONObject(i);CanvasItem(o.getString("id"),o.getString("type"),o.optString("text"),o.optDouble("x").toFloat(),o.optDouble("y").toFloat(),o.optLong("color",0xFF28334A))}}.getOrDefault(emptyList())
 var elements by remember(prefs){mutableStateOf(load())}
 var selected by remember(prefs){mutableStateOf<String?>(null)}
 var designName by remember(prefs){mutableStateOf(prefs.getString("name","Untitled design")?:"Untitled design")}
 var status by remember{mutableStateOf("Canvas ready")}
 var editText by remember{mutableStateOf("")}
 var showEdit by remember{mutableStateOf(false)}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri:Uri?->if(uri!=null)runCatching{
  val payload=JSONObject().put("format","jarvis-design-v1").put("name",designName).put("elements",JSONArray().also{a->elements.forEach{a.put(JSONObject().put("id",it.id).put("type",it.type).put("text",it.text).put("x",it.x.toDouble()).put("y",it.y.toDouble()).put("color",it.color))}})
  context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(payload.toString(2))}?:error("Could not export design");status="Design exported"
 }.onFailure{status=it.message?:"Export failed"}}
 fun save(next:List<CanvasItem>){val a=JSONArray();next.forEach{a.put(JSONObject().put("id",it.id).put("type",it.type).put("text",it.text).put("x",it.x.toDouble()).put("y",it.y.toDouble()).put("color",it.color))};prefs.edit().putString("canvas",a.toString()).putString("name",designName).apply();elements=next;status="Saved on this device"}
 Column(modifier.fillMaxSize().background(Color(0xFF080A0F)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
  Text("Design Studio",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold)
  Text(projectName?.let{"Visual canvas • $it"}?:"Visual canvas and layout editor",color=Color(0xFF9AA4B5),fontSize=12.sp)
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
   OutlinedTextField(designName,{designName=it},Modifier.weight(1f),singleLine=true,label={Text("Design name")})
   TextButton(onClick={save(elements)}){Text("Save")}
   TextButton(onClick={export.launch((designName.ifBlank{"jarvis-design"})+".json")}){Text("Export")}
  }
  Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Text","Card","Button").forEach{type->OutlinedButton(onClick={
   val item=CanvasItem(UUID.randomUUID().toString(),type.lowercase(),when(type){"Text"->"Your heading";"Button"->"Get started";else->"Content card"},.08f+(elements.size%3)*.08f,.08f+(elements.size%4)*.12f,0xFF28334A);save(elements+item);selected=item.id
  },modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=5.dp)){Text("+ $type",fontSize=11.sp)}}}
  BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Color(0xFFF1F3F8),RoundedCornerShape(14.dp)).padding(8.dp)){
   val canvasConstraints = constraints
  Box(Modifier.fillMaxSize()){
    elements.forEach{item->Box(Modifier.offset{IntOffset((item.x*canvasConstraints.maxWidth).roundToInt(),(item.y*canvasConstraints.maxHeight).roundToInt())}.widthIn(min=74.dp,max=190.dp)
     .background(if(item.type=="text")Color.Transparent else Color(item.color),RoundedCornerShape(10.dp))
     .then(if(selected==item.id)Modifier.background(Color(0x223F70FF),RoundedCornerShape(10.dp))else Modifier)
     .pointerInput(item.id){detectDragGestures(onDragStart={selected=item.id},onDrag={change,drag->change.consume();elements=elements.map{e->if(e.id==item.id)e.copy(x=(e.x+drag.x/canvasConstraints.maxWidth.coerceAtLeast(1)).coerceIn(0f,.78f),y=(e.y+drag.y/canvasConstraints.maxHeight.coerceAtLeast(1)).coerceIn(0f,.88f))else e}},onDragEnd={save(elements)})}
     .padding(horizontal=12.dp,vertical=10.dp)){Text(item.text,color=if(item.type=="text")Color(0xFF101522)else Color.White,fontSize=if(item.type=="text")17.sp else 12.sp,fontWeight=if(item.type=="text"||item.type=="button")FontWeight.Bold else FontWeight.Medium)}}
    if(elements.isEmpty())Text("Add Text, Card or Button to start. Drag elements to position them.",color=Color(0xFF5D6675),modifier=Modifier.align(Alignment.Center),fontSize=13.sp)
   }
  }
  selected?.let{id->val item=elements.firstOrNull{it.id==id};if(item!=null){
   Row(verticalAlignment=Alignment.CenterVertically){Text("Selected: ${item.type}",color=Color.White,fontSize=12.sp,modifier=Modifier.weight(1f));TextButton(onClick={editText=item.text;showEdit=true}){Text("Edit")};TextButton(onClick={save(elements.filterNot{it.id==id});selected=null}){Text("Delete",color=Color(0xFFFF9999))}}
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf(0xFF28334A,0xFF435D8A,0xFF734C86,0xFF267B72,0xFFB56B45).forEach{shade->Box(Modifier.size(28.dp).background(Color(shade),RoundedCornerShape(8.dp)).clickable{save(elements.map{e->if(e.id==id)e.copy(color=shade)else e})})}}
  }}
  Text(status,color=Color(0xFF9AA4B5),fontSize=10.sp)
 }
 if(showEdit)AlertDialog(onDismissRequest={showEdit=false},title={Text("Edit element text")},text={OutlinedTextField(editText,{editText=it},label={Text("Text")})},confirmButton={TextButton(onClick={selected?.let{id->save(elements.map{if(it.id==id)it.copy(text=editText)else it})};showEdit=false}){Text("Save")}},dismissButton={TextButton(onClick={showEdit=false}){Text("Cancel")}})
}