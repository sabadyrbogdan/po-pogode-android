package ru.sabadyr.weatherwear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import ru.sabadyr.weatherwear.domain.*

private val Forest = Color(0xFF285B49)
private val Paper = Color(0xFFF4F6F1)
private val Ink = Color(0xFF202E28)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Forest, onPrimary = Color.White,
                background = Paper, onBackground = Ink,
                surface = Color.White, onSurface = Ink,
                secondaryContainer = Color(0xFFE0EADD), onSecondaryContainer = Ink,
            )) { WeatherApp() }
        }
    }
}

@Composable
private fun WeatherApp(vm: WeatherViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val outingScroll = rememberScrollState()
    val historyScroll = rememberScrollState()
    val aboutScroll = rememberScrollState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.notices.collect { snackbar.showSnackbar(it) }
    }
    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Paper) {
                listOf("Мой выход", "История", "О приложении").forEachIndexed { index, title ->
                    NavigationBarItem(selected = tab == index, onClick = { tab = index },
                        icon = { Text(listOf("◉", "≡", "i")[index], fontSize = 22.sp) },
                        label = { Text(title) })
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 680.dp).fillMaxWidth()
                    .verticalScroll(when (tab) { 0 -> outingScroll; 1 -> historyScroll; else -> aboutScroll })
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text("ПО ПОГОДЕ", color = Forest, style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                when (tab) {
                    0 -> OutingScreen(vm)
                    1 -> HistoryScreen(vm)
                    else -> AboutScreen()
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun OutingScreen(vm: WeatherViewModel) {
    var cityDialog by rememberSaveable { mutableStateOf(false) }
    val outing = vm.outing
    Text("Что надеть\nсегодня?", fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { cityDialog = true }, enabled = vm.ready, modifier = Modifier.weight(1f)) {
            Text("${vm.city.name} ▾", maxLines = 2)
        }
        TextButton(onClick = vm::refresh, enabled = vm.ready && !vm.loading) { Text("Обновить") }
    }
    if (vm.city.locationDetail.isNotBlank()) Text(vm.city.locationDetail,
        style = MaterialTheme.typography.bodySmall, color = Color(0xFF58685F))
    if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Forest)
    vm.message?.let { message ->
        Surface(color = Color(0xFFE7ECDD), shape = RoundedCornerShape(16.dp)) {
            Text(message, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
    val forecast = vm.forecast
    val selected = vm.selectedWeather
    if (forecast != null && selected.isNotEmpty()) {
        WeatherCard(vm, selected)
        val ageMinutes = ((vm.now - forecast.fetchedAt) / 60).coerceAtLeast(0)
        Text(
            "Данные загружены ${formatTime(forecast.fetchedAt, forecast.timezone, "dd.MM HH:mm")}" +
                if (ageMinutes >= 60) " · сохранённый прогноз, обнови при возможности" else " · Open-Meteo",
            style = MaterialTheme.typography.bodySmall, color = Color(0xFF58685F),
        )
    } else if (!vm.loading) {
        Text(if (forecast == null) "Здесь появится погода для твоего выхода."
            else "Нет полного прогноза на выбранный промежуток. Обнови погоду.")
    }

    SectionLabel("01", "Когда и надолго ли?")
    ChoiceRow(listOf(0 to "Сейчас", 1 to "Через час", 3 to "Через 3 часа"), outing.startsInHours, vm.ready) {
        vm.updateOuting(outing.copy(startsInHours = it))
    }
    ChoiceRow(listOf(15 to "15 мин", 30 to "30 мин", 60 to "1 час", 120 to "2 часа", 240 to "4 часа"),
        outing.durationMinutes, vm.ready) { vm.updateOuting(outing.copy(durationMinutes = it)) }
    TextButton(onClick = vm::resetOuting, enabled = vm.ready && outing != Outing()) {
        Text("Сбросить время и активность")
    }

    SectionLabel("02", "Чем займёшься?")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Activity.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                pair.forEach { activity ->
                    val chosen = activity == outing.activity
                    OutlinedCard(
                        onClick = { vm.updateOuting(outing.copy(activity = activity)) },
                        enabled = vm.ready,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.outlinedCardColors(containerColor = if (chosen) Color(0xFFE0EADD) else Color.White),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(activity.label, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
                            Text(activity.detail, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (outing.activity.adjustable) {
        Text("Интенсивность", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Intensity.entries.forEach { intensity ->
                FilterChip(selected = outing.intensity == intensity,
                    enabled = vm.ready,
                    onClick = { vm.updateOuting(outing.copy(intensity = intensity)) }, label = { Text(intensity.label) })
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Будут долгие остановки", fontWeight = FontWeight.Medium)
            Text("Учесть дополнительный слой с собой", style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = outing.longStops, enabled = vm.ready,
            onCheckedChange = { vm.updateOuting(outing.copy(longStops = it)) })
    }

    SectionLabel("03", "Твой комплект")
    val result = vm.recommendation
    if (result != null) {
        result.calculation?.let { calculation ->
            Text(calculation.label, color = Forest, fontWeight = FontWeight.Medium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            result.garments.forEach { garment ->
                Surface(shape = RoundedCornerShape(18.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(garment.category.uppercase(Locale.forLanguageTag("ru")), color = Forest,
                            style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
                        Text(garment.description, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if (result.takeAlong.isNotEmpty()) {
            Text("Возьми с собой", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
            result.takeAlong.forEach { Text("• $it") }
        }
        Text("Почему такой выбор", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
        result.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        result.calculation?.takeIf { it.details.isNotEmpty() }?.let { calculation ->
            var showCalculation by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { showCalculation = !showCalculation }) {
                Text(if (showCalculation) "Скрыть расчёт ▴" else "Как посчитано ▾")
            }
            if (showCalculation) calculation.details.forEach {
                Text("• $it", style = MaterialTheme.typography.bodySmall, color = Color(0xFF58685F))
            }
        }
        if (result.canSave) {
            Button(onClick = vm::saveRecommendation, enabled = !vm.saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (vm.saving) "Сохраняем…" else "Сохранить комплект")
            }
        } else {
            Text("Этот вариант не сохраняется как готовый комплект: смотри ограничения выше.",
                style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        Text("Для подбора нужен прогноз на выбранное время.")
    }
    Text("Подбор ещё проверяется на практике. Свойства типовых вещей оценочные, индивидуальный комфорт может отличаться.",
        style = MaterialTheme.typography.bodySmall, color = Color(0xFF58685F))
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/") }) { Text("Источник погоды: Open-Meteo ↗") }

    if (cityDialog) CityDialog(vm) { vm.closeCitySearch(); cityDialog = false }
}

@Composable
private fun CityDialog(vm: WeatherViewModel, close: () -> Unit) {
    val recent by vm.recentCities.collectAsState()
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Выбери город") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = vm.searchQuery, onValueChange = vm::searchCities,
                    label = { Text("Название города") }, placeholder = { Text("Минимум 3 буквы") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (recent.isNotEmpty()) {
                        Text("Недавно выбранные", fontWeight = FontWeight.SemiBold)
                        recent.forEach { CityRow(it) { vm.selectCity(it); close() } }
                        HorizontalDivider()
                    }
                    if (vm.searchQuery.trim().length >= 3) {
                        Text("Результаты поиска", fontWeight = FontWeight.SemiBold)
                        if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                        vm.searchMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        vm.searchResults.forEach { CityRow(it) { vm.selectCity(it); close() } }
                    } else {
                        Text("Готовые варианты", fontWeight = FontWeight.SemiBold)
                        cities.filter { candidate -> recent.none { it.id == candidate.id } }
                            .forEach { CityRow(it) { vm.selectCity(it); close() } }
                        Text("Найти другой город можно по названию. Для поиска нужен интернет.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Закрыть") } },
    )
}

@Composable
private fun CityRow(city: City, select: () -> Unit) {
    TextButton(onClick = select, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Text(city.name)
            if (city.locationDetail.isNotBlank()) Text(city.locationDetail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WeatherCard(vm: WeatherViewModel, points: List<WeatherPoint>) {
    val zone = vm.forecast?.timezone ?: vm.city.timezone
    val start = vm.now + vm.outing.startsInHours * 3600L
    val end = start + vm.outing.durationMinutes * 60L
    Surface(color = Forest, contentColor = Color.White, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${formatTime(start, zone, "HH:mm")} — ${formatTime(end, zone, "HH:mm")}", color = Color(0xFFD7E5D6))
                    val min = points.minOf { it.temperature }.roundToInt()
                    val max = points.maxOf { it.temperature }.roundToInt()
                    Text(if (min == max) "$min°" else "$min…$max°", fontSize = 48.sp, fontWeight = FontWeight.Light)
                }
                WeatherMark(points.maxOf { it.code }, Modifier.size(78.dp))
            }
            Text("Ощущается от ${points.minOf { it.apparent }.roundToInt()}° до ${points.maxOf { it.apparent }.roundToInt()}°")
            HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
            Text("Ветер до ${points.maxOf { it.wind }.roundToInt()} м/с · порывы до ${points.maxOf { it.gusts }.roundToInt()} м/с",
                style = MaterialTheme.typography.bodyMedium)
            Text("Осадки: вероятность до ${points.maxOf { it.rainProbability }}% · влажность ${points.minOf { it.humidity }}–${points.maxOf { it.humidity }}%",
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WeatherMark(code: Int, modifier: Modifier) {
    val label = when {
        code <= 1 -> "Ясно или преимущественно ясно"
        code <= 3 -> "Облачно"
        code <= 48 -> "Туман"
        code >= 95 -> "Гроза"
        code in 71..77 || code in 85..86 -> "Снег"
        else -> "Осадки"
    }
    Canvas(modifier.semantics { contentDescription = label }) {
        if (code <= 2) drawCircle(Color(0xFFE2C88D), radius = size.width * 0.24f, center = Offset(size.width * 0.65f, size.height * 0.33f))
        val cloud = Color(0xFFDCE8DE)
        if (code >= 2) {
            drawCircle(cloud, radius = size.width * 0.22f, center = Offset(size.width * 0.30f, size.height * 0.50f))
            drawCircle(cloud, radius = size.width * 0.29f, center = Offset(size.width * 0.55f, size.height * 0.43f))
            drawCircle(cloud, radius = size.width * 0.20f, center = Offset(size.width * 0.77f, size.height * 0.53f))
        }
        if (code >= 51) {
            listOf(0.3f, 0.5f, 0.7f).forEach { x ->
                if (code in 71..77 || code in 85..86) drawCircle(cloud, 3.dp.toPx(), Offset(size.width * x, size.height * 0.87f))
                else drawLine(cloud, Offset(size.width * x, size.height * 0.78f),
                    Offset(size.width * (x - 0.04f), size.height * 0.92f), strokeWidth = 2.dp.toPx())
            }
        }
    }
}

@Composable
private fun SectionLabel(number: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(number, color = Forest, style = MaterialTheme.typography.labelMedium)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ChoiceRow(options: List<Pair<Int, String>>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, enabled = enabled, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

@Composable
private fun HistoryScreen(vm: WeatherViewModel) {
    val entries by vm.history.collectAsState()
    Text("Твои комплекты", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
    Text("Сохранённые рекомендации для прошлых выходов.")
    if (entries.isEmpty()) Text("Пока пусто. Подбери одежду на вкладке «Мой выход» и сохрани комплект.")
    entries.forEach { entry ->
        var expanded by rememberSaveable(entry.id) { mutableStateOf(false) }
        OutlinedCard(onClick = { expanded = !expanded }, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(entry.city, fontWeight = FontWeight.Bold)
                Text("${entry.activity} · ${entry.durationMinutes} мин")
                Text("Выход: ${formatTime(entry.startsAt, entry.timezone, "dd.MM HH:mm")} · время города",
                    style = MaterialTheme.typography.bodySmall)
                Text(if (expanded) "Свернуть ▴" else "Посмотреть комплект ▾", color = Forest)
                if (expanded) Text(entry.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun AboutScreen() {
    Text("Погода → одежда", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
    Text("Выбери время, длительность и активность — приложение предложит одежду по слоям и объяснит решение.")
    Text("Версия 0.3.0", fontWeight = FontWeight.Bold)
    Text("Реальный прогноз Open-Meteo, поиск городов, сохранение погоды, настроек и комплектов на устройстве. Недавно выбранные города появляются сверху списка. В истории отображаются последние 20 сохранений.")
    Text("В разработке", fontWeight = FontWeight.Bold)
    Text("Обратная связь о комфорте и проверка оценок типовых комплектов. Идея выбора процента жира отложена. Отдельного профиля не будет.")
    Text("Для холодных часов рассчитывается потребность в изоляции по уравнениям IREQ. Каталог содержит 48 типов вещей; свойства сочетаний оценочные. Для тёплой погоды действуют предварительные правила. На остановки предлагается отдельный запас одежды.")
    Text("Расчёт выполняется для сухой одежды в тени. Намокание, нагрев на солнце, температуры тела и безопасное время пребывания не вычисляются. Осадки влияют на выбор защиты; облачность не переводится в градусы.")
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri("https://doi.org/10.3390/ijerph22081188") }) {
        Text("Источник уравнений расчёта ↗")
    }
    TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/en/docs/geocoding-api") }) {
        Text("Поиск городов: Open-Meteo / GeoNames ↗")
    }
    Text("Автор: Сабадырь Богдан Павлович\nКТбо3-6 · ИКТИБ · Таганрог", style = MaterialTheme.typography.bodyMedium)
}

private fun formatTime(epoch: Long, timezone: String, pattern: String): String =
    Instant.ofEpochSecond(epoch).atZone(ZoneId.of(timezone)).format(DateTimeFormatter.ofPattern(pattern))
