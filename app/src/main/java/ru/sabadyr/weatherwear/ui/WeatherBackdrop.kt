package ru.sabadyr.weatherwear.ui

import android.animation.ValueAnimator
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import ru.sabadyr.weatherwear.R

private val Ink = Color(0xFF0B121C)
private val Mist = Color(0xFFBBCBD1)

@Composable
internal fun WeatherBackdrop(
    scene: WeatherScene?,
    style: WeatherStyle,
    animate: Boolean,
    scroll: () -> Int,
    modifier: Modifier = Modifier,
) {
    val illustrated = style == WeatherStyle.ILLUSTRATED
    val motionEnabled = animate && ValueAnimator.areAnimatorsEnabled()
    Crossfade(scene, modifier.background(Ink), animationSpec = tween(650), label = "Смена погоды") { sky ->
        if (sky == null) return@Crossfade
        Box(Modifier.fillMaxSize().clipToBounds()) {
            if (illustrated) {
                val artwork = illustratedImage(sky)
                if (artwork != null) {
                    Image(painterResource(artwork), contentDescription = null,
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(.67f),
                        contentScale = ContentScale.Crop, alignment = Alignment.BottomEnd)
                }
            } else {
                PlanetariumStage(sky, foreground = animate, scroll = scroll, modifier = Modifier.matchParentSize())
            }
            val shade = when (sky.light) {
                SceneLight.DAY -> .04f
                SceneLight.TWILIGHT -> if (illustrated) .37f else .14f
                SceneLight.NIGHT -> if (illustrated && sky.condition != SkyCondition.CLEAR) .59f else .11f
                SceneLight.UNKNOWN -> .24f
            }
            val tint = when (sky.condition) {
                SkyCondition.THUNDER -> Color(0xFF47416D)
                SkyCondition.RAIN -> Color(0xFF16424E)
                SkyCondition.FOG -> Mist
                else -> Ink
            }
            Box(Modifier.matchParentSize().background(tint.copy(alpha = when (sky.condition) {
                SkyCondition.FOG -> if (illustrated) .34f else .13f
                SkyCondition.THUNDER -> if (illustrated) .48f else .12f
                SkyCondition.RAIN -> if (illustrated) .32f else .05f
                else -> 0f
            })).background(Ink.copy(alpha = shade)))
            if (illustrated && sky.condition in listOf(SkyCondition.SNOW, SkyCondition.RAIN, SkyCondition.THUNDER, SkyCondition.WIND)) {
                WeatherParticles(sky.condition, motionEnabled, Modifier.matchParentSize())
            }
            Box(Modifier.matchParentSize()
                .background(Brush.horizontalGradient(listOf(Ink.copy(alpha = .56f), Color.Transparent)))
                .background(Brush.verticalGradient(
                    0f to Ink.copy(alpha = .42f), .28f to Color.Transparent,
                    .48f to Ink.copy(alpha = .16f),
                    (if (illustrated) .67f else .72f) to Ink.copy(alpha = if (illustrated) 1f else .31f),
                    1f to Ink.copy(alpha = if (illustrated) 1f else .62f),
                )))
        }
    }
}

@Composable
private fun PlanetariumStage(
    scene: WeatherScene,
    foreground: Boolean,
    scroll: () -> Int,
    modifier: Modifier,
) {
    val light = sceneAccent(scene) ?: MaterialTheme.colorScheme.primary
    val artwork = scene.image
    BoxWithConstraints(modifier) {
        val objectSize = minOf(maxWidth * .80f, maxHeight * .42f, 460.dp)
        Image(
            painterResource(atmosphereImage(scene)), contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd,
            alpha = if (foreground) .88f else .65f,
        )
        Canvas(Modifier.matchParentSize()) {
            val farLight = Offset(size.width * .80f, size.height * .27f)
            drawRect(Brush.radialGradient(
                listOf(light.copy(alpha = .24f), light.copy(alpha = .07f), Color.Transparent),
                center = farLight, radius = size.width * 1.07f,
            ))
            drawRect(Brush.radialGradient(
                listOf(light.copy(alpha = .14f), Color.Transparent),
                center = Offset(size.width * .17f, size.height * .83f), radius = size.width * .96f,
            ))
        }
        if (artwork != null) {
            Image(
                painterResource(artwork), contentDescription = null,
                modifier = Modifier.offset(
                    x = maxWidth * .73f - objectSize / 2,
                    y = maxHeight * .32f - objectSize / 2,
                ).size(objectSize).graphicsLayer {
                    translationY = -(scroll() * .20f).coerceAtMost(size.height * .72f)
                    alpha = if (foreground) (1f - scroll() / (size.height * 1.75f)).coerceIn(.22f, 1f) else .23f
                },
                contentScale = ContentScale.Fit,
            )
        }
    }
}

internal fun atmosphereImage(scene: WeatherScene): Int = when (scene.condition) {
    SkyCondition.SNOW -> R.drawable.atmosphere_snow
    SkyCondition.RAIN -> R.drawable.atmosphere_rain
    SkyCondition.THUNDER -> R.drawable.atmosphere_storm
    SkyCondition.CLEAR -> when (scene.light) {
        SceneLight.DAY, SceneLight.TWILIGHT -> R.drawable.atmosphere_dawn
        SceneLight.NIGHT -> R.drawable.atmosphere_night
        SceneLight.UNKNOWN -> R.drawable.atmosphere_clouds
    }
    else -> R.drawable.atmosphere_clouds
}

private fun illustratedImage(scene: WeatherScene): Int? = when (scene.condition) {
    SkyCondition.SNOW -> R.drawable.illustrated_snow
    SkyCondition.UNKNOWN -> null
    SkyCondition.CLEAR -> when (scene.light) {
        SceneLight.DAY -> R.drawable.illustrated_day
        SceneLight.NIGHT -> R.drawable.illustrated_night
        SceneLight.TWILIGHT -> R.drawable.illustrated_clouds
        SceneLight.UNKNOWN -> null
    }
    else -> R.drawable.illustrated_clouds
}

@Composable
private fun WeatherParticles(condition: SkyCondition, animate: Boolean, modifier: Modifier) {
    val snow = condition == SkyCondition.SNOW
    val wind = condition == SkyCondition.WIND
    val progress = if (animate) {
        rememberInfiniteTransition(label = "Движение погоды").animateFloat(
            0f, 1f, infiniteRepeatable(tween(if (snow) 11000 else 4200, easing = LinearEasing)),
            label = "Осадки и ветер",
        )
    } else null
    Canvas(modifier) {
        val phase = progress?.value ?: 0f
        repeat(if (wind) 12 else 45) { i ->
            val depth = 1 + i % 3
            val initialX = ((i * 37 + 11) % 113) / 113f
            val initialY = ((i * 59 + 19) % 127) / 127f
            val x = when {
                wind -> (initialX + phase * depth) % 1f
                snow -> initialX + .012f * depth * sin(2f * PI.toFloat() * (phase + initialY))
                else -> (initialX + 1f - phase * depth % 1f) % 1f
            }
            val y = if (wind) initialY else (initialY + phase * depth) % 1f
            val position = Offset(x * size.width, y * size.height)
            val color = Color.White.copy(alpha = .12f + depth * .075f)
            when {
                snow -> {
                    val radius = (.45f + depth * .68f).dp.toPx()
                    drawCircle(color, radius, position)
                }
                wind -> drawLine(color, position, position + Offset(26.dp.toPx(), -3.dp.toPx()), .65.dp.toPx())
                else -> drawLine(color, position, position + Offset((-depth).dp.toPx(), (5f + depth * 3f).dp.toPx()), .65.dp.toPx())
            }
        }
    }
}
