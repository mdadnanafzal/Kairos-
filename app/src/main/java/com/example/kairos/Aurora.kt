package com.example.kairos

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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The "Aurora" look: a soft glow behind every screen, with see-through "glass" cards on top.

private val GlowViolet = Color(0xFF6A4DFF)
private val GlowCoral = Color(0xFFFF6A5C)

/** Fills the screen with the glowing background and draws [content] on top. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val base = MaterialTheme.colorScheme.background
    val strength = if (isSystemInDarkTheme()) 1f else 0.45f // pastel in light mode
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(base)
                glow(GlowViolet, 0.7f * strength, Offset(size.width * 0.15f, size.height * 0.2f), size.width * 0.85f)
                glow(GlowCoral, 0.5f * strength, Offset(size.width * 1.02f, size.height * 0.38f), size.width * 0.7f)
            },
        content = content
    )
}

/** One soft round light: strongest in the middle, gone at [radius]. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.glow(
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
        alpha = if (isSystemInDarkTheme()) 0.62f else 0.72f
    )

/** For small text right on the glow, where the usual grey is hard to read. */
val onGlowColor: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)

/** The thin light edge that makes a card look like glass. */
val glassBorder: BorderStroke
    @Composable get() = BorderStroke(
        1.dp, if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.12f) else Color.White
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
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            border = glassBorder,
            shadowElevation = 8.dp
        ) {
            Row(Modifier.padding(5.dp).selectableGroup()) {
                Tab.entries.forEach { tab ->
                    val isSel = tab == selected
                    val content = if (isSel) colors.background else colors.onSurface
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSel) colors.onSurface else Color.Transparent)
                            .selectable(isSel, role = Role.Tab) { onSelect(tab) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(painterResource(tab.icon), contentDescription = null, Modifier.size(20.dp), tint = content)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tab.label,
                            color = content,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
