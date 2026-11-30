package ru.sabadyr.weatherwear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Настроить выход", style = MaterialTheme.typography.headlineSmall)
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val start = draft.startsAt(now)
                val end = start + draft.durationMinutes * 60L
                Text("Выход ${formatTime(start, zone, "dd.MM HH:mm")} · Возвращение ${formatTime(end, zone, "dd.MM HH:mm")}",
                    style = MaterialTheme.typography.bodySmall)
                TimeControl("Через сколько выйти", draft.startsInMinutes, Outing.startRange, StartOptions) {
                    draft = draft.copy(startsInMinutes = it)
                }
                TimeControl("Сколько буду на улице", draft.durationMinutes, Outing.durationRange, DurationOptions) {
                    draft = draft.copy(durationMinutes = it)
                }
                Text("Активность", style = MaterialTheme.typography.titleSmall)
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
                TextButton(onClick = {
                    draft = Outing()
                    lastTraining = Activity.RUN.name
                }, enabled = draft != Outing()) { Text("Сбросить время и активность") }
            }
            Button(onClick = { onApply(draft); close() }, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Text("Готово")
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
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { manual = true }, modifier = Modifier.semantics { contentDescription = "$title. Ввести вручную" }) {
                Text("Ввести · ${durationText(minutes)}")
            }
        }
        ChoiceRow(shortcuts, minutes, onSelect)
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
    if (manual) {
        ManualTimeDialog(title, minutes, range, select = {
            onSelect(it)
            manual = false
        }, dismiss = { manual = false })
    }
}

@Composable
private fun ManualTimeDialog(title: String, total: Int, range: IntRange, select: (Int) -> Unit, dismiss: () -> Unit) {
    var hours by rememberSaveable { mutableStateOf((total / 60).toString()) }
    var minutes by rememberSaveable { mutableStateOf((total % 60).toString()) }
    val value = minutesFromFields(hours, minutes)
    val valid = value != null && value in range
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeFields(hours, minutes, { hours = it }, { minutes = it })
                if (!valid) Text("От ${durationText(range.first)} до ${durationText(range.last)}. Минуты от 0 до 59.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClick = { value?.let(select) }, enabled = valid) { Text("Применить") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Отмена") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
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
