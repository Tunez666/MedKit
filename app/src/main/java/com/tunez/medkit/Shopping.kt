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


@Composable fun Buy(d:Snapshot,m:Medication){
    if(d.shoppingItem.any{it.medicationId==m.id && !it.purchased})Text(str(R.string.text_150))
    else Confirm(str(R.string.text_151)){suggest(m)}
}
@Composable fun Shopping(d:Snapshot,go:(String)->Unit){
    val vm=viewModel<MainModel>(owner())
    ItemForm(d,null)
    if(d.shoppingItem.isEmpty())Text(str(R.string.text_152))
    d.shoppingItem.sortedBy{it.purchased}.forEach{i-> key(i.id){
        Panel{
            Heading(i.name)
            Text(listOfNotNull(i.quantity,i.unit,i.notes).joinToString(" · "))
            Action(if(i.purchased)str(R.string.text_153) else str(R.string.text_154)){vm.run{shopping(i.copy(purchased=!i.purchased))}}
            if(i.purchased)d.medication.find{it.id==i.medicationId && it.archivedAt==null}?.let{PackageForm(d,it)}
            ItemForm(d,i)
            Confirm(str(R.string.text_155)){shopping(i,true)}
        }
    }}
    if(d.shoppingItem.any{it.purchased})Confirm(str(R.string.text_156)){
        state.shoppingItem.filter{it.purchased}.forEach{shopping(it,true)}
    }
}
@Composable fun ItemForm(d:Snapshot,i:ShoppingItem?){
    Form(if(i==null)str(R.string.text_157) else str(R.string.text_158),i==null){
        val med=Pick(str(R.string.text_112),listOf("" to str(R.string.text_159))+d.drugs(),i?.medicationId)
        val name=if(med=="")Field(str(R.string.text_41),i?.name.orEmpty()) else d.medication.single{it.id==med}.name
        val qty=Field(str(R.string.text_96),i?.quantity.orEmpty())
        val unit=Field(str(R.string.text_65),i?.unit.orEmpty())
        val note=Field(str(R.string.text_85),i?.notes.orEmpty())
        val action:Changes.()->Unit={
            qty.optional()?.let{amount(it)}
            shopping(ShoppingItem(i?.id?:uuid(),med.optional(),name,qty.optional(),unit.optional(),note.optional(),
                i?.purchased?:false,i?.createdAt?:stamp,stamp))
        }
        action
    }
}
