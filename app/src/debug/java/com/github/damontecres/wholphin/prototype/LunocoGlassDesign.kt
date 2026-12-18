// Lunoco prototype design foundations, added 2026-11-28.
package com.github.damontecres.wholphin.prototype

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text

internal object GlassTokens {
    val Text = Color(0xFFF1F5F6)
    val Muted = Color(0xFFC0CFD8)
    val Ink = Color(0xFF101922)
    val Primary = Color(0xFFDAEAF1)
    val Focus = Color(0xFFDAF3FF)
    val Secondary = Color(0xFF223546)
    val FocusedSecondary = Color(0xFF304B60)
    val Disabled = Color(0xFF26333E)
    val DisabledText = Color(0xFF9AABB6)
    val PanelTop = Color(0xFF233747)
    val PanelBottom = Color(0xFF111D28)
    val Scrim = Color(0x99060B11)
    val Progress = Color(0xFF8FCFE4)
    val ContentGradientStart = Color(0xFF0B141E)
    val ContentGradientEnd = Color(0x00223344)

    val SmallGap = 8.dp
    val Gap = 12.dp
    val EpisodeGap = 16.dp
    val PanelInset = 24.dp
    val ScreenInset = 48.dp
    val ActionHeight = 44.dp
    val PanelRadius = 22.dp
    val CardRadius = 16.dp
    val ActionRadius = 12.dp
    val FocusWidth = 2.dp
    val MenuActionsMaxHeight = 176.dp
    val PanelRimWidth = 1.dp
    const val PanelTopOpacity = .94f
    const val PanelBottomOpacity = .98f
    const val RimTopOpacity = .24f
    const val RimBottomOpacity = .07f
    const val FocusMotionMs = 120

    val Hero = TextStyle(fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.SemiBold)
    val Title = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    val CardTitle = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
    val Body = TextStyle(fontSize = 17.sp, lineHeight = 25.sp)
    val Label = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
}

internal data class GlassBehavior(val lightweight: Boolean, val animate: Boolean)

internal fun glassBehavior(lowRam: Boolean, hardwareAccelerated: Boolean, animationsEnabled: Boolean) =
    GlassBehavior(
        lightweight = lowRam || !hardwareAccelerated,
        animate = animationsEnabled && hardwareAccelerated && !lowRam,
    )

@Composable
internal fun rememberGlassBehavior(hardwareAccelerated: Boolean): GlassBehavior {
    val context = LocalContext.current
    return remember(context, hardwareAccelerated) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        glassBehavior(
            lowRam = activityManager.isLowRamDevice,
            hardwareAccelerated = hardwareAccelerated,
            animationsEnabled = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled(),
        )
    }
}

@Composable
internal fun GlassPanel(
    behavior: GlassBehavior,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(GlassTokens.PanelRadius)
    Box(
        modifier = modifier.clip(shape).drawWithCache {
            val radius = CornerRadius(GlassTokens.PanelRadius.toPx())
            val body = Brush.verticalGradient(
                listOf(
                    GlassTokens.PanelTop.copy(alpha = GlassTokens.PanelTopOpacity),
                    GlassTokens.PanelBottom.copy(alpha = GlassTokens.PanelBottomOpacity),
                ),
            )
            val rim = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = GlassTokens.RimTopOpacity),
                    Color.White.copy(alpha = GlassTokens.RimBottomOpacity),
                ),
            )
            val stroke = Stroke(GlassTokens.PanelRimWidth.toPx())
            onDrawBehind {
                if (behavior.lightweight) {
                    drawRoundRect(GlassTokens.PanelBottom, cornerRadius = radius)
                } else {
                    drawRoundRect(body, cornerRadius = radius)
                    drawRoundRect(rim, cornerRadius = radius, style = stroke)
                }
            }
        }.padding(GlassTokens.PanelInset),
        content = content,
    )
}

@Composable
internal fun GlassAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(GlassTokens.ActionRadius)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = GlassTokens.ActionHeight),
        contentPadding = PaddingValues(horizontal = GlassTokens.EpisodeGap, vertical = GlassTokens.SmallGap),
        shape = ButtonDefaults.shape(shape),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        colors = ButtonDefaults.colors(
            containerColor = if (primary) GlassTokens.Primary else GlassTokens.Secondary,
            contentColor = if (primary) GlassTokens.Ink else GlassTokens.Text,
            focusedContainerColor = if (primary) GlassTokens.Focus else GlassTokens.FocusedSecondary,
            focusedContentColor = if (primary) GlassTokens.Ink else GlassTokens.Text,
            disabledContainerColor = GlassTokens.Disabled,
            disabledContentColor = GlassTokens.DisabledText,
        ),
        border = ButtonDefaults.border(
            focusedBorder = Border(BorderStroke(GlassTokens.FocusWidth, GlassTokens.Focus), shape = shape),
        ),
    ) {
        Text(label, style = GlassTokens.Label)
    }
}

@Composable
internal fun Modifier.glassCardFocus(focused: Boolean, behavior: GlassBehavior): Modifier {
    val glow = animateFloatAsState(
        if (focused) 1f else 0f,
        animationSpec = if (behavior.animate) tween(GlassTokens.FocusMotionMs) else snap(),
        label = "Episode card focus rim",
    )
    return drawWithCache {
        val radius = CornerRadius(GlassTokens.CardRadius.toPx())
        val halo = Stroke(5.dp.toPx())
        val ring = Stroke(GlassTokens.FocusWidth.toPx())
        onDrawWithContent {
            drawContent()
            if (behavior.animate && glow.value > 0f) {
                drawRoundRect(GlassTokens.Progress.copy(alpha = .16f * glow.value), cornerRadius = radius, style = halo)
            }
            if (focused) drawRoundRect(GlassTokens.Focus, cornerRadius = radius, style = ring)
        }
    }
}
