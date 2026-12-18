// Modified by Lunoco contributors. Phase 38C changes incorporated into this release source on 2026-11-22.
package com.github.damontecres.wholphin.ui.components

import android.content.res.Resources
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.github.damontecres.wholphin.ui.theme.GlassDialog
import com.github.damontecres.wholphin.ui.theme.GlassAction
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.ui.theme.LocalLunocoContentStyle
import com.github.damontecres.wholphin.ui.theme.LunocoContentStyle
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.preferences.lazyListWrapScrolling
import com.github.damontecres.wholphin.services.StreamChoiceResult
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.formatBitrate
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.playback.SimpleMediaStream
import com.github.damontecres.wholphin.ui.roundMinutes
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID

/**
 * Parameters for rendering a [DialogPopup]
 */
data class DialogParams(
    val fromLongClick: Boolean,
    val title: String,
    val items: List<DialogItemEntry>,
)

sealed interface DialogItemEntry

data object DialogItemDivider : DialogItemEntry

/**
 * An item within a [DialogPopup]
 */
data class DialogItem(
    val headlineContent: @Composable () -> Unit,
    val onClick: () -> Unit,
    val overlineContent: @Composable (() -> Unit)? = null,
    val supportingContent: @Composable (() -> Unit)? = null,
    val leadingContent: @Composable (BoxScope.() -> Unit)? = null,
    val trailingContent: @Composable (() -> Unit)? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val dismissOnClick: Boolean = false,
) : DialogItemEntry {
    constructor(
        @StringRes text: Int,
        @StringRes iconStringRes: Int,
        iconColor: Color = Color.Unspecified,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = stringResource(text),
            )
        },
        leadingContent = {
            Text(
                text = stringResource(id = iconStringRes),
                fontFamily = FontAwesome,
                color = iconColor,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        @StringRes iconStringRes: Int,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        leadingContent = {
            Text(
                text = stringResource(id = iconStringRes),
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontFamily = FontAwesome,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        icon: ImageVector,
        iconColor: Color? = null,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = iconColor ?: LocalContentColor.current,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    companion object {
        fun divider(): DialogItemEntry = DialogItemDivider
    }
}

/**
 * Show a dialog with a list of entries.
 *
 * @param waitToLoad items start as disabled for about ~1s, which is useful if the dialog spawned from a long press
 */
@Composable
fun DialogPopup(
    showDialog: Boolean,
    title: String,
    dialogItems: List<DialogItemEntry>,
    onDismissRequest: () -> Unit,
    dismissOnClick: Boolean = true,
    waitToLoad: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    episodeGlass: Boolean = false,
) {
    var waiting by remember { mutableStateOf(waitToLoad) }
    if (showDialog) {
        if (waitToLoad) {
            LaunchedEffect(Unit) {
                // This is a hack because a long click will propagate here and click the first list item
                // So this disables the list items assuming the user will stop pressing when the dialog appears
                // This is also bypassed in the code below if the user releases the enter/d-pad center button
                waiting = true
                delay(1000)
                waiting = false
            }
        } else {
            waiting = false
        }
        if (episodeGlass) {
            GlassDialog(
                onDismissRequest,
                Modifier.widthIn(max = 380.dp).fillMaxWidth(.9f).testTag("lunoco-episode-menu"),
                protectText = true,
            ) {
                CompactEpisodeMenu(
                    title,
                    dialogItems.filterIsInstance<DialogItem>(),
                    waiting,
                    onReleased = { waiting = false },
                    onDismissRequest = onDismissRequest,
                )
            }
            return
        }
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = properties,
        ) {
            val neutral = LocalLunocoContentStyle.current
            val dialogShape = if (neutral) LunocoContentStyle.DialogShape else RoundedCornerShape(28.dp)
            val elevatedContainerColor = if (neutral) LunocoContentStyle.Panel
                else MaterialTheme.colorScheme.surfaceColorAtElevation(elevation)
            DialogPopupContent(
                title = title,
                dialogItems = dialogItems,
                waiting = waiting,
                onDismissRequest = onDismissRequest,
                dismissOnClick = dismissOnClick,
                modifier =
                    Modifier
                        .onKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            if (event.nativeKeyEvent.action == KeyEvent.ACTION_UP &&
                                code in
                                setOf(
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                                )
                            ) {
                                waiting = false
                            }
                            false
                        }.shadow(elevation = elevation, shape = dialogShape)
                        .graphicsLayer {
                            this.clip = true
                            this.shape = dialogShape
                        }.drawBehind { drawRect(color = elevatedContainerColor) }
                        .padding(PaddingValues(24.dp)),
            )
        }
    }
}

@Composable
private fun CompactEpisodeMenu(
    title: String,
    items: List<DialogItem>,
    waiting: Boolean,
    onReleased: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val initialFocus = remember { FocusRequester() }
    val firstEnabled = items.indexOfFirst { it.enabled }
    val listState = rememberLazyListState()
    Column(
        Modifier.onPreviewKeyEvent { event ->
            val code = event.nativeKeyEvent.keyCode
            if (waiting && (code == KeyEvent.KEYCODE_ENTER ||
                    code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER)
            ) {
                if (event.type == KeyEventType.KeyUp) onReleased()
                true
            } else false
        },
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SmallGap),
    ) {
        Text(title, style = GlassTokens.Title, color = GlassTokens.Text,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        CompositionLocalProvider(LocalContentColor provides GlassTokens.Text) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(GlassTokens.FocusWidth),
                modifier = Modifier.heightIn(max = GlassTokens.MenuActionsMaxHeight)
                    .testTag("lunoco-episode-menu-actions"),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SmallGap),
            ) {
                itemsIndexed(items) { index, item ->
                    GlassAction(
                        onClick = {
                            if (item.dismissOnClick) onDismissRequest()
                            item.onClick()
                        },
                        modifier = Modifier.fillMaxWidth()
                            .then(if (index == firstEnabled) Modifier.focusRequester(initialFocus) else Modifier),
                        primary = index == firstEnabled,
                        enabled = !waiting && item.enabled,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(GlassTokens.Gap)) {
                            item.leadingContent?.let { Box(content = it) }
                            Column(Modifier.weight(1f)) {
                                item.overlineContent?.invoke()
                                item.headlineContent()
                                item.supportingContent?.invoke()
                            }
                            item.trailingContent?.invoke()
                        }
                    }
                }
            }
        }
        if (listState.canScrollForward || listState.canScrollBackward) {
            Text(
                stringResource(if (listState.canScrollForward) R.string.lunoco_scroll_more else R.string.lunoco_scroll_end),
                color = GlassTokens.Muted,
                style = GlassTokens.Label,
            )
        }
    }
    LaunchedEffect(waiting, firstEnabled) {
        if (!waiting && firstEnabled >= 0) {
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == firstEnabled }) {
                listState.scrollToItem(firstEnabled)
            }
            withFrameNanos { }
            initialFocus.requestFocus()
        }
    }
}

@Composable
fun DialogPopupContent(
    title: String,
    dialogItems: List<DialogItemEntry>,
    waiting: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnClick: Boolean = true,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()
        val focusRequesters = remember { List(dialogItems.size) { FocusRequester() } }
        LazyColumn(
            state = listState,
            modifier = Modifier,
        ) {
            itemsIndexed(dialogItems) { index, item ->
                when (item) {
                    is DialogItemDivider -> {
                        HorizontalDivider(Modifier.height(16.dp))
                    }

                    is DialogItem -> {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        ListItem(
                            selected = item.selected,
                            enabled = !waiting && item.enabled,
                            onClick = {
                                if (dismissOnClick || item.dismissOnClick) {
                                    onDismissRequest.invoke()
                                }
                                item.onClick.invoke()
                            },
                            headlineContent = item.headlineContent,
                            overlineContent = item.overlineContent,
                            supportingContent = item.supportingContent,
                            leadingContent = item.leadingContent,
                            trailingContent = item.trailingContent,
                            interactionSource = interactionSource,
                            modifier =
                                Modifier
                                    .focusRequester(focusRequesters[index])
                                    .lazyListWrapScrolling(
                                        listState,
                                        focused,
                                        index == 0,
                                        index == dialogItems.lastIndex,
                                        focusRequesters[0],
                                        focusRequesters[dialogItems.lastIndex],
                                    ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DialogPopup(
    params: DialogParams,
    onDismissRequest: () -> Unit,
    dismissOnClick: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
) = DialogPopup(
    showDialog = true,
    waitToLoad = params.fromLongClick,
    title = params.title,
    dialogItems = params.items,
    onDismissRequest = onDismissRequest,
    dismissOnClick = dismissOnClick,
    properties = properties,
    elevation = elevation,
)

/**
 * A dialog that can be scrolled, typically for longer text content
 */
@Composable
fun ScrollableDialog(
    onDismissRequest: () -> Unit,
    width: Dp = 600.dp,
    maxHeight: Dp = 380.dp,
    itemSpacing: Dp = 8.dp,
    content: LazyListScope.() -> Unit,
) {
    val scrollAmount = 100f
    val columnState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun scroll(reverse: Boolean = false) {
        scope.launch(ExceptionHandler()) {
            columnState.scrollBy(if (reverse) -scrollAmount else scrollAmount)
        }
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
            ),
    ) {
        val neutral = LocalLunocoContentStyle.current
        val dialogShape = if (neutral) LunocoContentStyle.DialogShape else RoundedCornerShape(8.dp)
        LazyColumn(
            state = columnState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(itemSpacing),
            content = content,
            modifier =
                Modifier
                    .width(width)
                    .heightIn(max = maxHeight)
                    .focusable()
                    .shadow(elevation = 8.dp, shape = dialogShape)
                    .background(
                        if (neutral) LunocoContentStyle.Panel else MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp),
                        shape = dialogShape,
                    ).onKeyEvent {
                        if (it.type == KeyEventType.KeyUp) {
                            return@onKeyEvent false
                        }
                        if (it.key == Key.DirectionDown) {
                            scroll(false)
                            return@onKeyEvent true
                        }
                        if (it.key == Key.DirectionUp) {
                            scroll(true)
                            return@onKeyEvent true
                        }
                        return@onKeyEvent false
                    },
        )
    }
}

/**
 * Shows a basic dialog
 */
@Composable
fun BasicDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        val neutral = LocalLunocoContentStyle.current
        val dialogShape = if (neutral) LunocoContentStyle.DialogShape else RoundedCornerShape(8.dp)
        Box(
            modifier =
                Modifier
                    .shadow(elevation = elevation, shape = dialogShape)
                    .background(
                        if (neutral) LunocoContentStyle.Panel else MaterialTheme.colorScheme.surfaceColorAtElevation(elevation),
                        shape = dialogShape,
                    ),
        ) {
            content()
        }
    }
}

/**
 * Shows a confirmation dialog
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    bodyColor: Color = MaterialTheme.colorScheme.onSurface,
    @StringRes cancelStringRes: Int = R.string.cancel,
    @StringRes confirmStringRes: Int = R.string.confirm,
) = BasicDialog(
    onDismissRequest = onCancel,
    properties = properties,
    elevation = elevation,
    content = {
        ConfirmDialogContent(title, body, onCancel, onConfirm, Modifier, bodyColor, cancelStringRes, confirmStringRes)
    },
)

/**
 * Content for a confirmation dialog
 */
@Composable
fun ConfirmDialogContent(
    title: String,
    body: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    bodyColor: Color = MaterialTheme.colorScheme.onSurface,
    @StringRes cancelStringRes: Int = R.string.cancel,
    @StringRes confirmStringRes: Int = R.string.confirm,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier,
    ) {
        item {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillParentMaxWidth(),
            )
        }
        body?.let {
            item {
                Text(
                    text = body,
                    color = bodyColor,
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(
                    stringRes = cancelStringRes,
                    onClick = onCancel,
                )
                TextButton(
                    stringRes = confirmStringRes,
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    itemTitle: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    elevation: Dp = 3.dp,
) {
    BasicDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        elevation = elevation,
    ) {
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.wrapContentWidth(),
        ) {
            item {
                Text(
                    text = stringResource(R.string.delete_item),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            item {
                Text(
                    text = itemTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .padding(bottom = 8.dp),
                )
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    modifier = Modifier,
                ) {
                    Button(
                        onClick = onCancel,
                        modifier = Modifier.width(72.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = onConfirm,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = Color.Red.copy(alpha = .8f),
                                modifier = Modifier,
                            )
                            Text(
                                text = stringResource(R.string.confirm),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun chooseVersionParams(
    resources: Resources,
    sources: List<MediaSourceInfo>,
    chosenSourceId: UUID?,
    onClick: (Int) -> Unit,
): DialogParams =
    DialogParams(
        fromLongClick = false,
        title = resources.getString(R.string.choose_stream, resources.getString(R.string.version)),
        items =
            sources.filter { it.id.isNotNullOrBlank() }.mapIndexed { index, source ->
                val uuid = source.id?.toUUIDOrNull()
                val videoStream =
                    source.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
                val title = source.name ?: source.path ?: source.id ?: ""
                DialogItem(
                    headlineContent = {
                        Text(text = title)
                    },
                    leadingContent = {
                        SelectedLeadingContent(uuid != null && uuid == chosenSourceId)
                    },
                    supportingContent = {
                        val text =
                            remember {
                                buildList {
                                    videoStream?.displayTitle?.let(::add)
                                    source.bitrate?.let(::formatBitrate)?.let(::add)
                                }.joinToString(", ")
                            }
                        Text(text)
                    },
                    trailingContent = {
                        val runtime =
                            remember {
                                source.runTimeTicks
                                    ?.ticks
                                    ?.roundMinutes
                                    .toString()
                            }
                        Text(runtime)
                    },
                    onClick = { onClick.invoke(index) },
                )
            },
    )

@StringRes
fun resourceFor(type: MediaStreamType): Int =
    when (type) {
        MediaStreamType.AUDIO -> R.string.audio
        MediaStreamType.VIDEO -> R.string.video
        MediaStreamType.SUBTITLE -> R.string.subtitles
        MediaStreamType.EMBEDDED_IMAGE -> 0
        MediaStreamType.DATA -> 0
        MediaStreamType.LYRIC -> 0
    }

fun chooseStream(
    resources: Resources,
    streams: List<MediaStream>,
    streamChoice: StreamChoiceResult?,
    type: MediaStreamType,
    preferredSubtitleLanguage: String?,
    onClick: (Int) -> Unit,
): DialogParams {
    val filteredStreams = streams.filter { it.type == type }
    val currentIndex = streamChoice?.stream?.index
    return DialogParams(
        fromLongClick = false,
        title = resources.getString(R.string.choose_stream, resources.getString(resourceFor(type))),
        items =
            buildList {
                if (type == MediaStreamType.SUBTITLE) {
                    add(
                        DialogItem(
                            selected = currentIndex == null,
                            leadingContent = {
                                SelectedLeadingContent(currentIndex == null)
                            },
                            headlineContent = {
                                Text(text = stringResource(R.string.none))
                            },
                            supportingContent = {
                            },
                            trailingContent =
                                if (currentIndex == null && streamChoice != null) {
                                    {
                                        Text(
                                            text = streamChoice.reason.description.getString(),
                                        )
                                    }
                                } else {
                                    null
                                },
                            onClick = { onClick.invoke(TrackIndex.DISABLED) },
                        ),
                    )
                    add(
                        DialogItem(
                            leadingContent = {
                                SelectedLeadingContent(currentIndex == TrackIndex.ONLY_FORCED)
                            },
                            headlineContent = {
                                Text(text = stringResource(R.string.only_forced_subtitles))
                            },
                            supportingContent = {
                            },
                            onClick = { onClick.invoke(TrackIndex.ONLY_FORCED) },
                        ),
                    )
                    if (filteredStreams.isNotEmpty()) {
                        add(DialogItemDivider)
                    }
                }
                addAll(
                    filteredStreams
                        .let {
                            if (type == MediaStreamType.SUBTITLE && preferredSubtitleLanguage.isNotNullOrBlank()) {
                                it.sortedByDescending { it.language != null && it.language == preferredSubtitleLanguage }
                            } else {
                                it
                            }
                        }.mapIndexed { index, stream ->
                            val simpleStream = SimpleMediaStream.from(resources, stream, true)
                            DialogItem(
                                selected = currentIndex == stream.index,
                                leadingContent = {
                                    SelectedLeadingContent(currentIndex == stream.index)
                                },
                                headlineContent = {
                                    Text(
                                        text =
                                            simpleStream.streamTitle
                                                ?: simpleStream.displayTitle,
                                    )
                                },
                                supportingContent = {
                                    if (simpleStream.streamTitle != null) Text(text = simpleStream.displayTitle)
                                },
                                trailingContent =
                                    if (currentIndex == stream.index) {
                                        {
                                            Text(
                                                text = streamChoice.reason.description.getString(),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                onClick = { onClick.invoke(stream.index) },
                            )
                        },
                )
            },
    )
}
