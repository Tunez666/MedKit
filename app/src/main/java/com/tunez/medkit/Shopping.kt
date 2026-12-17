package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.stringResource as str
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*

@Composable
fun Buy(d: Snapshot, m: Medication) {
    if (d.shoppingItem.any { it.medicationId == m.id && !it.purchased }) Text(str(R.string.listed))
    else Confirm(str(R.string.buy)) { suggest(m) }
}

@Composable
fun Shopping(d: Snapshot, go: (String) -> Unit) {
    val vm = viewModel<MainModel>(owner())
    ItemForm(d, null)
    if (d.shoppingItem.isEmpty()) Text(str(R.string.empty_list))
    d.shoppingItem
        .sortedBy { it.purchased }
        .forEach { i ->
            key(i.id) {
                Panel {
                    Heading(i.name)
                    Text(listOfNotNull(i.quantity, i.unit, i.notes).joinToString(" · "))
                    Action(if (i.purchased) str(R.string.reopen) else str(R.string.purchased)) {
                        vm.run { shopping(i.copy(purchased = !i.purchased)) }
                    }
                    if (i.purchased)
                        d.medication
                            .find { it.id == i.medicationId && it.archivedAt == null }
                            ?.let { PackageForm(d, it) }
                    ItemForm(d, i)
                    Confirm(str(R.string.delete_item)) { shopping(i, true) }
                }
            }
        }
    if (d.shoppingItem.any { it.purchased })
        Confirm(str(R.string.clear_done)) {
            state.shoppingItem.filter { it.purchased }.forEach { shopping(it, true) }
        }
}

@Composable
fun ItemForm(d: Snapshot, i: ShoppingItem?) {
    Form(if (i == null) str(R.string.add_item) else str(R.string.edit_item), i == null) {
        val med =
            pick(
                str(R.string.drug),
                listOf("" to str(R.string.arbitrary)) + d.drugs(),
                i?.medicationId,
            )
        val name =
            if (med == "") field(str(R.string.name), i?.name.orEmpty())
            else d.medication.single { it.id == med }.name
        val qty = field(str(R.string.quantity), i?.quantity.orEmpty())
        val unit = field(str(R.string.unit), i?.unit.orEmpty())
        val note = field(str(R.string.comment), i?.notes.orEmpty())
        val action: Changes.() -> Unit = {
            qty.optional()?.let { amount(it) }
            shopping(
                ShoppingItem(
                    i?.id ?: uuid(),
                    med.optional(),
                    name,
                    qty.optional(),
                    unit.optional(),
                    note.optional(),
                    i?.purchased ?: false,
                    i?.createdAt ?: stamp,
                    stamp,
                )
            )
        }
        action
    }
}
