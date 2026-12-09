package ru.sabadyr.weatherwear

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import ru.sabadyr.weatherwear.domain.*
import ru.sabadyr.weatherwear.ui.ForecastCard
import ru.sabadyr.weatherwear.ui.IceIntro
import ru.sabadyr.weatherwear.ui.LocalPlanetarium
import ru.sabadyr.weatherwear.ui.PlanetariumDock
import ru.sabadyr.weatherwear.ui.PlanetariumScreen
import ru.sabadyr.weatherwear.ui.PlanetariumSky
import ru.sabadyr.weatherwear.ui.WeatherPrompt
import ru.sabadyr.weatherwear.ui.WeatherTheme
import ru.sabadyr.weatherwear.ui.WeatherBackdrop
import ru.sabadyr.weatherwear.ui.WeatherForecastSheet
import ru.sabadyr.weatherwear.ui.WeatherStyle
import ru.sabadyr.weatherwear.ui.WeatherScene
import ru.sabadyr.weatherwear.ui.garmentPhoto
import ru.sabadyr.weatherwear.ui.OutingEditor
import ru.sabadyr.weatherwear.ui.BreakTimerDialog
import ru.sabadyr.weatherwear.ui.DetailCard
import ru.sabadyr.weatherwear.ui.DetailToggle
import ru.sabadyr.weatherwear.ui.HistoryRecordSheet
import ru.sabadyr.weatherwear.ui.RecommendationDetails
import ru.sabadyr.weatherwear.ui.durationText
import ru.sabadyr.weatherwear.ui.startDelayText
import ru.sabadyr.weatherwear.ui.observedWeatherScene
import ru.sabadyr.weatherwear.ui.restoreWeatherStyle
import ru.sabadyr.weatherwear.ui.formatTime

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
            WeatherApp(playIntro, splashDismissed, lifecycle)
        }
    }
}

@Composable
private fun WeatherApp(
    playIntro: Boolean,
    splashDismissed: State<Boolean>,
    hostLifecycle: Lifecycle,
    vm: WeatherViewModel = viewModel(),
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val outingScroll = rememberScrollState()
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    var style by remember(preferences) {
        val stored = preferences.getString("weather_style", null)
        mutableStateOf(restoreWeatherStyle(stored, preferences.getBoolean("weather_scene", false)))
    }
    val observed = vm.forecast?.let { observedWeatherScene(it, vm.now) }
    var previousScene by remember { mutableStateOf<WeatherScene?>(null) }
    SideEffect { if (observed != null || !vm.loading) previousScene = observed }
    val scene = if (style == WeatherStyle.MATTE) null else observed ?: previousScene.takeIf { vm.loading }
    LaunchedEffect(vm, hostLifecycle) {
        hostLifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                vm.refreshIfDue()
                delay(60_000)
            }
        }
    }
    var playIce by remember { mutableStateOf(playIntro) }
    var introCount by remember { mutableIntStateOf(0) }
    val previewReady = remember { mutableStateOf(true) }
    val planetariumScroll = rememberLazyListState()
    WeatherTheme(scene, style) {
        Box(Modifier.fillMaxSize()) {
            when (style) {
                WeatherStyle.ATMOSPHERIC -> PlanetariumSky(scene, Modifier.matchParentSize(), moving = !playIce,
                    subdued = tab != 0)
                WeatherStyle.ILLUSTRATED -> WeatherBackdrop(scene, style, animate = tab == 0,
                    scroll = { if (tab == 0) outingScroll.value else 0 }, modifier = Modifier.matchParentSize())
                WeatherStyle.MATTE -> Unit
            }
            AppTabs(vm, tab, { tab = it }, outingScroll, style,
                planetarium = { modifier -> PlanetariumScreen(vm, observed, planetariumScroll, modifier) },
                replay = {
                    planetariumScroll.requestScrollToItem(0)
                    tab = 0
                    introCount++
                    playIce = true
                },
            ) { selected ->
                style = selected
                preferences.edit().putString("weather_style", selected.name).apply()
            }
            if (playIce) {
                key(introCount) {
                    IceIntro(if (introCount == 0) splashDismissed else previewReady, Modifier.matchParentSize()) {
                        playIce = false
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTabs(
    vm: WeatherViewModel,
    tab: Int,
    selectTab: (Int) -> Unit,
    outingScroll: ScrollState,
    style: WeatherStyle,
    planetarium: @Composable (Modifier) -> Unit,
    replay: () -> Unit,
    onStyleChange: (WeatherStyle) -> Unit,
) {
    val hasScene = style != WeatherStyle.MATTE
    val historyScroll = rememberScrollState()
    val aboutScroll = rememberScrollState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.notices.collect { snackbar.showSnackbar(it) }
    }
    Scaffold(
        containerColor = if (hasScene) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (style == WeatherStyle.ATMOSPHERIC) {
                PlanetariumDock(tab, selectTab) { TabIcon(it) }
            } else {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (hasScene) .93f else 1f),
                    tonalElevation = 0.dp,
                ) {
                    listOf("Мой выход", "История", "Настройки").forEachIndexed { index, title ->
                        NavigationBarItem(selected = tab == index, onClick = { selectTab(index) },
                            icon = { TabIcon(index) }, label = { Text(title) })
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (style == WeatherStyle.ATMOSPHERIC && tab == 0) {
                planetarium(Modifier.widthIn(max = 560.dp).fillMaxSize())
            } else {
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth()
                        .verticalScroll(when (tab) { 0 -> outingScroll; 1 -> historyScroll; else -> aboutScroll })
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (tab) {
                        0 -> OutingScreen(vm, style)
                        1 -> HistoryScreen(vm)
                        else -> SettingsScreen(style, onStyleChange, replay)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun OutingScreen(vm: WeatherViewModel, style: WeatherStyle) {
    var cityDialog by rememberSaveable { mutableStateOf(false) }
    var forecastSheet by rememberSaveable { mutableStateOf(false) }
    var outingEditor by rememberSaveable { mutableStateOf(false) }
    var breakTimer by rememberSaveable { mutableStateOf(false) }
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
            startsAt = outing.startsAt(vm.now),
            durationMinutes = outing.durationMinutes,
            saved = vm.usingSavedForecast,
            hasScene = style != WeatherStyle.MATTE,
        )
        TextButton(onClick = { forecastSheet = true }) { Text("Прогноз погоды") }
        if (forecastSheet) {
            WeatherForecastSheet(forecast, selected, vm.usingSavedForecast, vm.now) { forecastSheet = false }
        }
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
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (style == WeatherStyle.ATMOSPHERIC) .90f else 1f),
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
                add(startDelayText(outing.startsInMinutes))
                add(durationText(outing.durationMinutes))
                if (outing.activity.adjustable) add(outing.intensity.label)
                if (outing.longStops) add("С остановками")
            }
            Text(summary.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Text("Что надеть", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    val result = vm.recommendation
    (result?.breakAdvice ?: breakAdviceFor(outing, selected))?.let { StatusNote(it) }
    OutlinedButton(onClick = { breakTimer = true }) { Text("Таймер перерыва") }
    if (result == null) {
        StatusNote(
            if (vm.loading) "Загружаем прогноз для подбора."
            else "Комплект появится, когда будет прогноз на всё время выхода.",
        )
    } else {
        RecommendationPanel(result, vm.saving, style != WeatherStyle.MATTE, vm::saveRecommendation)
    }

    if (cityDialog) CityDialog(vm) { vm.closeCitySearch(); cityDialog = false }
    if (breakTimer) BreakTimerDialog(outing.startsInMinutes) { breakTimer = false }
    if (outingEditor) OutingEditor(outing, vm.now, forecast?.timezone ?: vm.city.timezone, vm::updateOuting) {
        outingEditor = false
    }
}

@Composable
private fun RecommendationPanel(result: Recommendation, saving: Boolean, showPhotos: Boolean, save: () -> Unit) {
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
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (showPhotos) 9.dp else 3.dp)) {
                        Text(garment.category, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        if (showPhotos && garment.itemIds.isNotEmpty()) {
                            garment.itemIds.forEach { id ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ClothingLine(ClothingCatalog.item(id))
                                    garment.alternatives[id].orEmpty().forEach { alternative ->
                                        Text("или", style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary)
                                        ClothingLine(ClothingCatalog.item(alternative))
                                    }
                                }
                            }
                        } else {
                            Text(garment.description, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
    if (result.takeAlong.isNotEmpty()) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Возьми с собой", style = MaterialTheme.typography.titleMedium)
                if (showPhotos) {
                    result.packing.forEach { suggestion ->
                        Text(suggestion.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        suggestion.items.forEach { item -> ClothingLine(item) }
                    }
                } else {
                    result.takeAlong.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }

    if (result.canSave) {
        Button(onClick = save, enabled = !saving, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (saving) "Сохраняем…" else "Сохранить комплект")
        }
    } else {
        StatusNote("Этот комплект пока нельзя сохранить.")
    }
    RecommendationDetails(result.explanation, result.calculation?.sections.orEmpty())
}

@Composable
private fun ClothingLine(item: ClothingItem) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        garmentPhoto(item.id)?.let { photo ->
            Image(painterResource(photo), contentDescription = null,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
        }
        Text(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
internal fun CityDialog(vm: WeatherViewModel, close: () -> Unit) {
    val recent by vm.recentCities.collectAsState()
    val palette = LocalPlanetarium.current
    val querying = vm.searchQuery.trim().length >= 3
    WeatherPrompt(
        onDismissRequest = close,
        containerColor = MaterialTheme.colorScheme.background,
        title = { Text("Выбери город") },
        text = { dismiss ->
            val choose: (City) -> Unit = { vm.selectCity(it); dismiss() }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (palette == null) {
                    OutlinedTextField(value = vm.searchQuery, onValueChange = vm::searchCities,
                        label = { Text("Название города") }, placeholder = { Text("Минимум 3 буквы") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    TextField(value = vm.searchQuery, onValueChange = vm::searchCities,
                        label = { Text("Название города") }, placeholder = { Text("Минимум 3 буквы") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                        colors = TextFieldDefaults.colors(focusedContainerColor = palette.void.copy(alpha = .52f),
                            unfocusedContainerColor = palette.void.copy(alpha = .52f),
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                }
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (querying) {
                        if (palette == null && recent.isNotEmpty()) {
                            Text("Недавно выбранные", fontWeight = FontWeight.SemiBold)
                            CityOptions(recent, vm.city.id, choose)
                            HorizontalDivider()
                        }
                        Text("Результаты поиска", style = MaterialTheme.typography.titleSmall)
                        if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                        vm.searchMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        vm.searchResults.forEach { CityRow(it, it.id == vm.city.id) { choose(it) } }
                    } else {
                        if (palette != null) CityRow(vm.city, current = true, select = { choose(vm.city) })
                        val recentOptions = recent.filter { palette == null || it.id != vm.city.id }
                        if (recentOptions.isNotEmpty()) {
                            Text("Недавно выбранные", style = MaterialTheme.typography.titleSmall)
                            CityOptions(recentOptions, vm.city.id, choose)
                        }
                        val presets = cities.filter { candidate ->
                            (palette == null || candidate.id != vm.city.id) && recent.none { it.id == candidate.id }
                        }
                        if (presets.isNotEmpty()) {
                            Text("Готовые варианты", style = MaterialTheme.typography.titleSmall)
                            CityOptions(presets, vm.city.id, choose)
                        }
                        Text("Найти другой город можно по названию. Для поиска нужен интернет.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { dismiss -> TextButton(onClick = dismiss) { Text("Закрыть") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CityOptions(options: List<City>, current: String, onChoose: (City) -> Unit) {
    if (LocalPlanetarium.current == null) {
        options.forEach { CityRow(it, it.id == current) { onChoose(it) } }
    } else {
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { city ->
                CityRow(city, false, Modifier.weight(1f)) { onChoose(city) }
            }
        }
    }
}

@Composable
private fun CityRow(city: City, current: Boolean, modifier: Modifier = Modifier, select: () -> Unit) {
    val palette = LocalPlanetarium.current
    val label: @Composable RowScope.() -> Unit = {
        Column(Modifier.weight(1f)) {
            Text(city.name, style = MaterialTheme.typography.titleSmall)
            if (city.locationDetail.isNotBlank()) Text(city.locationDetail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (palette != null && current) {
            Text("Выбран", color = palette.accent, style = MaterialTheme.typography.labelMedium)
        }
    }
    if (palette == null) {
        TextButton(onClick = select, modifier = modifier.fillMaxWidth(), content = label)
    } else {
        Surface(onClick = select, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp),
            color = if (current) palette.accent.copy(alpha = .16f) else palette.void.copy(alpha = .54f),
            border = BorderStroke(1.dp, if (current) palette.accent.copy(alpha = .31f) else palette.rim.copy(alpha = .43f))) {
            Row(Modifier.fillMaxWidth().heightIn(min = if (current) 54.dp else 62.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = label)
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
                drawLine(color, Offset(d * .16f, d * .32f), Offset(d * .84f, d * .32f), stroke, StrokeCap.Round)
                drawLine(color, Offset(d * .16f, d * .68f), Offset(d * .84f, d * .68f), stroke, StrokeCap.Round)
                drawLine(color, Offset(d * .38f, d * .20f), Offset(d * .38f, d * .44f), stroke, StrokeCap.Round)
                drawLine(color, Offset(d * .64f, d * .56f), Offset(d * .64f, d * .80f), stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun HistoryScreen(vm: WeatherViewModel) {
    val entries by vm.history.collectAsState()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    ScreenTitle("История")
    if (entries.isEmpty()) StatusNote("Пока пусто. На вкладке «Мой выход» можно подобрать одежду и сохранить комплект.")
    entries.forEach { entry ->
        key(entry.id) {
            OutlinedCard(onClick = { selectedId = entry.id }, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(entry.city, style = MaterialTheme.typography.titleMedium)
                    Text("${entry.activity} · ${durationText(entry.durationMinutes)}")
                    Text(
                        "Выход ${formatTime(entry.startsAt, entry.timezone, "dd.MM HH:mm")} по времени города",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Посмотреть комплект", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
    entries.firstOrNull { it.id == selectedId }?.let { entry ->
        HistoryRecordSheet(entry) { selectedId = null }
    }
}

@Composable
private fun SettingsScreen(style: WeatherStyle, onStyleChange: (WeatherStyle) -> Unit, replay: () -> Unit) {
    ScreenTitle("Настройки")
    DetailCard {
        Text("Оформление", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup()) {
            WeatherStyle.entries.forEachIndexed { index, option ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = style == option, role = Role.RadioButton, onClick = { onStyleChange(option) })
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = style == option, onClick = null)
                    Column {
                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                        Text(option.description, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (style == WeatherStyle.ATMOSPHERIC && ValueAnimator.areAnimatorsEnabled()) {
            TextButton(onClick = replay) { Text("Посмотреть заставку") }
        }
    }
    DetailCard {
        Text("Данные на устройстве", style = MaterialTheme.typography.titleMedium)
        Text("Настройки, загруженный прогноз, недавние города и сохранённые комплекты хранятся локально.",
            style = MaterialTheme.typography.bodyMedium)
        Text("Во вкладке «История» доступны последние 20 сохранённых комплектов.",
            style = MaterialTheme.typography.bodyMedium)
    }
    var aboutExpanded by rememberSaveable { mutableStateOf(false) }
    DetailToggle("О приложении", aboutExpanded) { aboutExpanded = !aboutExpanded }
    if (aboutExpanded) {
        val uriHandler = LocalUriHandler.current
        DetailCard {
            Text("По погоде · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            Text("Для холодной погоды используются уравнения IREQ для сухой одежды в тени. Для тёплой действуют правила выбора слоёв.",
                style = MaterialTheme.typography.bodyMedium)
            Text("Источники", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
            Text("Сабадырь Богдан Павлович\nКТбо3-6 · ИКТИБ · Таганрог",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
