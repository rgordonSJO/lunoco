package com.github.damontecres.wholphin.ui.detail.series

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.theme.GlassAction
import com.github.damontecres.wholphin.R

@Composable
internal fun FocusedEpisodeFooter(
    onOptions: () -> Unit,
    modifier: Modifier = Modifier,
    buttonOnFocusChanged: (FocusState) -> Unit = {},
) {
    GlassAction(
        label = stringResource(R.string.episode_options),
        onClick = onOptions,
        modifier = modifier.padding(start = 16.dp).onFocusChanged(buttonOnFocusChanged),
    )
}
