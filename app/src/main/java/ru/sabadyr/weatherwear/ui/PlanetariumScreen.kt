package ru.sabadyr.weatherwear.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import ru.sabadyr.weatherwear.CityDialog
import ru.sabadyr.weatherwear.WeatherViewModel
import ru.sabadyr.weatherwear.domain.ClothingCatalog
import ru.sabadyr.weatherwear.domain.Forecast
import ru.sabadyr.weatherwear.domain.Garment
import ru.sabadyr.weatherwear.domain.Outing
import ru.sabadyr.weatherwear.domain.Recommendation
import ru.sabadyr.weatherwear.domain.WeatherPoint
import ru.sabadyr.weatherwear.domain.breakAdviceFor

private enum class PlanetariumPanel { CITY, FORECAST, OUTING, TIMER }

@Composable
internal fun PlanetariumScreen(vm: WeatherViewModel, scene: WeatherScene?, scroll: LazyListState, modifier: Modifier) {
    val palette = checkNotNull(LocalPlanetarium.current)
    var panel by rememberSaveable { mutableStateOf<PlanetariumPanel?>(null) }
    val forecast = vm.forecast
    val outing = vm.outing
    val points = vm.selectedWeather
    val recommendation = vm.recommendation
    LazyColumn(
        modifier = modifier, state = scroll,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
    ) {
        item("city") {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    InstrumentButton(
                        onClick = { panel = PlanetariumPanel.CITY }, enabled = vm.ready,
                        modifier = Modifier.weight(1f), contentPadding = PaddingValues(end = 8.dp),
                    ) {
                        Text("${vm.city.name}  ▾", fontFamily = DomeSerif, fontSize = 35.sp,
                            lineHeight = 37.sp, color = palette.ink, modifier = Modifier.fillMaxWidth())
                    }
                    InstrumentButton(vm::refresh, enabled = vm.ready && !vm.loading) {
                        Text("Обновить", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (vm.city.locationDetail.isNotBlank()) {
                    Text(vm.city.locationDetail, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
                if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        item("instrument") {
            AtmosphericReading(forecast, scene)
        }
        item("departure") {
            DepartureTrack(
                outing, forecast, points, vm.ready, vm.now, vm.weatherRefreshFailed,
                edit = { panel = PlanetariumPanel.OUTING },
                details = { panel = PlanetariumPanel.FORECAST },
            )
        }
        item("clothes") {
            val advice = recommendation?.breakAdvice ?: breakAdviceFor(outing, points)
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Что надеть", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    InstrumentButton({ panel = PlanetariumPanel.TIMER }) { Text("Таймер перерыва") }
                }
                advice?.let { Text(it, color = palette.accent, style = MaterialTheme.typography.bodyMedium) }
                if (recommendation != null) {
                    OutfitOverview(recommendation, vm.saving, vm::saveRecommendation)
                } else {
                    Text(
                        if (vm.loading) "Загружаем прогноз для подбора."
                        else "Комплект появится, когда будет прогноз на всё время выхода.",
                        color = palette.muted,
                    )
                }
            }
        }
    }
    val close = { panel = null }
    when (panel) {
        PlanetariumPanel.CITY -> CityDialog(vm) { vm.closeCitySearch(); close() }
        PlanetariumPanel.FORECAST -> forecast?.let { PlanetariumForecastSheet(it, points, vm.usingSavedForecast, close) }
        PlanetariumPanel.OUTING -> OutingEditor(outing, vm.now, forecast?.timezone ?: vm.city.timezone, vm::updateOuting, close)
        PlanetariumPanel.TIMER -> BreakTimerDialog(outing.startsInMinutes, close)
        null -> Unit
    }
}

@Composable
private fun AtmosphericReading(forecast: Forecast?, scene: WeatherScene?) {
    val palette = checkNotNull(LocalPlanetarium.current)
    var drag by remember { mutableFloatStateOf(0f) }
    val easedDrag by animateFloatAsState(drag, spring(dampingRatio = .88f, stiffness = 265f), label = "Параллакс")
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 260.dp).padding(bottom = 14.dp)) {
        val wide = maxWidth >= 350.dp
        val artwork = Modifier.align(Alignment.TopEnd).fillMaxWidth(if (wide) .84f else .93f).aspectRatio(1.05f)
            .padding(start = 8.dp)
            .graphicsLayer { alpha = if (scene?.condition == SkyCondition.FOG) .47f else 1f }
            .pointerInput(scene) {
                detectHorizontalDragGestures(onDragEnd = { drag = 0f }, onDragCancel = { drag = 0f }) { change, amount ->
                    change.consume()
                    drag = (drag + amount * .0043f).coerceIn(-1f, 1f)
                }
            }
        WeatherHeroArt(scene, artwork) { easedDrag }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 28.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (forecast == null || scene == null) {
                Text("Ожидаем прогноз", style = MaterialTheme.typography.headlineLarge, color = palette.ink)
            } else {
                val point = forecast.current
                Telemetry("Наблюдение · ${formatTime(point.time, forecast.timezone, "HH:mm")}", palette.accent)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${point.temperature.roundToInt()}°", color = palette.ink, fontSize = 68.sp,
                        lineHeight = 72.sp, letterSpacing = (-2).sp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(scene.condition.label, style = MaterialTheme.typography.titleMedium, color = palette.ink)
                        Text("Ощущается ${point.apparent.roundToInt()}°", style = MaterialTheme.typography.bodySmall,
                            color = palette.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun DepartureTrack(
    outing: Outing,
    forecast: Forecast?,
    points: List<WeatherPoint>,
    enabled: Boolean,
    now: Long,
    refreshFailed: Boolean,
    edit: () -> Unit,
    details: () -> Unit,
) {
    val palette = checkNotNull(LocalPlanetarium.current)
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = palette.rim)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Telemetry("Мой выход", palette.accent)
                Text(outing.activity.label, style = MaterialTheme.typography.titleMedium)
            }
            InstrumentButton(edit, enabled) { Text("Изменить") }
        }
        val extras = listOfNotNull(outing.intensity.label.takeIf { outing.activity.adjustable },
            "С остановками".takeIf { outing.longStops })
        Text((listOf(startDelayText(outing.startsInMinutes), durationText(outing.durationMinutes)) + extras).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = palette.muted)
        if (forecast != null && points.isNotEmpty()) {
            val start = outing.startsAt(now)
            val zone = forecast.timezone
            val end = start + outing.durationMinutes * 60L
            val time = "${formatTime(start, zone, "HH:mm")}–${formatTime(end, zone, "HH:mm")}"
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Telemetry("Прогноз · $time", palette.accent)
                    Text(temperatureRange(points, WeatherPoint::temperature),
                        color = palette.ink, fontSize = 22.sp)
                }
                InstrumentButton(details) { Text("Подробности прогноза") }
            }
        } else if (forecast != null) {
            Text("Прогноз не покрывает весь выход. Обнови погоду или измени время выхода.",
                color = palette.muted, style = MaterialTheme.typography.bodySmall)
            InstrumentButton(details) { Text("Подробности прогноза") }
        }
        if (refreshFailed) {
            Text(
                if (forecast == null) "Не удалось загрузить погоду. Проверь подключение и нажми «Обновить»."
                else "Не удалось обновить погоду. Показаны сохранённые данные.",
                color = palette.muted, style = MaterialTheme.typography.bodySmall,
            )
        }
        HorizontalDivider(color = palette.rim.copy(alpha = .63f), modifier = Modifier.padding(top = 7.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutfitOverview(result: Recommendation, saving: Boolean, save: () -> Unit) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val groups = result.garments
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 310.dp || LocalDensity.current.fontScale > 1.2f) 1 else 2
        FlowRow(
            Modifier.fillMaxWidth(), maxItemsInEachRow = columns,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { group ->
                OutfitTile(group, Modifier.weight(1f).fillMaxRowHeight(1f)) { selectedCategory = group.category }
            }
        }
    }
    if (result.packing.isNotEmpty()) {
        HorizontalDivider(color = palette.rim)
        Text("Возьми с собой", style = MaterialTheme.typography.headlineSmall)
        result.packing.forEach { suggestion ->
            Text(suggestion.label, color = palette.accent, style = MaterialTheme.typography.labelLarge)
            suggestion.items.forEach { item -> GarmentStation(item.id, thumbnailSize = 48.dp) }
        }
    }
    if (result.canSave) {
        Button(
            onClick = save, enabled = !saving, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text(if (saving) "Сохраняем…" else "Сохранить комплект") }
    } else {
        Text("Этот комплект пока нельзя сохранить.", color = palette.muted)
    }
    RecommendationDetails(result.explanation, result.calculation?.sections.orEmpty())

    groups.firstOrNull { it.category == selectedCategory }?.let { group ->
        WeatherSheet(close = { selectedCategory = null }) { dismiss ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.category, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    InstrumentButton(dismiss) { Text("Закрыть") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    GarmentReadout(group)
                }
            }
        }
    }
}

@Composable
private fun OutfitTile(group: Garment, modifier: Modifier, open: () -> Unit) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val first = group.itemIds.firstOrNull()
    val more = (group.itemIds.size - 1).coerceAtLeast(0) + group.alternatives.values.sumOf { it.size }
    Surface(
        onClick = open,
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = palette.void.copy(alpha = .46f),
        border = BorderStroke(1.dp, palette.rim.copy(alpha = .57f)),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(group.category, Modifier.weight(1f), color = palette.accent,
                    style = MaterialTheme.typography.labelLarge)
                Text("›", color = palette.accent, fontSize = 19.sp, lineHeight = 19.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                first?.let(::garmentPhoto)?.let { image ->
                    Image(painterResource(image), contentDescription = null,
                        modifier = Modifier.size(43.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                }
                Text(
                    first?.let { ClothingCatalog.item(it).name } ?: group.description,
                    color = palette.ink, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            if (more > 0) Text("Ещё $more", color = palette.muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun GarmentReadout(group: Garment) {
    if (group.itemIds.isEmpty()) {
        Text(group.description, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
    } else {
        group.itemIds.forEach { id ->
            GarmentStation(id)
            group.alternatives[id].orEmpty().forEach { alternate ->
                Text("или", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                GarmentStation(alternate)
            }
        }
    }
}

@Composable
private fun GarmentStation(id: String, thumbnailSize: Dp = 92.dp) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val item = ClothingCatalog.item(id)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        garmentPhoto(id)?.let { image ->
            Image(painterResource(image), contentDescription = null,
                modifier = Modifier.size(thumbnailSize).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
        }
        Text(item.name, Modifier.weight(1f).padding(vertical = 6.dp),
            color = palette.ink, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanetariumForecastSheet(forecast: Forecast, points: List<WeatherPoint>, saved: Boolean, close: () -> Unit) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val visible = points.ifEmpty { listOf(forecast.current) }
    val wind = visible.maxOf { it.wind }.roundToInt()
    val gusts = visible.maxOf { it.gusts }.roundToInt()
    val minHumidity = visible.minOf { it.humidity }
    val maxHumidity = visible.maxOf { it.humidity }
    val humidity = if (minHumidity == maxHumidity) "$minHumidity%" else "$minHumidity–$maxHumidity%"
    val at = formatTime(forecast.fetchedAt, forecast.timezone, "dd.MM HH:mm")
    val source = if (saved) "Сохранённый прогноз" else "Open‑Meteo"
    WeatherSheet(close) { dismiss ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Подробности прогноза", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                InstrumentButton(dismiss) { Text("Закрыть") }
            }
            Text(temperatureRange(visible, WeatherPoint::temperature), color = palette.ink, fontFamily = DomeSerif,
                fontSize = 56.sp, lineHeight = 58.sp)
            val condition = weatherAppearance(visible.first()).condition.label
            Text(if (points.isEmpty()) condition else "На старте · $condition", color = palette.accent)
            val facts = buildList {
                add("Ощущается" to temperatureRange(visible, WeatherPoint::apparent))
                add("Ветер" to if (points.isEmpty()) "$wind м/с" else "до $wind м/с")
                add("Порывы" to "до $gusts м/с")
                add("Влажность" to humidity)
                if (points.isNotEmpty()) add("Вероятность осадков" to "до ${points.maxOf { it.rainProbability }}%")
            }
            FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.forEach { (label, value) ->
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(15.dp), color = palette.void.copy(alpha = .46f)) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(label, color = palette.muted, style = MaterialTheme.typography.labelMedium)
                            Text(value, color = palette.ink, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Text("$source · $at", color = palette.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Telemetry(text: String, color: Color) {
    Text(text, color = color, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun InstrumentButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 11.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(if (pressed) .974f else 1f, spring(stiffness = 510f), label = "Нажатие")
    val lift by animateFloatAsState(if (hovered) -2f else 0f, spring(stiffness = 470f), label = "Наведение")
    TextButton(onClick, modifier.heightIn(min = 48.dp).graphicsLayer {
        scaleX = scale; scaleY = scale; translationY = lift.dp.toPx()
    },
        enabled = enabled, interactionSource = interaction, contentPadding = contentPadding,
        shape = RoundedCornerShape(13.dp), content = content)
}

@Composable
internal fun PlanetariumDock(tab: Int, select: (Int) -> Unit, icon: @Composable (Int) -> Unit) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val position by animateFloatAsState(tab.toFloat(), spring(dampingRatio = .86f, stiffness = 330f), label = "Положение вкладки")
    Box(Modifier.fillMaxWidth().windowInsetsPadding(NavigationBarDefaults.windowInsets).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Surface(color = palette.metal.copy(alpha = .90f), contentColor = palette.ink,
            shape = RoundedCornerShape(25.dp), border = BorderStroke(.85.dp, palette.rim.copy(alpha = .65f))) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(4.dp).drawWithCache {
                val slot = size.width / 3f
                val inset = 2.dp.toPx()
                val radius = CornerRadius(19.dp.toPx())
                onDrawBehind {
                    val stretch = (abs(position - tab) * slot * .12f).coerceAtMost(slot * .15f)
                    val width = (slot - inset * 2f + stretch).coerceIn(0f, size.width)
                    val left = (slot * (position + .5f) - width * .5f).coerceIn(0f, size.width - width)
                    drawRoundRect(palette.accent.copy(alpha = .15f), Offset(left, inset),
                        Size(width, (size.height - inset * 2f).coerceAtLeast(0f)), radius)
                }
            },
        ) {
            listOf("Мой выход", "История", "Настройки").forEachIndexed { index, label ->
                val selected = tab == index
                val ink = if (selected) palette.accent else palette.muted
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val active by animateFloatAsState(if (!selected && hovered) .38f else 0f,
                    spring(stiffness = 410f), label = "Подсветка вкладки")
                val movement by animateFloatAsState(if (selected || hovered) -2f else 0f,
                    spring(stiffness = 410f), label = "Подъём вкладки")
                Column(
                    Modifier.weight(1f).heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(20.dp)).hoverable(interaction)
                        .selectable(selected, role = Role.Tab, onClick = { select(index) })
                        .background(palette.accent.copy(alpha = (.15f * active).coerceIn(0f, 1f)))
                        .padding(vertical = 8.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Box(Modifier.graphicsLayer { translationY = movement.dp.toPx() }) {
                        CompositionLocalProvider(LocalContentColor provides ink) { icon(index) }
                    }
                    Text(label, color = ink, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
        }
    }
}
