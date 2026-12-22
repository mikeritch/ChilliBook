package uk.chillibook.diary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.delay

@Composable
internal fun StreakCelebration(
    streak: Int,
    target: Rect,
    onFinished: () -> Unit,
    endedOn: LocalDate? = null,
    modifier: Modifier = Modifier
) {
    val message = when {
        endedOn == null -> "$streak days in a row!\nWell done for making time for yourself."
        streak == 1 -> "You made time for both check-ins on ${endedOn.format(DateTimeFormatter.ofPattern("d MMM"))}. Well done!"
        else -> {
            val start = endedOn.minusDays(streak - 1L)
            val date = DateTimeFormatter.ofPattern(if (start.year == endedOn.year) "d MMM" else "d MMM yyyy")
            "${start.format(date)} – ${endedOn.format(date)}\nYou completed both check-ins for $streak days in a row. Well done!"
        }
    }
    val time = remember(streak) { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(streak) {
        val still = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        val readingTime = accessibility?.calculateRecommendedTimeoutMillis(4200L, containsText = true) ?: 4200L
        if (still) {
            time.snapTo(.45f)
            delay(readingTime)
        } else {
            val duration = (readingTime + 2300L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            time.animateTo(1f, tween(duration, easing = LinearEasing))
        }
        finish()
    }
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null,
        onClickLabel = "Dismiss celebration", onClick = onFinished
    )) {
        FlowerShower(streak, { time.value }, Modifier.matchParentSize())
        Layout(
            modifier = Modifier.matchParentSize(),
            content = {
                Text(
                    message,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        .background(colors.surface, RoundedCornerShape(24.dp))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center
                )
                BloomingFlower(progress = { time.value.phase(0f, .15f) })
            }
        ) { children, limits ->
            val width = limits.maxWidth
            val height = limits.maxHeight
            val message = children[0].measure(Constraints(
                maxWidth = minOf((width * .88f).toInt(), 480.dp.roundToPx()),
                maxHeight = (height * .78f).toInt()
            ))
            val gap = 12.dp.roundToPx()
            val diameter = minOf((width * .78f).toInt(), (height * .84f).toInt() - message.height - gap)
                .coerceAtLeast(1)
            val flower = children[1].measure(Constraints.fixed(diameter, diameter))
            val x = (width - diameter) / 2
            val y = (height - diameter - gap - message.height) / 2
            layout(width, height) {
                message.placeWithLayer((width - message.width) / 2, y + diameter + gap) {
                    alpha = time.value.phase(.09f, .18f) * (1f - time.value.phase(.75f, .88f))
                }
                flower.placeWithLayer(x, y) {
                    val travel = FastOutSlowInEasing.transform(time.value.phase(.75f, 1f))
                    val growth = FastOutSlowInEasing.transform(time.value.phase(0f, .15f))
                    scaleX = (.2f + .8f * growth) * (1f - travel) + travel * minOf(target.width, target.height) / diameter
                    scaleY = scaleX
                    translationX = travel * (target.center.x - x - diameter / 2f)
                    translationY = travel * (target.center.y - y - diameter / 2f)
                    alpha = time.value.phase(0f, .04f)
                }
            }
        }
    }
}

private fun Float.phase(start: Float, end: Float) = ((this - start) / (end - start)).coerceIn(0f, 1f)

private val showerColors = listOf(
    Color(0xFFE18BAA), Color(0xFFA997D2), Color(0xFFF0A382), Color(0xFF76B6CC), Color(0xFF84BCA4)
)

private val blossom = Path().apply {
    repeat(6) {
        val angle = it * Math.PI / 3
        val center = Offset(cos(angle).toFloat(), sin(angle).toFloat()) * .58f
        addOval(Rect(center, .42f))
    }
}

private val sparkle = Path().apply {
    moveTo(0f, -1f)
    quadraticTo(.12f, -.12f, .78f, 0f)
    quadraticTo(.12f, .12f, 0f, 1f)
    quadraticTo(-.12f, .12f, -.78f, 0f)
    quadraticTo(-.12f, -.12f, 0f, -1f)
    close()
}

private data class Drop(val x: Float, val start: Float, val duration: Float, val radius: Float, val spin: Float)

@Composable
private fun FlowerShower(streak: Int, progress: () -> Float, modifier: Modifier) {
    val surface = MaterialTheme.colorScheme.surface
    val drops = remember(streak) {
        val random = Random(42)
        val week = if (streak >= 1000) 143 else streak.coerceAtLeast(0) / 7
        val level = sqrt(week / 143f)
        List(120 + week + (220 * level).toInt()) {
            Drop(random.nextFloat(), random.nextFloat() * .65f - .18f,
                .39f + random.nextFloat() * .24f, 7f + random.nextFloat() * (9f + level * 6f),
                random.nextFloat() * 360f - 180f)
        }
    }
    Canvas(modifier) {
        val time = progress()
        val fade = time.phase(0f, .07f) * (1f - time.phase(.72f, .97f))
        drawRect(surface, alpha = .95f * fade)
        drops.forEachIndexed { index, drop ->
            val t = (time - drop.start) / drop.duration
            if (t <= 0f || t >= 1f) return@forEachIndexed
            val flower = index % 3 == 0
            val x = size.width * drop.x + sin(drop.spin + t * 8f) * 22.dp.toPx()
            val y = (size.height + 48.dp.toPx()) * t - 24.dp.toPx()
            val radius = drop.radius.dp.toPx() * if (flower) 1f else .55f + .32f * sin(t * 23f)
            withTransform({
                translate(x, y)
                rotate(drop.spin * t, Offset.Zero)
                scale(radius, radius, Offset.Zero)
            }) {
                if (flower) {
                    drawPath(blossom, showerColors[index % showerColors.size], fade)
                    drawCircle(Color(0xFFFFE6A2), .33f, Offset.Zero, alpha = fade)
                } else {
                    drawPath(sparkle, Color(0xFFEAAF49), fade)
                }
            }
        }
    }
}
