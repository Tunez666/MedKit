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
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import dagger.hilt.android.AndroidEntryPoint
import java.time.*

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model by viewModels<MainModel>()

    override fun onResume() {
        super.onResume()
        model.reconcile()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Root(model) }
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
                Icons.Default.AddCircle,
                Icons.Default.DateRange,
                Icons.Default.Home,
                Icons.Default.ShoppingCart,
                Icons.Default.Settings,
            )
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        CompositionLocalProvider(LocalRouter provides nav) {
            Scaffold(
                snackbarHost = { SnackbarHost(toast) },
                bottomBar = {
                    if (intro == false && route?.toIntOrNull() != null)
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            tabs.forEachIndexed { i, title ->
                                NavigationBarItem(
                                    colors =
                                        NavigationBarItemDefaults.colors(
                                            indicatorColor =
                                                MaterialTheme.colorScheme.primaryContainer,
                                            selectedIconColor =
                                                MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    selected = route == i.toString(),
                                    onClick = {
                                        nav.navigate(i.toString()) {
                                            popUpTo("2") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(icons[i], null) },
                                    label = {
                                        val width =
                                            androidx.compose.ui.platform.LocalConfiguration.current
                                                .screenWidthDp
                                        val cap =
                                            with(
                                                androidx.compose.ui.platform.LocalDensity.current
                                            ) {
                                                (width / 25f).dp.toSp()
                                            }
                                        Text(
                                            title,
                                            fontSize = if (cap < 12.sp) cap else 12.sp,
                                            lineHeight = if (cap < 12.sp) cap * 1.35f else 16.sp,
                                            maxLines = 1,
                                        )
                                    },
                                )
                            }
                        }
                },
            ) { pad ->
                Box(
                    Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize().imePadding(),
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
                                    if (i == 0) Inventory(data) { nav.navigate("med/" + it) }
                                    else if (i == 1) Agenda(data)
                                    else if (i == 3) Shopping(data)
                                    else
                                        Page(tabs[i]) {
                                            when (i) {
                                                2 ->
                                                    Dashboard(data) {
                                                        nav.navigate(it) { launchSingleTop = true }
                                                    }

                                                else -> Settings { nav.navigate(it) }
                                            }
                                        }
                                }
                                composable("editor/{kind}/{parent}/{target}") { editor ->
                                    val args = requireNotNull(editor.arguments)
                                    val parent = args.getString("parent")
                                    val target = args.getString("target")
                                    CompositionLocalProvider(LocalEditor provides true) {
                                        when (args.getString("kind")) {
                                            "medicine" ->
                                                MedicationForm(
                                                    data,
                                                    if (target == "new") null
                                                    else data.medication.single { it.id == target },
                                                ) {
                                                    nav.navigate("med/" + it)
                                                }
                                            "opening",
                                            "package" ->
                                                PackageForm(
                                                    data,
                                                    data.medication.single { it.id == parent },
                                                    if (target == "new") null
                                                    else
                                                        data.medicationPackage.single {
                                                            it.id == target
                                                        },
                                                    markOpen = args.getString("kind") == "opening",
                                                )
                                            "schedule" ->
                                                ScheduleForm(
                                                    data,
                                                    if (target == "new") null
                                                    else
                                                        data.medicationSchedule.single {
                                                            it.id == target
                                                        },
                                                    initialDrug = parent?.takeUnless { it == "-" },
                                                )
                                            "manual" ->
                                                Manual(
                                                    data,
                                                    initialDrug = parent?.takeUnless { it == "-" },
                                                )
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
                                composable("settings/{section}") { entry ->
                                    val section = entry.arguments?.getString("section")!!
                                    Page(
                                        str(sections.single { it.route == section }.title),
                                        { nav.popBackStack() },
                                    ) {
                                        SettingsSection(data, section) { nav.navigate(it) }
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
}

@Composable
fun Page(title: String, back: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Gap.base),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (back != null) TextButton(onClick = back) { Text(str(R.string.go_back)) }
        PageTitle(title)
        body()
        Spacer(Modifier.height(32.dp))
    }
}

@Composable fun owner() = LocalActivity.current as MainActivity

@Composable
fun Tutorial(vm: MainModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    val titles =
        listOf(
            str(R.string.app_name),
            str(R.string.intro_stock),
            str(R.string.intro_dose),
            str(R.string.notifications),
            str(R.string.exact_settings),
        )
    val descriptions =
        listOf(
            str(R.string.welcome_info),
            str(R.string.stock_info),
            str(R.string.dose_info),
            str(R.string.permission_info),
            str(R.string.exact_intro),
        )
    val c = owner()
    val version = accessVersion(c)
    var refresh by remember { mutableIntStateOf(0) }
    val missing =
        remember(step, version, refresh) {
            (step == 3 && !Alerts.notificationsAllowed(c)) || (step == 4 && !Alerts.exact(c))
        }
    key(step) {
        Page(titles[step]) {
            LinearProgressIndicator(
                progress = { (step + 1) / titles.size.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
            Panel {
                if (step == 4)
                    Icon(
                        androidx.compose.ui.res.painterResource(R.drawable.alarm_clock),
                        null,
                        Modifier.size(108.dp).align(Alignment.CenterHorizontally),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                else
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
                key(version) {
                    if (step == 3) {
                        if (!missing) Text(str(R.string.enabled))
                        else Permission(true) { refresh++ }
                    }
                    if (step == 4) {
                        ExactAccess(true)
                        Hint(str(R.string.delivery_warning))
                    }
                }
            }
            val advance: () -> Unit = { if (step == 4) vm.tutorial(false) else step++ }
            if (missing)
                OutlinedButton(onClick = advance, modifier = Modifier.fillMaxWidth()) {
                    Text(str(R.string.without_permission))
                }
            else Action(str(if (step == 4) R.string.begin else R.string.next_step), click = advance)
            if (step > 0) Link(str(R.string.back)) { step-- }
            Link(str(R.string.skip_step)) { vm.tutorial(false) }
        }
    }
}

@Composable
fun Permission(onboarding: Boolean = false, changed: () -> Unit = {}) {
    val c = owner()
    val model = viewModel<MainModel>(c)
    var requested by rememberSaveable { mutableStateOf(false) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            requested = true
            changed()
            model.reconcile()
        }
    if (
        Build.VERSION.SDK_INT >= 33 &&
            !requested &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        AccessButton(str(R.string.allow_notifications), onboarding) {
            request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    } else if (onboarding && !Alerts.notificationsAllowed(c)) {
        Action(str(R.string.notification_settings)) {
            c.startActivity(
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName)
            )
        }
    }
}

@Composable
fun AccessButton(label: String, primary: Boolean, click: () -> Unit) {
    if (primary) Action(label, click = click) else Link(label, click = click)
}
