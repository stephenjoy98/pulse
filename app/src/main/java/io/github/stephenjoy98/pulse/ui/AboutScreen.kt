package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.haptics.*
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import io.github.stephenjoy98.common.ui.PageScaffold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.common.changelog.Changelog
import io.github.stephenjoy98.common.changelog.Release
import io.github.stephenjoy98.common.changelog.ReleaseNotes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.stephenjoy98.common.apps.*
import io.github.stephenjoy98.common.about.*

/** Everything Pulse currently does. Keep this in step with every release (see CLAUDE.md). */
private val FEATURES = listOf(
    R.drawable.ic_touch_app to "Counts every tap, swipe and long press in every app, also while Pulse is closed, through Shevery or Shizuku",
    R.drawable.ic_autorenew to "Basic mode, if you want it: goes on counting after a restart, with approximate places, until Shevery is connected",
    R.drawable.ic_insights to "Heatmaps of where you touch: of all apps or one, for today, the last 7 or 30 days or all time, upright or sideways, taps or swipes alone, and of the keyboard",
    R.drawable.ic_bar_chart to "Today: touches compared with your usual, how far your finger travelled, screen time, unlocks, your busiest hours and most touched apps",
    R.drawable.ic_grid_view to "Apps by touches, time, touches a minute or times opened, each with its own page; leave out the ones you don't want counted",
    R.drawable.ic_emoji_events to "Records: your busiest day and hour, and finger travel, screen time and unlocks by day, week, month, year and of all time",
    R.drawable.ic_smartphone to "The screen, the charger and the battery on any day, week or month: pick it from a calendar or drag back; pinch a day, or hold to see the time and the app that was open",
    R.drawable.ic_description to "A report by the hour, day, week or month, to save or share as CSV or PDF",
    R.drawable.ic_text_fields to "How often you press each letter, digit and other key, per day, never in which order",
    R.drawable.ic_shield to "Keeps totals per hour, never the order of touches; the lock screen and password boxes are left out",
    R.drawable.ic_delete to "Deletes a day, an app or everything when you want it gone, also from your backup",
    R.drawable.ic_backup to "Backs up to your Google account by itself, and brings your counts back after reinstalling",
    R.drawable.ic_devices to "Shows your other devices' counts too, one at a time or all added up",
    R.drawable.ic_link to "An icon on every page shows whether counting is active, and what to do when it isn't",
    R.drawable.ic_palette to "Light and dark themes, colours from your wallpaper, Material expressive, and a different vibration for each kind of action",
    R.drawable.ic_ac_unit to "A winter theme from December to February: snow follows the phone's tilt and piles up on the cards",
    R.drawable.ic_language to "Dates the way you write them, the same in all my apps on this phone if you like",
    R.drawable.ic_system_update to "Updates itself from GitHub releases, by hand or automatically",
    R.drawable.ic_open_in_new to "Lists my other apps: open the ones you have, read about and install the others",
)

@Composable
fun AboutScreen(onBack: () -> Unit, openPage: (Page) -> Unit) {
    // LinkRow, FeaturesCard, CreditsCard and MadeWith buzz by themselves (app-common).
    fun open(page: Page) = openPage(page)
    val context = LocalContext.current
    fun browse(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    PageScaffold("About", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Icon at the side, as in every app by @stephenjoy98 (see CLAUDE.md, "About page").
            Row(verticalAlignment = Alignment.CenterVertically) {
                // painterResource can't draw adaptive icons, so the launcher icon's two layers are drawn here.
                androidx.compose.foundation.layout.Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                        .then(Modifier.background(androidx.compose.ui.res.colorResource(R.color.ic_launcher_background))),
                ) {
                    // The 108 dp foreground, scaled so its 72 dp visible part fills the tile.
                    Image(
                        painterResource(R.mipmap.ic_launcher_foreground), null,
                        Modifier.size(64.dp).graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
                    )
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text("Pulse", style = MaterialTheme.typography.headlineSmall)
                    val channel = when (BuildConfig.CHANNEL) {
                        "beta" -> " · beta ${BuildConfig.BUILD_NUMBER}"
                        "dev" -> " · development build"
                        else -> ""
                    }
                    Text(
                        "Version ${BuildConfig.VERSION_NAME}$channel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "Pulse counts your taps and swipes and shows where on the screen they land, in which apps and at what hours. " +
                    "It adds them up and forgets the rest.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeaturesCard(FEATURES, onSeeAll = { open(Page.FEATURES) })

            // Links: icon, title, grey line; GitHub, Changelog, the app's own links, Licence. Same in every app.
            AboutCard(padding = 0.dp) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    LinkRow(R.drawable.ic_code, "GitHub", "@$GITHUB_USER") { browse(GITHUB_PROFILE) }
                    LinkRow(R.drawable.ic_history, "Changelog", "Everything that changed, version by version") { open(Page.CHANGELOG) }
                    LinkRow(R.drawable.ic_code, "Source code", "github.com/$GITHUB_USER/pulse") {
                        browse("https://github.com/$GITHUB_USER/pulse")
                    }
                    LinkRow(R.drawable.ic_description, "Licence", "GNU GPL 3.0 or later") {
                        browse("https://github.com/$GITHUB_USER/pulse/blob/main/LICENSE")
                    }
                }
            }

            AboutCard {
                Text("Thanks to Shizuku and Shevery", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android hides touches in other apps from Pulse. Shizuku by RikkaApps, and Shevery, which is built on it, let you allow it.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }

            CreditsCard("Open-source libraries", LIBRARIES) { browse(it) }

            AppsSection(Modifier.fillMaxWidth())
            // Privacy line, then the credit: the same order and look in every app.
            Text(
                "Your counts stay on your phone, and in your own backup if you sign in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            MadeWith(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) { browse(GITHUB_PROFILE) }
        }
    }
}


/** Everything Pulse is built with, with its licence (see THIRD_PARTY_NOTICES.md). */
private val LIBRARIES = listOf(
    Credit("app-common (shared look of @stephenjoy98's apps)", "GNU GPL 3.0 or later", "https://github.com/stephenjoy98/app-common"),
    Credit("Shizuku API", "MIT License", "https://github.com/RikkaApps/Shizuku-API"),
    Credit("multihaptic", "MIT License", "https://github.com/xfqwdsj/multihaptic"),
    Credit("Jetpack Compose, Material 3 and AndroidX (incl. WorkManager, Credential Manager)", "Apache License 2.0", "https://developer.android.com/jetpack/androidx"),
    Credit("Kotlin and kotlinx.coroutines", "Apache License 2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
    Credit("Firebase Authentication and Cloud Firestore", "Apache License 2.0 (SDK); Firebase Terms of Service", "https://firebase.google.com/terms"),
    Credit("Sign in with Google (Google Identity Services)", "Google APIs Terms of Service", "https://developers.google.com/terms"),
    Credit("Material icons", "Apache License 2.0", "https://github.com/google/material-design-icons"),
    Credit("JoyPixels emoji artwork (flag)", "JoyPixels Free License, with attribution", "https://www.joypixels.com/licenses"),
)

/** Every feature on its own page (opened from "See all" on About), so the About page itself never shifts. */
@Composable
fun FeaturesScreen(onBack: () -> Unit) {
    PageScaffold("What it does", onBack) { padding ->
        LazyColumn(
            contentPadding = padding,
            modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            item {
                Text(
                    "${FEATURES.size} features",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            items(FEATURES) { (icon, text) -> FeatureRow(icon, text) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val releases = remember { Changelog.load(context) }
    PageScaffold("Changelog", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            releases.forEach { ReleaseNotes(it) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

