package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*

@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) =
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

@Composable
fun Panel(modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(Gap.base),
            verticalArrangement = Arrangement.spacedBy(Gap.sm),
            content = body,
        )
    }
}

@Composable
fun Link(label: String, modifier: Modifier = Modifier, click: () -> Unit) {
    TextButton(onClick = click, modifier = modifier) { Text(label) }
}

@Composable
fun Action(label: String, modifier: Modifier = Modifier, click: () -> Unit) {
    Button(
        onClick = click,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(label)
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(Gap.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Gap.sm),
    ) {
        Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(icon, null, Modifier.padding(Gap.base).size(Gap.xl))
        }
        Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Text(
            description,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        action?.invoke()
    }
}

@Composable
fun Status(label: String, modifier: Modifier = Modifier, critical: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(
        modifier,
        shape = capsule(),
        color = if (critical) c.errorContainer else c.tertiaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = Gap.md, vertical = Gap.sm),
            horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, null, Modifier.size(Gap.base))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable private fun capsule() = MaterialTheme.shapes.small

enum class InputFormat {
    Text,
    Integer,
}

internal val LocalErrors = compositionLocalOf<MutableMap<Any, Int>?> { null }
internal val LocalAttempted = compositionLocalOf { false }

@Composable
fun field(
    label: String,
    initial: String = "",
    modifier: Modifier = Modifier,
    required: Boolean = false,
    decimal: Boolean = false,
    format: InputFormat = InputFormat.Text,
): String {
    var value by rememberSaveable { mutableStateOf(initial) }
    var edited by rememberSaveable { mutableStateOf(false) }
    val input = value.trim()
    val error =
        when {
            input.isEmpty() -> if (required) R.string.required_field else null
            decimal && runCatching { amount(input, !required) }.isFailure -> R.string.decimal_hint
            format == InputFormat.Integer && input.toIntOrNull() == null -> R.string.integer_hint
            else -> null
        }
    val errors = LocalErrors.current
    val token = remember { Any() }
    DisposableEffect(error, errors) {
        if (error != null) errors?.put(token, error)
        onDispose { errors?.remove(token) }
    }
    val invalid = (edited || LocalAttempted.current) && error != null
    OutlinedTextField(
        value,
        {
            edited = true
            value = it
        },
        modifier.fillMaxWidth(),
        label = { Text(label + if (required) " *" else "") },
        shape = MaterialTheme.shapes.small,
        singleLine = label != str(R.string.notes) && label != str(R.string.instruction),
        keyboardOptions =
            KeyboardOptions(
                keyboardType =
                    when {
                        decimal -> KeyboardType.Decimal
                        format == InputFormat.Integer -> KeyboardType.Number
                        else -> KeyboardType.Text
                    }
            ),
        isError = invalid,
        supportingText =
            if (invalid) {
                { Text(str(error!!)) }
            } else null,
    )
    return input
}

@Composable
fun pick(
    label: String,
    items: List<Pair<String, String>>,
    initial: String? = null,
    modifier: Modifier = Modifier,
): String {
    var id by rememberSaveable { mutableStateOf(initial ?: items.firstOrNull()?.first.orEmpty()) }
    ChoiceMenu(label, items, id, modifier) { id = it }
    return items.firstOrNull { it.first == id }?.first ?: items.firstOrNull()?.first.orEmpty()
}

@Composable
internal fun ChoiceMenu(
    label: String,
    items: List<Pair<String, String>>,
    id: String,
    modifier: Modifier,
    onSelect: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    val selected = items.find { it.first == id } ?: items.firstOrNull()
    Box(modifier.fillMaxWidth()) {
        Surface(
            onClick = { visible = true },
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(Gap.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Hint(label)
                    Heading(selected?.second.orEmpty())
                }
                Icon(Icons.Default.ArrowDropDown, null)
            }
        }
        DropdownMenu(visible, { visible = false }) {
            items.forEach { (key, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(key)
                        visible = false
                    },
                )
            }
        }
    }

}

@Composable
fun toggle(label: String, initial: Boolean, modifier: Modifier = Modifier): Boolean {
    var checked by rememberSaveable { mutableStateOf(initial) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, { checked = it })
    }
    return checked
}

@Composable
fun Confirm(
    title: String,
    after: () -> Unit = {},
    danger: Boolean = false,
    action: Changes.() -> Unit,
) {
    var show by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { show = true }) {
        Text(
            title,
            color =
                if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
    if (show) Confirmation(title, danger, { show = false }, after, action)
}

@Composable
fun Confirmation(
    title: String,
    danger: Boolean,
    close: () -> Unit,
    after: () -> Unit = {},
    action: Changes.() -> Unit,
) {
    val vm = viewModel<MainModel>(owner())
    var saving by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) close() },
        title = { Heading(title) },
        text = { Text(str(R.string.confirm_action)) },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    if (!saving) {
                        saving = true
                        vm.run(
                            {
                                close()
                                after()
                            },
                            { saving = false },
                            action,
                        )
                    }
                },
            ) {
                Text(
                    str(R.string.confirm),
                    color =
                        if (danger) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = close) { Text(str(R.string.cancel)) }
        },
    )
}

val LocalRouter =
    staticCompositionLocalOf<androidx.navigation.NavHostController> { error("Missing router") }
val LocalEditor = compositionLocalOf { false }

@Composable
fun validation(error: Int?) {
    val errors = LocalErrors.current
    val token = remember { Any() }
    DisposableEffect(error, errors) {
        if (error != null) errors?.put(token, error)
        onDispose { errors?.remove(token) }
    }
    if (error != null && LocalAttempted.current)
        Text(str(error), color = MaterialTheme.colorScheme.error)
}

private class Submission {
    lateinit var action: Changes.() -> Unit
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Form(
    title: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    after: () -> Unit = {},
    destination: String? = null,
    saveLabel: Int = R.string.save,
    body: @Composable () -> (Changes.() -> Unit),
) {
    val vm = viewModel<MainModel>(owner())
    val router = LocalRouter.current
    val full = destination != null
    var show by rememberSaveable { mutableStateOf(false) }
    if (!full || !LocalEditor.current) {
        val launch: () -> Unit = {
            if (destination != null)
                router.navigate("editor/" + destination) { launchSingleTop = true }
            else show = true
        }
        if (primary) Action(title, modifier, launch) else Link(title, modifier, launch)
        if (!show) return
    }
    val errors = remember { mutableStateMapOf<Any, Int>() }
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val dismiss: () -> Unit = { if (full) router.popBackStack() else show = false }
    val close: () -> Unit = { if (!saving) dismiss() }
    BackHandler(enabled = saving) {}
    val editor: @Composable () -> Unit = {
        Column(
            Modifier.widthIn(max = 760.dp)
                .fillMaxWidth()
                .then(if (full) Modifier.fillMaxHeight() else Modifier.imePadding())
                .padding(horizontal = Gap.base)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (full)
                    IconButton(enabled = !saving, onClick = close) {
                        Icon(Icons.Default.Close, str(R.string.cancel))
                    }
                Heading(title, Modifier.weight(1f).padding(vertical = Gap.md))
            }
            HorizontalDivider()
            val command = remember { Submission() }
            Column(
                Modifier.weight(1f, fill = full)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = Gap.base),
                verticalArrangement = Arrangement.spacedBy(Gap.md),
            ) {
                CompositionLocalProvider(
                    LocalErrors provides errors,
                    LocalAttempted provides failed,
                ) {
                    val action = body()
                    SideEffect { command.action = action }
                }
            }
            if (failed)
                Text(
                    str(errors.values.firstOrNull() ?: R.string.invalid),
                    color = MaterialTheme.colorScheme.error,
                )
            Row(
                Modifier.fillMaxWidth().padding(vertical = Gap.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            ) {
                if (!full)
                    TextButton(onClick = close, enabled = !saving) { Text(str(R.string.cancel)) }
                Button(
                    onClick = {
                        if (errors.isNotEmpty()) {
                            failed = true
                        } else if (!saving) {
                            saving = true
                            vm.run(
                                {
                                    dismiss()
                                    after()
                                },
                                {
                                    failed = true
                                    saving = false
                                },
                                command.action,
                            )
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(str(if (saving) R.string.working else saveLabel))
                }
            }
        }
    }
    // The Activity Scaffold owns system bars and IME padding. Keep the footer
    // outside the weighted scroll region and do not consume those insets twice.
    if (full) editor()
    else
        ModalBottomSheet(
            onDismissRequest = close,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            editor()
        }
}
