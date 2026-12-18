package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*
import kotlinx.coroutines.*

data class Section(
    val route: String,
    val title: Int,
    val hint: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

val sections =
    listOf(
        Section("family", R.string.family, R.string.family_hint, Icons.Default.Person),
        Section(
            "categories",
            R.string.categories,
            R.string.category_hint,
            Icons.AutoMirrored.Filled.List,
        ),
        Section("places", R.string.locations, R.string.place_hint, Icons.Default.LocationOn),
        Section("theme", R.string.look, R.string.look_hint, Icons.Default.Settings),
        Section(
            "alerts",
            R.string.notifications,
            R.string.alerts_hint,
            Icons.Default.Notifications,
        ),
        Section("diagnostics", R.string.diagnostics, R.string.diagnose_hint, Icons.Default.Build),
        Section("backup", R.string.backup, R.string.backup_hint, Icons.Default.Lock),
        Section("privacy", R.string.privacy, R.string.privacy_hint, Icons.Default.Info),
        Section("about", R.string.about, R.string.about_hint, Icons.Default.Favorite),
    )

@Composable
fun Settings(navigate: (String) -> Unit) {
    sections.chunked(3).forEach { group ->
        Surface(shape = MaterialTheme.shapes.large) {
            Column {
                group.forEachIndexed { i, section ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = Gap.base))
                    ListItem(
                        headlineContent = { Heading(str(section.title)) },
                        supportingContent = { Hint(str(section.hint)) },
                        leadingContent = {
                            Icon(section.icon, null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        },
                        modifier =
                            Modifier.clickable {
                                navigate(
                                    if (section.route == "diagnostics") "diagnostics"
                                    else "settings/" + section.route
                                )
                            },
                    )
                }
            }
        }
    }
}

@Composable
fun EntryMenu(label: String, action: Changes.() -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Default.MoreVert, str(R.string.options))
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(label, color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menu = false
                    confirm = true
                },
            )
        }
    }
    if (confirm) Confirmation(label, true, { confirm = false }, action = action)
}

@Composable
fun SettingsSection(d: Snapshot, section: String, navigate: (String) -> Unit) {
    val vm = viewModel<MainModel>(owner())
    val prefs = d.preferencesRow.single()
    when (section) {
        "family" ->
            Panel {
                d.profile
                    .filter { it.archivedAt == null }
                    .forEach { p ->
                        key(p.id) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    listOf("●", "◆", "★")[p.icon.toInt()],
                                    color =
                                        listOf(
                                            Color(0xff39956e),
                                            Color(0xff9d79ac),
                                            Color(0xffbd834e),
                                        )[p.color.toInt()],
                                )
                                Box(Modifier.weight(1f)) { Person(p) }
                                if (d.people().size > 1)
                                    EntryMenu(str(R.string.archive_profile)) {
                                        profile(p.copy(archivedAt = stamp))
                                    }
                            }
                            HorizontalDivider()
                        }
                    }
                Person(null)
            }
        "categories" ->
            Panel {
                if (d.category.isEmpty())
                    EmptyState(
                        Icons.AutoMirrored.Filled.List,
                        str(R.string.empty_reference),
                        str(R.string.reference_hint),
                    )
                d.category.forEach { c ->
                    key(c.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Form(c.name, modifier = Modifier.weight(1f)) {
                                val name = field(str(R.string.name), c.name, required = true)
                                val save: Changes.() -> Unit = {
                                    category(c.copy(name = name), false)
                                }
                                save
                            }
                            EntryMenu(str(R.string.delete_item)) { category(c, true) }
                        }
                    }
                }
                Form(str(R.string.new_category), primary = true) {
                    val name = field(str(R.string.name), required = true)
                    val save: Changes.() -> Unit = {
                        category(Category(name = name, createdAt = stamp), false)
                    }
                    save
                }
            }
        "places" ->
            Panel {
                if (d.storageLocation.isEmpty())
                    EmptyState(
                        Icons.Default.LocationOn,
                        str(R.string.empty_reference),
                        str(R.string.reference_hint),
                    )
                d.storageLocation.forEach { l ->
                    key(l.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Form(l.name, modifier = Modifier.weight(1f)) {
                                val name = field(str(R.string.name), l.name, required = true)
                                val save: Changes.() -> Unit = {
                                    location(l.copy(name = name), false)
                                }
                                save
                            }
                            EntryMenu(str(R.string.delete_item)) { location(l, true) }
                        }
                    }
                }
                Form(str(R.string.new_location), primary = true) {
                    val name = field(str(R.string.name), required = true)
                    val save: Changes.() -> Unit = {
                        location(StorageLocation(name = name, createdAt = stamp), false)
                    }
                    save
                }
            }
        "theme" ->
            Panel {
                listOf(R.string.system_theme, R.string.light_theme, R.string.dark_theme)
                    .forEachIndexed { i, title ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { vm.run { settings(prefs.copy(theme = i.toString())) } }
                                .padding(Gap.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Gap.md),
                        ) {
                            RadioButton(prefs.theme == i.toString(), null)
                            Text(str(title))
                        }
                    }
            }
        "alerts" ->
            Panel {
                Heading(str(R.string.repeat_interval) + " · " + prefs.repeatMinutes)
                Hint(str(R.string.warning_days) + " · " + prefs.warningDays)
                Form(str(R.string.edit_item), primary = true) {
                    val repeat =
                        field(
                            str(R.string.repeat_interval),
                            prefs.repeatMinutes.toString(),
                            decimal = true,
                        )
                    val days =
                        field(
                            str(R.string.warning_days),
                            prefs.warningDays.toString(),
                            decimal = true,
                        )
                    val save: Changes.() -> Unit = {
                        settings(
                            prefs.copy(repeatMinutes = repeat.toLong(), warningDays = days.toLong())
                        )
                    }
                    save
                }
                Link(str(R.string.diagnostics)) { navigate("diagnostics") }
            }
        "about" ->
            Panel {
                Text(str(R.string.about_info, BuildConfig.VERSION_NAME))
                Link(str(R.string.replay)) { vm.tutorial(true) }
            }
        "privacy" -> Panel { Text(str(R.string.privacy_info)) }
        "backup" -> BackupPanel(vm)
    }
}

@Composable
fun Person(p: Profile?) {
    Form(p?.name ?: str(R.string.new_profile), primary = p == null) {
        val name = field(str(R.string.person_name), p?.name.orEmpty(), required = true)
        val color =
            pick(
                str(R.string.color),
                listOf(
                    "0" to str(R.string.green),
                    "1" to str(R.string.purple),
                    "2" to str(R.string.ocher),
                ),
                p?.color,
            )
        val icon = pick(str(R.string.icon), listOf("0" to "●", "1" to "◆", "2" to "★"), p?.icon)
        val save: Changes.() -> Unit = {
            profile(Profile(p?.id ?: uuid(), name, color, icon, createdAt = p?.createdAt ?: stamp))
        }
        save
    }
}

@Composable
fun BackupPanel(vm: MainModel) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val ok = str(R.string.done)
    val failure = str(R.string.transfer_error)
    val running = str(R.string.working)
    fun perform(uri: android.net.Uri?, restore: Boolean) {
        val secret = password.toCharArray()
        password = ""
        status = running
        scope.launch {
            status =
                try {
                    withContext(Dispatchers.IO) {
                        val db = vm.repo.database
                        if (uri == null) {
                            db.replace(null)
                            vm.app
                                .getSharedPreferences("alarm_health", Context.MODE_PRIVATE)
                                .edit()
                                .clear()
                                .apply()
                            vm.repo.write { initializeDevice(vm.app) }
                        } else transfer(vm.app, db, uri, secret, restore)
                        if (restore) {
                            vm.app
                                .getSystemService(android.app.NotificationManager::class.java)
                                .cancelAll()
                            Alerts.sync(vm.app, vm.repo, Intent.ACTION_TIMEZONE_CHANGED)
                        }
                    }
                    if (uri == null) vm.tutorial(true)
                    ok
                } catch (_: Exception) {
                    failure
                }
        }
    }
    val create =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) {
            if (it != null) perform(it, false) else password = ""
        }
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) perform(it, true) else password = ""
        }
    val busy = status == running
    Panel {
        Hint(str(R.string.backup_hint))
        Button(
            onClick = { confirm = "export" },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(str(R.string.export_file))
        }
        OutlinedButton(
            onClick = { confirm = "import" },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(str(R.string.restore))
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank())
            Text(
                status,
                color =
                    if (status == failure) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
            )
    }
    Panel {
        Text(
            str(R.string.danger),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(onClick = { confirm = "wipe" }, enabled = !busy) {
            Text(str(R.string.wipe), color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirm.isNotEmpty()) {
        val wipe = confirm == "wipe"
        val restore = confirm == "import"
        val cancel = {
            password = ""
            confirm = ""
        }
        AlertDialog(
            onDismissRequest = cancel,
            title = {
                Heading(
                    str(
                        if (wipe) R.string.wipe_warning
                        else if (restore) R.string.restore else R.string.export_file
                    )
                )
            },
            text = {
                if (!wipe)
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (restore)
                            Text(
                                str(R.string.restore_warning),
                                color = MaterialTheme.colorScheme.error,
                            )
                        OutlinedTextField(
                            password,
                            { password = it },
                            label = { Text(str(R.string.password)) },
                            singleLine = true,
                            keyboardOptions =
                                androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType =
                                        androidx.compose.ui.text.input.KeyboardType.Password
                                ),
                            visualTransformation = PasswordVisualTransformation(),
                            isError = password.isNotEmpty() && password.length < 8,
                            supportingText = { Text(str(R.string.password_info)) },
                        )
                    }
            },
            confirmButton = {
                TextButton(
                    enabled = wipe || password.length >= 8,
                    onClick = {
                        confirm = ""
                        when {
                            wipe -> perform(null, true)
                            restore -> open.launch(arrayOf("*/*"))
                            else -> create.launch("MedKit.mkt")
                        }
                    },
                ) {
                    Text(
                        str(if (wipe) R.string.wipe else R.string.confirm),
                        color =
                            if (wipe) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                    )
                }
            },
            dismissButton = { Link(str(R.string.cancel), click = cancel) },
        )
    }
}
