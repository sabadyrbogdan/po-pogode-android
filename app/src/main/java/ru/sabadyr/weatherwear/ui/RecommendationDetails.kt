package ru.sabadyr.weatherwear.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ru.sabadyr.weatherwear.domain.ExplanationSection

@Composable
internal fun RecommendationDetails(
    explanation: List<ExplanationSection>,
    calculation: List<ExplanationSection>,
    fromHistory: Boolean = false,
) {
    DetailSection("Почему так", explanation, "В этой записи объяснение не сохранилось.".takeIf { fromHistory })
    DetailSection("Как посчитано", calculation, "В этой записи данные расчёта не сохранились.".takeIf { fromHistory })
}

@Composable
private fun DetailSection(title: String, sections: List<ExplanationSection>, emptyMessage: String?) {
    if (sections.isEmpty() && emptyMessage == null) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    DetailToggle(title, expanded) { expanded = !expanded }
    val detail: @Composable () -> Unit = {
        if (sections.isNotEmpty()) ExplanationCards(sections)
        else DetailCard { Text(requireNotNull(emptyMessage), style = MaterialTheme.typography.bodyMedium) }
    }
    if (LocalPlanetarium.current != null) {
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            detail()
        }
    } else if (expanded) {
        detail()
    }
}

@Composable
internal fun DetailToggle(title: String, expanded: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics {
            stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто"
        },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (expanded) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            val color = MaterialTheme.colorScheme.primary
            Canvas(Modifier.size(16.dp)) {
                val edge = size.height * if (expanded) .62f else .38f
                val tip = size.height - edge
                drawLine(color, Offset(size.width * .19f, edge), Offset(center.x, tip), 2.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(center.x, tip), Offset(size.width * .81f, edge), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ExplanationCards(sections: List<ExplanationSection>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sections.forEach { section ->
            DetailCard {
                Text(section.title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                if (section.formulas.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            section.formulas.forEach { formula ->
                                Text(formula, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                section.paragraphs.forEach { paragraph ->
                    Text(paragraph, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun DetailCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPlanetarium.current
    if (palette != null) {
        Column(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(listOf(palette.flare.copy(alpha = .115f), Color.Transparent)),
            ),
        ) {
            HorizontalDivider(color = palette.rim)
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            HorizontalDivider(color = palette.rim.copy(alpha = .7f))
        }
        return
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}
