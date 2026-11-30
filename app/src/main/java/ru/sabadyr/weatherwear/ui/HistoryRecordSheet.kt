package ru.sabadyr.weatherwear.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.sabadyr.weatherwear.data.HistoryEntry
import ru.sabadyr.weatherwear.data.HistoryLine
import ru.sabadyr.weatherwear.data.HistorySnapshot
import ru.sabadyr.weatherwear.domain.Intensity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryRecordSheet(entry: HistoryEntry, close: () -> Unit) {
    val snapshot = remember(entry.description) { HistorySnapshot.decode(entry.description) }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).padding(horizontal = 18.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Сохранённый комплект", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text(entry.city, style = MaterialTheme.typography.headlineSmall)
                }
                TextButton(onClick = close) { Text("Закрыть") }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val parameters = buildList {
                    add(HistoryLine("Активность", entry.activity))
                    add(HistoryLine("Выход", "${formatTime(entry.startsAt, entry.timezone, "dd.MM.yyyy HH:mm")} по времени города"))
                    add(HistoryLine("На улице", durationText(entry.durationMinutes)))
                    entry.startsInMinutes?.let { add(HistoryLine("Начало", startDelayText(it))) }
                    Intensity.entries.firstOrNull { it.name == entry.intensity }?.let {
                        add(HistoryLine("Интенсивность", it.label))
                    }
                    entry.longStops?.let { add(HistoryLine("Длительные остановки", if (it) "Да" else "Нет")) }
                }
                HistoryLinesCard("Параметры выхода", parameters)
                if (snapshot.outfit.isNotEmpty()) HistoryLinesCard("Что надеть", snapshot.outfit)
                if (snapshot.packing.isNotEmpty()) HistoryLinesCard("Возьми с собой", snapshot.packing)
                snapshot.breakAdvice?.let {
                    DetailCard {
                        Text("Перерыв", style = MaterialTheme.typography.titleMedium)
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Прогноз загружен ${formatTime(entry.weatherFetchedAt, entry.timezone, "dd.MM.yyyy HH:mm")}",
                    modifier = Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RecommendationDetails(snapshot.explanation, snapshot.calculation, fromHistory = true)
            }
        }
    }
}

@Composable
private fun HistoryLinesCard(title: String, lines: List<HistoryLine>) {
    DetailCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        lines.forEachIndexed { index, line ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (line.label.isNotBlank()) Text(line.label, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                Text(line.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
