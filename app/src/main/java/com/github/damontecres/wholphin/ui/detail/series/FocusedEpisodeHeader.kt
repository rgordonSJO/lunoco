package com.github.damontecres.wholphin.ui.detail.series

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.components.EpisodeName
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.components.VideoStreamDetails
import com.github.damontecres.wholphin.ui.detail.episode.EpisodeSynopsisPreview
import com.github.damontecres.wholphin.ui.detail.episode.plainEpisodeSynopsis

@Composable
fun FocusedEpisodeHeader(
    ep: BaseItem?,
    chosenStreams: ChosenStreams?,
    overviewOnFocus: (FocusState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dto = ep?.data
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        EpisodeName(dto, modifier = Modifier.padding(start = HeaderUtils.startPadding))

        ep?.ui?.quickDetails?.let {
            QuickDetails(
                it,
                ep.timeRemainingOrRuntime,
                Modifier.padding(start = HeaderUtils.startPadding),
            )
        }

        if (dto != null) {
            VideoStreamDetails(
                chosenStreams = chosenStreams,
                numberOfVersions = dto.mediaSourceCount ?: 0,
                modifier = Modifier.padding(start = HeaderUtils.startPadding),
            )
        }
        EpisodeSynopsisPreview(
            title = ep?.name.orEmpty(),
            synopsis = remember(dto?.overview) { plainEpisodeSynopsis(dto?.overview) },
            maxLines = 3,
            textWidth = .74f,
            modifier = Modifier.padding(start = HeaderUtils.startPadding),
            readMoreModifier = Modifier.onFocusChanged(overviewOnFocus),
            reserveLines = true,
        )
    }
}
