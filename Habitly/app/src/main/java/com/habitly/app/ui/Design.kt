package com.habitly.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.habitly.app.R
import java.text.NumberFormat
import java.util.Locale

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val HeadFont = FontFamily(listOf(400, 500, 600, 700, 900).map { weight -> Font(R.font.unbounded, weight = FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight))) })
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val BodyFont = FontFamily(listOf(400, 500, 600, 700).map { weight -> Font(R.font.manrope, weight = FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight))) })
val Palette = listOf(0xFF58CC02, 0xFF2BA77A, 0xFF36A3C7, 0xFF6289E8, 0xFF8A72DE, 0xFFBC77D0, 0xFFE27AA4, 0xFFE88969, 0xFFD6A53A, 0xFF9CAE47, 0xFF609F98, 0xFF8295B1)
val Glyphs: List<ImageVector> = listOf(
    Icons.Outlined.CheckCircle, Icons.Outlined.FitnessCenter, Icons.Outlined.DirectionsRun, Icons.Outlined.DirectionsBike,
    Icons.Outlined.SelfImprovement, Icons.Outlined.FavoriteBorder, Icons.Outlined.LocalDrink, Icons.Outlined.Bedtime,
    Icons.Outlined.MenuBook, Icons.Outlined.School, Icons.Outlined.Code, Icons.Outlined.Computer,
    Icons.Outlined.WorkOutline, Icons.Outlined.Brush, Icons.Outlined.Palette, Icons.Outlined.MusicNote,
    Icons.Outlined.CameraAlt, Icons.Outlined.Create, Icons.Outlined.Home, Icons.Outlined.CleaningServices,
    Icons.Outlined.Restaurant, Icons.Outlined.Coffee, Icons.Outlined.Spa, Icons.Outlined.Pets,
    Icons.Outlined.Park, Icons.Outlined.WbSunny, Icons.Outlined.Language, Icons.Outlined.Psychology,
    Icons.Outlined.SportsEsports, Icons.Outlined.PlayCircleOutline, Icons.Outlined.Movie, Icons.Outlined.Headphones,
    Icons.Outlined.ShoppingBag, Icons.Outlined.CardGiftcard, Icons.Outlined.Flight, Icons.Outlined.DirectionsWalk,
    Icons.Outlined.Medication, Icons.Outlined.Timer, Icons.Outlined.Bolt, Icons.Outlined.StarOutline,
    Icons.Outlined.AcUnit, Icons.Outlined.LocalFireDepartment, Icons.Outlined.Savings, Icons.Outlined.Eco,
    Icons.Outlined.Explore, Icons.Outlined.PeopleOutline, Icons.Outlined.PhoneAndroid, Icons.Outlined.SportsBasketball
)
val GlyphNames = listOf("Галочка", "Спорт", "Бег", "Велосипед", "Медитация", "Здоровье", "Вода", "Сон", "Книга", "Учёба", "Код", "Компьютер", "Работа", "Кисть", "Рисование", "Музыка", "Фото", "Письмо", "Дом", "Уборка", "Еда", "Кофе", "Забота", "Питомец", "Природа", "Солнце", "Языки", "Развитие", "Игры", "Видео", "Кино", "Аудио", "Покупки", "Подарок", "Путешествие", "Прогулка", "Лекарства", "Таймер", "Энергия", "Звезда", "Заморозка", "Стрик", "Сбережения", "Лист", "Открытия", "Общение", "Телефон", "Баскетбол")
fun xp(n: Long): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru")).format(n)
fun rateLabel(rate: Int): String {
    val percent = java.math.BigDecimal(rate).movePointLeft(2).stripTrailingZeros().toPlainString().replace('.', ',')
    return (if (rate > 0) "+" else "") + percent + "%"
}
fun dayWord(n: Int): String = when {
    n % 100 in 11..14 -> "дней"
    n % 10 == 1 -> "день"
    n % 10 in 2..4 -> "дня"
    else -> "дней"
}

@Composable fun HabitlyTheme(choice: String, content: @Composable () -> Unit) {
    val dark = choice == "oled" || choice == "dark" || choice == "tokyo" || (choice == "system" && isSystemInDarkTheme())
    val tokyo = choice == "tokyo"
    val bg = Color(if (choice == "oled") 0xFF000000 else if (tokyo) 0xFF1A1B26 else if (dark) 0xFF0D1B20 else 0xFFF7FAF5)
    val surface = Color(if (choice == "oled") 0xFF101010 else if (tokyo) 0xFF24283B else if (dark) 0xFF172A30 else 0xFFFFFFFF)
    val primary = Color(if (tokyo) 0xFF7AA2F7 else if (dark) 0xFF73D936 else 0xFF58CC02)
    val ink = Color(if (tokyo) 0xFFC0CAF5 else if (dark) 0xFFF0F7F1 else 0xFF203326)
    val muted = Color(if (tokyo) 0xFF9AA5CE else if (dark) 0xFFA4B8B4 else 0xFF687B6C)
    val activity = LocalActivity.current
    SideEffect {
        activity?.let {
            androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) it.window.isNavigationBarContrastEnforced = false
        }
    }
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(primary = primary, onPrimary = Color(0xFF173009), primaryContainer = primary.copy(alpha = .17f), onPrimaryContainer = ink, background = bg, onBackground = ink, surface = surface, onSurface = ink, surfaceVariant = surface, onSurfaceVariant = muted, secondary = if (tokyo) Color(0xFFBB9AF7) else primary, onSecondary = Color(0xFF173009), secondaryContainer = primary.copy(alpha = .14f), onSecondaryContainer = ink, outline = muted.copy(alpha = .35f), outlineVariant = muted.copy(alpha = .13f), surfaceContainer = surface, surfaceContainerLow = surface, surfaceContainerLowest = bg, surfaceDim = bg, surfaceBright = surface, surfaceContainerHigh = surface, surfaceContainerHighest = surface)
    val base = Typography()
    MaterialTheme(colorScheme = colors, typography = Typography(
        displayLarge = TextStyle(fontFamily = HeadFont, fontSize = 42.sp, fontWeight = FontWeight.SemiBold),
        headlineLarge = TextStyle(fontFamily = HeadFont, fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
        headlineSmall = TextStyle(fontFamily = HeadFont, fontSize = 19.sp, fontWeight = FontWeight.Medium),
        titleLarge = TextStyle(fontFamily = HeadFont, fontSize = 18.sp),
        titleMedium = base.titleMedium.copy(fontFamily = BodyFont, fontWeight = FontWeight.Bold),
        bodyLarge = base.bodyLarge.copy(fontFamily = BodyFont), bodyMedium = base.bodyMedium.copy(fontFamily = BodyFont),
        bodySmall = base.bodySmall.copy(fontFamily = BodyFont), labelLarge = base.labelLarge.copy(fontFamily = BodyFont, fontWeight = FontWeight.Bold),
        labelMedium = base.labelMedium.copy(fontFamily = BodyFont), labelSmall = base.labelSmall.copy(fontFamily = BodyFont)
    ), shapes = Shapes(small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(22.dp), large = RoundedCornerShape(28.dp)), content = content)
}
@Composable fun Glyph(index: Int, tint: Color, size: Dp = 46.dp) {
    Box(Modifier.size(size).background(tint.copy(alpha = .14f), RoundedCornerShape(size * .32f)), contentAlignment = Alignment.Center) {
        Icon(Glyphs[index.coerceIn(Glyphs.indices)], null, Modifier.size(size * .53f), tint = tint)
    }
}
@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
@Composable fun EmptyState(title: String, subtitle: String, icon: ImageVector = Icons.Outlined.Eco) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(52.dp), MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
