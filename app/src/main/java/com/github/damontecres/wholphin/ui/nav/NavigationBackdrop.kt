package com.github.damontecres.wholphin.ui.nav

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.github.damontecres.wholphin.ui.theme.rememberGlassBehavior
import kotlin.math.ceil

/** The actual Home scene, recorded before the floating navigation and its overlays are drawn. */
@Stable
internal class NavigationBackdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
        private set
    var extent by mutableStateOf(IntSize.Zero)
        private set

    internal fun placed(origin: Offset, extent: IntSize) {
        this.origin = origin
        this.extent = extent
    }
}

internal val LocalNavigationBackdrop = staticCompositionLocalOf<NavigationBackdrop?> { null }
internal val NavigationFrostRadius = 14.dp
internal val NavigationFrostOverscan = 48.dp

@Composable
internal fun rememberNavigationBackdrop(active: Boolean): NavigationBackdrop? {
    val view = LocalView.current
    val behavior = rememberGlassBehavior(view.isHardwareAccelerated)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!active || Build.VERSION.SDK_INT < 31 || behavior.lightweight ||
        !lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    ) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { NavigationBackdrop(layer) }
}

internal fun Modifier.navigationBackdropSource(source: NavigationBackdrop?, background: Color): Modifier {
    if (source == null) return this
    return onGloballyPositioned { source.placed(it.positionInRoot(), it.size) }
        .drawWithContent {
            source.layer.record {
                drawRect(background)
                this@drawWithContent.drawContent()
            }
            drawLayer(source.layer)
        }
}

/** Coordinates bridge the Home and navigation siblings. The blur surface is at most 1024 pixels wide. */
internal data class NavigationFrostRegion(
    val sampleSize: IntSize,
    val scale: Float,
    val sourceOffset: Offset,
    val outputTop: Float,
)

internal fun navigationFrostRegion(
    sceneOrigin: Offset,
    sceneSize: IntSize,
    laneOrigin: Offset,
    laneSize: Size,
    overscanPx: Float,
): NavigationFrostRegion? {
    if (sceneSize.width <= 0 || sceneSize.height <= 0 || laneSize.width <= 0 || laneSize.height <= 0) return null
    val inScene = laneOrigin - sceneOrigin
    if (inScene.x >= sceneSize.width || inScene.x + laneSize.width <= 0 ||
        inScene.y >= sceneSize.height || inScene.y + laneSize.height <= 0
    ) return null
    val top = inScene.y.coerceIn(0f, overscanPx)
    val bottom = (sceneSize.height - inScene.y - laneSize.height).coerceIn(0f, overscanPx)
    val height = laneSize.height + top + bottom
    val samplingScale = minOf(.5f, 1024f / laneSize.width, 160f / height)
    return NavigationFrostRegion(
        sampleSize = IntSize(
            ceil(laneSize.width * samplingScale).toInt().coerceIn(1, 1024),
            ceil(height * samplingScale).toInt().coerceIn(1, 160),
        ),
        scale = samplingScale,
        sourceOffset = Offset(-inScene.x, top - inScene.y),
        outputTop = -top,
    )
}
