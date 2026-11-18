package ru.sabadyr.weatherwear.ui

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toIntSize
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import ru.sabadyr.weatherwear.R

private const val FreezeEndMillis = 880
private const val CrackStartMillis = 990
private const val ShatterStartMillis = 1275
private const val IntroDurationMillis = 1800
private const val FreezeFrames = 24
private const val CrackFrames = 8
private const val ShatterFrames = 16
private const val AtlasColumns = 12
private const val AtlasRows = 4

@Composable
internal fun IceIntro(splashDismissed: State<Boolean>, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }
    if (!visible) return

    val time = remember { Animatable(0f) }
    val atlas = ImageBitmap.imageResource(R.drawable.ice_intro_frames)
    val wordmark = painterResource(R.drawable.ice_intro_wordmark)
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        // Некоторые запуски обходятся без системной заставки и её обратного вызова.
        withTimeoutOrNull(850L) { snapshotFlow { splashDismissed.value }.first { it } }
        // Один пропущенный кадр на старте не должен перескочить сразу через раскол.
        time.animateTo(CrackStartMillis.toFloat(), tween(CrackStartMillis, easing = LinearEasing))
        time.animateTo(
            ShatterStartMillis.toFloat(),
            tween(ShatterStartMillis - CrackStartMillis, easing = LinearEasing),
        )
        time.animateTo(
            IntroDurationMillis.toFloat(),
            tween(IntroDurationMillis - ShatterStartMillis, easing = LinearEasing),
        )
        visible = false
    }
    LaunchedEffect(context) {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@LaunchedEffect

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val effects = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attributes).build()
        try {
            val loaded = CompletableDeferred<Boolean>()
            effects.setOnLoadCompleteListener { _, _, status -> loaded.complete(status == 0) }
            val crack = effects.load(context, R.raw.ice_intro_crack, 1)
            if (crack == 0 || !loaded.await()) return@LaunchedEffect

            snapshotFlow { time.value >= CrackStartMillis }.first { it }
            effects.play(crack, 1f, 1f, 1, 0, 1f)
            awaitCancellation()
        } finally {
            effects.release()
        }
    }

    Box(
        modifier
            .clipToBounds()
            .semantics { contentDescription = "Ледяная заставка" }
            .clickable(interactionSource = null, indication = null, onClickLabel = "Пропустить заставку") {
                visible = false
            }
            .drawWithCache {
                val tile = IntSize(atlas.width / AtlasColumns, atlas.height / AtlasRows)
                val screen = size.toIntSize()
                val wordmarkSize = wordmark.intrinsicSize
                val wordmarkLeft = (size.width - wordmarkSize.width) / 2f
                val wordmarkTop = (size.height - wordmarkSize.height) / 2f
                onDrawBehind {
                    val progress = time.value
                    // Кадры разлёта собраны из фрагментов последнего замёрзшего кадра.
                    val frame = when {
                        progress < FreezeEndMillis -> frameAt(progress, 0, FreezeEndMillis, FreezeFrames)
                        progress < CrackStartMillis -> FreezeFrames - 1
                        progress < ShatterStartMillis -> FreezeFrames +
                            frameAt(progress, CrackStartMillis, ShatterStartMillis, CrackFrames)
                        else -> FreezeFrames + CrackFrames +
                            frameAt(progress, ShatterStartMillis, IntroDurationMillis, ShatterFrames)
                    }
                    if (frame < FreezeFrames - 1) {
                        drawRect(Color.Black)
                        translate(wordmarkLeft, wordmarkTop) {
                            with(wordmark) { draw(wordmarkSize) }
                        }
                    }
                    drawImage(
                        image = atlas,
                        srcOffset = IntOffset(frame % AtlasColumns * tile.width, frame / AtlasColumns * tile.height),
                        srcSize = tile,
                        dstSize = screen,
                        filterQuality = FilterQuality.Medium,
                    )
                }
            },
    )
}

private fun frameAt(progress: Float, start: Int, end: Int, count: Int): Int =
    (((progress - start) / (end - start)) * count).toInt().coerceIn(0, count - 1)
