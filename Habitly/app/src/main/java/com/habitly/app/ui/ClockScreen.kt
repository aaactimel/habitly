package com.habitly.app.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.habitly.app.AppViewModel
import com.habitly.app.domain.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable fun ClockScreen(p: Pomodoro, rewards: List<TimerReward>, busy: Boolean, fullScreen: Boolean, setFullScreen: (Boolean) -> Unit, vm: AppViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current
    var now by remember { mutableStateOf(vm.timerTime()) }
    val latest by rememberUpdatedState(p)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var orientationOverride by rememberSaveable { mutableStateOf<Int?>(null) }
    var showPomodoro by rememberSaveable { mutableStateOf(true) }
    var showControls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    LaunchedEffect(fullScreen, showControls, interaction) {
        if (!fullScreen) { orientationOverride = null; showControls = true }
        else if (showControls) { delay(4000); showControls = false }
    }
    var rewardNotice by remember { mutableStateOf<String?>(null) }
    var seenRewardIds by remember { mutableStateOf(rewards.map { it.id }.toSet()) }
    LaunchedEffect(rewards) {
        val added = rewards.filter { it.id !in seenRewardIds }
        seenRewardIds = rewards.map { it.id }.toSet()
        if (added.isNotEmpty()) {
            val earned = added.sumOf { it.xp }; val credited = added.sumOf { it.creditedXp }
            rewardNotice = if (credited < earned) "+$earned XP · на баланс +$credited. Не переусердствуйте!" else "+$earned XP · отличный фокус"
            delay(3500); rewardNotice = null
        }
    }
    var settings by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lifecycle, vm) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.showClockWarningOnce()
            while (true) {
                now = vm.timerTime()
                if (PomodoroRules.advance(latest, now) != latest) vm.syncTimer()
                delay(500)
            }
        }
    }
    // Window-scoped flag: never change the user's system screen-timeout setting.
    DisposableEffect(activity, lifecycle) {
        fun update() {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        lifecycle.addObserver(observer); update()
        onDispose { lifecycle.removeObserver(observer); activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(activity, orientationOverride) {
        val previous = activity?.requestedOrientation
        orientationOverride?.let { activity?.requestedOrientation = it }
        onDispose { activity?.requestedOrientation = previous ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    DisposableEffect(activity, fullScreen) {
        val controller = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        if (fullScreen) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullScreen) {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    BackHandler(fullScreen) { setFullScreen(false) }
    // A new persisted deadline can arrive between ticks; sample time with that state.
    val sampledNow = remember(p, now) { vm.timerTime() }
    val timer = PomodoroRules.advance(p, sampledNow)
    var previousPhase by remember { mutableStateOf(timer.phase to timer.cycle) }
    LaunchedEffect(timer.phase, timer.cycle) {
        val phase = timer.phase to timer.cycle
        if (phase != previousPhase && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            val tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55) }.getOrNull()
            try { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 180); delay(250) } finally { tone?.release() }
        }
        previousPhase = phase
    }
    val time = Instant.ofEpochMilli(now.wall).atZone(ZoneId.systemDefault())
    val clock: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(time.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("ru"))), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(time.format(DateTimeFormatter.ofPattern("HH:mm")), fontFamily = HeadFont, fontWeight = FontWeight.Black, fontSize = (maxWidth.value / 4.1f).coerceIn(32f, 110f).sp, maxLines = 1, letterSpacing = (-3).sp)
            }
            Text(time.format(DateTimeFormatter.ofPattern("ss")), fontFamily = HeadFont, fontWeight = FontWeight.Black, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
    val pomodoro: @Composable () -> Unit = {
        val accent = if (timer.phase in setOf("break", "longBreak")) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(accent.copy(alpha = .13f), MaterialTheme.colorScheme.surface))).padding(if (fullScreen) 18.dp else 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Помодоро", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { settings = true }, enabled = !busy) { Icon(Icons.Outlined.Tune, "Настроить помодоро") }
            }
            AnimatedContent(timer.phase, label = "timerPhase") { phase -> Text(when (phase) { "break" -> "ПЕРЕРЫВ"; "longBreak" -> "ДОЛГИЙ ПЕРЕРЫВ"; "finished" -> "ГОТОВО"; else -> "ФОКУС" }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val seconds = (PomodoroRules.remaining(timer, sampledNow) + 999) / 1000
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("%02d:%02d".format(seconds / 60, seconds % 60), fontFamily = HeadFont, fontWeight = FontWeight.Black, fontSize = (maxWidth.value / 6f).coerceIn(28f, 58f).sp, maxLines = 1)
            }
            LinearProgressIndicator(progress = { if (timer.phase == "finished") 1f else (1f - PomodoroRules.remaining(timer, sampledNow).toFloat() / PomodoroRules.duration(timer)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(4.dp), color = accent, gapSize = 0.dp, drawStopIndicator = {})
            Text(if (timer.phase == "finished") "Все ${timer.cycles} цикла завершены" else "Цикл ${timer.cycle} из ${timer.cycles} · ${timer.workMinutes}/${timer.breakMinutes} мин", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Следующий полный рабочий цикл: ${10 + timer.completedWorks * 5} XP до дневного процента", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = vm::resetTimer, enabled = !busy) { Icon(Icons.Outlined.RestartAlt, "Сбросить помодоро") }
                Button(onClick = vm::toggleTimer, enabled = !busy, modifier = Modifier.height(50.dp)) {
                    Icon(if (timer.running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (timer.running) "Пауза" else if (timer.phase == "finished") "Ещё раз" else "Начать")
                }
                FilledTonalIconButton(onClick = vm::skipTimer, enabled = !busy && timer.phase != "finished") { Icon(Icons.Outlined.SkipNext, "Следующий этап · пропуск работы без XP") }
            }
        }
    }
    Box(Modifier.fillMaxSize().displayCutoutPadding().pointerInput(fullScreen) {
        if (fullScreen) detectTapGestures { showControls = !showControls; interaction++ }
    }) {
        if (!showPomodoro) {
            Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { clock() }
        } else if (landscape) {
            Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { clock() }
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { pomodoro() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 72.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
                clock(); pomodoro()
            }
        }
        AnimatedVisibility(visible = rewardNotice != null, modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Text(rewardNotice.orEmpty(), Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        AnimatedVisibility(visible = !fullScreen || showControls, modifier = Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background.copy(alpha = .94f)).padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = showPomodoro, onClick = { showPomodoro = !showPomodoro; interaction++ }, label = { Text("Помодоро") }, leadingIcon = { Icon(if (showPomodoro) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (showPomodoro) "Скрыть помодоро, таймер продолжит работу" else "Показать помодоро", Modifier.size(18.dp)) })
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    orientationOverride = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    setFullScreen(true); interaction++
                }) { Icon(Icons.Outlined.ScreenRotation, if (landscape) "Вертикальный режим" else "Горизонтальный режим") }
                IconButton(onClick = { setFullScreen(!fullScreen); showControls = true; interaction++ }) {
                    Icon(if (fullScreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, if (fullScreen) "Вернуться в приложение" else "Скрыть интерфейс")
                }
            }
        }
    }
    if (settings) TimerSettings(p, { settings = false }) { work, rest, cycles, longEnabled, longMinutes, longEvery -> vm.configureTimer(work, rest, cycles, longEnabled, longMinutes, longEvery); settings = false }
}

@Composable private fun TimerSettings(p: Pomodoro, close: () -> Unit, save: (Int, Int, Int, Boolean, Int, Int) -> Unit) {
    var work by rememberSaveable { mutableStateOf(p.workMinutes.toString()) }
    var rest by rememberSaveable { mutableStateOf(p.breakMinutes.toString()) }
    var cycles by rememberSaveable { mutableStateOf(p.cycles.toString()) }
    var longEnabled by rememberSaveable { mutableStateOf(p.longBreakEnabled) }
    var longMinutes by rememberSaveable { mutableStateOf(p.longBreakMinutes.toString()) }
    var longEvery by rememberSaveable { mutableStateOf(p.longBreakEvery.toString()) }
    val valid = (!longEnabled || (longMinutes.toIntOrNull() in 1..180 && longEvery.toIntOrNull() in 1..100)) && work.toIntOrNull() in 1..180 && rest.toIntOrNull() in 1..120 && cycles.toIntOrNull() in 1..100
    AlertDialog(onDismissRequest = close, title = { Text("Ваш ритм") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(work, { if (it.length <= 3) work = it.filter(Char::isDigit) }, label = { Text("Работа · 1–180 минут") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(rest, { if (it.length <= 3) rest = it.filter(Char::isDigit) }, label = { Text("Перерыв · 1–120 минут") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(cycles, { if (it.length <= 3) cycles = it.filter(Char::isDigit) }, label = { Text("Циклы · 1–100") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = longEnabled, onCheckedChange = { longEnabled = it })
                Text("Долгий перерыв", style = MaterialTheme.typography.titleMedium)
            }
            if (longEnabled) {
                OutlinedTextField(longMinutes, { if (it.length <= 3) longMinutes = it.filter(Char::isDigit) }, label = { Text("Долгий перерыв · 1–180 минут") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(longEvery, { if (it.length <= 3) longEvery = it.filter(Char::isDigit) }, label = { Text("Каждые N циклов · 1–100") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            OutlinedButton(onClick = {
                val defaults = Pomodoro()
                save(defaults.workMinutes, defaults.breakMinutes, defaults.cycles, defaults.longBreakEnabled, defaults.longBreakMinutes, defaults.longBreakEvery)
            }, modifier = Modifier.fillMaxWidth()) { Text("Сбросить настройки · 30/5 × 3") }
            Text("Сохранение или сброс настроек начнёт новый сеанс. После последнего цикла перерыва нет.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { save(work.toInt(), rest.toInt(), cycles.toInt(), longEnabled, longMinutes.toIntOrNull()?.coerceIn(1, 180) ?: 15, longEvery.toIntOrNull()?.coerceIn(1, 100) ?: 4) }, enabled = valid) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = close) { Text("Отмена") } })
}
