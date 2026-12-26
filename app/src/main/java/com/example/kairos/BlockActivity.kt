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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import androidx.core.graphics.drawable.toBitmap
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

    AuroraBackground(warmth = 1f) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()), // small or sideways screens
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // A full ring around the app's icon: the day's time is used up
                ProgressRing(fraction = 1f, size = 180.dp, strokeWidth = 14.dp) {
                    if (info != null) {
                        Image(
                            packageManager.getApplicationIcon(info).toBitmap(192, 192).asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(20.dp))
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
                Text(
                    "Time's up for today",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "You've used $name for ${formatLimit((usedMs / 60_000).toInt())} today. " +
                        "Your limit is ${formatLimit(limitMinutes)}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = onGlowColor,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (extraTaken) "Your ${ExtraTime.MINUTES} extra minutes are used up too. It opens again after midnight."
                    else "It opens again after midnight.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onGlowColor,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text("Go to home screen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (!extraTaken) {
                TextButton(onClick = onMoreTime, modifier = Modifier.fillMaxWidth()) {
                    Text("${ExtraTime.MINUTES} more minutes (once a day)")
                }
            }
        }
    }
}
