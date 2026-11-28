package com.kaisen.jarvis
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
@Composable
fun DeveloperStudioCard(){
 val context=LocalContext.current
 val prefs=remember(context){context.getSharedPreferences("jarvis_dev_studio",Context.MODE_PRIVATE)}
 var treeUri by remember{mutableStateOf(prefs.getString("source_tree",null))}
 var files by remember{mutableStateOf(emptyList<WorkspaceDocument>())}
 var selected by remember{mutableStateOf<WorkspaceDocument?>(null)}
 var original by remember{mutableStateOf("")}
 var proposal by remember{mutableStateOf("")}
 var status by remember{mutableStateOf("Choose a source folder to inspect project files.")}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri:Uri?->if(uri!=null)runCatching{
  context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
  treeUri=uri.toString();prefs.edit().putString("source_tree",treeUri).apply()
  files=WorkspaceStorage.list(context,uri).filter{!it.isDirectory&&it.name.substringAfterLast('.', "").lowercase() in setOf("kt","kts","java","xml","json","md","gradle","properties")}
  selected=null;original="";proposal="";status="Source folder connected • \${files.size} supported files"
 }.onFailure{status=it.message?:"Could not open source folder"}}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri:Uri?->if(uri!=null)runCatching{
  val patch="JARVIS CHANGE PROPOSAL\nFile: \${selected?.relativePath}\n\n--- ORIGINAL\n$original\n\n+++ PROPOSED\n$proposal\n"
  context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(patch)}?:error("Export failed")
  status="Proposal exported. Original source was not changed."
 }.onFailure{status=it.message?:"Export failed"}}
 Column(Modifier.fillMaxWidth().background(Color(0xFF121722),RoundedCornerShape(16.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text("Developer Studio",color=Color.White,fontSize=17.sp)
  Text("Inspect source files and prepare a change proposal. Applying changes is locked until trusted owner authentication and a reviewed update pipeline exist.",color=Color(0xFF9AA4B5),fontSize=11.sp,lineHeight=16.sp)
  OutlinedButton(onClick={picker.launch(null)},modifier=Modifier.fillMaxWidth()){Text(if(treeUri==null)"Choose source folder" else "Change source folder")}
  if(files.isNotEmpty()){
   Text("SOURCE FILES (\${files.size})",color=Color(0xFF9AA4B5),fontSize=10.sp)
   LazyColumn(Modifier.fillMaxWidth().heightIn(max=140.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
    items(files.take(250),key={it.relativePath}){file->
     Text(file.relativePath,color=if(selected?.uri==file.uri)Color(0xFF91A7FF)else Color.White,fontSize=11.sp,
      modifier=Modifier.fillMaxWidth().background(Color(0xFF1A2230),RoundedCornerShape(7.dp)).clickable{
       runCatching{require(file.relativePath.length<=240);val content=WorkspaceStorage.read(context,file.uri);require(content.length<=256_000){"File exceeds the 256 KB preview limit"};selected=file;original=content;proposal=content;status="Loaded \${file.relativePath}"}
        .onFailure{status=it.message?:"Could not read file"}
      }.padding(9.dp))
    }
   }
  }
  selected?.let{file->
   Text("PROPOSED CONTENT • \${file.relativePath}",color=Color(0xFF9AA4B5),fontSize=10.sp)
   OutlinedTextField(proposal,{if(it.length<=256_000)proposal=it},Modifier.fillMaxWidth().heightIn(min=130.dp,max=240.dp),minLines=5)
   Text("Change size: \${kotlin.math.abs(proposal.length-original.length)} characters difference",color=Color(0xFF9AA4B5),fontSize=10.sp)
   OutlinedButton(onClick={export.launch(file.name+".proposal.txt")},enabled=proposal!=original,modifier=Modifier.fillMaxWidth()){Text("Export change proposal")}
   Text("Apply to source: locked • Authentication is not configured",color=Color(0xFFFFC27A),fontSize=10.sp)
  }
  Text(status,color=Color(0xFF9AA4B5),fontSize=10.sp)
 }
}