package ru.sabadyr.weatherwear

import android.animation.ValueAnimator
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.collect
import ru.sabadyr.weatherwear.domain.*
import ru.sabadyr.weatherwear.ui.ForecastCard
import ru.sabadyr.weatherwear.ui.IceIntro
import ru.sabadyr.weatherwear.ui.WeatherTheme
import ru.sabadyr.weatherwear.ui.formatTime

private val StartOptions = listOf(0 to "Сейчас", 1 to "Через час", 3 to "Через 3 часа")
private val DurationOptions = listOf(15 to "15 мин", 30 to "30 мин", 60 to "1 час", 120 to "2 часа", 240 to "4 часа")

class MainActivity : ComponentActivity() {
    private companion object {
        var introShown = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val playIntro = savedInstanceState == null && !introShown && ValueAnimator.areAnimatorsEnabled()
        introShown = true
        val splashDismissed = mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
        if (playIntro && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { startingWindow ->
                startingWindow.remove()
                splashDismissed.value = true
            }
        }
        val transparentBars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparentBars, navigationBarStyle = transparentBars)
        setContent {
            WeatherTheme {
                Box(Modifier.fillMaxSize()) {
                    WeatherApp()
                    if (playIntro) IceIntro(splashDismissed, Modifier.matchParentSize())
                }
            }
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
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp,
            ) {
                listOf("Мой выход", "История", "О приложении").forEachIndexed { index, title ->
                    NavigationBarItem(selected = tab == index, onClick = { tab = index },
                        icon = { TabIcon(index) },
                        label = { Text(title) })
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(when (tab) { 0 -> outingScroll; 1 -> historyScroll; else -> aboutScroll })
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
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
    var outingEditor by rememberSaveable { mutableStateOf(false) }
    val outing = vm.outing
    val forecast = vm.forecast
    val selected = vm.selectedWeather

    ScreenTitle("По погоде")
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(onClick = { cityDialog = true }, enabled = vm.ready, modifier = Modifier.weight(1f)) {
            Text("${vm.city.name} ▾")
        }
        TextButton(onClick = vm::refresh, enabled = vm.ready && !vm.loading) { Text("Обновить") }
    }
    if (vm.city.locationDetail.isNotBlank()) {
        Text(vm.city.locationDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (forecast != null) {
        ForecastCard(
            forecast = forecast,
            points = selected,
            startsAt = vm.now + outing.startsInHours * 3600L,
            durationMinutes = outing.durationMinutes,
            saved = vm.usingSavedForecast,
        )
    }
    if (vm.weatherRefreshFailed) {
        StatusNote(
            if (forecast == null) "Не удалось загрузить погоду. Проверь подключение и нажми «Обновить»."
            else "Не удалось обновить погоду.",
        )
    }
    if (forecast != null && selected.isEmpty() && !vm.loading) {
        StatusNote("Прогноз не покрывает весь выход. Обнови погоду или измени время выхода.")
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Мой выход", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = { outingEditor = true }, enabled = vm.ready) { Text("Изменить") }
            }
            Text(outing.activity.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            val summary = buildList {
                add(optionLabel(StartOptions, outing.startsInHours))
                add(optionLabel(DurationOptions, outing.durationMinutes))
                if (outing.activity.adjustable) add(outing.intensity.label)
                if (outing.longStops) add("С остановками")
            }
            Text(summary.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Text("Что надеть", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    val result = vm.recommendation
    if (result == null) {
        StatusNote(
            if (vm.loading) "Загружаем прогноз для подбора."
            else "Комплект появится, когда будет прогноз на всё время выхода.",
        )
    } else {
        RecommendationPanel(result, vm.saving, vm::saveRecommendation)
    }

    if (cityDialog) CityDialog(vm) { vm.closeCitySearch(); cityDialog = false }
    if (outingEditor) OutingEditor(vm) { outingEditor = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OutingEditor(vm: WeatherViewModel, close: () -> Unit) {
    val outing = vm.outing
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Настроить выход", style = MaterialTheme.typography.headlineSmall)
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Начало", style = MaterialTheme.typography.titleSmall)
                ChoiceRow(StartOptions, outing.startsInHours) {
                    vm.updateOuting(outing.copy(startsInHours = it))
                }
                Text("Длительность", style = MaterialTheme.typography.titleSmall)
                ChoiceRow(DurationOptions, outing.durationMinutes) {
                    vm.updateOuting(outing.copy(durationMinutes = it))
                }
                Text("Активность", style = MaterialTheme.typography.titleSmall)
                Activity.entries.chunked(2).forEach { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(IntrinsicSize.Min),
                    ) {
                        pair.forEach { activity ->
                            val chosen = activity == outing.activity
                            OutlinedCard(
                                onClick = { vm.updateOuting(outing.copy(activity = activity)) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = if (chosen) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surface,
                                ),
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(activity.label, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
                                    Text(activity.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (outing.activity.adjustable) {
                    Text("Интенсивность", style = MaterialTheme.typography.titleSmall)
                    ChoiceRow(Intensity.entries.map { it.ordinal to it.label }, outing.intensity.ordinal) {
                        vm.updateOuting(outing.copy(intensity = Intensity.entries[it]))
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Длительные остановки", fontWeight = FontWeight.Medium)
                        Text("Учесть запасной слой", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = outing.longStops,
                        onCheckedChange = { vm.updateOuting(outing.copy(longStops = it)) },
                        modifier = Modifier.semantics { contentDescription = "Длительные остановки" },
                    )
                }
                TextButton(onClick = vm::resetOuting, enabled = outing != Outing()) {
                    Text("Сбросить время и активность")
                }
            }
            Button(onClick = close, modifier = Modifier.fillMaxWidth()) { Text("Готово") }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun RecommendationPanel(result: Recommendation, saving: Boolean, save: () -> Unit) {
    result.calculation?.let {
        Text(it.label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
    if (result.garments.isNotEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                result.garments.forEachIndexed { index, garment ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(garment.category, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        Text(garment.description, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
    if (result.takeAlong.isNotEmpty()) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Возьми с собой", style = MaterialTheme.typography.titleMedium)
                result.takeAlong.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }

    var showReasons by rememberSaveable { mutableStateOf(false) }
    if (result.canSave) {
        OutlinedButton(onClick = { showReasons = !showReasons }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showReasons) "Скрыть объяснение" else "Почему такой выбор")
        }
    }
    if (showReasons || !result.canSave) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            result.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            result.calculation?.takeIf { it.details.isNotEmpty() }?.let { calculation ->
                var showCalculation by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { showCalculation = !showCalculation }) {
                    Text(if (showCalculation) "Скрыть расчёт" else "Как посчитано")
                }
                if (showCalculation) calculation.details.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (result.canSave) {
        Button(onClick = save, enabled = !saving, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (saving) "Сохраняем…" else "Сохранить комплект")
        }
    } else {
        StatusNote("Этот вариант нельзя сохранить как готовый комплект.")
    }
}

@Composable
private fun ScreenTitle(title: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun StatusNote(message: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Text(message, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CityDialog(vm: WeatherViewModel, close: () -> Unit) {
    val recent by vm.recentCities.collectAsState()
    AlertDialog(
        onDismissRequest = close,
        containerColor = MaterialTheme.colorScheme.background,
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
private fun TabIcon(index: Int) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val d = size.width
        val stroke = 1.8.dp.toPx()
        when (index) {
            0 -> {
                val roof = Offset(d * 0.5f, d * 0.16f)
                drawLine(color, Offset(d * 0.12f, d * 0.48f), roof, stroke, StrokeCap.Round)
                drawLine(color, roof, Offset(d * 0.88f, d * 0.48f), stroke, StrokeCap.Round)
                drawLine(color, Offset(d * 0.25f, d * 0.45f), Offset(d * 0.25f, d * 0.82f), stroke, StrokeCap.Round)
                drawLine(color, Offset(d * 0.25f, d * 0.82f), Offset(d * 0.75f, d * 0.82f), stroke, StrokeCap.Round)
                drawLine(color, Offset(d * 0.75f, d * 0.82f), Offset(d * 0.75f, d * 0.45f), stroke, StrokeCap.Round)
            }
            1 -> {
                drawCircle(color, radius = d * 0.36f, style = Stroke(stroke))
                drawLine(color, center, Offset(d * 0.5f, d * 0.29f), stroke, StrokeCap.Round)
                drawLine(color, center, Offset(d * 0.67f, d * 0.57f), stroke, StrokeCap.Round)
            }
            else -> {
                drawCircle(color, radius = d * 0.36f, style = Stroke(stroke))
                drawCircle(color, radius = stroke * 0.56f, center = Offset(d * 0.5f, d * 0.34f))
                drawLine(color, Offset(d * 0.5f, d * 0.47f), Offset(d * 0.5f, d * 0.67f), stroke, StrokeCap.Round)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

private fun optionLabel(options: List<Pair<Int, String>>, value: Int): String =
    options.firstOrNull { it.first == value }?.second ?: value.toString()

@Composable
private fun HistoryScreen(vm: WeatherViewModel) {
    val entries by vm.history.collectAsState()
    ScreenTitle("История")
    if (entries.isEmpty()) StatusNote("Пока пусто. На вкладке «Мой выход» можно подобрать одежду и сохранить комплект.")
    entries.forEach { entry ->
        key(entry.id) {
            var expanded by rememberSaveable { mutableStateOf(false) }
            OutlinedCard(onClick = { expanded = !expanded }, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(entry.city, style = MaterialTheme.typography.titleMedium)
                    Text("${entry.activity} · ${optionLabel(DurationOptions, entry.durationMinutes)}")
                    Text(
                        "Выход ${formatTime(entry.startsAt, entry.timezone, "dd.MM HH:mm")} по времени города",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (expanded) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        entry.startsInHours?.let {
                            Text("Начало · ${optionLabel(StartOptions, it)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        val intensity = Intensity.entries.firstOrNull { it.name == entry.intensity }
                        intensity?.let {
                            Text("Интенсивность · ${it.label}", style = MaterialTheme.typography.bodyMedium)
                        }
                        entry.longStops?.let {
                            Text(
                                if (it) "Длительные остановки · Да" else "Длительные остановки · Нет",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Text(
                            "Прогноз загружен ${formatTime(entry.weatherFetchedAt, entry.timezone, "dd.MM.yyyy HH:mm")}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (entry.longStops == null) {
                            Text("Дополнительные параметры в этой записи не сохранены.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(entry.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(if (expanded) "Свернуть" else "Посмотреть комплект", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AboutScreen() {
    ScreenTitle("О приложении")
    Text("«По погоде» подбирает одежду на время выхода и объясняет, какие слои и защиту стоит взять.", style = MaterialTheme.typography.bodyLarge)
    Text("Версия 0.4.0", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    Text("Прогноз, настройки, недавние города и сохранённые комплекты остаются на устройстве. История показывает последние 20 комплектов.")
    Text("Для холодной погоды используются уравнения IREQ для сухой одежды в тени. Для тёплой действуют оценочные правила. Осадки влияют на выбор защиты. Теплоизоляция типовых комплектов оценочная, а комфорт зависит от человека и условий.")
    val uriHandler = LocalUriHandler.current
    Text("Источники", style = MaterialTheme.typography.titleMedium)
    Column {
        TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/") }) {
            Text("Прогноз Open‑Meteo")
        }
        TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/en/docs/geocoding-api") }) {
            Text("Поиск городов · Open‑Meteo / GeoNames")
        }
        TextButton(onClick = { uriHandler.openUri("https://doi.org/10.3390/ijerph22081188") }) {
            Text("Уравнения расчёта IREQ")
        }
    }
    Text("Сабадырь Богдан Павлович\nКТбо3-6 · ИКТИБ · Таганрог", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
