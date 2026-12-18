// Lunoco prototype component checks, added 2026-11-28.
package com.github.damontecres.wholphin.prototype

import android.app.Application
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.test.TestActivity
import com.github.damontecres.wholphin.ui.theme.colors.JellyLuThemeColors
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class LunocoGlassPreviewTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val registration = object : TestWatcher() {
        override fun starting(description: Description?) {
            val app: Application = ApplicationProvider.getApplicationContext()
            shadowOf(app.packageManager).addOrUpdateActivity(ActivityInfo().apply {
                name = TestActivity::class.java.name
                packageName = app.packageName
            })
        }
    }
    @get:Rule(order = 2) val compose = createAndroidComposeRule<TestActivity>()

    @Before fun setUp() { hilt.inject() }

    private val longSynopsis = listOf(
        "At dusk, Mara and her father return to the lighthouse where she grew up. Below the cliff, a thin ribbon of moonlight follows the fishing boats into the harbour.",
        "The keeper shows her a weather journal that has been kept for thirty years. When the radio falls silent, Mara takes the lantern down to the water and follows the old markers along the shore.",
        "On the way home they pass an empty slipway, a boatyard shining with rain, and houses that are beginning to switch on their lights. Mara remembers the expedition she used to plan with her father.",
        "By morning the tide will erase their footprints. They stop at the last marker until a light from across the bay answers them.",
    ).joinToString("\n\n")

    private fun render(synopsis: String = longSynopsis, onAction: (String) -> Unit = {}) {
        compose.setContent {
            MaterialTheme(colorScheme = JellyLuThemeColors.darkScheme) {
                EpisodeGlassPreview(
                    behavior = GlassBehavior(lightweight = false, animate = false),
                    synopsis = synopsis,
                    onAction = onAction,
                )
            }
        }
    }

    private fun key(code: Int, held: Boolean = false) {
        compose.runOnIdle {
            val down = SystemClock.uptimeMillis()
            fun dispatch(time: Long, action: Int, repeat: Int = 0, flags: Int = 0) {
                compose.activity.dispatchKeyEvent(
                    KeyEvent(down, time, action, code, repeat, 0, 0, 0, flags, InputDevice.SOURCE_DPAD),
                )
            }
            dispatch(down, KeyEvent.ACTION_DOWN)
            if (held) dispatch(down + 600, KeyEvent.ACTION_DOWN, 1, KeyEvent.FLAG_LONG_PRESS)
            dispatch(if (held) down + 610 else down, KeyEvent.ACTION_UP)
        }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        assertEquals(1920, bitmap.width)
        assertEquals(1080, bitmap.height)
        val file = File("build/reports/liquid-glass-48a/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun compactMenuSupportsSecondaryActionsAndRestoresTheInvoker() {
        val actions = mutableListOf<String>()
        render(onAction = { actions.add(it) })
        val card = compose.onNodeWithTag("glass-episode-card").assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        val options = compose.onNodeWithTag("glass-episode-options").assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        val menu = compose.onNodeWithTag("glass-episode-menu").assertIsDisplayed()
        val menuBounds = menu.getUnclippedBoundsInRoot()
        assertTrue("Menu reaches TV edges", menuBounds.top.value >= 48 && menuBounds.bottom.value <= 492)
        assertTrue("Menu is overly tall", (menuBounds.bottom - menuBounds.top).value <= 260)
        compose.onNodeWithText("Resume").assertIsFocused()
        capture("02-context-menu")
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithText("Full synopsis").assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithText("More actions").assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("Restart").assertIsFocused()
        val scroll = compose.onNodeWithTag("glass-secondary-actions-scroll")
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        repeat(3) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
        compose.onNodeWithText("Back to episode options").assertIsFocused().assertIsDisplayed()
        assertTrue("Secondary actions must scroll to keep the focused item visible", scroll.value() > 0f)
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("More actions").assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithTag("glass-synopsis-reader").assertIsDisplayed()
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Full synopsis").assertIsFocused()
        key(KeyEvent.KEYCODE_BACK)
        menu.assertDoesNotExist()
        options.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        card.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER, held = true)
        menu.assertIsDisplayed()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        key(KeyEvent.KEYCODE_BACK)
        card.assertIsFocused()
    }

    @Test fun overflowingSynopsisIsReachableOnTheFirstUpAndBackRestoresFocus() {
        render()
        val card = compose.onNodeWithTag("glass-episode-card").assertIsFocused()
        capture("01-focused-episode")
        val more = compose.onNodeWithTag("glass-read-more").assertIsDisplayed()
        key(KeyEvent.KEYCODE_DPAD_UP)
        more.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        val text = compose.onNodeWithTag("glass-synopsis-scroll").assertIsFocused()
        val range = text.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("Synopsis must require scrolling", range.maxValue() > 0f)
        assertEquals(0f, range.value())
        capture("03-synopsis-reader")
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("D-pad Down did not scroll", range.value() > 0f)
        key(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(0f, range.value())
        key(KeyEvent.KEYCODE_BACK)
        more.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        card.assertIsFocused()
    }

    @Test fun changingSynopsisKeepsCardPositionAndShortSelectWorksWithAutomaticMaterial() {
        val actions = mutableListOf<String>()
        val synopsis = mutableStateOf("Mara returns to the coast.")
        compose.setContent {
            MaterialTheme(colorScheme = JellyLuThemeColors.darkScheme) {
                EpisodeGlassPreview(synopsis.value, onAction = { actions.add(it) })
            }
        }
        val card = compose.onNodeWithTag("glass-episode-card").assertIsFocused()
        val shortBounds = card.getUnclippedBoundsInRoot()
        val more = compose.onNodeWithTag("glass-read-more")
        more.assertDoesNotExist()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle {
            assertEquals(listOf("Resume"), actions)
            synopsis.value = longSynopsis
        }
        more.assertIsDisplayed()
        card.assertIsFocused()
        assertEquals(shortBounds, card.getUnclippedBoundsInRoot())
        key(KeyEvent.KEYCODE_DPAD_UP)
        more.assertIsFocused()
    }

    @Test fun updatePromptDefaultsToLaterAndOnlyExplicitUpdateInvokesTheCallback() {
        var updateRequests = 0
        compose.setContent {
            MaterialTheme(colorScheme = JellyLuThemeColors.darkScheme) {
                var shown by remember { mutableStateOf(false) }
                val sourceFocus = remember { FocusRequester() }
                LaunchedEffect(shown) {
                    if (!shown) {
                        withFrameNanos { }
                        sourceFocus.requestFocus()
                    }
                }
                Box(Modifier.fillMaxSize().background(GlassTokens.Ink)) {
                    Column(
                        Modifier.padding(GlassTokens.ScreenInset),
                        verticalArrangement = Arrangement.spacedBy(GlassTokens.Gap),
                    ) {
                        Text("About Lunoco", color = GlassTokens.Text, style = GlassTokens.Hero)
                        Text("Installed version 0.11.8", color = GlassTokens.Muted, style = GlassTokens.Body)
                        GlassAction(
                            "Check for updates",
                            { shown = true },
                            Modifier.testTag("glass-update-origin").focusRequester(sourceFocus)
                                .focusProperties { canFocus = !shown },
                        )
                    }
                    if (shown) {
                        LunocoUpdatePromptPreview(
                            onUpdateNow = { updateRequests++; shown = false },
                            onLater = { shown = false },
                            behavior = GlassBehavior(lightweight = false, animate = false),
                        )
                    }
                }
            }
        }
        val origin = compose.onNodeWithTag("glass-update-origin").assertIsFocused()
        val panel = compose.onNodeWithTag("glass-update-prompt")
        val later = compose.onNodeWithText("Later")
        val update = compose.onNodeWithText("Update now")
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        later.assertIsFocused()
        capture("04-update-prompt")
        key(KeyEvent.KEYCODE_DPAD_UP)
        later.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        update.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        later.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        panel.assertDoesNotExist()
        origin.assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        later.assertIsFocused()
        key(KeyEvent.KEYCODE_BACK)
        origin.assertIsFocused()
        compose.runOnIdle { assertEquals(0, updateRequests) }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        origin.assertIsFocused()
        compose.runOnIdle { assertEquals(1, updateRequests) }
    }

    @Test fun typographyColorsAndAdaptiveDefaultsMeetThePreviewContract() {
        val glassAtBrightEdge = GlassTokens.PanelTop.copy(alpha = GlassTokens.PanelTopOpacity).compositeOver(Color.White)
        fun contrast(a: Color, b: Color): Float {
            val l1 = maxOf(a.luminance(), b.luminance())
            val l2 = minOf(a.luminance(), b.luminance())
            return (l1 + .05f) / (l2 + .05f)
        }
        assertTrue(contrast(GlassTokens.Text, glassAtBrightEdge) >= 7f)
        assertTrue(contrast(GlassTokens.Muted, glassAtBrightEdge) >= 4.5f)
        assertTrue(contrast(GlassTokens.Ink, GlassTokens.Primary) >= 7f)
        assertTrue(contrast(GlassTokens.Focus, GlassTokens.FocusedSecondary) >= 3f)
        assertEquals(GlassBehavior(true, false), glassBehavior(true, true, true))
        assertEquals(GlassBehavior(true, false), glassBehavior(false, false, true))
        assertEquals(GlassBehavior(false, false), glassBehavior(false, true, false))
        assertEquals(GlassBehavior(false, true), glassBehavior(false, true, true))
    }
}
