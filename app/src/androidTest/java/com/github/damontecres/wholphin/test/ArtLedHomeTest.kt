package com.github.damontecres.wholphin.test

import android.graphics.Bitmap
import com.github.damontecres.wholphin.WholphinApplication
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.*
import com.github.damontecres.wholphin.ui.nav.*
import org.jellyfin.sdk.model.api.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewmodel.CreationExtras
import com.github.damontecres.wholphin.data.model.*
import com.github.damontecres.wholphin.preferences.*
import com.github.damontecres.wholphin.services.*
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.detail.PlaylistLoadingState
import com.github.damontecres.wholphin.ui.main.*
import com.github.damontecres.wholphin.ui.preferences.*
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.*
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalNavigationBackdrop
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.ui.nav.LocalNavigationFrostBlur
import androidx.compose.ui.input.key.Key
import android.os.Debug
import com.github.damontecres.wholphin.ui.theme.colors.JellyLuThemeColors
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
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
class ArtLedHomeTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private val variant = "48v"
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
        // HiltTestApplication does not initialize the production singleton used by BaseItem.
        val app = mockk<WholphinApplication>()
        val resources = compose.activity.resources
        every { app.resources } returns resources
        mockkObject(WholphinApplication.Companion)
        every { WholphinApplication.instance } returns app
        val thread = HandlerThread("FrostFrameMetrics").apply { start() }
        metricsThread = thread
        compose.activityRule.scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
            it.window.addOnFrameMetricsAvailableListener(frameListener, Handler(thread.looper))
        }
    }

    @After fun releaseMetrics() {
        unmockkStatic("androidx.hilt.lifecycle.viewmodel.HiltViewModelFactory")
        unmockkObject(WholphinApplication.Companion)
        if (metricsThread != null) {
            compose.activityRule.scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(frameListener) }
            metricsThread?.quitSafely()
        }
        val dir = requireNotNull(compose.activity.getExternalFilesDir(null))
        File(dir, "phase48v-frame-timing.txt").writeText((listOf(variant) + results).joinToString("\n") + "\n")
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


    private val dir get() = requireNotNull(compose.activity.getExternalFilesDir(null))
    private fun bitmap(name: String) = requireNotNull(BitmapFactory.decodeFile(File(dir, "$name.png").path))
    private fun capture(name: String): Bitmap {
        compose.waitForIdle()
        val b = compose.onRoot().captureToImage().asAndroidBitmap()
        val path = File(dir, "phase48v-${b.width}x${b.height}-$name.png")
        path.outputStream().use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        return b
    }
    private fun key(key: Key) = compose.onNode(isFocused()).performKeyInput { pressKey(key) }

    @Test fun productionHome() {
        val compact = compose.activity.resources.displayMetrics.widthPixels < 1500
        val drawerVM = mockk<NavDrawerViewModel>(relaxed = true)
        val homeVM = mockk<HomeViewModel>(relaxed = true)
        val playlistVM = mockk<AddPlaylistViewModel>(relaxed = true)
        val exploreVM = mockk<com.github.damontecres.wholphin.ui.discovery.MovieExploreViewModel>(relaxed = true)
        val spotlightVM = mockk<SpotlightViewModel>(relaxed = true)
        val images = mockk<ImageUrlService>(relaxed = true)
        val navigation = NavigationManager()
        val server = JellyfinServer(UUID(7, 1), "Local", "https://preview.invalid", "10.11.0")
        val user = JellyfinUser(id = UUID(7, 2), name = "Local", serverId = server.id, accessToken = null)
        val preferences = UserPreferences(AppPreferencesSerializer().defaultValue.updateInterfacePreferences {
            showClock = false
            showLogos = false
        }, null)
        val libraries = listOf("Movies" to CollectionType.MOVIES, "Shows" to CollectionType.TVSHOWS,
            "Kids Movies" to CollectionType.MOVIES, "Kids Shows" to CollectionType.TVSHOWS,
            "Live TV" to CollectionType.LIVETV, "Home Movies" to CollectionType.HOMEVIDEOS)
            .mapIndexed { index, (name, type) ->
                val id = UUID(9, index.toLong())
                ServerNavDrawerItem(id, name, Destination.MediaItem(id, BaseItemKind.COLLECTION_FOLDER), type)
            }
        every { drawerVM.serviceState } returns MutableStateFlow(NavDrawerItemState(items = libraries))
        every { drawerVM.navigationManager } returns navigation

        every { homeVM.navigationManager } returns navigation
        every { homeVM.libraryItems } returns MutableStateFlow(libraries)
        every { exploreVM.state } returns MutableStateFlow(com.github.damontecres.wholphin.ui.discovery.MovieExploreState())
        every { playlistVM.playlistState } returns MutableStateFlow(PlaylistLoadingState.Pending)
        every { spotlightVM.available } returns MutableStateFlow(true)
        every { spotlightVM.entryPending } returns MutableStateFlow(false)
        fun movie(bright: Boolean): BaseItemDto {
        val tone = if (bright) "bright" else "dark"
        return BaseItemDto(
            id = UUID(28, if (bright) 1L else 2L), type = BaseItemKind.MOVIE,
            name = if (bright) "No Other Choice" else "The Iron Giant",
            productionYear = if (bright) 2025 else 1999, officialRating = if (bright) "R" else "PG",
            genres = if (bright) listOf("Crime", "Thriller") else listOf("Family", "Animation"),
            backdropImageTags = listOf("local-$tone"),
            overview = if (bright) "A family man finds himself out of work and decides to take the competition into his own hands."
                else "A boy in a small coastal town discovers a giant robot and sets out to protect his extraordinary new friend.",
        )
        }
        val bright = movie(true)
        val dark = movie(false)
        val longTitle = "The Extraordinary Journey of a Traveller Who Had No Map"
        val movies = if (compact) listOf(bright.copy(name = longTitle), dark) else listOf(bright, dark)
        every { spotlightVM.state } returns MutableStateFlow(SpotlightState(resolved = true, movies = movies))
        val art = listOf("bright","dark").map { tone ->
            val dest = File(compose.activity.cacheDir, "feature-$tone.png")
            dest.outputStream().use {
                Bitmap.createBitmap(bitmap("scene-$tone"),932,114,984,552).compress(Bitmap.CompressFormat.PNG,100,it)
            }
            android.net.Uri.fromFile(dest).toString()
        }
        every { images.getItemImageUrl(any<UUID>(), ImageType.BACKDROP,
            maxWidth = 1600, maxHeight = 900, tag = any()) } answers {
            art[firstArg<UUID>().leastSignificantBits.toInt()-1]
        }
        val shelf = bitmap("posters")
        val posters = listOf("Klara and the Sun", "Wildwood", "Whalefall", "The Dog Stars",
            "Street Fighter", "Breeder", "You Can Really See Everything", "Fjord")
        val titles = listOf("Continue Watching", "Recently Added in Movies", "Recently Added in Shows")
        val library = titles.mapIndexed { row, title ->
            val list = posters.mapIndexed { index, name ->
                val id = UUID(row + 1L, index + 1L)
                val position = 600_000_000L * (10 + index * 7)
                BaseItem(BaseItemDto(id = id, type = BaseItemKind.MOVIE, name = name,
                    runTimeTicks = 60_000_000_000L, productionYear = 2025,
                    userData = if (row == 0) org.jellyfin.sdk.model.api.UserItemDataDto(
                        playbackPositionTicks = position, played = false, playCount = 0,
                        isFavorite = false, key = "local", itemId = id) else null))
            }
            HomeRowLoadingState.Success(StringStringProvider(title), list,
                rowType = if (row == 0) HomeRowConfig.ContinueWatching()
                    else HomeRowConfig.RecentlyAdded(UUID(8, row.toLong())))
        }
        every { homeVM.state } returns MutableStateFlow(HomeState(LoadingState.Success,
            LoadingState.Success, library, HomePageResolvedSettings.EMPTY))
        val urls = posters.indices.map { index ->
            val file = File(compose.activity.cacheDir, "poster-$index.png")
            file.outputStream().use { output ->
                Bitmap.createBitmap(shelf, 60 + index * 216, 565, 184, 272)
                    .compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            android.net.Uri.fromFile(file).toString()
        }
        val thumbnails = posters.indices.map { index ->
            val file = File(compose.activity.cacheDir, "landscape-$index.png")
            file.outputStream().use { output ->
                Bitmap.createBitmap(shelf, 60 + index * 216, 585, 184, 104)
                    .compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            android.net.Uri.fromFile(file).toString()
        }
        every { images.getItemImageUrl(any<BaseItem>(), any(), any(), any(), any()) } answers {
            val item = firstArg<BaseItem>()
            val sources = if (item.id.mostSignificantBits == 1L) thumbnails else urls
            sources[item.id.leastSignificantBits.toInt() - 1]
        }

        // Populate the activity's normal store before Hilt resolves the destination.
        val models = mapOf<Class<*>, ViewModel>(
            HomeViewModel::class.java to homeVM, SpotlightViewModel::class.java to spotlightVM,
            AddPlaylistViewModel::class.java to playlistVM,
            com.github.damontecres.wholphin.ui.discovery.MovieExploreViewModel::class.java to exploreVM)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = models.getValue(modelClass) as T
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = create(modelClass)
        }
        // The disposable activity is a ComponentActivity. Only the DI boundary is substituted.
        mockkStatic("androidx.hilt.lifecycle.viewmodel.HiltViewModelFactory")
        every { androidx.hilt.lifecycle.viewmodel.HiltViewModelFactory(any(), any()) } returns factory
        compose.runOnUiThread {
            val provider = ViewModelProvider(compose.activity, factory)
            provider[HomeViewModel::class.java]
            provider[SpotlightViewModel::class.java]
            provider[AddPlaylistViewModel::class.java]
            provider[com.github.damontecres.wholphin.ui.discovery.MovieExploreViewModel::class.java]
        }
        val store = compose.activity.viewModelStore
        val owner = object : ViewModelStoreOwner { override val viewModelStore = store }
        val glass = java.util.concurrent.atomic.AtomicBoolean()
        var input: androidx.compose.ui.input.InputModeManager? = null
        compose.setContent {
            val inputManager = androidx.compose.ui.platform.LocalInputModeManager.current
            SideEffect { input = inputManager }
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner, LocalImageUrlService provides images,
                LocalNavigationFrostBlur providesComputed {
                    // Only the sampled strip asks for this value. Observe, never substitute its radius.
                    check(LocalNavigationBackdrop.currentValue != null)
                    glass.set(true)
                    NavigationFrostRadius
                }) {
                MaterialTheme(colorScheme = JellyLuThemeColors.darkScheme) {
                    JellyLuBrowseShell(Destination.Home(), preferences, user, server, drawerVM, {})
                }
            }
        }
        compose.runOnIdle { input!!.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
        val home = compose.onNodeWithContentDescription("Home")
        val settings = compose.onNodeWithContentDescription("Settings")
        val play = compose.onNodeWithText("Play")
        compose.waitUntil(35000) { glass.get() && compose.onAllNodesWithText(movies.first().name!!).fetchSemanticsNodes().isNotEmpty() }
        check(NavigationFrostRadius == 14.dp && compose.activity.window.decorView.isHardwareAccelerated)
        results += "productionShell=true sourcePresent=true stripRead=true defaultRadius=$NavigationFrostRadius hardware=true"
        Thread.sleep(850)
        play.assertIsFocused()
        home.assertIsSelected()
        compose.onAllNodesWithText("Home", useUnmergedTree=true).assertCountEquals(0)
        val initialPlay = play.fetchSemanticsNode().boundsInRoot
        fun verifyResume(label: String) {
            val node = compose.onNode(hasContentDescription("Klara and the Sun", substring = true)
                and hasClickAction()).assertIsDisplayed().fetchSemanticsNode()
            val bounds = node.boundsInRoot
            val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
            check(bounds.top >= home.fetchSemanticsNode().boundsInRoot.bottom &&
                bounds.bottom <= screen.bottom && bounds.height >= node.size.height - 1f &&
                bounds.width >= node.size.width - 1f) { "Cropped resume card: $bounds / ${node.size}" }
            compose.onNodeWithText("90 min left", useUnmergedTree = true).assertIsDisplayed()
            results += "$label firstCard=$bounds fullSize=${node.size} play=$initialPlay"
        }
        capture("bright")
        if (compact) {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            val title = compose.onNodeWithText(longTitle, useUnmergedTree = true)
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val rect = title.fetchSemanticsNode().boundsInRoot
            check(layouts.single().lineCount == 2 && rect.top >= home.fetchSemanticsNode().boundsInRoot.bottom)
            results += "compactTitleLines=2 bounds=$rect play=$initialPlay"
        } else verifyResume("bright")
        key(Key.DirectionUp)
        home.assertIsFocused()
        capture("home")
        repeat(6) { key(Key.DirectionRight) }
        settings.assertIsFocused()
        home.assertIsSelected()
        capture("settings")
        if (compact) {
            repeat(6) { key(Key.DirectionLeft) }
            home.assertIsFocused()
            return
        }
        val openingTitle = movies.first().name!!
        compose.waitUntil(35000) { compose.onAllNodesWithText(dark.name!!).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(420)
        settings.assertIsFocused()
        capture("dark-settings")
        home.performSemanticsAction(SemanticsActions.RequestFocus)
        key(Key.DirectionDown)
        play.assertIsFocused()
        capture("dark")
        verifyResume("dark")
        check(play.fetchSemanticsNode().boundsInRoot == initialPlay)
        compose.waitUntil(35000) { compose.onAllNodesWithText(openingTitle).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(420)
        key(Key.DirectionDown)
        compose.onNode(isFocused()).assertIsDisplayed()
        capture("resume")
        verifyResume("down")
        compose.onNode(isFocused()).assert(hasContentDescription("Klara and the Sun", substring = true))
        key(Key.DirectionDown)
        capture("shelf")
        fun visible() {
            val b = compose.onNode(isFocused()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            check(b.top >= home.fetchSemanticsNode().boundsInRoot.bottom && b.bottom <= 1081f) { "Clipped card $b" }
        }
        visible()
        repeat(7) { key(Key.DirectionRight) }
        visible()
        capture("last")
        repeat(7) { key(Key.DirectionLeft) }
        repeat(2) { key(Key.DirectionUp) }
        play.assertIsFocused()
        capture("return")
        key(Key.DirectionUp)
        settings.performSemanticsAction(SemanticsActions.RequestFocus)
        measure("dpad") {
            repeat(8) {
                key(Key.DirectionLeft)
                compose.onNodeWithContentDescription("Search").assertIsFocused()
                key(Key.DirectionRight)
                settings.assertIsFocused()
            }
        }
        home.performSemanticsAction(SemanticsActions.RequestFocus)
        key(Key.DirectionDown)
        measure("scroll") {
            repeat(4) {
                key(Key.DirectionDown)
                key(Key.DirectionDown)
                visible()
                key(Key.DirectionUp)
                key(Key.DirectionUp)
                play.assertIsFocused()
            }
        }
        if (InstrumentationRegistry.getArguments().getString("motion") != "true") return
        compose.waitUntil(35000) { compose.onAllNodesWithText(openingTitle).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.autoAdvance = false
        var index = 0
        fun record(count: Int) {
            repeat(count) {
                compose.mainClock.advanceTimeBy(96)
                capture("motion-" + (index++).toString().padStart(3, '0'))
            }
        }
        try {
            record(4)
            key(Key.DirectionUp)
            record(5)
            repeat(6) { key(Key.DirectionRight); record(3) }
            settings.assertIsFocused()
            record(4)
            // Skip the still part of the timer. Use the real production rotation.
            repeat(100) {
                if (compose.onAllNodesWithText(dark.name!!).fetchSemanticsNodes().isEmpty()) {
                    compose.mainClock.advanceTimeBy(96)
                    Thread.sleep(12)
                }
            }
            record(9)
            compose.onNodeWithText(dark.name!!).assertIsDisplayed()
            settings.assertIsFocused()
            repeat(6) { key(Key.DirectionLeft); record(2) }
            repeat(3) { key(Key.DirectionDown); record(9) }
            repeat(2) { key(Key.DirectionUp); record(9) }
            play.assertIsFocused()
            record(3)
        } finally { compose.mainClock.autoAdvance = true }
    }
}
