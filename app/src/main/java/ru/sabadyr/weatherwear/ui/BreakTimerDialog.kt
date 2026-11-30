package ru.sabadyr.weatherwear.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private const val ClockLimitMinutes = 24 * 60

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
    val length = minutesFromFields(hours, minutes)
    val delay = if (includeDelay) startsInMinutes else 0
    val seconds = breakTimerSeconds(length, delay)

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Таймер перерыва") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Через сколько напомнить")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (preset in listOf(30, 60, 120)) {
                        FilterChip(
                            selected = length == preset,
                            onClick = {
                                hours = (preset / 60).toString()
                                minutes = (preset % 60).toString()
                            },
                            label = { Text(durationText(preset)) },
                        )
                    }
                }
                TimeFields(hours, minutes, { hours = it }, { minutes = it })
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
                    seconds != null -> Text("До сигнала · ${durationText(seconds / 60)}")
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
        confirmButton = {
            TextButton(
                enabled = seconds != null,
                onClick = {
                    val timerSeconds = seconds ?: return@TextButton
                    val timer = Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, timerSeconds)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, "Перерыв · По погоде")
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    try {
                        context.startActivity(timer)
                        close()
                    } catch (_: ActivityNotFoundException) {
                        launchFailed = true
                    } catch (_: SecurityException) {
                        launchFailed = true
                    }
                },
            ) { Text("Запустить") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } },
    )
}
