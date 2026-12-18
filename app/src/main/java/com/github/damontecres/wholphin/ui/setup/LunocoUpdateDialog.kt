package com.github.damontecres.wholphin.ui.setup

import android.content.Intent
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.platform.testTag
import com.github.damontecres.wholphin.ui.theme.GlassDialog
import com.github.damontecres.wholphin.ui.theme.GlassAction
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.Release
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.ui.nav.Destination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val LocalLunocoUpdater = staticCompositionLocalOf<UpdateChecker?> { null }
internal val LocalLunocoUpdatePlaybackActive = staticCompositionLocalOf<() -> Boolean> { { false } }
internal fun Modifier.observeUpdateInteraction(updater: UpdateChecker?) =
    if (updater == null) this else onPreviewKeyEvent { updater.userInteraction(); false }

internal fun lunocoUpdateSurfaceAllowed(
    manual: Boolean,
    destination: Destination?,
    playbackActive: Boolean = false,
): Boolean = !playbackActive && if (manual) {
    destination is Destination.Settings || destination == Destination.UpdateApp
} else {
    destination is Destination.Home
}

/** Automatic offers occur only on a ready, idle Home; never in setup, playback or another window. */
@Composable
internal fun LunocoUpdateHost(destination: Destination?) {
    val updater = LocalLunocoUpdater.current ?: return
    val activity = LocalActivity.current ?: return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val playbackActive = rememberUpdatedState(LocalLunocoUpdatePlaybackActive.current)
    val currentDestination = rememberUpdatedState(destination)
    val state by updater.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var download by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    var returnedFromPermission by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Restore the offer, and leave the actual download behind a fresh click.
        returnedFromPermission = true
    }
    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updater.cleanup()
        updater.dismiss()
        open = false
        // ACTION_VIEW results are not reliable installation-success evidence. No success claim.
    }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            if (destination is Destination.Settings || destination == Destination.UpdateApp)
                Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            updater.consumeNotice()
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                open = false
                download?.cancel()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.release, state.manual, state.checking, destination) {
        val checking = state.checking && state.manual
        if (state.release == null && !checking) { open = false; return@LaunchedEffect }
        if (open && state.release != null) updater.presented()
        val allowed = lunocoUpdateSurfaceAllowed(state.manual, destination)
        if (!allowed) {
            returnedFromPermission = false
            download?.cancel()
            open = false
            if (state.manual) { updater.cancelCheck(); updater.dismiss() }
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val active = playbackActive.value()
                if (active && open) {
                    open = false
                    download?.cancel()
                }
                if (!open) {
                    val focused = activity.window.decorView.hasWindowFocus()
                    if (!focused || active) updater.userInteraction()
                    if (!active && focused && (returnedFromPermission || updater.session.mayPrompt(
                            state.manual, updater.homeReady, updater.idleMs(), true, focused,
                        ))
                    ) {
                        returnedFromPermission = false
                        if (state.release != null) updater.presented()
                        open = true
                    }
                }
                delay(250)
            }
        }
    }
    val close = {
        returnedFromPermission = false
        updater.cancelCheck()
        download?.cancel()
        open = false
        updater.dismiss()
        Unit
    }
    val dismiss = {
        if (!state.downloading && download?.isActive != true) {
            state.release?.update?.let(updater::defer)
        }
        close()
    }
    if (open && lunocoUpdateSurfaceAllowed(state.manual, destination, playbackActive.value()) && (state.release != null || (state.checking && state.manual))) {
        val release = state.release
        LunocoUpdateDialog(release, state.downloading, state.percent, dismiss,
            onUpdate = {
            if (release != null && download?.isActive != true &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                lunocoUpdateSurfaceAllowed(state.manual, currentDestination.value, playbackActive.value())
            ) {
                if (!updater.canInstall()) {
                    try {
                        Toast.makeText(context, R.string.lunoco_updates_permission, Toast.LENGTH_LONG).show()
                        permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + context.packageName)))
                    } catch (_: Exception) {
                        Toast.makeText(context, R.string.lunoco_updates_install_failed, Toast.LENGTH_LONG).show()
                    }
                } else {
                    val manualOrigin = state.manual
                    download = scope.launch {
                    try {
                        val file = updater.download(release)
                        check(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                        check(lunocoUpdateSurfaceAllowed(manualOrigin, currentDestination.value, playbackActive.value()))
                        installer.launch(updater.installationIntent(file))
                    } catch (ex: CancellationException) { throw ex }
                    catch (_: Exception) {
                        updater.cleanup()
                        close()
                        Toast.makeText(context, R.string.lunoco_updates_install_failed, Toast.LENGTH_LONG).show()
                    }
                    }
                }
            }
        }, checking = state.checking && state.manual)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LunocoUpdateDialog(
    release: Release?,
    downloading: Boolean,
    percent: Int,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    checking: Boolean = false,
) {
    val later = remember { FocusRequester() }
    GlassDialog(onDismiss, Modifier.widthIn(max = 440.dp).fillMaxWidth(.88f)
        .testTag("lunoco-update-panel")) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(GlassTokens.FocusWidth),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.Gap),
        ) {
            Text(
                stringResource(if (checking) R.string.lunoco_updates_checking else R.string.lunoco_updates_title),
                color = GlassTokens.Text,
                style = GlassTokens.Title,
            )
            if (release != null) {
                Text(
                    stringResource(R.string.lunoco_updates_version, release.update?.versionName ?: release.version.toString()),
                    color = GlassTokens.Muted,
                    style = GlassTokens.Label,
                )
            }
            if (downloading) {
                Text(stringResource(R.string.lunoco_updates_downloading, percent), color = GlassTokens.Text, style = GlassTokens.Body)
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = GlassTokens.Focus,
                    trackColor = GlassTokens.Secondary,
                )
            } else if (!checking) {
                val note = remember(release?.body) {
                    release?.body.orEmpty().lineSequence().map(String::trim)
                        .map { it.trimStart('#', '-', '*', ' ') }
                        .firstOrNull { it.length > 25 && !it.startsWith("http") }
                        ?.take(250)
                }
                Text(note ?: stringResource(R.string.lunoco_updates_body), color = GlassTokens.Muted,
                    style = GlassTokens.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.Gap, androidx.compose.ui.Alignment.End),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SmallGap),
            ) {
                if (checking || downloading) {
                    GlassAction(stringResource(R.string.lunoco_updates_cancel), onDismiss, Modifier.focusRequester(later))
                } else {
                    GlassAction(stringResource(R.string.lunoco_updates_later), onDismiss, Modifier.focusRequester(later))
                    GlassAction(stringResource(R.string.lunoco_updates_now), onUpdate, primary = true)
                }
            }
        }
        LaunchedEffect(checking, downloading) { later.requestFocus() }
    }
}
