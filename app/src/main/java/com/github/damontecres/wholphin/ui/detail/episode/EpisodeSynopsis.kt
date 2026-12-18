// Lunoco synopsis presentation updated 2026-12-02.
package com.github.damontecres.wholphin.ui.detail.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.theme.GlassAction
import com.github.damontecres.wholphin.ui.theme.GlassDialog
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import kotlinx.coroutines.launch

private val markup = Regex("<\\s*/?\\s*[A-Za-z][^>]*>|&(?:#[0-9]+|#x[0-9a-fA-F]+|[A-Za-z]+);")
private val previewWhitespace = Regex("[\\s\\u00A0]+")

internal fun plainEpisodeSynopsis(overview: String?): String? {
    val synopsis = overview?.takeIf(String::isNotBlank) ?: return null
    return (if (markup.containsMatchIn(synopsis)) {
        HtmlCompat.fromHtml(synopsis, HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
    } else {
        synopsis
    }).trim().takeIf(String::isNotEmpty)
}

@Composable
internal fun EpisodeSynopsisPreview(
    title: String,
    synopsis: String?,
    maxLines: Int,
    textWidth: Float,
    modifier: Modifier = Modifier,
    readMoreModifier: Modifier = Modifier,
    reserveLines: Boolean = false,
    onOverflowChanged: (Boolean) -> Unit = {},
) {
    val text = remember(synopsis) { synopsis?.replace(previewWhitespace, " ").orEmpty() }
    var expanded by remember(text) { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Leave a real minimum target for translated labels at narrow TV widths.
        val gap = GlassTokens.Gap
        val width = minOf(maxWidth * textWidth, (maxWidth - 92.dp - gap).coerceAtLeast(0.dp))
        val pixels = with(LocalDensity.current) { width.roundToPx() }
        val overflowing = text.isNotEmpty() && measurer.measure(
            text, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = pixels),
        ).hasVisualOverflow
        SideEffect { onOverflowChanged(overflowing) }
        if (text.isNotEmpty() || reserveLines) Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = if (reserveLines) GlassTokens.ActionHeight else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = if (reserveLines) Alignment.Top else Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = style,
                minLines = if (reserveLines) maxLines else 1,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(width).testTag("series-episode-description"),
            )
            if (overflowing) {
                GlassAction(
                    stringResource(R.string.episode_read_more),
                    onClick = { expanded = true },
                    modifier = readMoreModifier.testTag("episode-read-more"),
                )
            }
        }
    }
    if (expanded && synopsis != null) EpisodeSynopsisDialog(title, synopsis) { expanded = false }
}

@Composable
internal fun EpisodeSynopsisDialog(episode: BaseItem, onDismiss: () -> Unit) {
    val synopsis = remember(episode.data.overview) { plainEpisodeSynopsis(episode.data.overview) }
    synopsis?.let { EpisodeSynopsisDialog(episode.name.orEmpty(), it, onDismiss) }
}

@Composable
private fun EpisodeSynopsisDialog(title: String, synopsis: String, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val step = with(LocalDensity.current) { 75.dp.toPx() }
    GlassDialog(
        onDismiss,
        Modifier.widthIn(max = 640.dp).fillMaxWidth(.94f).heightIn(max = 372.dp)
            .testTag("lunoco-synopsis-panel"),
        protectText = true,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.Gap)) {
            Text(title, color = GlassTokens.Text, style = GlassTokens.Title, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(GlassTokens.Gap)) {
                Text(
                    synopsis,
                    color = GlassTokens.Text,
                    style = GlassTokens.Body,
                    modifier = Modifier.weight(1f)
                        .focusRequester(focus)
                        .onPreviewKeyEvent { event ->
                            val direction = when (event.key) {
                                Key.DirectionUp -> -1
                                Key.DirectionDown -> 1
                                else -> 0
                            }
                            if (direction != 0 && event.type == KeyEventType.KeyDown) {
                                scope.launch { scroll.scrollBy(step * direction) }
                            }
                            direction != 0
                        }
                        .verticalScroll(scroll)
                        .focusable()
                        .testTag("episode-full-synopsis"),
                )
                val max = scroll.maxValue
                if (max in 1 until Int.MAX_VALUE) {
                    BoxWithConstraints(
                        Modifier.width(4.dp).fillMaxHeight().background(GlassTokens.Secondary)
                            .testTag("lunoco-synopsis-scroll-indicator"),
                    ) {
                        val viewport = with(LocalDensity.current) { maxHeight.toPx() }
                        val fraction = (viewport / (viewport + max)).coerceIn(.12f, 1f)
                        val thumb = maxHeight * fraction
                        val position = (maxHeight - thumb) * (scroll.value.toFloat() / max)
                        Box(Modifier.offset(y = position).fillMaxWidth().height(thumb).background(GlassTokens.Progress))
                    }
                }
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
