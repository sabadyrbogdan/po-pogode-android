package ru.sabadyr.weatherwear.ui

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.sabadyr.weatherwear.R

private const val FullTurn = 6.2831855f
private const val SkyTransitionMillis = 720
private val NeutralPhoto = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
internal fun PlanetariumSky(scene: WeatherScene?, modifier: Modifier, moving: Boolean, subdued: Boolean) {
    val palette = checkNotNull(LocalPlanetarium.current)
    AnimatedContent(
        targetState = scene,
        modifier = modifier.background(palette.void).clipToBounds(),
        transitionSpec = {
            fadeIn(tween(SkyTransitionMillis, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(snap(delayMillis = SkyTransitionMillis))
        },
        label = "Смена погоды",
    ) { sky ->
        val colors = planetariumPalette(sky)
        val strength = if (subdued) .48f else 1f
        BoxWithConstraints(Modifier.fillMaxSize().background(colors.void)) {
            if (sky != null && sky.condition != SkyCondition.UNKNOWN) {
                val backdrop = atmosphereImage(sky)
                val phase = weatherMotion(sky, moving)
                Image(
                    painterResource(backdrop), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                    alignment = Alignment.Center, alpha = .58f * strength,
                )
                val photograph = when (sky.condition) {
                    SkyCondition.RAIN -> R.drawable.atmosphere_window_photo
                    SkyCondition.FOG -> R.drawable.atmosphere_fog_photo
                    else -> null
                }
                photograph?.let { AtmospherePhoto(it, Modifier.matchParentSize(), .42f * strength) }
                val objectSize = minOf(maxWidth * .82f, maxHeight * .42f, 450.dp)
                when (sky.condition) {
                    SkyCondition.CLOUDS, SkyCondition.WIND, SkyCondition.FOG -> {
                        val windy = sky.condition == SkyCondition.WIND
                        val widths = listOf(.76f, .94f, .64f)
                        val heights = listOf(.08f, .29f, .56f)
                        val cloud = painterResource(R.drawable.planetarium_cloud)
                        val travel = maxWidth
                        val rise = maxHeight
                        val night = sky.light == SceneLight.NIGHT
                        widths.forEachIndexed { index, width ->
                            Image(
                                cloud, null,
                                Modifier.offset(
                                    x = travel * if (index == 1) .39f else -.14f,
                                    y = rise * heights[index] - travel * width * .30f,
                                ).size(travel * width).graphicsLayer {
                                    val count = if (windy && index == 1) 3 else index + 1
                                    val t = (phase?.value ?: .28f) * FullTurn * count + index * 2.2f
                                    translationX = travel.toPx() * (if (windy) .30f else .21f) * sin(t)
                                    translationY = rise.toPx() * .035f * sin(t + 1.2f)
                                    alpha = strength * when {
                                        sky.condition == SkyCondition.FOG -> .24f
                                        night -> .54f - index * .07f
                                        else -> .76f - index * .10f
                                    }
                                },
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                    else -> sky.image?.let { art ->
                        Image(
                            painterResource(art), null,
                            Modifier.align(Alignment.TopEnd).offset(x = maxWidth * .06f, y = maxHeight * .06f)
                                .size(objectSize),
                            contentScale = ContentScale.Fit, alpha = .9f * strength,
                        )
                    }
                }
                WeatherAir(sky, colors, phase, Modifier.matchParentSize(), strength)
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to colors.void.copy(alpha = .19f), .24f to Color.Transparent,
                .76f to colors.void.copy(alpha = .35f), 1f to colors.void.copy(alpha = .55f),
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
private fun weatherMotion(scene: WeatherScene, moving: Boolean): State<Float>? {
    if (!moving || !ValueAnimator.areAnimatorsEnabled()) return null
    val duration = when (scene.condition) {
        SkyCondition.RAIN, SkyCondition.THUNDER -> 9100
        SkyCondition.WIND -> 15000
        SkyCondition.CLOUDS, SkyCondition.FOG -> 26000
        SkyCondition.CLEAR -> 12000
        else -> 16200
    }
    return rememberInfiniteTransition(label = "Движение погоды").animateFloat(
        0f, 1f, infiniteRepeatable(tween(duration, easing = LinearEasing)), label = "Положение частиц",
    )
}

@Composable
private fun WeatherAir(
    scene: WeatherScene,
    palette: PlanetariumPalette,
    clock: State<Float>?,
    modifier: Modifier,
    strength: Float,
) {
    Box(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithCache onDrawBehind {}
        val lightCenter = Offset(w * .77f, h * .23f)
        val halo = Brush.radialGradient(listOf(palette.flare.copy(alpha = .30f),
            palette.flare.copy(alpha = .09f), Color.Transparent), lightCenter, w * .84f)
        val mistRadius = w * .78f
        val mistCenter = Offset(mistRadius, mistRadius)
        val mist = List(3) { index ->
            Brush.radialGradient(listOf(palette.accent.copy(alpha = .24f - index * .037f),
                palette.accent.copy(alpha = .07f), Color.Transparent), mistCenter, mistRadius)
        }
        val ray = Brush.radialGradient(
            listOf(Color(0xFFFFD18A), Color(0x9DEDB46C), Color.Transparent), Offset.Zero, 1f,
        )
        val flare = Brush.radialGradient(
            listOf(Color(0x9DFFE0AB), Color(0x42FCC77C), Color.Transparent), Offset.Zero, 1f,
        )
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
                    if (scene.condition == SkyCondition.THUNDER && clock != null) {
                        val flash = (1f - abs(phase - .68f) / .062f).coerceIn(0f, 1f)
                        drawRect(palette.flare, alpha = flash * flash * strength * .18f)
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
                    if (scene.light == SceneLight.DAY || scene.light == SceneLight.TWILIGHT) {
                        val brightness = strength * if (scene.light == SceneLight.DAY) 1f else .55f
                        val sway = sin(phase * FullTurn)
                        for (i in 0..3) {
                            val shimmer = .62f + .38f * sin((phase + .16f * i) * FullTurn)
                            rotate(6f + i * 19f + sway * (6f + 2f * i), lightCenter) {
                                translate(lightCenter.x, lightCenter.y + h * .42f) {
                                    scale(w * (.062f + i * .012f), h * .69f, pivot = Offset.Zero) {
                                        drawCircle(ray, radius = 1f, center = Offset.Zero, alpha = .33f * shimmer * brightness)
                                    }
                                }
                            }
                        }
                        for (i in 0..2) {
                            val x = w * (.59f - i * .16f + .052f * sway)
                            val y = h * (.40f + i * .17f + .034f * sway)
                            val radius = w * (.088f + i * .022f)
                            translate(x, y) {
                                scale(radius, radius, pivot = Offset.Zero) {
                                    drawCircle(flare, radius = 1f, center = Offset.Zero, alpha = .54f * brightness)
                                }
                            }
                        }
                    } else if (scene.light == SceneLight.NIGHT) {
                        for ((i, seed) in seeds.withIndex()) {
                            val alpha = .25f + .20f * sin((phase + seed.y) * FullTurn)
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
