package com.hippo.ehviewer.ui.scene.watchlater;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WatchLaterProgressTest {

    @Test
    public void countsLikeTheDownloadList() {
        assertEquals("1/20", WatchLaterProgress.of(0, 20).text());
        assertEquals("20/20", WatchLaterProgress.of(19, 20).text());
        // A stale start page past the end is clamped to the last page.
        assertEquals("20/20", WatchLaterProgress.of(40, 20).text());
        assertNull(WatchLaterProgress.of(5, 0));
    }

    @Test
    public void mostlyReadFromNinetyFivePercent() {
        assertTrue(WatchLaterProgress.of(18, 20).isMostlyRead()); // 19/20 = 95%
        assertFalse(WatchLaterProgress.of(17, 20).isMostlyRead()); // 18/20 = 90%
        assertTrue(WatchLaterProgress.of(94, 100).isMostlyRead());
        assertFalse(WatchLaterProgress.of(93, 100).isMostlyRead());
        assertTrue(WatchLaterProgress.of(0, 1).isMostlyRead());
        assertFalse(WatchLaterProgress.of(0, 2).isMostlyRead());
    }

    @Test
    public void highlightLevelsAtHalfThreeQuartersAndMostlyRead() {
        assertEquals(WatchLaterProgress.LEVEL_NONE, WatchLaterProgress.of(48, 100).level()); // 49%
        assertEquals(WatchLaterProgress.LEVEL_HALF, WatchLaterProgress.of(49, 100).level()); // 50%
        assertEquals(WatchLaterProgress.LEVEL_HALF, WatchLaterProgress.of(73, 100).level()); // 74%
        assertEquals(WatchLaterProgress.LEVEL_THREE_QUARTERS, WatchLaterProgress.of(74, 100).level());
        assertEquals(WatchLaterProgress.LEVEL_THREE_QUARTERS, WatchLaterProgress.of(93, 100).level());
        assertEquals(WatchLaterProgress.LEVEL_MOSTLY_READ, WatchLaterProgress.of(94, 100).level());
        assertEquals(WatchLaterProgress.LEVEL_NONE, new WatchLaterProgress(0, 0).level());
    }
}
