@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.habitly.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.habitly.app.*
import com.habitly.app.backup.Backup
import com.habitly.app.domain.*
import com.habitly.app.notifications.Reminders
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable fun HabitlyApp(vm: AppViewModel) {
    val current by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val s = current
    HabitlyTheme(s?.preferences?.theme ?: appearance) {
        if (s == null) { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(40.dp)) { CircularProgressIndicator() } }; return@HabitlyTheme }
        val context = LocalContext.current
        val pickerTheme = if (MaterialTheme.colorScheme.background.luminance() < .5f) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var today by remember { mutableStateOf(LocalDate.now()) }
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) { today = LocalDate.now(); vm.refresh(); Reminders.schedule(context, vm.state.value?.preferences ?: s.preferences) } }
            lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(Unit) { vm.refresh(); while (true) { delay(1000); vm.state.value?.pomodoro?.let { if (it.running && PomodoroRules.remaining(it, vm.timerTime()) == 0L) vm.syncTimer() }; val date = LocalDate.now(); if (today != date) { today = date; vm.refresh(); Reminders.schedule(context, vm.state.value?.preferences ?: s.preferences) } } }
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route ?: "home"
        var clockExpanded by rememberSaveable { mutableStateOf(false) }
        val fullScreen = route == "clock" && clockExpanded
        LaunchedEffect(route) { if (route != "clock") clockExpanded = false }
        val snack = remember { SnackbarHostState() }
        LaunchedEffect(vm) { vm.notices.collect { notice -> if (snack.showSnackbar(notice.text, actionLabel = if (notice.undo != null) "Отменить" else null, withDismissAction = true) == SnackbarResult.ActionPerformed) notice.undo?.let(vm::undo) } }
        var editHabit by remember { mutableStateOf<Habit?>(null) }
        var creatingHabit by remember { mutableStateOf(false) }
        var editProduct by remember { mutableStateOf<Product?>(null) }
        var creatingProduct by remember { mutableStateOf(false) }
        var purchase by remember { mutableStateOf<Product?>(null) }
        var token by remember { mutableStateOf(newId()) }
        var pendingImport by remember { mutableStateOf<AppState?>(null) }
        var license by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) scope.launch {
                try { withContext(Dispatchers.IO) { val text = Backup.encode(vm.repo.read()); context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }; vm.message("Резервная копия сохранена") }
                catch (_: Exception) { vm.message("Не удалось записать файл") }
            }
        }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                try {
                    pendingImport = withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)!!.use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) { val n = input.read(buffer); if (n < 0) break; require(output.size() + n <= Backup.MAX_BYTES) { "Файл больше 16 МБ" }; output.write(buffer, 0, n) }
                            output.toByteArray()
                        }
                        require(bytes.size <= Backup.MAX_BYTES) { "Файл больше 16 МБ" }
                        Backup.decode(bytes.toString(Charsets.UTF_8))
                    }
                } catch (e: Exception) { vm.message("Копия не принята: ${e.message ?: "повреждённый файл"}") }
            }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted) vm.message("Уведомления запрещены системой. Остальные функции доступны") }
        fun open(routeName: String) { nav.navigate(routeName) { launchSingleTop = true; popUpTo("home") { saveState = true }; restoreState = true } }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (fullScreen) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            topBar = { if (!fullScreen) TopAppBar(title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text(when (route) { "home" -> "Habitly"; "calendar" -> "Календарь"; "stats" -> "Статистика"; "shop" -> "Магазин"; "settings" -> "Настройки"; "manage" -> "Мои задачи"; "streak" -> "Серия"; "clock" -> "Часы"; else -> "История" }, style = MaterialTheme.typography.headlineSmall); if (route == "home") Text(rateLabel(Engine.dailyRate(s, today)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }, navigationIcon = { if (route in listOf("settings", "history", "manage", "streak")) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Outlined.ArrowBack, "Назад") } }, actions = { if (route !in listOf("settings", "history", "manage", "streak")) IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Outlined.Settings, "Настройки") } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)) },
            bottomBar = {
                if (!fullScreen && route in listOf("home", "calendar", "stats", "shop", "clock")) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    listOf(Triple("home", "Сегодня", Icons.Outlined.CheckCircle), Triple("calendar", "Календарь", Icons.Outlined.CalendarMonth), Triple("stats", "Статистика", Icons.Outlined.Insights), Triple("shop", "Магазин", Icons.Outlined.ShoppingBag), Triple("clock", "Часы", Icons.Outlined.AccessTime)).forEach { (name, label, icon) ->
                        NavigationBarItem(selected = route == name, onClick = { open(name) }, icon = { Icon(icon, label) }, label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)) }, colors = NavigationBarItemDefaults.colors(selectedTextColor = MaterialTheme.colorScheme.onSurface, selectedIconColor = MaterialTheme.colorScheme.onSurface, indicatorColor = MaterialTheme.colorScheme.primaryContainer))
                    }
                }
            }, snackbarHost = { SnackbarHost(snack) }
        ) { padding ->
            NavHost(nav, "home", Modifier.padding(padding).consumeWindowInsets(padding)) {
                composable("home") { HomeScreen(s, today, busy, vm::complete, { editHabit = it }, { creatingHabit = true }, { nav.navigate("manage") }, vm::undo, { nav.navigate("streak") }) }
                composable("calendar") { CalendarScreen(s, today) }
                composable("stats") { StatsScreen(s, today, { nav.navigate("streak") }) }
                composable("shop") { ShopScreen(s, today, { token = newId(); purchase = it }, { editProduct = it }, { creatingProduct = true }, { nav.navigate("history") }) }
                composable("clock") { ClockScreen(s.pomodoro, s.timerRewards, busy, fullScreen, { clockExpanded = it }, vm) }
                composable("history") { HistoryScreen(s) }
                composable("streak") { StreakScreen(s, today, busy, vm::claimMilestone) }
                composable("manage") { ManageScreen(s, { editHabit = it }, vm::archive, vm::move, { creatingHabit = true }, vm::deleteHabit) }
                composable("settings") {
                    SettingsScreen(s, { theme -> vm.settings(s.preferences.copy(theme = theme)) }, { enabled ->
                        vm.settings(s.preferences.copy(reminders = enabled))
                        if (enabled && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }, { TimePickerDialog(context, pickerTheme, { _, h, m -> vm.settings(s.preferences.copy(hour = h, minute = m)) }, s.preferences.hour, s.preferences.minute, true).show() },
                        { exporter.launch("Habitly-$today.json") }, { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, { nav.navigate("manage") }, { license = true })
                }
            }
        }
        if (creatingHabit || editHabit != null) HabitEditor(editHabit, s, today, { creatingHabit = false; editHabit = null }, vm::save, { vm.archive(it, true) }, vm::deleteHabit)
        if (creatingProduct || editProduct != null) ProductEditor(editProduct, today, { creatingProduct = false; editProduct = null }, vm::save, vm::delete)
        purchase?.let { selected ->
            val p = if (selected.id == "freeze") selected.copy(price = Engine.freezePrice(today), dailyLimit = 1) else s.products.firstOrNull { it.id == selected.id } ?: selected
            ModalBottomSheet(onDismissRequest = { purchase = null }) {
                Column(Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Glyph(p.icon, androidx.compose.ui.graphics.Color(p.color), 64.dp)
                    Text(p.name, style = MaterialTheme.typography.headlineSmall)
                    if (p.description.isNotBlank()) Text(p.description)
                    Text("${xp(p.price)} XP", style = MaterialTheme.typography.headlineLarge)
                    val full = p.id == "freeze" && s.freezes >= 2
                    val limitReached = p.dailyLimit > 0 && s.purchasesToday(p.id, today) >= p.dailyLimit
                    val deficit = p.price - s.balance
                    if (p.dailyLimit > 0) Text("Сегодня куплено: ${s.purchasesToday(p.id, today)}/${p.dailyLimit}. Сброс в 00:00.", style = MaterialTheme.typography.bodySmall)
                    Text(if (limitReached) "Дневной лимит исчерпан. Снова доступно после 00:00." else if (full) "У вас уже 2 заморозки" else if (deficit > 0) "Не хватает ${xp(deficit)} XP" else "После покупки: ${xp(s.balance - p.price)} XP", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { vm.buy(p, token); purchase = null }, enabled = !busy && deficit <= 0 && !full && !limitReached, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Получить награду") }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        pendingImport?.let { imported -> AlertDialog(onDismissRequest = { pendingImport = null }, title = { Text("Заменить данные?") }, text = { Text("В копии: ${imported.habits.count { !it.deleted }} задач, ${imported.completions.count { !it.voided }} выполнений, ${xp(imported.balance)} XP. Текущие данные будут заменены. Сначала сохраните экспорт, если он нужен.") }, confirmButton = { TextButton(onClick = { vm.importState(imported); pendingImport = null }) { Text("Заменить") } }, dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Отмена") } }) }
        if (license) AlertDialog(onDismissRequest = { license = false }, title = { Text("О приложении") }, text = { LazyColumn { item { Text("Habitly 1.3.0\nПолностью офлайн. Без рекламы и аккаунтов.\n\nШрифты Unbounded и Manrope — SIL Open Font License 1.1. Иконки Material — Apache 2.0.\n\n" + context.assets.open("licenses/Unbounded.txt").bufferedReader().use { it.readText() } + "\n\n" + context.assets.open("licenses/Manrope.txt").bufferedReader().use { it.readText() }) } } }, confirmButton = { TextButton(onClick = { license = false }) { Text("Готово") } })
    }
}
