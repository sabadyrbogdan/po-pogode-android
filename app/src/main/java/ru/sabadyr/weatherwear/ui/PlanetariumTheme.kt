package ru.sabadyr.weatherwear.ui

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.sabadyr.weatherwear.R

internal data class PlanetariumPalette(val accent: Color, val flare: Color, val void: Color) {
    val ink = Color(0xFFF6F4F3)
    val muted get() = lerp(Color(0xFFBEC7D3), accent, .22f)
    val metal get() = lerp(void, accent, .095f)
    val rim get() = lerp(metal, accent, .31f)
}

internal val LocalPlanetarium = compositionLocalOf<PlanetariumPalette?> { null }
internal val DomeSerif = FontFamily(Font(R.font.design_cormorant_garamond))
private val DomeSans = FontFamily(Font(R.font.design_golos_text))

internal fun planetariumPalette(scene: WeatherScene?): PlanetariumPalette {
    val (accent, flare) = when (scene?.condition) {
        SkyCondition.SNOW -> Color(0xFFD8F4FF) to Color(0xFF62B4E3)
        SkyCondition.RAIN -> Color(0xFFBFE4FF) to Color(0xFF4699C6)
        SkyCondition.THUNDER -> Color(0xFFEBD4FF) to Color(0xFF9C64ED)
        SkyCondition.FOG -> Color(0xFFE0E6E7) to Color(0xFF829296)
        SkyCondition.CLOUDS -> Color(0xFFDDE8F0) to Color(0xFF778B9A)
        SkyCondition.WIND -> Color(0xFFCEF1DB) to Color(0xFF5FAD91)
        SkyCondition.CLEAR -> when (scene.light) {
            SceneLight.DAY -> Color(0xFFFFDBA7) to Color(0xFFF39B41)
            SceneLight.TWILIGHT -> Color(0xFFFFD1B8) to Color(0xFFEB735B)
            SceneLight.NIGHT, SceneLight.UNKNOWN -> Color(0xFFD4DFFF) to Color(0xFF829CE6)
        }
        else -> Color(0xFFD9E2F3) to Color(0xFF7289A8)
    }
    val amount = when (scene?.light) {
        SceneLight.DAY -> .15f
        SceneLight.TWILIGHT -> .14f
        else -> .075f
    }
    return PlanetariumPalette(accent, flare, lerp(Color(0xFF070A10), flare, amount))
}

@Composable
internal fun PlanetariumTheme(scene: WeatherScene?, content: @Composable () -> Unit) {
    val target = planetariumPalette(scene)
    val accent by animateColorAsState(target.accent, tween(480), label = "Цвет интерфейса")
    val flare by animateColorAsState(target.flare, tween(460), label = "Погодный свет")
    val darkness by animateColorAsState(target.void, tween(460), label = "Глубина сцены")
    val palette = PlanetariumPalette(accent, flare, darkness)
    val base = Typography()
    val typography = base.copy(
        headlineLarge = base.headlineLarge.copy(fontFamily = DomeSerif),
        headlineMedium = base.headlineMedium.copy(fontFamily = DomeSerif),
        headlineSmall = base.headlineSmall.copy(fontFamily = DomeSerif),
        titleLarge = base.titleLarge.copy(fontFamily = DomeSans),
        titleMedium = base.titleMedium.copy(fontFamily = DomeSans, fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(fontFamily = DomeSans),
        bodyMedium = base.bodyMedium.copy(fontFamily = DomeSans),
        labelLarge = base.labelLarge.copy(fontFamily = DomeSans),
    )
    val colors = darkColorScheme(
        primary = palette.accent, onPrimary = palette.void, primaryContainer = palette.rim,
        onPrimaryContainer = palette.ink, secondary = palette.accent, onSecondary = palette.void,
        secondaryContainer = palette.metal, onSecondaryContainer = palette.ink,
        background = palette.void, onBackground = palette.ink, surface = palette.metal,
        onSurface = palette.ink, onSurfaceVariant = palette.muted,
        outline = lerp(palette.rim, palette.muted, .30f), outlineVariant = palette.rim.copy(alpha = .8f),
        surfaceVariant = palette.metal, surfaceContainerLow = palette.void,
        surfaceContainer = palette.metal, surfaceContainerHigh = palette.metal,
        surfaceContainerHighest = lerp(palette.metal, palette.accent, .10f),
        inverseSurface = lerp(palette.metal, palette.flare, .26f),
        inverseOnSurface = palette.ink, inversePrimary = palette.accent,
    )
    MaterialTheme(
        colorScheme = colors, typography = typography,
        shapes = Shapes(medium = RoundedCornerShape(10.dp), large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(24.dp)),
    ) {
        CompositionLocalProvider(LocalPlanetarium provides palette) {
            PlanetariumSheetHost(content)
        }
    }
}

private typealias PlanetariumPanelContent = @Composable (active: Boolean) -> Unit
private val LocalPlanetariumSheets = compositionLocalOf<MutableList<PlanetariumPanelContent>?> { null }

@Composable
private fun PlanetariumSheetHost(content: @Composable () -> Unit) {
    val panels = remember { mutableStateListOf<PlanetariumPanelContent>() }
    CompositionLocalProvider(LocalPlanetariumSheets provides panels) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().behindPanel(panels.isNotEmpty())) { content() }
            panels.forEachIndexed { index, panel ->
                key(panel) {
                    val active = index == panels.lastIndex
                    Box(Modifier.matchParentSize().behindPanel(!active)) { panel(active) }
                }
            }
        }
    }
}

private fun Modifier.behindPanel(covered: Boolean): Modifier =
    if (covered) clearAndSetSemantics { hideFromAccessibility() } else this

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherSheet(
    close: () -> Unit,
    legacyColor: Color = BottomSheetDefaults.ContainerColor,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    val panels = LocalPlanetariumSheets.current
    if (panels == null) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = close, sheetState = state, containerColor = legacyColor) { content(close) }
        return
    }

    val latestClose by rememberUpdatedState(close)
    val latestContent by rememberUpdatedState(content)
    val panel: PlanetariumPanelContent = remember {
        { active -> PlanetariumSheet(active, { latestClose() }) { latestContent(it) } }
    }
    DisposableEffect(panels, panel) {
        panels.add(panel)
        onDispose { panels.remove(panel) }
    }
}

@Composable
private fun PlanetariumSheet(
    active: Boolean,
    close: () -> Unit,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val motion = ValueAnimator.areAnimatorsEnabled()
    val reveal = remember { Animatable(if (motion) 0f else 1f) }
    var measured by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(true) }
    val focusManager = LocalFocusManager.current
    val latestClose by rememberUpdatedState(close)
    val finish = {
        focusManager.clearFocus(force = true)
        latestClose()
    }
    val dismiss: () -> Unit = {
        if (active && open) {
            if (motion) open = false else finish()
        }
    }
    BackHandler(enabled = active, onBack = dismiss)
    LaunchedEffect(open, measured) {
        if (!open) {
            if (reveal.value > 0f) reveal.animateTo(0f, tween(370, easing = PanelExit))
            finish()
        } else if (motion && measured) {
            // Draw the collapsed shape before expanding the panel.
            withFrameNanos { }
            reveal.animateTo(1f, tween(540, easing = PanelEnter))
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = reveal.value }
            .background(palette.void.copy(alpha = .49f)).clickable(
                interactionSource = null, indication = null, onClickLabel = "Закрыть панель", onClick = dismiss,
            ))
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 10.dp, vertical = 7.dp)) {
            var drag by remember { mutableFloatStateOf(0f) }
            val shift by animateFloatAsState(drag, spring(stiffness = 530f), label = "Положение панели")
            val latestDismiss by rememberUpdatedState(dismiss)
            Surface(
                Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).fillMaxWidth()
                    .onSizeChanged { if (it.width > 0 && it.height > 0) measured = true }
                    .graphicsLayer {
                        val amount = reveal.value
                        val contraction = 1f - amount
                        transformOrigin = TransformOrigin(.5f, 1f)
                        scaleX = 1f - contraction * .57f
                        scaleY = 1f - contraction * .82f
                        translationY = size.height * contraction * .27f + if (motion) shift else 0f
                        alpha = (amount * 4f).coerceIn(0f, 1f)
                        shape = if (amount > .999f) PanelShape else GenieShape(contraction, 30.dp.toPx())
                        clip = true
                    },
                shape = PanelShape, color = palette.metal.copy(alpha = .97f),
                contentColor = palette.ink, border = BorderStroke(1.dp, palette.rim.copy(alpha = .55f)),
            ) {
                Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(
                    listOf(palette.flare.copy(alpha = .14f), Color.Transparent),
                ))) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        Box(Modifier.fillMaxWidth().height(29.dp).pointerInput(Unit) {
                            val threshold = 66.dp.toPx()
                            detectVerticalDragGestures(
                                onDragCancel = { drag = 0f },
                                onDragEnd = { if (drag >= threshold) latestDismiss() else drag = 0f },
                            ) { change, distance ->
                                change.consume()
                                drag = (drag + distance).coerceIn(0f, threshold * 2f)
                            }
                        }, contentAlignment = Alignment.Center) {
                            Box(Modifier.width(32.dp).height(3.dp)
                                .background(palette.accent.copy(alpha = .44f), RoundedCornerShape(8.dp)))
                        }
                        content(dismiss)
                    }
                }
            }
        }
    }
}

private val PanelEnter = CubicBezierEasing(.28f, .16f, .24f, 1f)
private val PanelExit = CubicBezierEasing(.35f, .03f, .75f, .67f)
private val PanelShape = RoundedCornerShape(30.dp)

private fun GenieShape(contraction: Float, cornerRadius: Float) = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val inset = w * .37f * contraction
    val radius = minOf(cornerRadius, h * .5f, w * .5f - inset)
    moveTo(radius, 0f)
    lineTo(w - radius, 0f)
    quadraticTo(w, 0f, w, radius)
    cubicTo(w, h * .40f, w - inset, h * .67f, w - inset, h - radius)
    quadraticTo(w - inset, h, w - inset - radius, h)
    lineTo(inset + radius, h)
    quadraticTo(inset, h, inset, h - radius)
    cubicTo(inset, h * .67f, 0f, h * .40f, 0f, radius)
    quadraticTo(0f, 0f, radius, 0f)
    close()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> WeatherChoices(
    options: List<Pair<T, String>>,
    selected: T?,
    columns: Int,
    onSelect: (T) -> Unit,
) {
    val palette = checkNotNull(LocalPlanetarium.current)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = columns,
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        options.forEach { (value, label) ->
            val active = selected == value
            val shape = RoundedCornerShape(14.dp)
            Surface(Modifier.weight(1f).clip(shape).selectable(active, role = Role.RadioButton, onClick = { onSelect(value) }),
                shape = shape, color = if (active) palette.accent.copy(alpha = .21f) else palette.void.copy(alpha = .48f),
                border = BorderStroke(1.dp, if (active) palette.accent.copy(alpha = .35f) else palette.rim.copy(alpha = .44f)),
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) palette.ink else palette.muted, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeatherPrompt(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable (() -> Unit) -> Unit,
    confirmButton: @Composable (() -> Unit) -> Unit,
    dismissButton: (@Composable (() -> Unit) -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
) {
    if (LocalPlanetarium.current == null) {
        AlertDialog(onDismissRequest = onDismissRequest, title = title, text = { text(onDismissRequest) },
            confirmButton = { confirmButton(onDismissRequest) },
            dismissButton = dismissButton?.let { button -> { button(onDismissRequest) } }, containerColor = containerColor)
    } else {
        WeatherSheet(close = onDismissRequest) { dismiss ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.headlineMedium) { title() }
                    }
                    if (dismissButton == null) confirmButton(dismiss)
                }
                Column(Modifier.weight(1f, fill = false)) { text(dismiss) }
                if (dismissButton != null) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        dismissButton(dismiss)
                        confirmButton(dismiss)
                    }
                }
            }
        }
    }
}
