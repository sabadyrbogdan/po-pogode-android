package ru.sabadyr.weatherwear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

internal fun minutesFromFields(hours: String, minutes: String): Int? {
    val hour = hours.toIntOrNull() ?: return null
    val minute = minutes.toIntOrNull() ?: return null
    if (hour !in 0..99 || minute !in 0..59) return null
    return hour * 60 + minute
}

@Composable
internal fun TimeFields(hours: String, minutes: String, onHoursChange: (String) -> Unit, onMinutesChange: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)
        OutlinedTextField(
            hours, { onHoursChange(it.filter(Char::isDigit).take(2)) },
            modifier = Modifier.weight(1f), label = { Text("Часы") },
            singleLine = true, keyboardOptions = numbers,
        )
        OutlinedTextField(
            minutes, { onMinutesChange(it.filter(Char::isDigit).take(2)) },
            modifier = Modifier.weight(1f), label = { Text("Минуты") },
            singleLine = true, keyboardOptions = numbers,
        )
    }
}
