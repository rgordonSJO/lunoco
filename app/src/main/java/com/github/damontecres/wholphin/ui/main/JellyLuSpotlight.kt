// Modified by Lunoco contributors. Phase 38C changes incorporated into this release source on 2026-11-22.
package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.github.damontecres.wholphin.ui.theme.LunocoGlassSurface
import com.github.damontecres.wholphin.ui.theme.lunocoGlassHasOpticalRim
import com.github.damontecres.wholphin.ui.theme.LunocoGlassArtworkSource
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.*
import coil3.compose.AsyncImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.seasonEpisode
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.colors.LunocoUiColors
import org.jellyfin.sdk.model.api.ImageType

internal fun spotlightPageIndex(index: Int, count: Int, delta: Int): Int =
    if (count <= 0) 0 else Math.floorMod(index + delta, count)

// The parent owns scroll geometry. Only entering the control group requests a reveal.
internal val LocalSpotlightReveal = staticCompositionLocalOf<() -> Unit> { {} }
internal val LocalSpotlightScrollOffset = staticCompositionLocalOf<() -> Int> { { 0 } }
internal val LocalHomeResetGeneration = staticCompositionLocalOf { 0L }

/** Only this lazy-item scope observes movie/pager state. Poster focus never changes artwork. */
@Composable
internal fun JellyLuSpotlight(
    viewModel: SpotlightViewModel,
    groupFocus: FocusRequester,
    rowFocus: FocusRequester?,
    onFocus: (Int) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.loading && state.movies.isEmpty()) return
    val background = MaterialTheme.colorScheme.background
    val selectedId = rememberSaveable(state.scope?.toString(), state.selectionDay) { mutableStateOf<String?>(null) }
    val requestedIndex = state.movies.indexOfFirst { it.id.toString() == selectedId.value }.coerceAtLeast(0)
    val requestedMovie = state.movies.getOrNull(requestedIndex)
    val imageService = LocalImageUrlService.current
    val context = LocalContext.current
    val backdrop = remember(state.scope, imageService, requestedMovie?.id, requestedMovie?.backdropImageTags) {
        requestedMovie?.backdropImageTags?.firstOrNull()?.let { tag ->
            imageService.getItemImageUrl(requestedMovie.id, ImageType.BACKDROP,
                maxWidth = 1600, maxHeight = 900, tag = tag)
        }
    }
    val backdropRequest = remember(backdrop, context) {
        backdrop?.let { ImageRequest.Builder(context).data(it).size(1600, 900).scale(coil3.size.Scale.FIT).build() }
    }
    val frame by key(state.scope, state.selectionDay) {
        rememberSpotlightFrame(requestedMovie, backdropRequest)
    }
    val movie = frame.movie
    val index = state.movies.indexOfFirst { it.id == movie?.id }.coerceAtLeast(0)
    // Actions stay referentially stable while reading the currently committed presentation.
    // Do not capture a movie/index in remembered callbacks: daily snapshots can replace both.
    val currentMovie = rememberUpdatedState(movie)
    val currentMovies = rememberUpdatedState(state.movies)
    val manualNavigation = remember(selectedId) { mutableLongStateOf(0L) }
    // If the next artwork is pending, actions belong to the still-visible movie. Cancel that
    // pending selection before leaving so Details/Back restores the movie the user actually saw.
    val onPlay = remember(viewModel, selectedId) { {
        currentMovie.value?.let { selectedId.value = it.id.toString(); viewModel.play(it) }; Unit
    } }
    val onDetails = remember(viewModel, selectedId) { {
        currentMovie.value?.let { selectedId.value = it.id.toString(); viewModel.details(it) }; Unit
    } }
    val onPage = remember(selectedId) {
        { delta: Int ->
            val movies = currentMovies.value
            val currentIndex = movies.indexOfFirst { it.id.toString() == selectedId.value }.coerceAtLeast(0)
            movies.getOrNull(spotlightPageIndex(currentIndex, movies.size, delta))?.let {
                selectedId.value = it.id.toString()
            }
            Unit
        }
    }
    val onPrevious = remember(onPage, manualNavigation) { { manualNavigation.longValue++; onPage(-1) } }
    val onNext = remember(onPage, manualNavigation) { { manualNavigation.longValue++; onPage(1) } }
    val onAutomaticNext = remember(onPage) { { onPage(1) } }
    SpotlightAutoRotation(state.movies.size, selectedId, manualNavigation, onAutomaticNext)
    val logo = remember(state.scope, imageService, movie?.id, movie?.imageTags) {
        movie?.imageTags?.get(ImageType.LOGO)?.let { tag ->
            imageService.getItemImageUrl(movie.id, ImageType.LOGO,
                maxWidth = 760, maxHeight = 120, tag = tag)
        }
    }
    val description = remember(movie?.overview) {
        HtmlCompat.fromHtml(movie?.overview.orEmpty().take(2000), HtmlCompat.FROM_HTML_MODE_LEGACY)
            .toString().replace(Regex("\\s+"), " ").trim()
    }
    val metadata = remember(movie?.id, movie?.genres, movie?.productionYear, movie?.officialRating) {
        (movie?.genres.orEmpty().take(2) + listOfNotNull(movie?.productionYear?.toString(), movie?.officialRating))
            .joinToString("  ·  ")
    }
    val pageDescription = stringResource(R.string.jellylu_spotlight_page,
        index + 1, state.movies.size, movie?.name.orEmpty())
    val navigationInset = LocalHomeNavigationInset.current
    val scrollOffset = LocalSpotlightScrollOffset.current
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        val compact = maxWidth < 800.dp
        val fontScale = LocalDensity.current.fontScale
        val margin = if (compact) HomeCinematic.CompactInset else HomeCinematic.Inset
        val copyWidth = minOf(maxWidth - margin * 2, if (compact) 348.dp else 436.dp)
        // At 960 × 540dp reserve the shelf heading, a full 159dp resume card
        // and bottom clearance. Only the picture extends under the heading.
        val stage = navigationInset + when {
            compact && fontScale > 1.05f -> 210.dp
            compact -> 198.dp
            else -> 258.dp
        }
        val pictureHeight = stage + if (compact) 24.dp else 44.dp
        Box(Modifier.fillMaxWidth().height(stage)) {
            Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)
                .height(pictureHeight)) {
                LunocoGlassArtworkSource(
                    hasArtwork = frame.painter != null,
                ) {
                    key(state.scope) {
                        SpotlightArtwork(frame.painter, HomeCinematic.Navy, Modifier.fillMaxSize())
                    }
                    Box(Modifier.matchParentSize().drawWithCache {
                        val artStart = spotlightArtworkStartFraction(frame.painter, size)
                        // Fade from the actual fitted image edge. Wide scenes retain their
                        // upper midtones, while the bottom-left copy rests against dark navy.
                        val seam = artStart.coerceIn(.01f, .68f)
                        val end = (seam + .32f).coerceIn(.56f, .92f)
                        val lateral = Brush.horizontalGradient(
                            0f to HomeCinematic.Navy, seam to HomeCinematic.Navy,
                            seam + (end - seam) * .38f to HomeCinematic.Navy.copy(alpha = .72f),
                            end to Color.Transparent,
                        )
                        val copyShade = Brush.radialGradient(
                            0f to HomeCinematic.Navy.copy(alpha = .88f),
                            .58f to HomeCinematic.Navy.copy(alpha = .58f),
                            1f to Color.Transparent,
                            center = Offset(size.width * .16f, size.height * .57f),
                            radius = size.width * .43f,
                        )
                        val vertical = Brush.verticalGradient(
                            0f to HomeCinematic.Navy.copy(alpha = .28f), .24f to Color.Transparent,
                            .72f to Color.Transparent, .88f to background.copy(alpha = .45f),
                            1f to background,
                        )
                        onDrawBehind { drawRect(lateral); drawRect(copyShade); drawRect(vertical) }
                    })
                }
            }
            // The hero artwork fills the pinned lane; text and actions stop at its lower edge.
            Box(Modifier.matchParentSize().drawWithContent {
                if (navigationInset == 0.dp) {
                    drawContent()
                } else {
                    val edge = (navigationInset.toPx() + scrollOffset()).coerceAtMost(size.height)
                    clipRect(top = edge) { this@drawWithContent.drawContent() }
                }
            }) {
                Column(
                    modifier = Modifier.align(Alignment.BottomStart)
                        .padding(start = margin, end = margin, bottom = if (compact) 10.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                ) {
                    if (movie == null) {
                        Text(stringResource(R.string.jellylu_spotlight_loading), color = GlassTokens.Text)
                    } else {
                        SpotlightTitle(movie.name.orEmpty(), logo, Modifier.width(copyWidth), compact, fontScale)
                        if (metadata.isNotBlank()) Text(metadata, fontSize = if (compact) 12.sp else 13.sp,
                            lineHeight = if (compact) 16.sp else 18.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = HomeCinematic.Accent, modifier = Modifier.width(copyWidth))
                        if (description.isNotBlank()) Text(description, fontSize = if (compact) 13.sp else 14.sp,
                            lineHeight = if (compact) 17.sp else 20.sp,
                            maxLines = if (compact || fontScale > 1.05f) 1 else 2, overflow = TextOverflow.Ellipsis,
                            color = GlassTokens.Text, modifier = Modifier.width(copyWidth))
                        Spacer(Modifier.height(if (compact) 1.dp else 5.dp))
                        SpotlightControls(
                            groupFocus = groupFocus, rowFocus = rowFocus, onFocus = onFocus,
                            hasMultiple = state.movies.size > 1, resume = spotlightResumeMs(movie) > 0,
                            pageDescription = pageDescription, onPlay = onPlay, onDetails = onDetails,
                            onPrevious = onPrevious, onNext = onNext,
                        )
                    }
                }
                if (state.movies.size > 1) Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = margin, bottom = if (compact) 29.dp else 33.dp),
                ) {
                    repeat(state.movies.size) { dot ->
                        Box(Modifier.size(if (dot == index) 20.dp else 5.dp, 4.dp)
                            .background(if (dot == index) HomeCinematic.Accent
                                else GlassTokens.Muted.copy(alpha = .40f), CircleShape))
                    }
                }
            }
        }
    }
}

/**
 * The page announcement may change, but unchanged buttons keep the same callbacks/modifiers.
 * Focus identity and saveable last-control state survive paging and Details/Back as before.
 */
@Composable
private fun SpotlightControls(
    groupFocus: FocusRequester,
    rowFocus: FocusRequester?,
    onFocus: (Int) -> Unit,
    hasMultiple: Boolean,
    resume: Boolean,
    pageDescription: String,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val navFocus = LocalJellyLuRailFocus.current
    val controls = remember { List(4) { FocusRequester() } }
    val resetGeneration = LocalHomeResetGeneration.current
    // Save the generation with the control: rememberSaveable inputs alone do not
    // invalidate a restored value when this lazy item was disposed offscreen.
    val lastControl = rememberSaveable { longArrayOf(resetGeneration, 0L) }
    if (lastControl[0] != resetGeneration) {
        lastControl[0] = resetGeneration
        lastControl[1] = 0L
    }
    val reveal = LocalSpotlightReveal.current
    val groupWasFocused = remember { booleanArrayOf(false) }
    val groupModifier = remember(groupFocus, hasMultiple, reveal, lastControl) {
        Modifier.onFocusChanged {
                if (it.hasFocus != groupWasFocused[0]) {
                    if (it.hasFocus) reveal()
                }
                groupWasFocused[0] = it.hasFocus
            }
            .focusProperties {
                onEnter = {
                    controls[lastControl[1].toInt().coerceIn(0, if (hasMultiple) 3 else 1)].requestFocus()
                }
            }
            .focusRequester(groupFocus).focusGroup()
    }
    val controlModifiers = remember(onFocus, navFocus, rowFocus, lastControl) {
        List(4) { control ->
            Modifier.focusRequester(controls[control])
                .onFocusChanged {
                    if (it.isFocused) {
                        lastControl[1] = control.toLong()
                        onFocus(control)
                    }
                }
                .focusProperties {
                    navFocus?.let { up = it }
                    rowFocus?.let { down = it }
                }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = groupModifier.semantics { stateDescription = pageDescription },
    ) {
        SpotlightButton(onPlay, controlModifiers[0], primary = true, minimumWidth = 106.dp) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(21.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(if (resume) R.string.resume else R.string.play))
        }
        SpotlightButton(onDetails, controlModifiers[1], minimumWidth = 98.dp) {
            Icon(Icons.Default.Info, null, Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.jellylu_spotlight_details))
        }
        if (hasMultiple) {
            Spacer(Modifier.width(8.dp))
            SpotlightButton(onPrevious, controlModifiers[2].width(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    stringResource(R.string.jellylu_spotlight_previous), Modifier.size(20.dp))
            }
            SpotlightButton(onNext, controlModifiers[3].width(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    stringResource(R.string.jellylu_spotlight_next), Modifier.size(20.dp))
            }
        }
    }
}

/** Logo completion invalidates only this fixed title area, not the banner and controls. */
@Composable
private fun SpotlightTitle(title: String, logo: String?, modifier: Modifier, compact: Boolean, fontScale: Float) {
    val readiness = remember { SpotlightLogoReadiness() }
    val imageLoader = SingletonImageLoader.get(LocalContext.current)
    var logoLoaded by remember(logo) { mutableStateOf(readiness.contains(logo, imageLoader.memoryCache)) }
    // Make wrapping independent of title length and asynchronous logo arrival.
    // At very large scales, reserve one readable line above the action row.
    val titleSize = when {
        compact -> 28.sp
        fontScale > 1.05f -> 40.sp
        else -> 50.sp
    }
    val lineHeight = titleSize * 1.1f
    val lines = if (fontScale <= 1.25f) 2 else 1
    val titleHeight = with(LocalDensity.current) { lineHeight.toDp() * lines + 4.dp }
    Box(modifier.height(titleHeight)
        .semantics(mergeDescendants = true) { heading() }) {
        if (!logoLoaded) Text(title, fontSize = titleSize,
            lineHeight = lineHeight, letterSpacing = (-1).sp,
            fontWeight = FontWeight.Bold, maxLines = lines, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.align(Alignment.BottomStart))
        if (logo != null) {
            AsyncImage(logo, if (logoLoaded) title else null,
                contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                onSuccess = { readiness.success(logo, it.result.memoryCacheKey); logoLoaded = true },
                onError = { readiness.failure(logo); logoLoaded = false },
                modifier = Modifier.fillMaxWidth().height(minOf(titleHeight, if (compact) 64.dp else 90.dp)))
        }
    }
}

@Composable
internal fun SpotlightButton(
    onClick: () -> Unit,
    modifier: Modifier,
    primary: Boolean = false,
    minimumWidth: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val glass = LunocoGlassSurface(interaction, primary = primary)
    val opticalRim = lunocoGlassHasOpticalRim()
    Button(onClick, modifier = modifier.widthIn(min = minimumWidth).heightIn(min = 42.dp).then(glass),
        interactionSource = interaction,
        border = ButtonDefaults.border(
            border = if (opticalRim) Border.None else Border(BorderStroke(1.dp, LunocoUiColors.NavigationBorder), shape = RoundedCornerShape(50)),
            focusedBorder = Border(BorderStroke(2.dp, LunocoUiColors.NavigationFocusOutline), shape = RoundedCornerShape(50)),
        ),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        colors = ButtonDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (primary) LunocoUiColors.GlassPrimaryContent else MaterialTheme.colorScheme.onBackground,
            focusedContainerColor = Color.Transparent,
            focusedContentColor = if (primary) LunocoUiColors.GlassPrimaryContent else LunocoUiColors.NavigationIvory,
        ),
    ) {
        Row(
            modifier = Modifier.defaultMinSize(
                minWidth = (minimumWidth - 12.dp).coerceAtLeast(0.dp),
                minHeight = 38.dp,
            ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Paint the decorative track on the existing image node instead of measuring and placing
 * another Box for every active resume card. The separate progress fill keeps its original
 * bounds, RTL alignment and accessibility semantics.
 */
internal fun Modifier.homeResumeProgressTrack(visible: Boolean): Modifier =
    if (!visible) this else drawWithCache {
        val height = 3.dp.roundToPx().toFloat().coerceAtMost(size.height)
        val origin = Offset(0f, size.height - height)
        val trackSize = Size(size.width, height)
        onDrawWithContent {
            drawContent()
            drawRect(LunocoUiColors.ProgressTrack, topLeft = origin, size = trackSize)
        }
    }

/** Compact Home-only resume card: actions and remote play remain owned by the existing row. */
@Composable
internal fun CompactHomeResumeCard(
    item: BaseItem,
    cardHeight: androidx.compose.ui.unit.Dp,
    aspectRatio: Float,
    imageType: ImageType,
    contentScale: ContentScale,
    useSeries: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
) {
    val imageService = LocalImageUrlService.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val width = cardHeight * aspectRatio
    val imageUrl = remember(item, imageType, cardHeight, density, useSeries) {
        imageService.getItemImageUrl(item, imageType,
            fillHeight = with(density) { cardHeight.roundToPx() }, useSeriesForPrimary = useSeries)
    }
    val progress = remember(item.data.userData, item.data.runTimeTicks) { homeWatchProgress(item.data) }
    val time = when {
        progress.remainingTicks == null -> null
        progress.remainingTicks < 600_000_000L -> stringResource(R.string.jellylu_home_less_minute_left)
        else -> stringResource(R.string.jellylu_home_minutes_left, progress.remainingMinutes!!)
    }
    val detail = listOfNotNull(item.data.seasonEpisode.takeIf { item.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE }, time)
        .joinToString(" · ")
    val cardTitle = item.title ?: item.name.orEmpty()
    val accessible = listOfNotNull(cardTitle, detail.takeIf { it.isNotBlank() }).joinToString(", ")
    Card(onClick = onClick, onLongClick = onLongClick,
        scale = CardDefaults.scale(focusedScale = 1f),
        shape = CardDefaults.shape(RoundedCornerShape(9.dp)),
        border = CardDefaults.border(focusedBorder = Border(BorderStroke(2.dp, LunocoUiColors.NavigationFocusOutline),
            shape = RoundedCornerShape(9.dp))),
        modifier = modifier.width(width).semantics { contentDescription = accessible },
    ) {
        val fraction = progress.fraction?.takeIf { it > 0f && it < 1f }
        Box(Modifier.fillMaxWidth().height(cardHeight)) {
            AsyncImage(imageUrl, null, contentScale = contentScale,
                modifier = Modifier.fillMaxSize().homeResumeProgressTrack(fraction != null))
            fraction?.let { fraction ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(fraction).height(3.dp)
                    .background(HomeCinematic.Accent)
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) })
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.fillMaxWidth().background(HomeCinematic.Navy)
                .heightIn(min = 51.dp).padding(horizontal = 3.dp, vertical = 7.dp),
        ) {
            Text(cardTitle, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            Text(detail, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = HomeCinematic.Accent,
                modifier = Modifier.fillMaxWidth())
        }
    }
}
