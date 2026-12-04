package ru.sabadyr.weatherwear.ui

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.sabadyr.weatherwear.R

private const val FullTurn = 6.2831855f
private val NeutralPhoto = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
internal fun PlanetariumSky(scene: WeatherScene?, modifier: Modifier, moving: Boolean, subdued: Boolean) {
    val palette = checkNotNull(LocalPlanetarium.current)
    Crossfade(scene, modifier.background(palette.void), animationSpec = tween(560), label = "Смена погоды") { sky ->
        Box(Modifier.fillMaxSize()) {
            if (sky != null) {
                val backdrop = when (sky.condition) {
                    SkyCondition.RAIN -> R.drawable.atmosphere_rain
                    SkyCondition.SNOW -> R.drawable.atmosphere_snow
                    SkyCondition.THUNDER -> R.drawable.atmosphere_storm
                    SkyCondition.CLEAR -> when (sky.light) {
                        SceneLight.DAY, SceneLight.TWILIGHT -> R.drawable.atmosphere_dawn
                        SceneLight.NIGHT -> R.drawable.atmosphere_night
                        SceneLight.UNKNOWN -> R.drawable.atmosphere_clouds
                    }
                    else -> R.drawable.atmosphere_clouds
                }
                val photograph = when (sky.condition) {
                    SkyCondition.RAIN -> R.drawable.atmosphere_window_photo
                    SkyCondition.FOG, SkyCondition.CLOUDS -> R.drawable.atmosphere_fog_photo
                    else -> null
                }
                if (photograph != null) {
                    AtmospherePhoto(photograph, Modifier.matchParentSize(), if (subdued) .18f else .44f)
                } else {
                    Image(painterResource(backdrop), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter, alpha = if (subdued) .24f else .51f)
                }
                WeatherAir(sky, Modifier.matchParentSize(), moving, if (subdued) .48f else 1f)
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to palette.void.copy(alpha = .21f), .38f to Color.Transparent,
                .77f to palette.void.copy(alpha = .63f), 1f to palette.void.copy(alpha = .88f),
            )))
        }
    }
}

@Composable
private fun AtmospherePhoto(@DrawableRes id: Int, modifier: Modifier, alpha: Float) {
    val context = LocalContext.current
    val targetWidth = context.resources.displayMetrics.widthPixels
    val photo by produceState<ImageBitmap?>(null, id, targetWidth) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, id, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = if (bounds.outWidth >= targetWidth * 2) 2 else 1
                inScaled = false
            }
            BitmapFactory.decodeResource(context.resources, id, options)?.asImageBitmap()
        }
    }
    val ready = androidx.compose.animation.core.animateFloatAsState(if (photo == null) 0f else alpha,
        tween(380), label = "Появление фото")
    photo?.let { Image(it, null, modifier.graphicsLayer { this.alpha = ready.value },
        contentScale = ContentScale.Crop, colorFilter = NeutralPhoto) }
}

@Composable
internal fun WeatherHeroArt(scene: WeatherScene?, modifier: Modifier, sway: () -> Float) {
    Crossfade(scene, modifier, animationSpec = tween(560), label = "Изображение погоды") { sky ->
        val art = sky?.image
        if (art != null) {
            Image(painterResource(art), null, Modifier.fillMaxSize().graphicsLayer {
                val shift = sway().coerceIn(-1f, 1f)
                translationX = shift * 12.dp.toPx()
                rotationY = shift * 6f
                cameraDistance = 36.dp.toPx()
            }, contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun WeatherAir(scene: WeatherScene, modifier: Modifier, moving: Boolean, strength: Float) {
    val palette = checkNotNull(LocalPlanetarium.current)
    val clock = if (moving && ValueAnimator.areAnimatorsEnabled()) {
        rememberInfiniteTransition(label = "Движение погоды").animateFloat(0f, 1f,
            infiniteRepeatable(tween(if (scene.condition == SkyCondition.RAIN) 9100 else 16200, easing = LinearEasing)),
            label = "Положение частиц")
    } else null
    Box(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithCache onDrawBehind {}
        val lightCenter = Offset(w * .77f, h * .22f)
        val halo = Brush.radialGradient(listOf(palette.flare.copy(alpha = .30f),
            palette.flare.copy(alpha = .09f), Color.Transparent), lightCenter, w * .84f)
        val mistRadius = w * .78f
        val mistCenter = Offset(mistRadius, mistRadius)
        val mist = List(3) { index ->
            Brush.radialGradient(listOf(palette.accent.copy(alpha = .24f - index * .037f),
                palette.accent.copy(alpha = .07f), Color.Transparent), mistCenter, mistRadius)
        }
        val seeds = List(52) { index -> Offset((index * .618034f + .07f) % 1f, (index * .414214f + .12f) % 1f) }
        onDrawBehind {
            drawRect(halo, alpha = strength)
            val phase = clock?.value ?: .28f
            when (scene.condition) {
                SkyCondition.RAIN, SkyCondition.THUNDER -> {
                    for ((i, seed) in seeds.withIndex()) {
                        val depth = 1 + i % 4
                        val distance = phase * (2 + depth) + seed.y
                        val y = distance % 1f * h
                        val x = ((seed.x + 1f - (distance % 1f) * .19f) % 1f) * w
                        val length = (5 + depth * 4).dp.toPx()
                        drawLine(palette.accent.copy(alpha = strength * (.09f + depth * .031f)), Offset(x, y),
                            Offset(x - length * .31f, y + length), (.45f + depth * .21f).dp.toPx(), StrokeCap.Round)
                        if (i % 3 == 0) {
                            val trail = (phase * (1 + i % 3) + seed.y) % 1f
                            val runoff = Offset((if (i % 2 == 0) seed.x * .21f else .71f + seed.x * .29f) * w,
                                (trail * trail * .63f + trail * .37f) * h)
                            drawGlassDrop(runoff, (1.4f + depth * .85f).dp.toPx(), palette, strength)
                        }
                    }
                }
                SkyCondition.FOG, SkyCondition.CLOUDS, SkyCondition.WIND -> {
                    mist.forEachIndexed { index, veil ->
                        val drift = w * (.12f + index * .04f) * sin((phase + index * .22f) * FullTurn)
                        translate(-w * .27f + drift, h * (.12f + index * .21f)) {
                            scale(1f, h * (.26f - index * .023f) / (mistRadius * 2f), pivot = Offset.Zero) {
                                drawCircle(veil, mistRadius, mistCenter,
                                    alpha = strength * if (scene.condition == SkyCondition.FOG) 1f else .59f)
                            }
                        }
                    }
                }
                SkyCondition.SNOW -> for ((i, seed) in seeds.withIndex()) {
                    val depth = 1 + i % 4
                    val x = seed.x * w + sin((phase + seed.y) * FullTurn) * (depth * 5).dp.toPx()
                    val y = (seed.y + phase * (1 + depth / 2)) % 1f * h
                    val radius = (.45f + depth * .54f).dp.toPx()
                    drawCircle(palette.accent.copy(alpha = strength * (.12f + depth * .062f)), radius, Offset(x, y))
                }
                SkyCondition.CLEAR -> {
                    val shimmer = .83f + .17f * sin(phase * FullTurn)
                    drawCircle(halo, w * .77f, lightCenter, alpha = shimmer * strength)
                    if (scene.light == SceneLight.NIGHT) {
                        for ((i, seed) in seeds.withIndex()) {
                            val alpha = .12f + .12f * sin((phase + seed.y) * FullTurn)
                            drawCircle(palette.accent.copy(alpha = strength * alpha), (.55f + i % 3 * .32f).dp.toPx(),
                                Offset(seed.x * w, seed.y * h * .66f))
                        }
                    }
                }
                SkyCondition.UNKNOWN -> Unit
            }
        }
    })
}

private fun DrawScope.drawGlassDrop(at: Offset, radius: Float, palette: PlanetariumPalette, strength: Float) {
    val trail = Brush.verticalGradient(listOf(Color.Transparent, palette.accent.copy(alpha = .26f * strength)),
        startY = at.y - radius * 9f, endY = at.y)
    drawLine(trail, at - Offset(radius * .10f, radius * 9f), at, radius * .53f, StrokeCap.Round)
    drawOval(palette.void.copy(alpha = .47f * strength), at - Offset(radius, radius * 1.2f), Size(radius * 2f, radius * 2.45f))
    drawOval(palette.accent.copy(alpha = .48f * strength), at + Offset(-radius * .65f, radius * .42f),
        Size(radius * 1.3f, radius * .65f))
    drawCircle(Color.White.copy(alpha = .54f * strength), radius * .26f, at - Offset(radius * .43f, radius * .56f))
}
