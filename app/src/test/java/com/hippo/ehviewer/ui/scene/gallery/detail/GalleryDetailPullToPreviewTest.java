package com.hippo.ehviewer.ui.scene.gallery.detail;

import org.junit.Test;

import static org.junit.Assert.*;

public class GalleryDetailPullToPreviewTest {

    private final GalleryDetailPullToPreview pull = new GalleryDetailPullToPreview(72f, 160f, 8f);

    @Test public void offsetFollowsFingerWithIncreasingResistance() {
        pull.pull(10f);
        float first = pull.offset();
        assertEquals(10f * GalleryDetailPullToPreview.INITIAL_RESISTANCE, first, 0.5f);
        pull.pull(10f);
        float second = pull.offset() - first;
        assertTrue(second > 0f && second < first);
        pull.pull(100_000f);
        assertTrue(pull.offset() < pull.maxOffset());
    }

    @Test public void armsAtThresholdAndDisarmsOnlyPastHysteresis() {
        pullToOffset(71f);
        assertFalse(pull.isArmed());
        pullToOffset(72.5f);
        assertTrue(pull.isArmed());
        assertEquals(1f, pull.progress(), 0f);
        pullToOffset(66f);
        assertTrue(pull.isArmed());
        pullToOffset(63f);
        assertFalse(pull.isArmed());
    }

    @Test public void givingBackTravelStopsAtZero() {
        pull.pull(30f);
        assertEquals(-30f, pull.pull(-50f), 0.001f);
        assertFalse(pull.isPulled());
        assertEquals(0f, pull.pull(-5f), 0f);
        assertEquals(0f, pull.offset(), 0f);
    }

    @Test public void releaseReportsArmedOnceAndKeepsOffsetForBounce() {
        pullToOffset(90f);
        float offset = pull.offset();
        assertTrue(pull.release());
        assertFalse(pull.release());
        assertEquals(offset, pull.offset(), 0.001f);
    }

    @Test public void bounceBackNeverArms() {
        pull.setOffset(100f);
        assertEquals(100f, pull.offset(), 0.01f);
        assertFalse(pull.isArmed());
        pull.setOffset(0f);
        assertFalse(pull.isPulled());
    }

    @Test public void scaleRaisesThresholdWithoutJumpingTheOffset() {
        pull.setScale(1.5f);
        assertEquals(108f, pull.threshold(), 0.001f);
        assertEquals(240f, pull.maxOffset(), 0.001f);
        pullToOffset(100f);
        assertFalse(pull.isArmed());
        pull.setScale(1f);
        assertEquals(100f, pull.offset(), 0.01f);
    }

    @Test public void scaledPullNeedsProportionallyMoreTravel() {
        float normal = travelToArm();
        pull.reset();
        pull.setScale(1.5f);
        assertEquals(normal * 1.5f, travelToArm(), 2f);
    }

    private float travelToArm() {
        float travel = 0f;
        while (!pull.isArmed()) travel += pull.pull(1f);
        return travel;
    }

    private void pullToOffset(float offset) {
        while (pull.offset() < offset) pull.pull(0.25f);
        while (pull.offset() > offset) pull.pull(-0.25f);
    }
}
