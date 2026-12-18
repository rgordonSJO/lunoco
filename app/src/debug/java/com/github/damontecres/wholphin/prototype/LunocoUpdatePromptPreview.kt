// Lunoco update prompt prototype, added 2026-12-02.
package com.github.damontecres.wholphin.prototype

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text

@Composable
internal fun LunocoUpdatePromptPreview(
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
    behavior: GlassBehavior = rememberGlassBehavior(LocalView.current.isHardwareAccelerated),
) {
    val later = remember { FocusRequester() }
    val update = remember { FocusRequester() }
    val title = "Update available"

    BackHandler(onBack = onLater)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        later.requestFocus()
    }

    Box(
        modifier.fillMaxSize().background(GlassTokens.Scrim).padding(GlassTokens.ScreenInset),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(
            behavior,
            Modifier.widthIn(max = 400.dp).fillMaxWidth()
                .semantics { paneTitle = title }.testTag("glass-update-prompt"),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.EpisodeGap)) {
                Text(title, color = GlassTokens.Text, style = GlassTokens.Title)
                Text(
                    "A new version of Lunoco is ready. You can keep watching and update later.",
                    color = GlassTokens.Muted,
                    style = GlassTokens.Body,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.Gap, Alignment.End),
                ) {
                    GlassAction(
                        "Later",
                        onLater,
                        Modifier.focusRequester(later).focusProperties {
                            left = FocusRequester.Cancel
                            right = update
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        },
                    )
                    GlassAction(
                        "Update now",
                        onUpdateNow,
                        Modifier.focusRequester(update).focusProperties {
                            left = later
                            right = FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        },
                        primary = true,
                    )
                }
            }
        }
    }
}
