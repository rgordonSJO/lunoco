// Modified by Lunoco contributors on 2026-11-25 for the Phase 40A episode browser.
package com.github.damontecres.wholphin.ui.detail.series

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.ItemRowFields
import com.github.damontecres.wholphin.ui.main.recentEpisodeIds
import com.github.damontecres.wholphin.util.ApiRequestPager
import com.github.damontecres.wholphin.util.BlockingList
import com.github.damontecres.wholphin.util.GetEpisodesRequestHandler
import kotlinx.coroutines.CoroutineScope
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import java.util.UUID

data class RecentSeriesEpisodes(
    val season: BaseItem,
    val seasonIndex: Int,
    val episodes: List<BaseItem?>,
    val episodeIndex: Int,
    val episodeId: UUID?,
    val selectedEpisode: BaseItem? = null,
) {
    // Keep the chosen item even if the pager evicts its page while resolving a long season.
    val playbackEpisode: BaseItem?
        get() = selectedEpisode ?: episodes.getOrNull(episodeIndex)?.takeIf { it.id == episodeId }

    fun selectEpisode(index: Int, episode: BaseItem): RecentSeriesEpisodes =
        copy(episodeIndex = index, episodeId = episode.id, selectedEpisode = episode)
}

/** Number is only a lookup hint; a missing ID must never focus a different numbered episode. */
internal suspend fun exactRecentItemIndex(
    items: List<BaseItem?>, id: UUID, numberHint: Int?,
): Int {
    suspend fun at(index: Int): BaseItem? =
        if (items is BlockingList<*>) (items as BlockingList<BaseItem?>).getBlocking(index) else items[index]
    val hint = numberHint?.minus(1)?.coerceAtLeast(0)
    if (hint != null && hint in items.indices && at(hint)?.id == id) return hint
    for (index in items.indices) if (index != hint && at(index)?.id == id) return index
    return -1
}

internal suspend fun loadRecentSeriesEpisodes(
    api: ApiClient,
    userId: UUID,
    seriesId: UUID,
    seasons: List<BaseItem?>,
    target: SeasonEpisodeIds,
    scope: CoroutineScope,
): RecentSeriesEpisodes? {
    // The recent episode identifies the season. Playback order comes from that season's episodes.
    val seasonIndex = exactRecentItemIndex(seasons, target.seasonId, target.seasonNumber)
    if (seasonIndex < 0) return null
    val season = if (seasons is BlockingList<*>) {
        (seasons as BlockingList<BaseItem?>).getBlocking(seasonIndex)
    } else seasons[seasonIndex]
    season ?: return null
    return loadRecentBrowserSeason(api, userId, seriesId, season, seasonIndex, scope, resolveStart = true)
}

internal suspend fun loadRecentBrowserSeason(
    api: ApiClient,
    userId: UUID,
    seriesId: UUID,
    season: BaseItem,
    seasonIndex: Int,
    scope: CoroutineScope,
    resolveStart: Boolean = false,
): RecentSeriesEpisodes {
    val pager = recentEpisodePager(api, userId, seriesId, season.id, scope, resolveStart)
    pager.init(0)
    val selected = if (resolveStart) {
        resolveRecentSeasonStart(seriesId, season, pager.size, pager::getBlocking)
    } else {
        if (pager.isNotEmpty()) pager.getBlocking(0)?.let { IndexedValue(0, it) } else null
    }
    if (selected != null && resolveStart) pager.getBlocking(selected.index)
    return RecentSeriesEpisodes(
        season, seasonIndex, pager, selected?.index ?: 0, selected?.value?.id, selected?.value,
    )
}

// User data arrives with the user-scoped season pages. Wait for the scan before
// exposing the initial selection, since another page may contain a resume point.
internal suspend fun resolveRecentSeasonStart(
    seriesId: UUID,
    season: BaseItem,
    episodeCount: Int,
    episodeAt: suspend (Int) -> BaseItem?,
): IndexedValue<BaseItem>? {
    val order = compareBy<BaseItem> { seasonPlaybackPriority(it) }
        .thenByDescending { item ->
            item.data.userData?.lastPlayedDate?.takeIf { seasonPlaybackPriority(item) == SeasonPlaybackPriority.RESUME }
        }
        .thenBy { it.indexNumber ?: Int.MAX_VALUE }
        .thenBy { it.id }
    var selected: IndexedValue<BaseItem>? = null
    for (index in 0 until episodeCount) {
        val episode = episodeAt(index) ?: continue
        if (!isPlayableSeasonEpisode(episode, seriesId, season)) continue
        val previous = selected
        if (previous == null || order.compare(episode, previous.value) < 0) {
            selected = IndexedValue(index, episode)
        }
    }
    return selected
}

internal fun isPlayableSeasonEpisode(episode: BaseItem, seriesId: UUID, season: BaseItem): Boolean =
    recentEpisodeIds(episode.data, seriesId)?.seasonId == season.id &&
        !(season.indexNumber != 0 && episode.data.parentIndexNumber == 0)

private enum class SeasonPlaybackPriority { RESUME, UNWATCHED, UNKNOWN, WATCHED }

private fun seasonPlaybackPriority(episode: BaseItem): SeasonPlaybackPriority = when {
    episode.data.userData?.played == true -> SeasonPlaybackPriority.WATCHED
    episode.resumeMs > 0 -> SeasonPlaybackPriority.RESUME
    episode.data.userData?.played == false -> SeasonPlaybackPriority.UNWATCHED
    else -> SeasonPlaybackPriority.UNKNOWN
}

private fun recentEpisodePager(
    api: ApiClient,
    userId: UUID,
    seriesId: UUID,
    seasonId: UUID,
    scope: CoroutineScope,
    resolveStart: Boolean,
): ApiRequestPager<GetEpisodesRequest> {
    val fields = ItemRowFields + listOf(ItemFields.PARENT_ID, ItemFields.PLAY_ACCESS, ItemFields.OVERVIEW)
    val request = GetEpisodesRequest(
        seriesId = seriesId, userId = userId, seasonId = seasonId,
        isMissing = if (resolveStart) false else null,
        sortBy = ItemSortBy.INDEX_NUMBER,
        fields = if (resolveStart) fields + ItemFields.MEDIA_SOURCE_COUNT else fields,
    )
    return ApiRequestPager(api, request, GetEpisodesRequestHandler, scope)
}
