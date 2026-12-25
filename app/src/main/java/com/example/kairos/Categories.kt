package com.example.kairos

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.concurrent.ConcurrentHashMap

/**
 * The groups apps are sorted into. The ORDER matters: it's the order of the colored
 * segments in the category bar, chosen so neighbouring colors stay easy to tell
 * apart, also for color-blind people (checked with a palette validator).
 */
enum class Category(val label: String) {
    SOCIAL("Social"),
    ENTERTAINMENT("Entertainment"),
    GAMES("Games"),
    COMMUNICATION("Communication"),
    PRODUCTIVITY("Productivity"),
    SHOPPING("Shopping & Food"),
    OTHER("Other")
}

/** Each category's color, with its own shade for dark and light mode. */
val Category.color: Color
    @Composable get() {
        val dark = isSystemInDarkTheme()
        return when (this) {
            Category.SOCIAL -> if (dark) Color(0xFFE24D8B) else Color(0xFFEE7FAC)        // magenta
            Category.ENTERTAINMENT -> if (dark) Color(0xFF338CED) else Color(0xFF257DE0) // blue
            Category.GAMES -> if (dark) Color(0xFFD28E05) else Color(0xFFF2A600)         // yellow
            Category.COMMUNICATION -> if (dark) Color(0xFF9887EF) else Color(0xFF6A4CE2) // violet
            Category.PRODUCTIVITY -> if (dark) Color(0xFF0AAC23) else Color(0xFF008A17)  // green
            Category.SHOPPING -> if (dark) Color(0xFFB05CC4) else Color(0xFFA347C0)      // plum
            Category.OTHER -> if (dark) Color(0xFF6B6E82) else Color(0xFFA3A6B5)         // gray
        }
    }

/** Total time for one category. */
data class CategoryUsage(val category: Category, val timeMs: Long)

object Categories {

    /**
     * Popular apps we know the right group for. Android's own app categories are often
     * missing or too broad (e.g. WhatsApp and YouTube give none), so these come first.
     */
    private val knownApps: Map<String, Category> = buildMap {
        listOf(
            "com.instagram.android", "com.instagram.barcelona", "com.facebook.katana",
            "com.facebook.lite", "com.twitter.android", "com.snapchat.android",
            "com.reddit.frontpage", "com.linkedin.android", "com.pinterest",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.tumblr",
            "com.bereal.ft", "in.mohalla.sharechat", "com.quora.android"
        ).forEach { put(it, Category.SOCIAL) }
        listOf(
            "com.google.android.youtube", "com.netflix.mediaclient", "in.startv.hotstar",
            "com.amazon.avod.thirdpartyclient", "com.jio.media.ondemand",
            "com.spotify.music", "com.google.android.apps.youtube.music",
            "tv.twitch.android.app", "com.mxtech.videoplayer.ad", "com.graymatrix.did",
            "com.sonyliv", "com.jio.jiocinema", "com.amazon.mp3", "com.gaana",
            "com.jio.media.jiobeats"
        ).forEach { put(it, Category.ENTERTAINMENT) }
        listOf(
            "com.supercell.clashofclans", "com.supercell.clashroyale", "com.dts.freefireth",
            "com.pubg.imobile", "com.king.candycrushsaga", "com.ludo.king",
            "com.mojang.minecraftpe", "com.activision.callofduty.shooter"
        ).forEach { put(it, Category.GAMES) }
        listOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger",
            "com.facebook.orca", "org.thoughtcrime.securesms", "com.discord",
            "com.google.android.gm", "com.samsung.android.email.provider",
            "com.microsoft.office.outlook", "com.samsung.android.messaging",
            "com.google.android.apps.messaging", "com.samsung.android.dialer",
            "com.google.android.dialer", "com.truecaller", "com.Slack",
            "com.microsoft.teams", "us.zoom.videomeetings", "com.skype.raider",
            "com.google.android.apps.tachyon"
        ).forEach { put(it, Category.COMMUNICATION) }
        listOf(
            "com.google.android.apps.docs", "com.google.android.apps.docs.editors.docs",
            "com.google.android.apps.docs.editors.sheets",
            "com.google.android.apps.docs.editors.slides", "com.microsoft.office.word",
            "com.microsoft.office.excel", "com.microsoft.office.officehubrow",
            "notion.id", "com.google.android.calendar", "com.samsung.android.calendar",
            "com.google.android.keep", "com.samsung.android.app.notes", "com.todoist",
            "com.google.android.apps.tasks", "com.samsung.android.app.reminder",
            "com.sec.android.app.clockpackage", "com.google.android.deskclock",
            "com.openai.chatgpt", "com.google.android.apps.bard",
            "com.google.android.apps.authenticator2", "com.sec.android.app.popupcalculator",
            "com.google.android.calculator", "com.github.android"
        ).forEach { put(it, Category.PRODUCTIVITY) }
        listOf(
            "in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping",
            "com.flipkart.android", "com.myntra.android", "com.ril.ajio",
            "com.meesho.supply", "com.fsn.nykaa", "com.zzkko", "com.jpl.jiomart",
            "com.application.zomato", "in.swiggy.android", "com.zeptoconsumerapp",
            "com.grofers.customerapp", "com.bigbasket.mobileapp", "com.poncho.eatclub",
            "com.gokhana.customer", "com.dunzo.user", "com.Dominos", "com.ubercab.eats",
            "com.ebay.mobile"
        ).forEach { put(it, Category.SHOPPING) }
        // Apps whose own Android category is misleading (e.g. Chrome calls itself
        // "social", the Play Store "productivity"). Browsers and system apps are Other.
        listOf(
            "com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox",
            "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
            "com.google.android.googlequicksearchbox", "com.android.vending",
            "com.samsung.android.lool"
        ).forEach { put(it, Category.OTHER) }
    }

    // Remember answers so we only ask Android once per app
    private val cache = ConcurrentHashMap<String, Category>()

    // Categories the user picked by hand (loaded from the database). These win.
    // Always replaced as a whole, because the screens and the background checks both use it.
    @Volatile
    private var overrides: Map<String, Category> = emptyMap()

    /** Replaces the hand-picked categories with the ones saved in the database. */
    fun setOverrides(saved: List<CategoryOverride>) {
        overrides = buildMap {
            for (o in saved) {
                // Skip anything we don't recognise (e.g. a category removed in a later version)
                val cat = Category.entries.firstOrNull { it.name == o.category } ?: continue
                put(o.packageName, cat)
            }
        }
    }

    /** True if the user picked this app's category by hand. */
    fun isOverridden(packageName: String) = overrides.containsKey(packageName)

    /** Which group an app belongs to: the user's choice first, then automatic. */
    fun categoryFor(context: Context, packageName: String): Category =
        overrides[packageName] ?: automaticCategoryFor(context, packageName)

    /** The category Kairos picks by itself: our list first, then Android's own category. */
    fun automaticCategoryFor(context: Context, packageName: String): Category =
        cache.getOrPut(packageName) {
            val known = knownApps[packageName]
            val result = known ?: fromAndroid(context.packageManager, packageName)
            // Shows in Logcat (tag "Kairos") how each app got its group, to spot mistakes
            Log.d("Kairos", "category $packageName -> $result (${if (known != null) "list" else "android"})")
            result
        }

    private fun fromAndroid(pm: PackageManager, packageName: String): Category {
        val info = try {
            pm.getApplicationInfo(packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return Category.OTHER
        }
        return when (info.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> Category.SOCIAL
            ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> Category.ENTERTAINMENT
            ApplicationInfo.CATEGORY_GAME -> Category.GAMES
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> Category.PRODUCTIVITY
            else -> Category.OTHER
        }
    }

    /**
     * Adds up time per category, from (packageName, timeMs) pairs.
     * Returns only categories that were used, in the fixed [Category] order.
     */
    fun summarize(context: Context, usage: List<Pair<String, Long>>): List<CategoryUsage> {
        val totals = mutableMapOf<Category, Long>()
        for ((pkg, ms) in usage) {
            val cat = categoryFor(context, pkg)
            totals[cat] = (totals[cat] ?: 0L) + ms
        }
        return Category.entries
            .filter { (totals[it] ?: 0L) > 0L }
            .map { CategoryUsage(it, totals.getValue(it)) }
    }
}
