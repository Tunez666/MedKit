package com.tunez.medkit.domain
import com.tunez.medkit.data.*
import java.time.*
import java.time.temporal.ChronoUnit

fun amount(text:String,zero:Boolean=false):Long =
    text.trim().replace(',','.').also { require(it.matches(Regex("[0-9]{1,9}([.][0-9]{1,3})?"))) }
        .toBigDecimal().movePointRight(3).longValueExact().also { require(zero || it>0) }
fun Long.display()=toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString().replace('.',',')

fun MedicationPackage.until(zone:ZoneId):Instant? {
    val factory=expirationDate?.let {
        (if(expirationPrecision=="MONTH") YearMonth.parse(it).atEndOfMonth() else LocalDate.parse(it))
            .plusDays(1).atStartOfDay(zone).toInstant()
    }
    val opened=if(openedAt!=null && life!=null) ZonedDateTime.parse(openedAt)
        .plus(life,ChronoUnit.valueOf(requireNotNull(lifeUnit))).toInstant() else null
    return listOfNotNull(factory,opened).minOrNull()
}
fun MedicationPackage.expired(now:ZonedDateTime)=until(now.zone)?.let { it<=now.toInstant() }==true
fun MedicationPackage.available(now:ZonedDateTime)=status in listOf("SEALED","OPEN") &&
    !expired(now) && !(openedAt!=null && life==null) && expirationDate!=null

fun allocate(packs:List<MedicationPackage>,now:ZonedDateTime,quantity:Long):Map<MedicationPackage,Long>{
    require(quantity>0)
    var left=quantity
    val result=linkedMapOf<MedicationPackage,Long>()
    for(pack in packs.filter{it.available(now)}.sortedBy{it.until(now.zone)}){
        val portion=minOf(left,pack.remainingQuantity)
        if(portion>0) result[pack]=portion
        left-=portion
        if(left==0L) return result
    }
    return emptyMap()
}

fun MedicationSchedule.matches(date:LocalDate):Boolean {
    val start=LocalDate.parse(startDate)
    if(!active || archivedAt!=null || date<start || (endDate!=null && date>LocalDate.parse(endDate))) return false
    return when(recurrenceType){
        "DAILY" -> true
        "WEEK" -> date.dayOfWeek.value.toString() in configuration.split(",")
        "INTERVAL" -> ChronoUnit.DAYS.between(start,date)%configuration.toLong()==0L
        else -> false
    }
}
