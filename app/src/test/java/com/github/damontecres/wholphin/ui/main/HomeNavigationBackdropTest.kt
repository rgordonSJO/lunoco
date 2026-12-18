package com.github.damontecres.wholphin.ui.main

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.github.damontecres.wholphin.ui.nav.navigationFrostRegion
import org.junit.Assert.*
import org.junit.Test

class HomeNavigationBackdropTest {
    @Test fun a4kHomeUsesOneBoundedNavigationStrip() {
        val region = requireNotNull(navigationFrostRegion(Offset.Zero, IntSize(3840, 2160),
            Offset.Zero, Size(3840f, 224f), 192f))
        assertEquals(1024, region.sampleSize.width)
        assertTrue(region.sampleSize.height <= 160)
        assertEquals(0f, region.outputTop, 0f)
        assertEquals(0f, region.sourceOffset.x, 0f)
        assertEquals(0f, region.sourceOffset.y, 0f)
    }

    @Test fun offscreenLaneHasNoUsableSource() {
        assertNull(navigationFrostRegion(Offset.Zero, IntSize(1920, 1080),
            Offset(0f, 1080f), Size(1920f, 112f), 96f))
    }
}
