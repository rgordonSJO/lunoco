package com.github.damontecres.wholphin.ui.detail.series

import com.github.damontecres.wholphin.data.model.BaseItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.PlayAccess
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID
import kotlin.random.Random

class RecentSeasonStartTest {
    private val seriesId = UUID(80, 1)
    private val season = season(4)
    private val firstOfJanuary = LocalDateTime.of(2026, 1, 1, 0, 0)

    private fun season(number: Int) =
        BaseItem(BaseItemDto(id = UUID(80, 10L + number), type = BaseItemKind.SEASON, indexNumber = number))

    private fun episode(
        number: Int,
        season: BaseItem = this.season,
        played: Boolean? = false,
        resumeTicks: Long = 0L,
        lastPlayedDay: Long? = null,
        createdDay: Long = number.toLong(),
    ) = BaseItem(
        BaseItemDto(
            id = UUID(season.id.leastSignificantBits, number.toLong()),
            type = BaseItemKind.EPISODE,
            indexNumber = number,
            seasonId = season.id,
            parentIndexNumber = season.indexNumber,
            seriesId = seriesId,
            dateCreated = firstOfJanuary.plusDays(createdDay),
            userData = played?.let {
                UserItemDataDto(
                    played = it, playbackPositionTicks = resumeTicks, playCount = if (it) 1 else 0,
                    isFavorite = false, key = "fixture-$number", itemId = UUID(season.id.leastSignificantBits, number.toLong()),
                    lastPlayedDate = lastPlayedDay?.let(firstOfJanuary::plusDays),
                )
            },
        ),
    )

    private fun choose(items: List<BaseItem>, season: BaseItem = this.season) = runBlocking {
        resolveRecentSeasonStart(seriesId, season, items.size, items::get)
    }

    @Test fun newSeasonStartsAtOneWhenFinaleIsTheLatestImport() {
        val episodes = (1..10).map { episode(it) }
        assertEquals(10, episodes.maxBy { requireNotNull(it.data.dateCreated) }.indexNumber)
        assertEquals(episodes.first().id, choose(episodes)?.value?.id)
        assertEquals(episodes.first().id, choose(episodes.reversed())?.value?.id)
    }

    @Test fun randomizedImportTimestampsAndResultOrderDoNotSetPlaybackOrder() {
        val random = Random(48)
        val episodes = (1..10).map { episode(it, createdDay = random.nextLong(100)) }.shuffled(random)
        assertEquals(episode(1).id, choose(episodes)?.value?.id)
        assertEquals(episodes.indexOfFirst { it.indexNumber == 1 }, choose(episodes)?.index)
    }

    @Test fun earlierSeasonsAndForeignSeriesCannotBecomeThePlaybackTarget() {
        val otherSeasons = (1..3).map { episode(1, season(it), played = true) }
        val foreign = BaseItem(episode(1).data.copy(seriesId = UUID(81, 9)))
        assertEquals(episode(2).id, choose(otherSeasons + foreign + episode(2))?.value?.id)
    }

    @Test fun mostRecentlyPlayedResumeWinsAndTiesUseEpisodeNumber() {
        val resumed3 = episode(3, resumeTicks = 90_000_000, lastPlayedDay = 10)
        val resumed7 = episode(7, resumeTicks = 30_000_000, lastPlayedDay = 12)
        val resumed8 = episode(8, resumeTicks = 120_000_000, lastPlayedDay = 12)
        val watched9 = episode(9, played = true, resumeTicks = 10_000_000, lastPlayedDay = 20)
        val result = choose(listOf(episode(1), resumed8, resumed3, watched9, resumed7))?.value
        assertEquals(resumed7.id, result?.id)
        assertEquals(3_000L, result?.resumeMs)
    }

    @Test fun weeklyEpisodeAndEarliestUnwatchedFollowWatchedEpisodes() {
        assertEquals(episode(11).id, choose((1..10).map { episode(it, played = true) } + episode(11))?.value?.id)
        assertEquals(episode(5).id, choose((1..10).map { episode(it, played = it < 5) })?.value?.id)
    }

    @Test fun missingEarlyEpisodesUseEarliestPlayableNumber() {
        val missing = BaseItem(episode(1).data.copy(locationType = LocationType.VIRTUAL))
        val inaccessible = BaseItem(episode(2).data.copy(playAccess = PlayAccess.NONE))
        val noMedia = BaseItem(episode(3).data.copy(mediaSourceCount = 0))
        val placeholder = BaseItem(episode(1).data.copy(isPlaceHolder = true))
        assertEquals(episode(4).id, choose(listOf(missing, inaccessible, noMedia, placeholder, episode(4)))?.value?.id)
    }

    @Test fun specialsAreEligibleOnlyForTheirOwnSeason() {
        val specials = season(0)
        val special = episode(1, specials, resumeTicks = 1_000_000)
        val misplacedSpecial = BaseItem(special.data.copy(seasonId = season.id))
        assertEquals(episode(3).id, choose(listOf(special, misplacedSpecial, episode(3)))?.value?.id)
        assertNull(choose(listOf(special, misplacedSpecial)))
        assertEquals(special.id, choose(listOf(episode(3), special), specials)?.value?.id)
    }

    @Test fun completedSeasonReplaysTheEarliestRegularEpisode() {
        val watched = (3..10).map { episode(it, played = true) }
        assertEquals(watched.first().id, choose(watched.reversed())?.value?.id)
    }

    @Test fun missingUserDataPrefersKnownUnwatchedThenEarliestUnknown() {
        val unknown = listOf(episode(2, played = null), episode(1, played = null))
        assertEquals(episode(4).id, choose(unknown + episode(4))?.value?.id)
        assertEquals(episode(1).id, choose(unknown + episode(3, played = true))?.value?.id)
    }

    @Test fun selectionWaitsForMetadataOnLaterPagesAndDoesNotMutateIt() = runBlocking {
        val late = CompletableDeferred<BaseItem>()
        val earlier = episode(1)
        val resolved = async {
            resolveRecentSeasonStart(seriesId, season, 2) { if (it == 0) earlier else late.await() }
        }
        assertFalse(resolved.isCompleted)
        val resume = episode(6, resumeTicks = 18_000_000)
        late.complete(resume)
        assertEquals(resume.id, resolved.await()?.value?.id)
        assertEquals(false, earlier.data.userData?.played)
        assertEquals(18_000_000L, resume.data.userData?.playbackPositionTicks)
    }
}
