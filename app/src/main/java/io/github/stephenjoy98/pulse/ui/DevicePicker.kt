package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Devices
import kotlinx.coroutines.launch

/** Whose counts the page shows; tapping it opens [DevicesSheet]. Only there with two or more devices. [device]: null for all. */
@Composable
fun DevicePill(device: Device?, onClick: () -> Unit) {
    val name = device?.name ?: "All devices"
    val c = MaterialTheme.colorScheme
    Surface(tapped(onClick = onClick), Modifier.semantics { contentDescription = "Showing $name. Change" }, shape = RoundedCornerShape(18.dp), color = c.surfaceContainerHigh) {
        Row(Modifier.height(36.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MaterialIcon(device?.kind?.icon ?: R.drawable.ic_devices, null, Modifier.size(18.dp), c.onSurfaceVariant)
            // The page's own title stands beside it on Heatmap, so a long name gives way.
            Text(name, Modifier.padding(horizontal = 6.dp).widthIn(max = 132.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MaterialIcon(R.drawable.ic_expand_more, null, Modifier.size(18.dp), c.onSurfaceVariant)
        }
    }
}

/** Picks a device to look at, or with [all] every device added up. [viewed] and what's picked are as in [Devices.viewed]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSheet(viewed: String?, others: List<Device>, all: Boolean, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun pick(id: String?) { onPick(id); scope.launch { sheet.hide(); onDismiss() } }
    val self = Devices.self()
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            Text("Devices", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 12.dp, bottom = 16.dp))
            SettingsGroup(null) {
                if (all) tile { DeviceRow(R.drawable.ic_devices, "All devices", "Added up", viewed == Devices.ALL) { pick(Devices.ALL) } }
                tile { DeviceRow(self.kind.icon, self.name, "This ${self.kind.word}", viewed == null || !all && viewed == Devices.ALL) { pick(null) } }
                for (d in others) tile { DeviceRow(d.kind.icon, d.name, "Up to date as of ${moment(context, d.upTo)}", viewed == d.id) { pick(d.id) } }
            }
        }
    }
}

@Composable
private fun DeviceRow(icon: Int, name: String, text: String, chosen: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = tapped(Haptic.SELECT, onClick)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MaterialIcon(icon, null, tint = c.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        if (chosen) MaterialIcon(R.drawable.ic_check, null)
    }
}
