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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import dagger.hilt.android.AndroidEntryPoint
import java.time.*

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Root(viewModel()) }
    }
}

@Composable
fun Root(vm: MainModel) {
    val intro by vm.intro.collectAsState()
    val db by vm.data.collectAsState()
    val toast = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { toast.showSnackbar(vm.app.getString(it)) } }
    MedTheme(
        when (db?.preferencesRow?.firstOrNull()?.theme) {
            "1" -> false
            "2" -> true
            else -> isSystemInDarkTheme()
        }
    ) {
        val tabs =
            listOf(
                str(R.string.inventory),
                str(R.string.intake),
                str(R.string.home),
                str(R.string.purchases),
                str(R.string.more),
            )
        val icons =
            listOf(
                Icons.Default.Favorite,
                Icons.Default.DateRange,
                Icons.Default.Home,
                Icons.Default.ShoppingCart,
                Icons.Default.MoreVert,
            )
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        Scaffold(
            snackbarHost = { SnackbarHost(toast) },
            bottomBar = {
                if (intro == false && route?.toIntOrNull() != null)
                    NavigationBar {
                        tabs.forEachIndexed { i, title ->
                            NavigationBarItem(
                                selected = route == i.toString(),
                                onClick = {
                                    nav.navigate(i.toString()) {
                                        popUpTo("2") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icons[i], null) },
                                label = { Text(title) },
                            )
                        }
                    }
            },
        ) { pad ->
            Box(
                Modifier.padding(pad).fillMaxSize().imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val data = db
                when {
                    intro == null || data == null -> CircularProgressIndicator()
                    intro == true -> Tutorial(vm)
                    else ->
                        NavHost(
                            nav,
                            startDestination = "2",
                            modifier = Modifier.widthIn(max = 760.dp),
                        ) {
                            for (i in tabs.indices) composable(i.toString()) {
                                Page(tabs[i]) {
                                    when (i) {
                                        0 -> Inventory(data) { nav.navigate("med/" + it) }
                                        1 -> Agenda(data)
                                        2 ->
                                            Dashboard(data) {
                                                nav.navigate(it) { launchSingleTop = true }
                                            }
                                        3 -> Shopping(data) { nav.navigate("med/" + it) }
                                        else -> Settings(data) { nav.navigate(it) }
                                    }
                                }
                            }
                            composable("med/{id}") { back ->
                                data.medication
                                    .find { it.id == back.arguments?.getString("id") }
                                    ?.let { m ->
                                        Page(m.name, { nav.popBackStack() }) {
                                            Detail(data, m) { nav.popBackStack() }
                                        }
                                    }
                            }
                            composable("diagnostics") {
                                Page(str(R.string.diagnostics), { nav.popBackStack() }) {
                                    Diagnostics(data)
                                }
                            }
                        }
                }
            }
        }
    }
}

@Composable
fun Page(title: String, back: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (back != null) TextButton(onClick = back) { Text(str(R.string.go_back)) }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        body()
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun Panel(body: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = body,
        )
    }
}

@Composable fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
fun Link(label: String, click: () -> Unit) {
    TextButton(onClick = click) { Text(label) }
}

@Composable
fun Action(label: String, click: () -> Unit) {
    Button(onClick = click) { Text(label) }
}

@Composable
fun Field(label: String, initial: String = ""): String {
    var value by rememberSaveable { mutableStateOf(initial) }
    OutlinedTextField(
        value,
        { value = it },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
    )
    return value.trim()
}

@Composable
fun Pick(label: String, items: List<Pair<String, String>>, initial: String? = null): String {
    var id by rememberSaveable { mutableStateOf(initial ?: items.firstOrNull()?.first.orEmpty()) }
    var visible by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { visible = true }) {
            Text(label + "  ·  " + items.find { it.first == id }?.second.orEmpty() + " ▾")
        }
        DropdownMenu(visible, { visible = false }) {
            items.forEach { (key, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        id = key
                        visible = false
                    },
                )
            }
        }
    }
    return id
}

@Composable
fun Toggle(label: String, initial: Boolean): Boolean {
    var checked by rememberSaveable { mutableStateOf(initial) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, { checked = it })
        Text(label)
    }
    return checked
}

@Composable
fun Form(
    title: String,
    primary: Boolean = false,
    after: () -> Unit = {},
    body: @Composable () -> (Changes.() -> Unit),
) {
    val vm: MainModel = viewModel(owner())
    var show by rememberSaveable { mutableStateOf(false) }
    val close = { show = false }
    if (primary) Action(title) { show = true } else Link(title) { show = true }
    if (show)
        Dialog(close) {
            Surface(shape = MaterialTheme.shapes.medium) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Heading(title)
                    var failed by remember { mutableStateOf(false) }
                    var saving by remember { mutableStateOf(false) }
                    val save = body()
                    if (failed) Status(str(R.string.invalid), true)
                    Action(str(R.string.confirm)) {
                        if (!saving) {
                            saving = true
                            vm.run(
                                {
                                    close()
                                    after()
                                },
                                {
                                    failed = true
                                    saving = false
                                },
                                save,
                            )
                        }
                    }
                    Link(str(R.string.cancel), close)
                }
            }
        }
}

@Composable fun owner() = LocalContext.current as MainActivity

@Composable
fun Confirm(title: String, after: () -> Unit = {}, action: Changes.() -> Unit) {
    Form(title, after = after) {
        Text(str(R.string.confirm_action))
        action
    }
}

@Composable
fun Tutorial(vm: MainModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    val titles =
        listOf(
            str(R.string.app_name),
            str(R.string.intro_stock),
            str(R.string.intro_dose),
            str(R.string.reminders),
        )
    val descriptions =
        listOf(
            str(R.string.welcome_info),
            str(R.string.stock_info),
            str(R.string.dose_info),
            str(R.string.permission_info),
        )
    Page(titles[step]) {
        LinearProgressIndicator(progress = { (step + 1) / 4f }, modifier = Modifier.fillMaxWidth())
        Panel {
            Icon(
                listOf(
                    Icons.Default.Favorite,
                    Icons.Default.AddCircle,
                    Icons.Default.DateRange,
                    Icons.Default.Notifications,
                )[step],
                null,
                Modifier.size(108.dp).align(Alignment.CenterHorizontally),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(descriptions[step], style = MaterialTheme.typography.titleMedium)
            if (step == 3) Permission()
        }
        Action(if (step == 3) str(R.string.begin) else str(R.string.next_step)) {
            if (step == 3) vm.tutorial(false) else step++
        }
        if (step > 0) Link(str(R.string.back)) { step-- }
        Link(str(R.string.skip_step)) { vm.tutorial(false) }
    }
}

@Composable
fun Permission() {
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    if (Build.VERSION.SDK_INT >= 33)
        Link(str(R.string.allow_notifications)) {
            request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
}
