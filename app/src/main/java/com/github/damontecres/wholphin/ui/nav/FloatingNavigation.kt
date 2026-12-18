package com.github.damontecres.wholphin.ui.nav

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import com.github.damontecres.wholphin.ui.main.HomeCinematic
import com.github.damontecres.wholphin.ui.theme.LunocoGlassSurface
import com.github.damontecres.wholphin.ui.theme.colors.LunocoUiColors

internal val LocalFloatingNavigationCompact = staticCompositionLocalOf { false }
internal val LocalNavigationFrostBlur = staticCompositionLocalOf { NavigationFrostRadius }
// The shared Home shell supplies its existing content group; other destinations keep spatial search.
internal val LocalFloatingNavigationDown = staticCompositionLocalOf<FocusRequester?> { null }
private val NavigationPillShape = RoundedCornerShape(50)
private val LocalNavigationMask = staticCompositionLocalOf<NavigationMask?> { null }
private val LocalNavigationHasBackdrop = staticCompositionLocalOf { false }

@Stable
private class NavigationMask {
    var laneOrigin by mutableStateOf(Offset.Zero)
    val pills = mutableStateMapOf<Any, Rect>()
}

/** Replay one spatially aligned strip of Home. The capsule path is applied after diffusion. */
@Composable
private fun NavigationBackdropStrip(
    source: NavigationBackdrop,
    mask: NavigationMask,
    modifier: Modifier,
) {
    val strip = rememberGraphicsLayer()
    val blur = LocalNavigationFrostBlur.current
    Box(modifier.drawWithCache {
        val origin = mask.laneOrigin
        val region = navigationFrostRegion(source.origin, source.extent, origin, size, NavigationFrostOverscan.toPx())
        val apertures = Path()
        if (region == null) {
            onDrawBehind {}
        } else {
            val radius = blur.toPx() * region.scale
            strip.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            // References the live source display list. Artwork fades and shelf scrolling
            // invalidate that source through normal Compose drawing.
            strip.record(size = region.sampleSize) {
                scale(region.scale, pivot = Offset.Zero) {
                    translate(region.sourceOffset.x, region.sourceOffset.y) {
                        drawLayer(source.layer)
                    }
                }
            }
            onDrawBehind {
                // Moving or clipping the controls does not recreate the sampled layer or effect.
                apertures.reset()
                mask.pills.values.forEach { bounds ->
                    val pill = bounds.translate(-origin)
                    apertures.addRoundRect(RoundRect(pill, CornerRadius(pill.height / 2f)))
                }
                clipPath(apertures) {
                    translate(top = region.outputTop) {
                        scale(1f / region.scale, pivot = Offset.Zero) {
                            drawLayer(strip)
                        }
                    }
                }
            }
        }
    })
}

/** Transparent reserved lane; only its controls paint a surface. Never scrolls Home. */
@Composable
internal fun FloatingNavigationRow(
    onFocusChanged: (Boolean) -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val backdrop = LocalNavigationBackdrop.current
    val mask = remember { NavigationMask() }
    val lane = Modifier.fillMaxWidth().height(56.dp)
    BoxWithConstraints(if (backdrop != null) lane.onGloballyPositioned { mask.laneOrigin = it.positionInRoot() } else lane) {
        val compact = maxWidth < 800.dp
        val width = maxWidth
        val scroll = rememberScrollState()
        if (backdrop != null) {
            NavigationBackdropStrip(backdrop, mask, Modifier.matchParentSize())
        }
        CompositionLocalProvider(
            LocalFloatingNavigationCompact provides compact,
            LocalNavigationMask provides mask.takeIf { backdrop != null },
            LocalNavigationHasBackdrop provides (backdrop != null),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .focusProperties { canFocus = false }
                    .horizontalScroll(scroll)
                    .widthIn(min = width).height(56.dp)
                    .padding(horizontal = if (compact) HomeCinematic.CompactInset else HomeCinematic.Inset)
                    .onFocusChanged { onFocusChanged(it.hasFocus) }
                    .focusGroup(),
                content = content,
            )
        }
    }
}

/** Selected destination uses its pill surface; remote focus adds a separate 2dp outline. */
@Composable
internal fun BrowseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val downFocus = LocalFloatingNavigationDown.current
    val compact = LocalFloatingNavigationCompact.current
    val interaction = remember { MutableInteractionSource() }
    val mask = LocalNavigationMask.current
    val maskKey = remember { Any() }
    if (mask != null) {
        DisposableEffect(mask, maskKey) {
            onDispose { mask.pills.remove(maskKey) }
        }
    }
    val aperture = if (mask == null) Modifier else Modifier.onGloballyPositioned {
        val origin = it.positionInRoot()
        mask.pills[maskKey] = Rect(origin.x, origin.y, origin.x + it.size.width, origin.y + it.size.height)
    }
    val glass = LunocoGlassSurface(interaction, selected = selected, navigationDiffusion = LocalNavigationHasBackdrop.current)
    Button(
        interactionSource = interaction,
        onClick = onClick,
        scale = ButtonDefaults.scale(focusedScale = 1f),
        shape = ButtonDefaults.shape(NavigationPillShape),
        border = ButtonDefaults.border(
            border = Border.None,
            focusedBorder = Border(
                BorderStroke(2.dp, LunocoUiColors.NavigationFocusOutline),
                shape = NavigationPillShape,
            ),
        ),
        colors = ButtonDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = LunocoUiColors.NavigationIvory,
            focusedContainerColor = Color.Transparent,
            focusedContentColor = LunocoUiColors.NavigationIvory,
        ),
        contentPadding = PaddingValues(horizontal = if (compact) 7.dp else 10.dp, vertical = 6.dp),
        modifier = modifier.focusProperties { downFocus?.let { down = it } }
            .height(40.dp).then(aperture).then(glass).semantics { this.selected = selected },
        content = content,
    )
}
