package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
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
fun Shopping(d: Snapshot) {
    val vm = viewModel<MainModel>(owner())
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Gap.base),
        verticalArrangement = Arrangement.spacedBy(Gap.md),
    ) {
        item { PageTitle(str(R.string.purchases)) }
        item { ItemForm(d, null) }
        if (d.shoppingItem.isEmpty())
            item {
                EmptyState(
                    Icons.Default.ShoppingCart,
                    str(R.string.empty_list),
                    str(R.string.shopping_hint),
                )
            }
        listOf(false, true).forEach { done ->
            val group = d.shoppingItem.filter { it.purchased == done }
            if (group.isNotEmpty())
                item {
                    Heading(
                        str(if (done) R.string.purchased else R.string.needed) + " · " + group.size
                    )
                }
            items(group, key = { it.id }) { i ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(done, { vm.run { shopping(i.copy(purchased = !done)) } })
                        Column(Modifier.weight(1f)) {
                            Heading(i.name)
                            val meta =
                                listOfNotNull(i.quantity, i.unit, i.notes).joinToString(" · ")
                            if (meta.isNotBlank()) Hint(meta)
                        }
                    }
                    if (done)
                        d.medication
                            .find { it.id == i.medicationId && it.archivedAt == null }
                            ?.let { PackageForm(d, it) }
                    HorizontalDivider()
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        ItemForm(d, i)
                        Confirm(str(R.string.delete_item), danger = true) { shopping(i, true) }
                    }
                }
            }
        }
        if (d.shoppingItem.any { it.purchased })
            item {
                Confirm(str(R.string.clear_done), danger = true) {
                    state.shoppingItem.filter { it.purchased }.forEach { shopping(it, true) }
                }
            }
    }
}

@Composable
fun ItemForm(d: Snapshot, i: ShoppingItem?) {
    Form(if (i == null) str(R.string.add_item) else str(R.string.edit_item), primary = i == null) {
        val med =
            pick(
                str(R.string.drug),
                listOf("" to str(R.string.arbitrary)) + d.drugs(),
                i?.medicationId,
            )
        val name =
            if (med == "") field(str(R.string.name), i?.name.orEmpty(), required = true)
            else d.medication.single { it.id == med }.name
        val qty = field(str(R.string.quantity), i?.quantity.orEmpty(), decimal = true)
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
