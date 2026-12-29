package com.example.kairos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val SheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

/**
 * Every panel that slides up from the bottom: a piece of the same plaster wall as the pages,
 * with a title in dots. Put tiles ([KairosCard]) on it for the content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KairosSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    icon: (@Composable () -> Unit)? = null, // left of the title
    content: @Composable ColumnScope.() -> Unit
) {
    val darkIcons = !isSystemInDarkTheme() // for Android's own bars, on the white wall
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(), // a tall panel stops below the clock
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = null, // ours is drawn on the wall, see below
        contentWindowInsets = { WindowInsets(0) }, // the wall runs on behind Android's bottom bar
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = darkIcons,
            isAppearanceLightNavigationBars = darkIcons
        )
    ) {
        // The thin edge sets the panel apart from the page behind it, also in dark mode
        Box {
            WallPicture(Modifier.matchParentSize())
            Box(Modifier.matchParentSize().border(1.dp, onWallColor.copy(alpha = 0.18f), SheetShape))
            Column {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .background(onWallColor.copy(alpha = 0.4f), RoundedCornerShape(50))
                )
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (icon != null) {
                            icon()
                            Spacer(Modifier.width(14.dp))
                        }
                        PageTitle(title)
                    }
                    if (subtitle != null) WallText(subtitle)
                    content()
                }
            }
        }
    }
}

/** An explanation right on the wall. */
@Composable
fun WallText(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = onWallColor
    )
}

/** A text button right on the wall. Orange letters would be too hard to read on white. */
@Composable
fun WallTextButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
    ) { Text(text) }
}
