package uk.chillibook.diary

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.delay

private val kindWords = listOf(
    "I’m glad you’re here.",
    "You can take today at your own pace.",
    "A little rest is always welcome.",
    "One small thing is plenty.",
    "It’s lovely to see you again.",
    "You deserve a bit of kindness, too.",
    "Some days ask a lot of you. I’m cheering you on.",
    "Take all the time you need.",
    "It’s okay to leave a few things for tomorrow.",
    "I’m rooting for you. 🌱",
    "Thanks for making a little time for yourself.",
    "However today feels, you’re welcome here."
)

@Composable
internal fun FriendlyFlower(progress: () -> Float, flying: Boolean, onPosition: (Rect) -> Unit) {
    var phrase by remember { mutableIntStateOf(kindWords.indices.random()) }
    val bubble = remember { MutableTransitionState(false) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(phrase, flying) {
        if (bubble.targetState && !flying) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5500L, containsText = true) ?: 5500L)
        }
        bubble.targetState = false
    }
    Box(Modifier.onGloballyPositioned { onPosition(it.boundsInRoot()) }) {
        IconButton(onClick = {
            phrase = (phrase + 1) % kindWords.size
            bubble.targetState = true
        }, enabled = !flying, modifier = Modifier.size(48.dp).semantics {
            contentDescription = "A kind word from the flower"
        }) {
            BloomingFlower(progress, Modifier.graphicsLayer { alpha = if (flying) 0f else 1f })
        }
        val color = MaterialTheme.colorScheme.primary
        val offset = with(LocalDensity.current) { IntOffset(0, 45.dp.roundToPx()) }
        if (bubble.targetState || bubble.currentState) Popup(alignment = Alignment.TopStart, offset = offset) {
            AnimatedVisibility(bubble, enter = fadeIn(), exit = fadeOut(tween(450))) {
                Column(Modifier.widthIn(max = 246.dp)) {
                    Canvas(Modifier.padding(start = 15.dp).size(18.dp, 10.dp)) {
                        drawPath(Path().apply {
                            moveTo(size.width / 2, 0f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }, color)
                    }
                    Surface(shape = RoundedCornerShape(18.dp), color = color,
                        contentColor = MaterialTheme.colorScheme.onPrimary) {
                        Text(kindWords[phrase], Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            }
        }
    }
}
