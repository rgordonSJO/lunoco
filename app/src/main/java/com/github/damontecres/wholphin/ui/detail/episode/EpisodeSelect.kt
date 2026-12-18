package com.github.damontecres.wholphin.ui.detail.episode

import android.view.KeyEvent
import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.github.damontecres.wholphin.R

/**
 * One action per remote press. Open the menu on release so the held key
 * cannot activate the first menu item.
 */
@Composable
internal fun Modifier.episodeSelect(onPlay: () -> Unit, onOptions: () -> Unit): Modifier {
    val input = remember { EpisodeSelectPress() }
    val play = rememberUpdatedState(onPlay)
    val options = rememberUpdatedState(onOptions)
    val label = stringResource(R.string.episode_options)
    return onFocusChanged { if (!it.hasFocus) input.cancel() }
        .onPreviewKeyEvent { event ->
            val key = event.nativeKeyEvent
            val activation = input.onKey(key)
            when (activation) {
                EpisodeSelectAction.PLAY -> play.value()
                EpisodeSelectAction.OPTIONS -> options.value()
                EpisodeSelectAction.CONSUMED, null -> Unit
            }
            activation != null
        }.semantics {
            customActions = listOf(CustomAccessibilityAction(label) {
                options.value()
                true
            })
        }
}

internal enum class EpisodeSelectAction { PLAY, OPTIONS, CONSUMED }

internal class EpisodeSelectPress {
    private var pressedKey: Int? = null
    private var held = false

    fun cancel() {
        pressedKey = null
        held = false
    }

    fun onKey(event: KeyEvent): EpisodeSelectAction? {
        val code = event.keyCode
        when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_MENU,
            -> Unit
            else -> return null
        }
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    pressedKey = code
                    held = false
                }
                if (pressedKey == code && (event.repeatCount > 0 || event.isLongPress)) held = true
                EpisodeSelectAction.CONSUMED
            }
            KeyEvent.ACTION_UP -> {
                val match = pressedKey == code && !event.isCanceled
                val longPress = held || event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
                cancel()
                when {
                    !match -> EpisodeSelectAction.CONSUMED
                    code == KeyEvent.KEYCODE_MENU || longPress -> EpisodeSelectAction.OPTIONS
                    else -> EpisodeSelectAction.PLAY
                }
            }
            else -> null
        }
    }
}
