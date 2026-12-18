package com.github.damontecres.wholphin.test

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.test.platform.app.InstrumentationRegistry
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.main.HomePageContent
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalNavigationBackdrop
import com.github.damontecres.wholphin.ui.nav.LunocoTopNavigation
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.ui.nav.jellyLuBrowseLinks
import com.github.damontecres.wholphin.ui.nav.lunocoBrowseGroups
import com.github.damontecres.wholphin.ui.nav.navigationBackdropSource
import com.github.damontecres.wholphin.ui.nav.rememberNavigationBackdrop
import com.github.damontecres.wholphin.ui.nav.LocalNavigationFrostBlur
import androidx.compose.ui.input.key.Key
import android.os.Debug
import com.github.damontecres.wholphin.ui.theme.colors.JellyLuThemeColors
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

@HiltAndroidTest
@OptIn(ExperimentalTestApi::class)
class NavigationFrostInstrumentedTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private val variant = InstrumentationRegistry.getArguments().getString("frostVariant", "default")
    private val blur = when (variant) {
        "default" -> null
        "frost24" -> 24.dp
        "frost18" -> 18.dp
        "frost14" -> 14.dp
        else -> error("Unknown frost strength: $variant")
    }
    private val results = mutableListOf<String>()
    @Volatile private var measuring = false
    private val droppedCallbacks = java.util.concurrent.atomic.AtomicInteger()
    private val frameDurations = ConcurrentLinkedQueue<Long>()
    private val frameListener = Window.OnFrameMetricsAvailableListener { _, metric, dropped ->
        if (!measuring) return@OnFrameMetricsAvailableListener
        droppedCallbacks.addAndGet(dropped)
        metric.getMetric(FrameMetrics.TOTAL_DURATION).takeIf { it > 0 }?.let(frameDurations::add)
    }
    private var metricsThread: HandlerThread? = null

    @Before fun prepare() {
        hilt.inject()
        val thread = HandlerThread("FrostFrameMetrics").apply { start() }
        metricsThread = thread
        compose.activityRule.scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
            it.window.addOnFrameMetricsAvailableListener(frameListener, Handler(thread.looper))
        }
    }

    @After fun releaseMetrics() {
        if (metricsThread != null) {
            compose.activityRule.scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(frameListener) }
            metricsThread?.quitSafely()
        }
        val dir = requireNotNull(compose.activity.getExternalFilesDir(null))
        File(dir, "phase48p-frame-timing.txt").writeText((listOf(variant) + results).joinToString("\n") + "\n")
    }

    private fun measure(name: String, workload: () -> Unit) {
        compose.waitForIdle()
        frameDurations.clear()
        droppedCallbacks.set(0)
        measuring = true
        workload()
        compose.waitForIdle()
        Thread.sleep(260)
        measuring = false
        val frames = frameDurations.sorted()
        fun p(value: Double) = if (frames.isEmpty()) "-" else
            frames[(kotlin.math.ceil(frames.size * value).toInt() - 1).coerceAtLeast(0)].toString()
        val memory = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        results += "window=$name frames=${frames.size} p50Ns=${p(.50)} p90Ns=${p(.90)} " +
            "p99Ns=${p(.99)} droppedCallbacks=${droppedCallbacks.get()} " +
            "pssKiB=${memory.totalPss} graphicsKiB=${memory.getMemoryStat("summary.graphics")}"
    }

    @Test fun hardwareFrostTracksActualHomeEdgesAndScrollWhileThePillStaysFocused() {
        val libraries = listOf(
            "Movies" to CollectionType.MOVIES, "Shows" to CollectionType.TVSHOWS,
            "Live TV" to CollectionType.LIVETV, "Home Movies" to CollectionType.HOMEVIDEOS,
        ).mapIndexed { i, (name, type) ->
            val id = UUID(48, i.toLong())
            ServerNavDrawerItem(id, name, Destination.MediaItem(id, BaseItemKind.COLLECTION_FOLDER), type)
        }
        var navVisible by mutableStateOf(true)
        var detail by mutableStateOf(false)
        var dark by mutableStateOf(false)
        var checker by mutableStateOf(false)
        var split by mutableStateOf(.62f)
        var backdropAvailable = false
        var active by mutableStateOf(true)
        var art by mutableStateOf<String?>(null)
        val fixtures = listOf("film-bright", "film-dark", "poster-shelf").associateWith { name ->
            val file = File(requireNotNull(compose.activity.getExternalFilesDir(null)), "$name.png")
            requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "Missing comparison fixture $name" }.asImageBitmap()
        }
        var scroll: (Boolean) -> Unit = {}
        val red = Color(0xFFDF2525)
        val blue = Color(0xFF244FE4)
        compose.setContent {
            MaterialTheme(colorScheme = JellyLuThemeColors.darkScheme) {
                val source = rememberNavigationBackdrop(active = active)
                val list = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val base = MaterialTheme.colorScheme.background
                val shelfPosition = with(LocalDensity.current) { 260.dp.roundToPx() }
                SideEffect {
                    backdropAvailable = source != null
                    scroll = { toShelf -> scope.launch { list.scrollToItem(0, if (toShelf) shelfPosition else 0) } }
                }
                val locals = buildList<ProvidedValue<*>> {
                    add(LocalNavigationBackdrop provides source)
                    blur?.let { add(LocalNavigationFrostBlur provides it) }
                }
                CompositionLocalProvider(*locals.toTypedArray()) {
                    Box(Modifier.fillMaxSize()) {
                        HomePageContent(
                            homeRows = emptyList(), position = RowColumn(-1, 0),
                            onFocusPosition = {}, onClickItem = { _, _ -> }, onLongClickItem = { _, _ -> },
                            onClickPlay = { _, _ -> }, showClock = false, onUpdateBackdrop = {},
                            showLogo = false, showViewMore = false, takeFocus = false, listState = list,
                            jellyLuHome = true, spotlightAvailable = true,
                            modifier = Modifier.fillMaxSize().navigationBackdropSource(source, base),
                            spotlightContent = { _, _ ->
                                Box(Modifier.fillMaxWidth().height(950.dp)) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val seam = size.width * split
                                        val left = if (dark) Color(0xFF253333) else red
                                        val right = if (dark) Color(0xFF27274B) else blue
                                        drawRect(right)
                                        drawRect(left, size = Size(seam, size.height))
                                        val plate = fixtures[art]
                                        if (plate != null) {
                                            drawRect(Color(0xFF10131B))
                                            drawImage(plate, dstSize = IntSize(
                                                size.width.toInt(),
                                                (size.width * plate.height / plate.width).toInt(),
                                            ))
                                        }
                                        if (checker) {
                                            val block = 12.dp.toPx()
                                            for (row in 0..6) for (column in 0..(size.width / block).toInt()) {
                                                drawRect(
                                                    if ((row + column) % 2 == 0) Color(0xFFF3F3F3) else Color(0xFF343434),
                                                    topLeft = Offset(column * block, row * block),
                                                    size = Size(block, block),
                                                )
                                            }
                                        }
                                        if (detail && plate == null && !checker) {
                                            val width = 4.dp.toPx()
                                            repeat((size.width / (width * 2)).toInt()) { i ->
                                                drawRect(Color.White.copy(alpha = .75f), topLeft = Offset(i * width * 2, 0f),
                                                    size = Size(width, 190.dp.toPx()))
                                            }
                                            drawRect(Color(0xFF4BB789), topLeft = Offset(0f, 200.dp.toPx()))
                                        }
                                    }
                                    if (detail && art == null) Text(
                                        "POSTERS AND SHARP TEXT    POSTERS AND SHARP TEXT    POSTERS AND SHARP TEXT",
                                        Modifier.padding(top = 14.dp), fontSize = 21.sp, color = Color.White,
                                    )
                                }
                            },
                        )
                        if (navVisible) Box(Modifier.zIndex(1f)) {
                            LunocoTopNavigation(
                                Destination.Home(), lunocoBrowseGroups(jellyLuBrowseLinks(libraries)), null,
                                remember { FocusRequester() }, {}, {}, {}, {}, {}, {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue("This test requires Android's hardware-accelerated RenderEffect path", backdropAvailable)
        val settings = compose.onNodeWithContentDescription("Settings")
        settings.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused().assertIsDisplayed()
        val pill = compose.onNodeWithText("Home Movies").assertIsDisplayed()
        val bounds = pill.fetchSemanticsNode().boundsInRoot
        val x = bounds.center.x.toInt()
        val y = (bounds.bottom - bounds.height * .22f).toInt()
        val windowWidth = frame().width
        compose.runOnIdle { split = x / windowWidth.toFloat(); navVisible = false }
        val source = capture("edge-source")
        compose.runOnIdle { navVisible = true }
        settings.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        val frosted = capture("edge-frost")
        val rawLeft = source.getPixel(x - 8, y)
        val rawRight = source.getPixel(x + 8, y)
        assertTrue(redBias(rawLeft) - redBias(rawRight) > 220)
        val left = redBias(frosted.getPixel(x - 8, y))
        val right = redBias(frosted.getPixel(x + 8, y))
        assertTrue("Frost must diffuse the actual sharp edge within the capsule",
            left >= right && left - right < 115 && kotlin.math.abs(left) < 85 && kotlin.math.abs(right) < 85)
        val gapX = (bounds.left - 3f).toInt()
        assertEquals("A gap outside the pill must show the original scene",
            source.getPixel(gapX, y), frosted.getPixel(gapX, y))

        compose.runOnIdle { split = (x + bounds.width) / windowWidth.toFloat() }
        val moved = capture("edge-moved")
        assertTrue("Moving the source edge under a stationary pill changes its local sample",
            redBias(moved.getPixel(x, y)) > redBias(frosted.getPixel(x, y)) + 22)
        settings.assertIsFocused()
        compose.runOnIdle { detail = true }
        val detailed = capture("detailed-bright")
        val sampleX = (bounds.left + bounds.width * .32f).toInt()
        val run = 24
        fun variation(image: Bitmap, py: Int): Int =
            (sampleX until sampleX + run).zipWithNext().sumOf { (a, b) ->
                kotlin.math.abs(AndroidColor.red(image.getPixel(a, py)) - AndroidColor.red(image.getPixel(b, py)))
            }
        assertTrue("The composed high-frequency detail is softer inside the pill",
            variation(detailed, y) < variation(detailed, bounds.bottom.toInt() + 10))
        compose.runOnIdle { dark = true }
        val beforeScroll = capture("detailed-dark")
        settings.assertIsFocused()
        compose.runOnIdle { scroll(true) }
        val scrolled = capture("scrolled")
        assertNotEquals("Scrolling exposes the new composed background", beforeScroll.getPixel(x, y), scrolled.getPixel(x, y))
        assertTrue("Shelf green replaces the original hero behind the pill",
            AndroidColor.green(scrolled.getPixel(x, y)) > AndroidColor.red(scrolled.getPixel(x, y)) + 15)
        settings.assertIsFocused()
        compose.runOnIdle { active = false }
        capture("fallback")
        assertFalse("Leaving Home disables the capture and effect layers", backdropAvailable)
        compose.runOnIdle { active = true }
        compose.waitForIdle()
        assertTrue("Re-entry creates a usable backdrop", backdropAvailable)
        settings.assertIsFocused()

        compose.runOnIdle { scroll(false) }
        // Film and shelf plates use unoccluded crops captured in Phase 48O.
        for (name in fixtures.keys) {
            compose.runOnIdle { art = name }
            capture(name)
            settings.assertIsFocused()
        }
        compose.runOnIdle { art = "film-dark"; navVisible = false }
        capture("film-dark-source")
        compose.runOnIdle { navVisible = true; art = "film-bright" }
        settings.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        capture("spotlight-before")
        compose.runOnIdle { art = "film-dark" }
        capture("spotlight-after")
        settings.assertIsFocused()
        compose.runOnIdle { scroll(true) }
        capture("film-scrolled")
        compose.runOnIdle { scroll(false) }
        capture("return-spotlight")
        settings.assertIsFocused()
        compose.runOnIdle { checker = true; art = null; active = false; detail = false }
        capture("wordmark-checker")
        compose.runOnIdle { checker = false; active = true; art = "film-bright" }
        compose.waitForIdle()
        Thread.sleep(2000)

        val search = compose.onNodeWithContentDescription("Search")
        measure("idle") { Thread.sleep(3500) }
        measure("dpad") {
            repeat(8) {
                settings.performKeyInput { pressKey(Key.DirectionLeft) }
                search.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
                settings.assertIsFocused()
            }
        }
        measure("scroll") {
            repeat(6) {
                compose.runOnIdle { scroll(true) }
                compose.waitForIdle()
                compose.runOnIdle { scroll(false) }
                compose.waitForIdle()
            }
        }
        measure("spotlight-scene-swap") {
            repeat(10) { i ->
                compose.runOnIdle { art = if (i % 2 == 0) "film-dark" else "film-bright" }
                settings.assertIsFocused()
                Thread.sleep(180)
            }
        }
        measure("capture-away-return") {
            repeat(6) {
                compose.runOnIdle { active = false }
                compose.waitForIdle()
                compose.runOnIdle { active = true }
                settings.assertIsFocused()
            }
        }
        settings.assertIsFocused()
    }

    private fun redBias(pixel: Int) = AndroidColor.red(pixel) - AndroidColor.blue(pixel)

    private fun frame() = compose.onRoot().captureToImage().asAndroidBitmap()

    private fun capture(name: String): Bitmap {
        compose.waitForIdle()
        return frame().also { image ->
            val dir = requireNotNull(compose.activity.getExternalFilesDir(null))
            File(dir, "phase48p-${image.width}x${image.height}-$name.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
    }
}
