// Lunoco episode surface prototype, added 2026-11-28.
package com.github.damontecres.wholphin.prototype

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.detail.episode.episodeSelect
import kotlinx.coroutines.launch

private enum class Overlay { None, Menu, SecondaryActions, Reader }

@Composable
internal fun EpisodeGlassPreview(
    synopsis: String,
    modifier: Modifier = Modifier,
    behavior: GlassBehavior = rememberGlassBehavior(LocalView.current.isHardwareAccelerated),
    onAction: (String) -> Unit = {},
) {
    var overlay by remember { mutableStateOf(Overlay.None) }
    var returnToMenu by remember { mutableStateOf(false) }
    var menuReturnIndex by remember { mutableIntStateOf(0) }
    val cardFocus = remember { FocusRequester() }
    val optionsFocus = remember { FocusRequester() }
    val moreFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }
    val readerFocus = remember { FocusRequester() }
    var returnFocus by remember { mutableStateOf(cardFocus) }

    fun openReader(fromMenu: Boolean) {
        returnToMenu = fromMenu
        if (!fromMenu) returnFocus = moreFocus
        overlay = Overlay.Reader
    }

    fun dismiss() {
        overlay = when (overlay) {
            Overlay.Reader -> if (returnToMenu) Overlay.Menu else Overlay.None
            Overlay.SecondaryActions -> Overlay.Menu
            else -> Overlay.None
        }
    }

    BackHandler(enabled = overlay != Overlay.None, onBack = ::dismiss)
    LaunchedEffect(overlay) {
        withFrameNanos { }
        val target = when (overlay) {
            Overlay.None -> returnFocus
            Overlay.Menu, Overlay.SecondaryActions -> menuFocus
            Overlay.Reader -> readerFocus
        }
        target.requestFocus()
    }

    fun openMenu(from: FocusRequester) {
        returnFocus = from
        menuReturnIndex = 0
        overlay = Overlay.Menu
    }
    Box(modifier.fillMaxSize().background(GlassTokens.Ink)) {
        Box(Modifier.fillMaxSize().coastArtwork())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to GlassTokens.ContentGradientStart,
            .42f to GlassTokens.ContentGradientStart.copy(alpha = .84f),
            1f to GlassTokens.ContentGradientEnd,
        )))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent,
            .76f to GlassTokens.ContentGradientStart.copy(alpha = .55f),
            1f to GlassTokens.ContentGradientStart,
        )))
        Column(Modifier.padding(GlassTokens.ScreenInset).width(548.dp)) {
            Text("The Quiet Coast", color = GlassTokens.Text, style = GlassTokens.Hero)
            Text("Season 1", color = GlassTokens.Muted, style = GlassTokens.Label)
            Spacer(Modifier.height(32.dp))
            Text("E2 · The water at dusk", color = GlassTokens.Text, style = GlassTokens.Title)
            Spacer(Modifier.height(GlassTokens.SmallGap))
            val canBrowse = overlay == Overlay.None
            SynopsisPreview(synopsis, canBrowse, moreFocus, cardFocus) { openReader(false) }
            Spacer(Modifier.height(GlassTokens.EpisodeGap))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.EpisodeGap),
            ) {
                EpisodeArtworkCard(
                    behavior = behavior,
                    onClick = { onAction("Resume") },
                    onOptions = { openMenu(cardFocus) },
                    modifier = Modifier.focusRequester(cardFocus).focusProperties {
                        canFocus = canBrowse
                        up = moreFocus
                        right = optionsFocus
                    },
                )
                GlassAction(
                    label = "Episode options",
                    onClick = { openMenu(optionsFocus) },
                    modifier = Modifier.testTag("glass-episode-options").focusRequester(optionsFocus).focusProperties {
                        canFocus = canBrowse
                        left = cardFocus
                    },
                )
            }
        }

        if (overlay != Overlay.None) {
            Box(Modifier.fillMaxSize().background(GlassTokens.Scrim))
            when (overlay) {
                Overlay.Menu, Overlay.SecondaryActions -> EpisodeMenu(
                    behavior = behavior,
                    secondary = overlay == Overlay.SecondaryActions,
                    focus = menuFocus,
                    focusIndex = if (overlay == Overlay.Menu) menuReturnIndex else 0,
                    onChoose = { label ->
                        when (label) {
                            "Full synopsis" -> {
                                menuReturnIndex = 1
                                openReader(true)
                            }
                            "More actions" -> {
                                menuReturnIndex = 2
                                overlay = Overlay.SecondaryActions
                            }
                            "Back to episode options" -> overlay = Overlay.Menu
                            else -> {
                                onAction(label)
                                dismiss()
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.Center).width(338.dp),
                )
                Overlay.Reader -> SynopsisReader(
                    behavior,
                    synopsis,
                    readerFocus,
                    Modifier.align(Alignment.Center).width(590.dp),
                )
                Overlay.None -> Unit
            }
        }
    }
}

@Composable
private fun SynopsisPreview(
    synopsis: String,
    canBrowse: Boolean,
    actionFocus: FocusRequester,
    cardFocus: FocusRequester,
    openReader: () -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val actionWidth = 116.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val textWidth = (maxWidth - actionWidth - GlassTokens.Gap).coerceAtLeast(0.dp)
        val width = with(density) { textWidth.roundToPx() }
        val overflow = remember(synopsis, measurer, width) {
            measurer.measure(
                synopsis,
                style = GlassTokens.Body,
                overflow = TextOverflow.Ellipsis,
                maxLines = 2,
                constraints = Constraints(maxWidth = width),
            ).hasVisualOverflow
        }
        // Text layout rounds a real second line differently from a reserved empty line.
        val previewHeight = with(density) { GlassTokens.Body.lineHeight.toDp() * 2 } + 2.dp
        Row(
            modifier = Modifier.heightIn(min = previewHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.Gap),
        ) {
            Text(
                synopsis,
                color = GlassTokens.Muted,
                style = GlassTokens.Body,
                overflow = TextOverflow.Ellipsis,
                minLines = 2,
                maxLines = 2,
                modifier = Modifier.width(textWidth),
            )
            Box(Modifier.width(actionWidth)) {
                if (overflow) {
                    GlassAction("Read more", openReader,
                        Modifier.testTag("glass-read-more").focusRequester(actionFocus).focusProperties { canFocus = canBrowse; down = cardFocus },
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeArtworkCard(
    behavior: GlassBehavior,
    onClick: () -> Unit,
    onOptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.CardRadius)
    Column(
        modifier = modifier.testTag("glass-episode-card")
            .onFocusChanged { focused = it.isFocused }
            .episodeSelect(onPlay = onClick, onOptions = onOptions)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            Modifier.width(270.dp).aspectRatio(16f / 9).glassCardFocus(focused, behavior)
                .clip(shape).coastArtwork(),
        ) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(.38f).height(4.dp).background(GlassTokens.Progress))
        }
        Spacer(Modifier.height(GlassTokens.SmallGap))
        Text("The water at dusk", color = GlassTokens.Text, style = GlassTokens.CardTitle)
    }
}

@Composable
private fun EpisodeMenu(
    behavior: GlassBehavior,
    secondary: Boolean,
    focus: FocusRequester,
    focusIndex: Int,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val actions = if (secondary) {
        listOf("Restart", "Mark as watched", "Add to favorites", "Back to episode options")
    } else {
        listOf("Resume", "Full synopsis", "More actions")
    }
    GlassPanel(behavior, modifier.testTag("glass-episode-menu")) {
        key(secondary) {
            Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SmallGap)) {
                Text("The water at dusk", color = GlassTokens.Text, style = GlassTokens.Title)
                Spacer(Modifier.height(4.dp))
                val scroll = if (secondary) {
                    Modifier.heightIn(max = GlassTokens.MenuActionsMaxHeight)
                        .verticalScroll(rememberScrollState())
                        .testTag("glass-secondary-actions-scroll")
                } else Modifier
                Column(
                    modifier = scroll,
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SmallGap),
                ) {
                    actions.forEachIndexed { index, action ->
                        GlassAction(
                            action,
                            onClick = { onChoose(action) },
                            modifier = Modifier.fillMaxWidth()
                                .then(if (index == focusIndex) Modifier.focusRequester(focus) else Modifier),
                            primary = !secondary && index == 0,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SynopsisReader(
    behavior: GlassBehavior,
    synopsis: String,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { 54.dp.toPx() }
    GlassPanel(behavior, modifier.testTag("glass-synopsis-reader")) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.Gap)) {
            Text("The water at dusk", color = GlassTokens.Text, style = GlassTokens.Title)
            Text(
                synopsis,
                color = GlassTokens.Text,
                style = GlassTokens.Body,
                modifier = Modifier.fillMaxWidth().heightIn(max = 292.dp)
                    .focusRequester(focus)
                    .onPreviewKeyEvent {
                        val direction = when (it.key) {
                            Key.DirectionUp -> -1
                            Key.DirectionDown -> 1
                            else -> 0
                        }
                        if (direction != 0 && it.type == KeyEventType.KeyDown) {
                            scope.launch { scroll.scrollBy(direction * step) }
                        }
                        direction != 0
                    }
                    .verticalScroll(scroll)
                    .focusable()
                    .testTag("glass-synopsis-scroll"),
            )
        }
    }
}

/** Original fixture artwork, independent of Jellyfin and production resources. */
private fun Modifier.coastArtwork() = drawWithCache {
    fun ridge(vararg coordinates: Pair<Float, Float>) =
        Path().apply {
            moveTo(coordinates[0].first * size.width, coordinates[0].second * size.height)
            coordinates.drop(1).forEach { (x, y) -> lineTo(x * size.width, y * size.height) }
            close()
        }

    val sky = Brush.verticalGradient(listOf(Color(0xFF142735), Color(0xFF5C8796), Color(0xFF203B49)))
    val moon = Offset(size.width * .73f, size.height * .31f)
    val halo = Brush.radialGradient(
        listOf(Color(0xFFD9E8DE).copy(alpha = .30f), Color.Transparent),
        center = moon,
        radius = size.height * .32f,
    )
    val far = ridge(0f to .63f, .45f to .58f, .59f to .52f, .64f to .45f, .69f to .55f,
        .76f to .60f, .83f to .48f, .89f to .41f, 1f to .56f, 1f to 1f, 0f to 1f)
    val near = ridge(0f to .81f, .54f to .77f, .72f to .80f, .84f to .76f, .90f to .68f,
        1f to .70f, 1f to 1f, 0f to 1f)
    val water = Brush.verticalGradient(
        listOf(Color(0xFF476879), Color(0xFF183847), Color(0xFF142733)),
        startY = size.height * .56f,
        endY = size.height,
    )
    onDrawBehind {
        drawRect(sky)
        drawRect(halo)
        drawCircle(Color(0xFFDDE9DF), radius = size.height * .056f, center = moon)
        drawPath(far, Color(0xFF293E4D))
        drawRect(water, topLeft = Offset(0f, size.height * .64f),
            size = androidx.compose.ui.geometry.Size(size.width, size.height * .36f))
        repeat(5) { layer ->
            val delta = layer * size.height * .023f
            val length = size.width * (.034f + layer * .012f)
            val y = size.height * .66f + delta
            drawLine(Color(0xFF89AFB4).copy(alpha = .24f), Offset(moon.x - length, y), Offset(moon.x + length, y), 1.5.dp.toPx())
        }
        drawPath(near, Color(0xFF10232F))
    }
}
