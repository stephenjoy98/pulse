package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.haptics.*
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.common.ui.SwipeSnackbarHost

/** A Material icon from res/drawable (vector drawables made by tools/make_icons.py). */
@Composable
fun MaterialIcon(@DrawableRes res: Int, contentDescription: String?, modifier: Modifier = Modifier, tint: Color? = null) {
    if (tint != null) Icon(painterResource(res), contentDescription, modifier, tint)
    else Icon(painterResource(res), contentDescription, modifier)
}

/** An icon button with a long-press tooltip showing its label. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipIconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // The outer Box carries layout modifiers so alignment inside a parent Box still works.
    Box(modifier) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(label) } },
            state = rememberTooltipState(),
        ) {
            IconButton(onClick = tapped(onClick = onClick), enabled = enabled) { MaterialIcon(icon, label) }
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) = TipIconButton(R.drawable.ic_arrow_back, "Back", onBack)

/** A page with a large collapsing title and a back button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState? = null,
    navIcon: @Composable () -> Unit = { BackButton(onBack) },
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = navIcon,
                actions = { actions() },
                scrollBehavior = scroll,
            )
        },
        snackbarHost = { if (snackbar != null) SwipeSnackbarHost(snackbar) },
        content = content,
    )
}

/** A wide AlertDialog: every pop-up in the app is wide (heat-map rule). */
@Composable
fun WideAlertDialog(
    onDismiss: () -> Unit,
    title: String,
    confirm: @Composable () -> Unit,
    dismiss: (@Composable () -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        title = { Text(title) },
        text = text,
        confirmButton = confirm,
        dismissButton = dismiss,
    )
}

