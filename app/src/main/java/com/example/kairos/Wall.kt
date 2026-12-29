package com.example.kairos

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.util.Random

// The look of Kairos: matte black tiles on a rough plaster wall, with one accent color (orange).

/** Fills the screen with the plaster wall (white, or dark at night) and draws [content] on it. */
@Composable
fun WallBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        WallPicture(Modifier.matchParentSize())
        content()
    }
}

/** The plaster itself, always at the same scale, so pages and panels look like one wall. */
@Composable
fun WallPicture(modifier: Modifier) {
    Image(
        painterResource(if (isSystemInDarkTheme()) R.drawable.wall_night else R.drawable.wall_day),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        alignment = Alignment.TopCenter
    )
}

/** For small text right on the wall, a bit softer than the titles. */
val onWallColor: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)

/** How round the tiles are. */
val TileShape = RoundedCornerShape(18.dp)

/** Smaller parts inside a tile, such as the selected tab and buttons. */
val InnerShape = RoundedCornerShape(13.dp)

/**
 * A very fine, uneven grain: it makes the tiles look matte instead of like flat, shiny plastic.
 * It's made once and shared by all tiles. Each grain is one dp big.
 */
private val grainBitmap: Bitmap by lazy {
    val size = 192
    val random = Random(3) // a fixed start, so it always looks the same
    val pixels = IntArray(size * size) {
        val alpha = (11 + 8 * random.nextGaussian()).toInt().coerceIn(0, 32) // of 255
        alpha shl 24 or 0xFFFFFF
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/** Draws the matte grain over a tile's color, below its content. */
@Composable
fun Modifier.matte(): Modifier {
    val density = LocalDensity.current.density
    val brush = remember(density) {
        ShaderBrush(BitmapShader(grainBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(density, density) })
        })
    }
    return background(brush)
}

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

/** The floating bar at the bottom that switches between the tabs. */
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
            shape = TileShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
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

/** Options side by side, with an orange highlight that slides to the selected one. */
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
                .clip(InnerShape)
                .background(colors.primary)
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            labels.forEachIndexed { i, label ->
                val isSel = i == selected
                val color by animateColorAsState(
                    if (isSel) colors.onPrimary else colors.onSurface.copy(alpha = 0.8f), label = "tab"
                )
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(InnerShape)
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
