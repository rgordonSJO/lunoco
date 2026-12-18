// Modified by Lunoco contributors. Phase 38C changes incorporated into this release source on 2026-11-22.
package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp

// Scoped to Home; detail/library/player surfaces retain their existing presentation.
val LocalJellyLuHomeCards = staticCompositionLocalOf { false }
// Compatibility name retained: this points to Home in the compact top navigation.
val LocalJellyLuRailFocus = staticCompositionLocalOf<FocusRequester?> { null }
// Read only when completing a deferred Home focus transition, never on poster focus.
internal val LocalJellyLuNavigationHasFocus = staticCompositionLocalOf<() -> Boolean> { { false } }

// Nonzero only in the shared Home overlay shell. Standalone/non-Home callers retain geometry.
internal val LocalHomeNavigationInset = staticCompositionLocalOf { 0.dp }

/** Keep normal browsing stable and give the opening shelf a dedicated reading position. */
internal class JellyLuHomeBringIntoViewSpec(
    private val inset: Float,
    private val topInset: Float = inset,
    private val presentingShelf: () -> Boolean = { false },
) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        when {
            size > containerSize - topInset - inset -> offset - topInset
            // A shelf entering from the hero has a consistent reading line. The
            // header and focus stroke fit above it even with a pinned navigation row.
            presentingShelf() -> offset - minOf(topInset + inset, containerSize - size - inset)
            offset < topInset -> offset - topInset
            offset + size > containerSize - inset -> offset + size - containerSize + inset
            else -> 0f
        }
}
