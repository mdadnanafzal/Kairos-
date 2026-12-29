package com.example.kairos

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.kairos.ui.theme.Doto
import com.example.kairos.ui.theme.KairosTheme

/**
 * The full-screen "Time's up" page that covers an app once its daily limit is reached.
 * LimitWatcherService opens it. Because it's a real screen on top, the app underneath
 * is paused and its time stops counting.
 */
class BlockActivity : ComponentActivity() {

    // The intent says which app is blocked. It changes if another app gets blocked later.
    private var request by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request = intent
        enableEdgeToEdge()
        setContent {
            KairosTheme {
                // Back would return to the blocked app, so it goes home instead
                BackHandler { goHome() }
                request?.let {
                    BlockScreen(it, onGoHome = ::goHome, onMoreTime = { giveMoreTime(it) })
                }
            }
        }
    }

    // Android reuses this page if it's still open in the background
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = intent
    }

    /** "5 more minutes": closing this page shows the app underneath again. */
    private fun giveMoreTime(request: Intent) {
        val app = request.getStringExtra(PACKAGE) ?: return
        ExtraTime.grant(this, app, request.getLongExtra(USED_MS, 0L))
        finish()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    companion object {
        const val PACKAGE = "package"
        const val USED_MS = "usedMs"
        const val LIMIT_MINUTES = "limitMinutes"

        fun show(context: Context, limit: AppLimit, usedMs: Long) {
            context.startActivity(
                Intent(context, BlockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(PACKAGE, limit.packageName)
                    .putExtra(USED_MS, usedMs)
                    .putExtra(LIMIT_MINUTES, limit.minutes)
            )
        }
    }
}

@Composable
private fun BlockActivity.BlockScreen(
    request: Intent,
    onGoHome: () -> Unit,
    onMoreTime: () -> Unit
) {
    val app = request.getStringExtra(BlockActivity.PACKAGE).orEmpty()
    val usedMs = request.getLongExtra(BlockActivity.USED_MS, 0L)
    val extraTaken = ExtraTime.endsAtMs(this, app) != null
    val limitMinutes = request.getIntExtra(BlockActivity.LIMIT_MINUTES, 0)
    val info = try {
        packageManager.getApplicationInfo(app, 0)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
    val name = info?.let { packageManager.getApplicationLabel(it).toString() } ?: app

    WallBackground {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()), // small or sideways screens
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Time's up for today",
                    style = MaterialTheme.typography.headlineLarge.copy(fontFamily = Doto, fontWeight = FontWeight.Black),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                KairosCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (info != null) {
                            Image(
                                packageManager.getApplicationIcon(info).toBitmap(192, 192).asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.size(44.dp).clip(InnerShape),
                                colorFilter = blackAndWhite
                            )
                            Spacer(Modifier.width(14.dp))
                        }
                        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(16.dp))
                    DotNumber(formatLimit((usedMs / 60_000).toInt()), 76.sp)
                    Text(
                        "used today. Your limit is ${formatLimit(limitMinutes)}.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    SquareBar(1f, rows = 2, over = true)
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    if (extraTaken) "Your ${ExtraTime.MINUTES} extra minutes are used up too. It opens again after midnight."
                    else "It opens again after midnight.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onWallColor,
                    textAlign = TextAlign.Center
                )
            }
            KairosButton("Go to home screen", onGoHome)
            if (!extraTaken) {
                WallTextButton("${ExtraTime.MINUTES} more minutes (once a day)", onMoreTime)
            }
        }
        }
    }
}
