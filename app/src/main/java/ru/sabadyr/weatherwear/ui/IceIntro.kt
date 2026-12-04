package ru.sabadyr.weatherwear.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random
import ru.sabadyr.weatherwear.R

@Composable
internal fun IceIntro(splashDismissed: State<Boolean>, modifier: Modifier = Modifier, onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    var play by remember { mutableStateOf(false) }
    var hasFrame by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var fracture by remember { mutableStateOf(false) }
    val opacity = remember { Animatable(1f) }
    val split = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            finished()
            return@LaunchedEffect
        }
        withTimeoutOrNull(350L) { snapshotFlow { splashDismissed.value }.first { it } }
        play = true
    }
    LaunchedEffect(play, fracture, ended) {
        if (play && !fracture && !ended) {
            delay(3000)
            ended = true
        }
    }
    LaunchedEffect(fracture) {
        if (fracture) {
            split.animateTo(1f, tween(685, easing = LinearEasing))
            finished()
        }
    }
    LaunchedEffect(ended) {
        if (ended) {
            opacity.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
            finished()
        }
    }

    val backdrop = if (fracture) modifier else modifier.background(Color.Black)
    Box(backdrop.graphicsLayer { alpha = opacity.value }
        .semantics { contentDescription = "Ледяная заставка" }
        .clickable(interactionSource = null, indication = null, onClickLabel = "Пропустить заставку") { finished() },
        contentAlignment = Alignment.Center,
    ) {
        if (fracture) {
            FracturedIce(Modifier.fillMaxSize()) { split.value }
        } else if (play) {
            AndroidView(
                factory = { IceVideoView(it, onFrame = { hasFrame = true }, onEnd = { completed ->
                    if (!ended && completed && hasFrame) fracture = true else ended = true
                }) },
                modifier = Modifier.fillMaxSize(), onReset = null, onRelease = { it.close() },
            )
        }
        if (!fracture && !hasFrame) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ice_intro_wordmark), null, Modifier.fillMaxWidth(.73f).aspectRatio(1f))
            }
        }
    }
}

private data class IceShard(val outline: Path, val center: Offset, val travel: Offset, val turn: Float)

@Composable
private fun FracturedIce(modifier: Modifier, progress: () -> Float) {
    val frozen = ImageBitmap.imageResource(R.drawable.ice_intro_frozen)
    Box(modifier.drawWithCache {
        val screen = size.toIntSize()
        val random = Random(23)
        val columns = 5
        val rows = 4
        val origin = Offset(size.width / 2f, size.height / 2f)
        val nodes = List(rows + 1) { row ->
            List(columns + 1) { column ->
                val x = if (column in 1 until columns) column + (random.nextFloat() - .5f) * .78f else column.toFloat()
                val y = if (row in 1 until rows) row + (random.nextFloat() - .5f) * .76f else row.toFloat()
                Offset(x / columns * size.width, y / rows * size.height)
            }
        }
        fun shard(a: Offset, b: Offset, c: Offset): IceShard {
            val middle = (a + b + c) / 3f
            val direction = middle - origin
            return IceShard(Path().apply {
                moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close()
            }, middle, Offset(direction.x * (.48f + random.nextFloat() * .82f),
                direction.y * .57f + size.height * (.10f + random.nextFloat() * .21f)),
                (random.nextFloat() - .5f) * 55f)
        }
        val shards = buildList {
            for (row in 0 until rows) for (column in 0 until columns) {
                val a = nodes[row][column]
                val b = nodes[row][column + 1]
                val c = nodes[row + 1][column]
                val d = nodes[row + 1][column + 1]
                if (random.nextBoolean()) {
                    add(shard(a, b, d)); add(shard(a, d, c))
                } else {
                    add(shard(a, b, c)); add(shard(b, d, c))
                }
            }
        }
        onDrawBehind {
            val moment = progress()
            if (moment < .18f) {
                drawImage(frozen, dstSize = screen, filterQuality = FilterQuality.Low)
                val crack = Color(0xFF2C4E63).copy(alpha = (moment / .18f) * .63f)
                shards.forEach { drawPath(it.outline, crack, style = Stroke(1.05f.dp.toPx())) }
            } else {
                val movement = ((moment - .18f) / .82f).coerceIn(0f, 1f)
                val alpha = (1f - (movement - .33f) / .67f).coerceIn(0f, 1f)
                for (piece in shards) {
                    withTransform({
                        translate(piece.travel.x * movement, piece.travel.y * movement + size.height * .63f * movement * movement)
                        rotate(piece.turn * movement, piece.center)
                    }) {
                        clipPath(piece.outline) {
                            drawImage(frozen, dstSize = screen, alpha = alpha, filterQuality = FilterQuality.Low)
                        }
                    }
                }
            }
        }
    })
}

private class IceVideoView(context: Context, private val onFrame: () -> Unit, private val onEnd: (Boolean) -> Unit) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var video: MediaPlayer? = null
    private var output: Surface? = null
    private var hasFrame = false

    init { surfaceTextureListener = this }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        val surface = Surface(texture)
        val player = MediaPlayer()
        output = surface
        video = player
        try {
            resources.openRawResourceFd(R.raw.ice_intro_freeze).use { player.setDataSource(it) }
            player.setSurface(surface)
            player.setOnPreparedListener { if (video === it) it.start() }
            player.setOnCompletionListener { onEnd(true) }
            player.setOnErrorListener { _, _, _ -> close(); onEnd(false); true }
            player.prepareAsync()
        } catch (_: IOException) {
            close()
            onEnd(false)
        } catch (_: IllegalStateException) {
            close()
            onEnd(false)
        }
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
        if (!hasFrame) {
            hasFrame = true
            onFrame()
        }
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        close()
        return true
    }

    fun close() {
        video?.release()
        video = null
        output?.release()
        output = null
    }
}
