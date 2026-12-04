package ru.sabadyr.weatherwear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import ru.sabadyr.weatherwear.domain.Activity
import ru.sabadyr.weatherwear.domain.Intensity
import ru.sabadyr.weatherwear.domain.Outing

private val StartOptions = listOf(0 to "Сейчас", 60 to "Через час", 180 to "Через 3 часа")
private val DurationOptions = listOf(15, 30, 60, 120, 240).map { it to durationText(it) }
private const val SliderStepMinutes = 5
private val TrainingOptions = Activity.entries.filter { it.isTraining }.map { it to it.label }
private val MainActivities = Activity.entries.filterNot { it.isTraining }.map { it to it.label } +
    (Activity.RUN to "Тренируюсь")
private enum class OutingSection { TIME, ACTIVITY }
private val DraftSaver = listSaver<Outing, Any>(
    save = { listOf(it.activity.name, it.intensity.name, it.startsInMinutes, it.durationMinutes, it.longStops) },
    restore = { Outing(Activity.valueOf(it[0] as String), Intensity.valueOf(it[1] as String),
        it[2] as Int, it[3] as Int, it[4] as Boolean) },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OutingEditor(initial: Outing, now: Long, zone: String, onApply: (Outing) -> Unit, close: () -> Unit) {
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(initial) }
    var lastTraining by rememberSaveable {
        mutableStateOf(if (initial.activity.isTraining) initial.activity.name else Activity.RUN.name)
    }
    val palette = LocalPlanetarium.current
    var section by rememberSaveable { mutableStateOf(OutingSection.TIME) }
    val reset = {
        draft = Outing()
        lastTraining = Activity.RUN.name
    }
    WeatherSheet(close, legacyColor = MaterialTheme.colorScheme.background) { dismiss ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Настроить выход", style = if (palette == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium)
            val start = draft.startsAt(now)
            val end = start + draft.durationMinutes * 60L
            if (palette != null) {
                OutingTimeline(start, end, zone, palette)
                WeatherChoices(listOf(OutingSection.TIME to "Время", OutingSection.ACTIVITY to "Активность"), section, 2) { section = it }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (palette == null) {
                    Text("Выход ${formatTime(start, zone, "dd.MM HH:mm")} · Возвращение ${formatTime(end, zone, "dd.MM HH:mm")}",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (palette == null || section == OutingSection.TIME) {
                    TimeControl("Через сколько выйти", draft.startsInMinutes, Outing.startRange, StartOptions) {
                        draft = draft.copy(startsInMinutes = it)
                    }
                    TimeControl("Сколько буду на улице", draft.durationMinutes, Outing.durationRange, DurationOptions) {
                        draft = draft.copy(durationMinutes = it)
                    }
                }
                if (palette == null || section == OutingSection.ACTIVITY) {
                    if (palette == null) Text("Активность", style = MaterialTheme.typography.titleSmall)
                    ChoiceRow(MainActivities, if (draft.activity.isTraining) Activity.RUN else draft.activity) {
                        val activity = if (it == Activity.RUN) Activity.valueOf(lastTraining) else it
                        val intensity = if (activity == Activity.OUTDOOR_WORK && draft.activity != activity) Intensity.MODERATE
                            else draft.intensity
                        draft = draft.copy(activity = activity, intensity = intensity)
                    }
                    if (draft.activity.isTraining) {
                        Text("Вид тренировки", style = MaterialTheme.typography.titleSmall)
                        ChoiceRow(TrainingOptions, draft.activity) {
                            lastTraining = it.name
                            draft = draft.copy(activity = it)
                        }
                    }
                    if (draft.activity.adjustable) {
                        Text("Интенсивность", style = MaterialTheme.typography.titleSmall)
                        ChoiceRow(Intensity.entries.map { it to it.label }, draft.intensity) {
                            draft = draft.copy(intensity = it)
                        }
                        if (draft.activity == Activity.OUTDOOR_WORK) {
                            Text(when (draft.intensity) {
                                Intensity.LIGHT -> "В основном стою или выполняю лёгкие задачи."
                                Intensity.MODERATE -> "Ровная работа с движением, например в огороде."
                                Intensity.HIGH -> "Часто поднимаю и переношу тяжести."
                            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Длительные остановки", style = MaterialTheme.typography.titleSmall)
                            Text("Учесть запасной слой", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = draft.longStops, onCheckedChange = { draft = draft.copy(longStops = it) },
                            modifier = Modifier.semantics { contentDescription = "Длительные остановки" })
                    }
                }
                if (palette == null) {
                    TextButton(onClick = reset, enabled = draft != Outing()) { Text("Сбросить время и активность") }
                }
            }
            if (palette == null) {
                Button(onClick = { onApply(draft); dismiss() }, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text("Готово")
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = reset, enabled = draft != Outing(), modifier = Modifier.weight(1f)) { Text("Сбросить") }
                    Button(onClick = { onApply(draft); dismiss() }, modifier = Modifier.weight(1.7f),
                        shape = RoundedCornerShape(15.dp)) { Text("Готово") }
                }
            }
        }
    }
}

@Composable
private fun OutingTimeline(start: Long, end: Long, zone: String, palette: PlanetariumPalette) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = palette.accent.copy(alpha = .10f)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Выход", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                Text(formatTime(start, zone, "dd.MM · HH:mm"), style = MaterialTheme.typography.titleSmall)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Возвращение", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                Text(formatTime(end, zone, "dd.MM · HH:mm"), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun TimeControl(
    title: String,
    minutes: Int,
    range: IntRange,
    shortcuts: List<Pair<Int, String>>,
    onSelect: (Int) -> Unit,
) {
    var manual by rememberSaveable { mutableStateOf(false) }
    val palette = LocalPlanetarium.current
    val controls: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(if (palette == null) 0.dp else 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { manual = true }, modifier = Modifier.semantics { contentDescription = "$title. Ввести вручную" }) {
                    Text("Ввести · ${durationText(minutes)}")
                }
            }
            if (palette == null) ChoiceRow(shortcuts, minutes, onSelect) else WeatherChoices(shortcuts, minutes, 3, onSelect)
            Slider(
                value = minutes.toFloat(),
                onValueChange = { value ->
                    val steps = ((value - range.first) / SliderStepMinutes).roundToInt()
                    onSelect((range.first + steps * SliderStepMinutes).coerceIn(range))
                },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                modifier = Modifier.semantics { contentDescription = title },
            )
        }
    }
    if (palette == null) controls() else Surface(shape = RoundedCornerShape(19.dp), color = palette.void.copy(alpha = .32f)) {
        controls()
    }
    if (manual) {
        ManualTimeDialog(title, minutes, range, select = {
            onSelect(it)
        }, dismiss = { manual = false })
    }
}

@Composable
private fun ManualTimeDialog(title: String, total: Int, range: IntRange, select: (Int) -> Unit, dismiss: () -> Unit) {
    var hours by rememberSaveable { mutableStateOf((total / 60).toString()) }
    var minutes by rememberSaveable { mutableStateOf((total % 60).toString()) }
    val value = minutesFromFields(hours, minutes)
    val valid = value != null && value in range
    WeatherPrompt(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeFields(hours, minutes, { hours = it }, { minutes = it })
                if (!valid) Text("От ${durationText(range.first)} до ${durationText(range.last)}. Минуты от 0 до 59.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { exit ->
            TextButton(onClick = { value?.let(select); exit() }, enabled = valid) { Text("Применить") }
        },
        dismissButton = { exit -> TextButton(onClick = exit) { Text("Отмена") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    if (LocalPlanetarium.current != null) {
        WeatherChoices(options, selected, 2, onSelect)
        return
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

internal fun durationText(minutes: Int): String = when {
    minutes < 60 -> "$minutes мин"
    minutes % 60 == 0 -> "${minutes / 60} ч"
    else -> "${minutes / 60} ч ${minutes % 60} мин"
}

internal fun startDelayText(minutes: Int): String = if (minutes == 0) "Сейчас" else "Через ${durationText(minutes)}"
