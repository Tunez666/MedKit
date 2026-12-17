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


@Composable fun now():ZonedDateTime = viewModel<MainModel>(owner()).time.collectAsState().value
fun String.optional()=ifBlank{null}
fun Long.date(zone:ZoneId)=Instant.ofEpochMilli(this).atZone(zone).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
fun Snapshot.packs(m:Medication)=medicationPackage.filter{it.medicationId==m.id}
fun List<MedicationPackage>.total(time:ZonedDateTime)=filter{it.available(time)}.sumOf{it.remainingQuantity}
@Composable fun Status(label:String,critical:Boolean=false){
    Text((if(critical)"✕ " else "⚠ ")+label,color=if(critical)MaterialTheme.colorScheme.error else
        if(MaterialTheme.colorScheme.background.red<0.5f) Color(0xffffce78) else Color(0xff865000))
}
@Composable fun Dashboard(d:Snapshot,go:(String)->Unit){
    val time=now()
    val meds=d.medication.filter{it.archivedAt==null}
    val packs=meds.flatMap{d.packs(it)}.filter{it.remainingQuantity>0 && it.status!="DISCARDED"}
    val low=meds.filter{d.packs(it).total(time)<=it.lowStockThreshold}
    val urgent=packs.filter{p->p.until(time.zone)?.let{it<=time.plusDays(d.preferencesRow.single().warningDays).toInstant()}!=false ||
        p.openedAt!=null && p.life==null}.sortedBy{it.until(time.zone)}
    val expired=urgent.count{it.expired(time)}
    Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Heading(meds.size.toString()+" · "+str(R.string.text_22))
            Text(str(R.string.text_23)+"  "+packs.size+"     "+str(R.string.text_24)+"  "+low.size)
            Text(str(R.string.text_25)+"  "+(urgent.size-expired)+"     "+str(R.string.text_26)+"  "+expired)
        }
    }
    Panel{
        Heading(str(R.string.text_27))
        val next=d.intakeEvent.filter{it.status=="WAIT"}.minByOrNull{it.scheduledAt!!}
        if(next==null)Text(str(R.string.text_28)) else Event(d,next)
        Link(str(R.string.text_29)){go("1")}
    }
    MedicationForm(d,null){go("med/"+it)}
    ScheduleForm(d,null)
    Link(str(R.string.text_30)){go("3")}
    if(low.isNotEmpty())Heading(str(R.string.text_31))
    low.forEach{Summary(d,it){go("med/"+it.id)}}
    if(urgent.isNotEmpty())Heading(str(R.string.text_32))
    urgent.forEach{p-> Panel{
        Link(meds.single{it.id==p.medicationId}.name){go("med/"+p.medicationId)}
        Expiry(p,time)
    }}
}
@Composable fun Expiry(p:MedicationPackage,time:ZonedDateTime){
    val end=p.until(time.zone)
    if(p.openedAt!=null && p.life==null) Status(str(R.string.text_33))
    if(end==null)Status(str(R.string.text_34))
    else if(p.expired(time))Status(str(R.string.text_35),true)
    else Text(str(R.string.text_36)+" "+end.toEpochMilli().date(time.zone))
}
@Composable fun Summary(d:Snapshot,m:Medication,open:()->Unit){
    val time=now()
    val packs=d.packs(m)
    val total=packs.total(time)
    Panel{
        Link(m.name,open)
        Text(listOfNotNull(m.dosageForm,m.strength).joinToString(" · "))
        Heading(total.display()+" "+m.stockUnit)
        Text(str(R.string.text_23)+" "+packs.count{it.remainingQuantity>0})
        if(total<=m.lowStockThreshold){
            Status(str(R.string.text_24)+" · "+str(R.string.text_37)+" "+m.lowStockThreshold.display())
            Buy(d,m)
        }
        if(packs.any{it.remainingQuantity>0 && it.expired(time)}) Status(str(R.string.text_26),true)
        if(packs.any{it.remainingQuantity>0 && !it.expired(time) && (!it.available(time) || it.expired(time.plusDays(d.preferencesRow.single().warningDays)))}) Status(str(R.string.text_25))
    }
}
@Composable fun Inventory(d:Snapshot,go:(String)->Unit){
    MedicationForm(d,null,go)
    val q=Field(str(R.string.text_38))
    val time=now()
    val all=listOf("" to str(R.string.text_39))
    val sort=Pick(str(R.string.text_40),listOf("n" to str(R.string.text_41),"q" to str(R.string.text_42),"d" to str(R.string.text_43)))
    val cat=Pick(str(R.string.text_44),all+d.category.map{it.id to it.name})
    val loc=Pick(str(R.string.text_45),all+d.storageLocation.map{it.id to it.name})
    val filter=Pick(str(R.string.text_46),all+listOf("o" to str(R.string.text_47),"x" to str(R.string.text_48),"a" to str(R.string.text_49)))
    val meds=d.medication.filter{m->
        (m.archivedAt!=null)==(filter=="a") && listOfNotNull(m.name,m.activeIngredient,m.notes).any{it.contains(q,true)} &&
        (cat.isEmpty() || cat==m.categoryId) &&
        (loc.isEmpty() && filter !in listOf("o","x") || d.packs(m).any{
            (loc.isEmpty() || loc==it.storageLocationId) && when(filter){"o"->it.status=="OPEN";"x"->it.expired(time);else->true}
        })
    }
    if(meds.isEmpty())Text(str(R.string.text_50))
    when(sort){
        "q"->meds.sortedBy{d.packs(it).total(time)}
        "d"->meds.sortedBy{d.packs(it).mapNotNull{p->p.until(time.zone)}.minOrNull()?:Instant.MAX}
        else->meds.sortedBy{it.name.lowercase()}
    }.forEach{m->key(m.id){ Summary(d,m){go(m.id)} }}
}
@Composable fun MedicationForm(d:Snapshot,m:Medication?,go:(String)->Unit){
    val id=rememberSaveable{m?.id?:uuid()}
    Form(if(m==null)str(R.string.text_51) else str(R.string.text_52),true,{if(m==null)go(id)}){
        val name=Field(str(R.string.text_41),m?.name.orEmpty())
        val ingredient=Field(str(R.string.text_53),m?.activeIngredient.orEmpty())
        val maker=Field(str(R.string.text_54),m?.manufacturer.orEmpty())
        val form=Field(str(R.string.text_55),m?.dosageForm.orEmpty())
        val strength=Field(str(R.string.text_56),m?.strength.orEmpty())
        val units=listOf(str(R.string.text_57),str(R.string.text_58),str(R.string.text_59),str(R.string.text_60),str(R.string.text_61),str(R.string.text_62),str(R.string.text_63),str(R.string.text_64))
        val selected=m?.stockUnit?:Pick(str(R.string.text_65),units.map{it to it}+("" to str(R.string.text_66)))
        val unit=if(selected.isBlank())Field(str(R.string.text_67)) else selected
        val category=Pick(str(R.string.text_44),listOf("" to str(R.string.text_68))+d.category.map{it.id to it.name},m?.categoryId)
        val threshold=Field(str(R.string.text_37),m?.lowStockThreshold?.display()?:"0")
        val notes=Field(str(R.string.text_69),m?.notes.orEmpty())
        val apply:Changes.()->Unit={
            medication(Medication(id,name,ingredient.optional(),maker.optional(),form,strength.optional(),unit,
                category.optional(),amount(threshold,true),notes.optional(),m?.gtin,m?.archivedAt,m?.createdAt?:stamp,m?.updatedAt?:stamp))
        }
        apply
    }
}
@Composable fun Detail(d:Snapshot,m:Medication,back:()->Unit){
    val time=now()
    val packs=d.packs(m)
    val active=m.archivedAt==null
    Panel{
        Text(listOfNotNull(m.dosageForm,m.strength,m.activeIngredient,m.manufacturer,d.category.find{it.id==m.categoryId}?.name,m.notes).joinToString(" · "))
        Heading(str(R.string.text_70)+" "+packs.total(time).display()+" "+m.stockUnit)
        Text(str(R.string.text_71)+" "+packs.sumOf{it.remainingQuantity}.display()+" "+m.stockUnit)
        if(active){MedicationForm(d,m){}; Buy(d,m)}
    }
    if(active) PackageForm(d,m)
    packs.forEach{p->key(p.id){Panel{
        Heading(p.remainingQuantity.display()+" / "+p.initialQuantity.display()+" "+m.stockUnit)
        Text(listOfNotNull(p.batchNumber,p.expirationDate,d.storageLocation.find{it.id==p.storageLocationId}?.name,p.notes).joinToString(" · "))
        Text(when(p.status){"OPEN"->str(R.string.text_72);"EMPTY"->str(R.string.text_73);"DISCARDED"->str(R.string.text_74);else->str(R.string.text_75)})
        p.openedAt?.let{Text(it)}
        Expiry(p,time)
        if(active && p.status!="DISCARDED"){
            if(p.status=="SEALED") Form(str(R.string.text_76)){
                val date=Field(str(R.string.text_77),time.toLocalDate().toString()+" "+time.toLocalTime().withSecond(0).withNano(0))
                val life=Field(str(R.string.text_78))
                val unit=Pick(str(R.string.text_79),listOf("HOURS" to str(R.string.text_80),"DAYS" to str(R.string.text_81),"MONTHS" to str(R.string.text_82)))
                val action:Changes.()->Unit={open(p,LocalDateTime.parse(date.replace(' ','T')).atZone(now.zone),life.optional()?.toLong(),unit)}
                action
            }
            Form(str(R.string.text_83)){
                val q=Field(str(R.string.text_84),p.remainingQuantity.display())
                val note=Field(str(R.string.text_85))
                val action:Changes.()->Unit={adjust(p,amount(q,true),false,note)}
                action
            }
            Confirm(str(R.string.text_86)){adjust(p,0,true,"")}
        }
    }}}
    Heading(str(R.string.text_87))
    d.medicationSchedule.filter{it.medicationId==m.id && it.archivedAt==null}.forEach{Plan(d,it)}
    Heading(str(R.string.text_88))
    d.stockMovement.filter{it.medicationId==m.id}.sortedByDescending{it.createdAt}.forEach{
        val reason=when(it.movementType){"ADD"->str(R.string.text_89);"USE"->str(R.string.text_1);"REFILL"->str(R.string.text_90);"UNDO"->str(R.string.text_8);"ADJUST"->str(R.string.text_91);"EXPIRED"->str(R.string.text_92);else->str(R.string.text_93)}
        Text(it.createdAt.date(time.zone)+" · "+reason+" "+it.quantityDelta.display()+" "+it.notes.orEmpty())
    }
    if(active)Confirm(str(R.string.text_94),back){medication(m.copy(archivedAt=stamp))}
}
@Composable fun PackageForm(d:Snapshot,m:Medication){
    Form(str(R.string.text_95),true){
        val q=Field(str(R.string.text_96)+" · "+m.stockUnit)
        val expiry=Field(str(R.string.text_97))
        val batch=Field(str(R.string.text_98))
        val location=Pick(str(R.string.text_45),listOf("" to str(R.string.text_99))+d.storageLocation.map{it.id to it.name})
        val notes=Field(str(R.string.text_69))
        val action:Changes.()->Unit={
            add(MedicationPackage(medicationId=m.id,batchNumber=batch.optional(),initialQuantity=amount(q),remainingQuantity=amount(q),
                expirationDate=expiry,expirationPrecision=if(expiry.length==7)"MONTH" else "DAY",
                storageLocationId=location.optional(),status="SEALED",notes=notes.optional(),createdAt=stamp))
        }
        action
    }
}
