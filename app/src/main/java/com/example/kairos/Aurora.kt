package com.example.kairos

import android.animation.ValueAnimator
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

// The "Aurora" look: a soft glow behind every screen, with see-through "glass" cards on top.

// The two lights, each from calm to warm (see dayWarmth). Text contrast was checked on all of them.
private val LeftGlow = listOf(Color(0xFF4A5CFF), Color(0xFF6A4DFF), Color(0xFF8A48E8))
private val RightGlow = listOf(Color(0xFF17A08C), Color(0xFFB0509E), Color(0xFFFF6A5C))

/** The color at [warmth] (0..1) on a scale of three colors. */
private fun List<Color>.at(warmth: Float): Color =
    if (warmth < 0.5f) lerp(this[0], this[1], warmth * 2) else lerp(this[1], this[2], warmth * 2 - 1)

/**
 * Fills the screen with the slowly drifting glow and draws [content] on top.
 * [warmth] sets the colors (0 = calm, 1 = warm), [brightness] fades the glow in at the start.
 */
@Composable
fun AuroraBackground(
    warmth: Float,
    modifier: Modifier = Modifier,
    brightness: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit
) {
    val base = MaterialTheme.colorScheme.background
    val strength = if (isSystemInDarkTheme()) 1f else 0.45f // pastel in light mode
    val shownWarmth by animateFloatAsState(warmth, tween(1500), label = "warmth")
    val seconds by driftSeconds()
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(base)
                val light = strength * brightness()
                // Each light swings on its own rhythm, so the pattern never visibly repeats
                fun swing(period: Float) = sin(seconds * 2 * PI / period).toFloat()
                glow(
                    LeftGlow.at(shownWarmth), 0.7f * light,
                    Offset(size.width * (0.17f + 0.13f * swing(23f)), size.height * (0.2f + 0.05f * swing(31f))),
                    size.width * (0.85f + 0.06f * swing(17f))
                )
                glow(
                    RightGlow.at(shownWarmth), 0.5f * light,
                    Offset(size.width * (0.98f - 0.13f * swing(29f)), size.height * (0.38f + 0.06f * swing(19f))),
                    size.width * (0.7f + 0.06f * swing(27f))
                )
            },
        content = content
    )
}

/**
 * The clock behind the drifting glow, in seconds. It ticks 20 times a second: plenty for something
 * this slow and soft, and easier on the battery than the screen's full 120. It only runs while the
 * app is on screen, and stands still if animations are off or the phone is saving power.
 */
@Composable
private fun driftSeconds(): State<Double> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    return produceState(0.0, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val power = context.getSystemService(PowerManager::class.java)
            while (ValueAnimator.areAnimatorsEnabled() && !power.isPowerSaveMode) {
                value = SystemClock.uptimeMillis() / 1000.0
                delay(50)
            }
        }
    }
}

/** One soft round light: strongest in the middle, gone at [radius]. */
private fun DrawScope.glow(
    color: Color, alpha: Float, center: Offset, radius: Float
) = drawRect(
    Brush.radialGradient(
        0f to color.copy(alpha = alpha),
        0.5f to color.copy(alpha = alpha * 0.45f),
        1f to color.copy(alpha = 0f),
        center = center,
        radius = radius
    )
)

/**
 * The see-through color of cards. Solid enough to keep text and the status colors readable
 * on top of the glow, so don't make it lighter without checking the contrast.
 */
val glassColor: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainer.copy(
        alpha = if (isSystemInDarkTheme()) 0.62f else 0.78f
    )

/** For small text right on the glow, where the usual grey is hard to read. */
val onGlowColor: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)

/** The thin edge that makes a card look like glass: light from above, fading out downwards. */
val glassBorder: BorderStroke
    @Composable get() = BorderStroke(
        1.dp,
        if (isSystemInDarkTheme()) Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))
        ) else SolidColor(Color.White)
    )

/** Lets a list fade out at the top edge and behind the floating tab bar ([bottom] high). */
fun Modifier.fadingEdges(bottom: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val top = 14.dp.toPx() / size.height
        val barTop = 1f - bottom.toPx() / size.height
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                top to Color.Black,
                barTop.coerceIn(top, 1f) to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn // keeps the list only where the gradient is black
        )
    }

/** The floating pill at the bottom that switches between the tabs. */
@Composable
fun TabPill(selected: Tab, onSelect: (Tab) -> Unit) {
    // Wide enough for large text settings too
    val tabWidth = (118 * LocalDensity.current.fontScale).coerceIn(118f, 172f).dp
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = glassBorder,
            shadowElevation = 12.dp
        ) {
            SlidingSwitch(
                labels = Tab.entries.map { it.label },
                selected = selected.ordinal,
                onSelect = { onSelect(Tab.entries[it]) },
                modifier = Modifier.width(tabWidth * Tab.entries.size),
                icons = Tab.entries.map { it.icon }
            )
        }
    }
}

/** Options side by side, with a soft highlight that slides to the selected one. */
@Composable
fun SlidingSwitch(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<Int> = emptyList()
) {
    val colors = MaterialTheme.colorScheme
    val tick = rememberTick()
    BoxWithConstraints(modifier.padding(5.dp).height(48.dp)) {
        val slot = maxWidth / labels.size
        val x by animateDpAsState(
            slot * selected, spring(dampingRatio = 0.85f, stiffness = 500f), label = "highlight"
        )
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 0) }
                .width(slot)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(
                    if (isSystemInDarkTheme()) colors.onSurface.copy(alpha = 0.14f)
                    else colors.primary.copy(alpha = 0.14f)
                )
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            labels.forEachIndexed { i, label ->
                val isSel = i == selected
                val color by animateColorAsState(
                    if (isSel) colors.onSurface else colors.onSurface.copy(alpha = 0.65f), label = "tab"
                )
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .selectable(isSel, role = Role.Tab) {
                            if (!isSel) tick()
                            onSelect(i)
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    icons.getOrNull(i)?.let {
                        Icon(painterResource(it), contentDescription = null, Modifier.size(20.dp), tint = color)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        label,
                        color = color,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
