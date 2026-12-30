package io.github.stephenjoy98.pulse.ui

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.IndeterminateHaptics
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import kotlinx.coroutines.launch

/** What the icon at the top of every page says about counting. */
enum class CountingState(@DrawableRes val icon: Int, val dot: Color, val label: String) {
    ACTIVE(R.drawable.ic_link, ChargerColour, "Active"),
    /** Connected but switched off: without its own colour the icon would look fine while nothing is counted. */
    OFF(R.drawable.ic_link, Color(0xFFF5A623), "Counting is off"),
    STARTING(R.drawable.ic_link, Color(0xFF8E918F), "Starting"),
    /** Shevery isn't connected, but touches are counted all the same. */
    BASIC(R.drawable.ic_link_off, Color(0xFF4C9BFF), "Basic mode"),
    NOT_ACTIVE(R.drawable.ic_link_off, Color(0xFFF5A623), "Not active");

    companion object {
        fun of(connection: Connection.State, counting: Boolean, basic: Boolean): CountingState = when {
            basic -> BASIC
            connection.step == Connection.Step.STARTING -> STARTING
            connection.step != Connection.Step.READY || connection.error != null -> NOT_ACTIVE
            counting -> ACTIVE
            else -> OFF
        }
    }
}

/** The connection icon with its dot; tapping it opens [ConnectionSheet]. */
@Composable
fun ConnectionIcon(state: CountingState, onClick: () -> Unit) = Box {
    TipIconButton(state.icon, "Connection: ${state.label}", onClick)
    Box(
        Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 9.dp).size(11.dp)
            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape).padding(1.dp).background(state.dot, CircleShape),
    )
}

/** Says how counting is going and, when something is needed, has the one button that does it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionSheet(connection: Connection.State, counting: Boolean, basic: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun close() { scope.launch { sheet.hide(); onDismiss() } }

    val server = installedServer(context)
    val name = server?.second ?: "Shevery"
    var button: String? = null
    var action: () -> Unit = {}
    val title: String
    val text: String
    when (connection.step) {
        Connection.Step.NO_SERVER -> if (basic) {
            title = "Counting in Basic mode"
            val limits = "Touches are counted, but their places are approximate, and keys and finger travel aren't counted."
            if (server == null) text = "$limits\n\nTo count exactly, install Shevery or Shizuku and start it. Pulse then switches by itself."
            else {
                text = "$name isn't connected. $limits\n\nConnect to Wi-Fi so $name can use wireless debugging. Pulse then switches to exact counting by itself."
                button = "Open $name"
                action = { context.packageManager.getLaunchIntentForPackage(server.first)?.let(context::startActivity); close() }
            }
        } else {
            title = "$name isn't active"
            if (server == null) text = "Pulse counts through Shevery or Shizuku. Install one of them, start it, then come back."
            else {
                text = "Touches aren't being counted. Open $name and check that it's running; counting then goes on by itself."
                button = "Open $name"
                action = { context.packageManager.getLaunchIntentForPackage(server.first)?.let(context::startActivity); close() }
            }
        }
        Connection.Step.NO_PERMISSION -> {
            title = "Allow Pulse to use $name"
            text = if (connection.denied) "It wasn't allowed. If the button doesn't ask again, allow Pulse in $name's list of apps."
            else "Android hides touches in other apps from Pulse. $name can show them, if you allow it."
            button = "Allow"
            action = { Connection.requestPermission() }
        }
        Connection.Step.STARTING -> {
            title = "Starting"
            text = "The touch reader starts in a few seconds."
        }
        Connection.Step.FAILED -> {
            title = "The touch reader didn't start"
            text = "If trying again doesn't help, Copy report in Settings has the reason."
            button = "Try again"
            action = { Connection.retry() }
        }
        Connection.Step.READY -> if (counting && connection.error == null) {
            title = "Counting touches"
            text = "$name is active. Counting goes on while Pulse is closed."
        } else {
            title = if (connection.error != null) "Something went wrong" else "Counting is off"
            text = connection.error ?: "$name is active, but touches aren't being counted. Pulse adds them up per hour, app and small square of the screen, and leaves out the lock screen and passwords."
            button = if (connection.error != null) "Try again" else "Start counting"
            action = {
                scope.launch {
                    val worked = Connection.setCounting(true)
                    haptic(if (worked) Haptic.CONFIRM else Haptic.REJECT)
                    if (worked) close()
                }
            }
        }
    }
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            if (connection.step == Connection.Step.STARTING) IndeterminateHaptics()
            button?.let { Button(tapped(onClick = action), Modifier.padding(top = 20.dp).fillMaxWidth().height(52.dp)) { Text(it) } }
        }
    }
}

/** Package and name of the Shevery or Shizuku on this phone. */
private fun installedServer(context: Context): Pair<String, String>? = SERVERS.firstNotNullOfOrNull { p ->
    runCatching { p to context.packageManager.getApplicationInfo(p, 0).loadLabel(context.packageManager).toString() }.getOrNull()
}
