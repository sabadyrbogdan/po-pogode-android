package ru.sabadyr.weatherwear.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val ClockLimitMinutes = 24 * 60
private val BreakPresets = listOf(30, 60, 120).map { it to durationText(it) }

internal fun breakTimerSeconds(breakMinutes: Int?, minutesBeforeOuting: Int): Int? {
    if (breakMinutes == null || breakMinutes !in 1..ClockLimitMinutes ||
        minutesBeforeOuting !in 0..ClockLimitMinutes - breakMinutes) return null
    return (breakMinutes + minutesBeforeOuting) * 60
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BreakTimerDialog(startsInMinutes: Int, close: () -> Unit) {
    val context = LocalContext.current
    var hours by rememberSaveable { mutableStateOf("1") }
    var minutes by rememberSaveable { mutableStateOf("0") }
    var includeDelay by rememberSaveable { mutableStateOf(false) }
    var launchFailed by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    val length = minutesFromFields(hours, minutes)
    val delay = if (includeDelay) startsInMinutes else 0
    val seconds = breakTimerSeconds(length, delay)
    val palette = LocalPlanetarium.current
    val selectPreset: (Int) -> Unit = {
        hours = (it / 60).toString()
        minutes = (it % 60).toString()
        custom = false
    }

    WeatherPrompt(
        onDismissRequest = close,
        title = { Text("Таймер перерыва") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (palette == null) Text("Через сколько напомнить")
                if (palette != null) {
                    val remaining = seconds?.div(60)
                    val readout = if (remaining == null) "—" else
                        (remaining / 60).toString().padStart(2, '0') + ":" + (remaining % 60).toString().padStart(2, '0')
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = palette.accent.copy(alpha = .085f)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            TimerGlass(palette)
                            Column {
                                Text(readout, color = palette.ink, fontSize = 44.sp, lineHeight = 48.sp)
                                Text("До сигнала", color = palette.muted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    WeatherChoices(BreakPresets, length, 3, selectPreset)
                    TextButton(onClick = { custom = !custom }) { Text(if (custom) "Свернуть ввод" else "Своё время") }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((preset, title) in BreakPresets) {
                            FilterChip(selected = length == preset, onClick = { selectPreset(preset) }, label = { Text(title) })
                        }
                    }
                }
                if (palette == null || custom) {
                    TimeFields(hours, minutes, { hours = it }, { minutes = it })
                }
                if (startsInMinutes > 0) {
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(value = includeDelay, role = Role.Checkbox, onValueChange = { includeDelay = it })
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = includeDelay, onCheckedChange = null)
                        Text("Прибавить время до выхода · ${durationText(startsInMinutes)}")
                    }
                }
                when {
                    seconds != null -> if (palette == null) Text("До сигнала · ${durationText(seconds / 60)}")
                    delay > 0 -> Text("Отсчёт вместе со временем до выхода должен быть от 1 минуты до 24 часов.")
                    else -> Text("Укажи от 1 минуты до 24 часов. В поле «Минуты» — от 0 до 59.")
                }
                Text("Звук выбирается в «Часах». Там же можно остановить таймер.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (launchFailed) {
                    Text("Не удалось запустить таймер. Его можно поставить вручную в приложении «Часы».",
                        color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { dismiss ->
            val launch: () -> Unit = action@{
                val timerSeconds = seconds ?: return@action
                val timer = Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, timerSeconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Перерыв · По погоде")
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                try {
                    context.startActivity(timer)
                    dismiss()
                } catch (_: ActivityNotFoundException) {
                    launchFailed = true
                } catch (_: SecurityException) {
                    launchFailed = true
                }
            }
            if (palette == null) TextButton(onClick = launch, enabled = seconds != null) { Text("Запустить") }
            else Button(onClick = launch, enabled = seconds != null, shape = RoundedCornerShape(15.dp)) { Text("Запустить") }
        },
        dismissButton = { dismiss -> TextButton(onClick = dismiss) { Text("Отмена") } },
    )
}

@Composable
private fun TimerGlass(palette: PlanetariumPalette) {
    Canvas(Modifier.size(59.dp, 72.dp)) {
        val w = size.width
        val h = size.height
        val glass = Path().apply {
            moveTo(w * .24f, h * .12f)
            cubicTo(w * .24f, h * .34f, w * .48f, h * .43f, w * .48f, h * .50f)
            cubicTo(w * .48f, h * .58f, w * .24f, h * .66f, w * .24f, h * .88f)
            lineTo(w * .76f, h * .88f)
            cubicTo(w * .76f, h * .66f, w * .52f, h * .58f, w * .52f, h * .50f)
            cubicTo(w * .52f, h * .43f, w * .76f, h * .34f, w * .76f, h * .12f)
            close()
        }
        val light = Brush.horizontalGradient(listOf(palette.accent.copy(alpha = .46f),
            palette.flare.copy(alpha = .17f), Color.Transparent))
        drawPath(glass, light)
        drawPath(glass, palette.accent.copy(alpha = .63f), style = Stroke(1.dp.toPx()))
        val sand = Path().apply {
            moveTo(w * .29f, h * .85f)
            quadraticTo(w * .49f, h * .61f, w * .71f, h * .85f)
            close()
        }
        drawPath(sand, Brush.verticalGradient(listOf(palette.accent, palette.flare), h * .65f, h * .88f))
        for (height in listOf(.10f, .90f)) {
            drawLine(palette.accent, Offset(w * .16f, h * height), Offset(w * .84f, h * height),
                2.dp.toPx(), StrokeCap.Round)
        }
    }
}
