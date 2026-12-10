package com.hippo.ehviewer.gallery;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.os.SystemClock;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, manifest = Config.NONE)
public class ReaderVisitsTest {
    @Test
    public void onlyAReaderOpenedAfterTheListOpenedTheGalleryCounts() {
        ReaderVisits.opened(1);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        long listOpenedAt = SystemClock.elapsedRealtime();
        // Read before the list opened it.
        assertFalse(ReaderVisits.openedSince(1, listOpenedAt));
        ReaderVisits.opened(2);
        assertTrue(ReaderVisits.openedSince(2, listOpenedAt));
        // Another gallery was read last.
        assertFalse(ReaderVisits.openedSince(1, listOpenedAt));
        assertFalse(ReaderVisits.openedSince(0, listOpenedAt));
    }
}
