package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

@Composable
fun Settings(d: Snapshot, navigate: (String) -> Unit) {
    val vm = viewModel<MainModel>(owner())
    val prefs = d.preferencesRow.single()
    Panel {
        Heading(str(R.string.family))
        d.profile
            .filter { it.archivedAt == null }
            .forEach { p ->
                key(p.id) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            listOf("●", "◆", "★")[p.icon.toInt()],
                            color =
                                listOf(Color(0xff39956e), Color(0xff9d79ac), Color(0xffbd834e))[
                                    p.color.toInt()],
                        )
                        Person(p)
                    }
                    if (d.people().size > 1)
                        Confirm(str(R.string.archive_profile)) {
                            profile(p.copy(archivedAt = stamp))
                        }
                }
            }
        Person(null)
    }
    Panel {
        Heading(str(R.string.categories))
        d.category.forEach { c ->
            key(c.id) {
                Form(c.name) {
                    val name = Field(str(R.string.name), c.name)
                    val save: Changes.() -> Unit = { category(c.copy(name = name), false) }
                    save
                }
                Confirm(str(R.string.delete_item)) { category(c, true) }
            }
        }
        Form(str(R.string.new_category)) {
            val name = Field(str(R.string.name))
            val save: Changes.() -> Unit = {
                category(Category(name = name, createdAt = stamp), false)
            }
            save
        }
        Heading(str(R.string.locations))
        d.storageLocation.forEach { l ->
            key(l.id) {
                Form(l.name) {
                    val name = Field(str(R.string.name), l.name)
                    val save: Changes.() -> Unit = { location(l.copy(name = name), false) }
                    save
                }
                Confirm(str(R.string.delete_item)) { location(l, true) }
            }
        }
        Form(str(R.string.new_location)) {
            val name = Field(str(R.string.name))
            val save: Changes.() -> Unit = {
                location(StorageLocation(name = name, createdAt = stamp), false)
            }
            save
        }
    }
    Panel {
        Form(str(R.string.appearance)) {
            val theme =
                Pick(
                    str(R.string.theme),
                    listOf(
                        "0" to str(R.string.system_theme),
                        "1" to str(R.string.light_theme),
                        "2" to str(R.string.dark_theme),
                    ),
                    prefs.theme,
                )
            val repeat = Field(str(R.string.repeat_interval), prefs.repeatMinutes.toString())
            val days = Field(str(R.string.warning_days), prefs.warningDays.toString())
            val save: Changes.() -> Unit = {
                settings(
                    prefs.copy(
                        theme = theme,
                        repeatMinutes = repeat.toLong(),
                        warningDays = days.toLong(),
                    )
                )
            }
            save
        }
        Link(str(R.string.diagnostics)) { navigate("diagnostics") }
        Link(str(R.string.replay)) { vm.tutorial(true) }
    }
    BackupPanel(vm)
    Panel {
        Heading(str(R.string.about))
        Text(str(R.string.about_info))
        Heading(str(R.string.privacy))
        Text(str(R.string.privacy_info))
    }
}

@Composable
fun Person(p: Profile?) {
    Form(p?.name ?: str(R.string.new_profile)) {
        val name = Field(str(R.string.person_name), p?.name.orEmpty())
        val color =
            Pick(
                str(R.string.color),
                listOf(
                    "0" to str(R.string.green),
                    "1" to str(R.string.purple),
                    "2" to str(R.string.ocher),
                ),
                p?.color,
            )
        val icon = Pick(str(R.string.icon), listOf("0" to "●", "1" to "◆", "2" to "★"), p?.icon)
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
                            vm.repo.write { initialize(vm.app.getString(R.string.me)) }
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
            it?.let { perform(it, false) }
        }
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            it?.let { perform(it, true) }
        }
    Panel {
        Heading(str(R.string.backup))
        Text(str(R.string.password_info))
        OutlinedTextField(
            password,
            { password = it },
            label = { Text(str(R.string.password)) },
            visualTransformation = PasswordVisualTransformation(),
        )
        if (status != running) {
            if (password.length >= 8) {
                Link(str(R.string.export_file)) { create.launch("MedKit.mkt") }
                Link(str(R.string.restore)) { confirm = "import" }
            }
            Link(str(R.string.wipe)) { confirm = "wipe" }
        }
        if (status.isNotBlank()) Text(status)
    }
    if (confirm.isNotEmpty())
        AlertDialog(
            onDismissRequest = { confirm = "" },
            title = {
                Text(
                    if (confirm == "wipe") str(R.string.wipe_warning)
                    else str(R.string.restore_warning)
                )
            },
            confirmButton = {
                Link(str(R.string.confirm)) {
                    if (confirm == "wipe") perform(null, true) else open.launch(arrayOf("*/*"))
                    confirm = ""
                }
            },
            dismissButton = { Link(str(R.string.cancel)) { confirm = "" } },
        )
}
