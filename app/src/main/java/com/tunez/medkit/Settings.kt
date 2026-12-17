package com.tunez.medkit
import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import dagger.hilt.android.AndroidEntryPoint
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*
import java.time.format.DateTimeFormatter

import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.*

@Composable fun Settings(d:Snapshot,navigate:(String)->Unit){
    val vm=viewModel<MainModel>(owner())
    val prefs=d.preferencesRow.single()
    Panel{
        Heading(str(R.string.text_160))
        d.profile.filter{it.archivedAt==null}.forEach{p->key(p.id){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(listOf("●","◆","★")[p.icon.toInt()],color=listOf(Color(0xff39956e),Color(0xff9d79ac),Color(0xffbd834e))[p.color.toInt()])
                Person(p)
            }
            if(d.people().size>1)Confirm(str(R.string.text_161)){profile(p.copy(archivedAt=stamp))}
        }}
        Person(null)
    }
    Panel{
        Heading(str(R.string.text_162))
        d.category.forEach{c->key(c.id){
            Form(c.name){
                val name=Field(str(R.string.text_41),c.name)
                val save:Changes.()->Unit={category(c.copy(name=name),false)}
                save
            }
            Confirm(str(R.string.text_155)){category(c,true)}
        }}
        Form(str(R.string.text_163)){
            val name=Field(str(R.string.text_41))
            val save:Changes.()->Unit={category(Category(name=name,createdAt=stamp),false)}
            save
        }
        Heading(str(R.string.text_164))
        d.storageLocation.forEach{l->key(l.id){
            Form(l.name){
                val name=Field(str(R.string.text_41),l.name)
                val save:Changes.()->Unit={location(l.copy(name=name),false)}
                save
            }
            Confirm(str(R.string.text_155)){location(l,true)}
        }}
        Form(str(R.string.text_165)){
            val name=Field(str(R.string.text_41))
            val save:Changes.()->Unit={location(StorageLocation(name=name,createdAt=stamp),false)}
            save
        }
    }
    Panel{
        Form(str(R.string.text_166)){
            val theme=Pick(str(R.string.text_167),listOf("0" to str(R.string.text_168),"1" to str(R.string.text_169),"2" to str(R.string.text_170)),prefs.theme)
            val repeat=Field(str(R.string.text_171),prefs.repeatMinutes.toString())
            val days=Field(str(R.string.text_172),prefs.warningDays.toString())
            val save:Changes.()->Unit={settings(prefs.copy(theme=theme,repeatMinutes=repeat.toLong(),warningDays=days.toLong()))}
            save
        }
        Link(str(R.string.text_5)){navigate("diagnostics")}
        Link(str(R.string.text_173)){vm.tutorial(true)}
    }
    BackupPanel(vm)
    Panel{
        Heading(str(R.string.text_174))
        Text(str(R.string.text_175))
        Heading(str(R.string.text_176))
        Text(str(R.string.text_177))
    }
}
@Composable fun Person(p:Profile?){
    Form(p?.name?:str(R.string.text_178)){
        val name=Field(str(R.string.text_179),p?.name.orEmpty())
        val color=Pick(str(R.string.text_180),listOf("0" to str(R.string.text_181),"1" to str(R.string.text_182),"2" to str(R.string.text_183)),p?.color)
        val icon=Pick(str(R.string.text_184),listOf("0" to "●","1" to "◆","2" to "★"),p?.icon)
        val save:Changes.()->Unit={profile(Profile(p?.id?:uuid(),name,color,icon,createdAt=p?.createdAt?:stamp))}
        save
    }
}
@Composable fun BackupPanel(vm:MainModel){
    val scope=rememberCoroutineScope()
    var password by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf("")}
    val ok=str(R.string.text_185)
    val failure=str(R.string.text_186)
    val running=str(R.string.text_187)
    fun perform(uri:android.net.Uri?,restore:Boolean){
        val secret=password.toCharArray()
        password=""
        status=running
        scope.launch{
            status=try{
                withContext(Dispatchers.IO){
                    val db=vm.repo.database
                    if(uri==null){
                        db.replace(null)
                        vm.repo.write{initialize(vm.app.getString(R.string.me))}
                    }else transfer(vm.app,db,uri,secret,restore)
                    if(restore){
                        vm.app.getSystemService(android.app.NotificationManager::class.java).cancelAll()
                        Alerts.sync(vm.app,vm.repo,Intent.ACTION_TIMEZONE_CHANGED)
                    }
                }
                if(uri==null)vm.tutorial(true)
                ok
            }catch(_:Exception){failure}
        }
    }
    val create=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){it?.let{perform(it,false)}}
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){it?.let{perform(it,true)}}
    Panel{
        Heading(str(R.string.text_188))
        Text(str(R.string.text_189))
        OutlinedTextField(password,{password=it},label={Text(str(R.string.text_190))},visualTransformation=PasswordVisualTransformation())
        if(status!=running){
            if(password.length>=8){
                Link(str(R.string.text_191)){create.launch("MedKit.mkt")}
                Link(str(R.string.text_192)){confirm="import"}
            }
            Link(str(R.string.text_193)){confirm="wipe"}
        }
        if(status.isNotBlank())Text(status)
    }
    if(confirm.isNotEmpty())AlertDialog(onDismissRequest={confirm=""},
        title={Text(if(confirm=="wipe")str(R.string.text_194) else str(R.string.text_195))},
        confirmButton={Link(str(R.string.text_7)){
            if(confirm=="wipe")perform(null,true) else open.launch(arrayOf("*/*"))
            confirm=""
        }},dismissButton={Link(str(R.string.text_8)){confirm=""}})
}
