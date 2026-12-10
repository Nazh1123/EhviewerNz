/*
 * Copyright 2026 Hippo Seven
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.hippo.ehviewer.ui.scene.gallery.detail;

/**
 * Overscroll state of the pull past the detail bottom: finger travel is damped into a
 * visible offset, and the pull is armed once that offset reaches the release threshold.
 */
final class GalleryDetailPullToPreview {

    /** Slope of the damping curve at rest: the first pixels follow the finger at this rate. */
    static final float INITIAL_RESISTANCE = 0.8f;

    private final float mBaseThreshold;
    private final float mBaseMaxOffset;
    private final float mHysteresis;

    private float mScale = 1f;
    /** Undamped finger travel past the bottom. */
    private float mDistance;
    private boolean mArmed;

    GalleryDetailPullToPreview(float threshold, float maxOffset, float hysteresis) {
        if (threshold <= 0f || maxOffset <= threshold || hysteresis < 0f) {
            throw new IllegalArgumentException();
        }
        mBaseThreshold = threshold;
        mBaseMaxOffset = maxOffset;
        mHysteresis = hysteresis;
    }

    /** Scales the threshold and the maximum offset together, keeping the curve's shape. */
    void setScale(float scale) {
        if (scale <= 0f) throw new IllegalArgumentException();
        float offset = offset();
        mScale = scale;
        // Keep the visible offset steady; only the remaining travel changes.
        mDistance = distanceFor(Math.min(offset, maxOffset() * 0.99f));
    }

    float threshold() {
        return mBaseThreshold * mScale;
    }

    float maxOffset() {
        return mBaseMaxOffset * mScale;
    }

    /**
     * Applies finger travel: positive pulls further past the bottom, negative gives the pull
     * back. Returns the travel taken; a negative delta is taken only while a pull remains.
     */
    float pull(float delta) {
        float before = mDistance;
        mDistance = Math.max(0f, mDistance + delta);
        updateArmed(true);
        return mDistance - before;
    }

    float offset() {
        return offsetFor(mDistance);
    }

    /** Visible progress toward the threshold, from 0 to 1. */
    float progress() {
        return Math.min(1f, offset() / threshold());
    }

    boolean isArmed() {
        return mArmed;
    }

    boolean isPulled() {
        return mDistance > 0f;
    }

    /** Ends the gesture, returning whether it was armed; the offset stays for the bounce back. */
    boolean release() {
        boolean armed = mArmed;
        mArmed = false;
        return armed;
    }

    /** Moves the offset during the bounce back; it never arms the pull. */
    void setOffset(float offset) {
        mDistance = distanceFor(Math.max(0f, Math.min(offset, maxOffset() * 0.99f)));
        updateArmed(false);
    }

    void reset() {
        mDistance = 0f;
        mArmed = false;
    }

    private void updateArmed(boolean canArm) {
        float offset = offset();
        if (mArmed) {
            if (offset < threshold() - mHysteresis) mArmed = false;
        } else if (canArm && offset >= threshold()) {
            mArmed = true;
        }
    }

    /** Rubber band curve: follows the finger at first and approaches the maximum offset. */
    private float offsetFor(float distance) {
        if (distance <= 0f) return 0f;
        float max = maxOffset();
        return max * (1f - 1f / (INITIAL_RESISTANCE * distance / max + 1f));
    }

    private float distanceFor(float offset) {
        if (offset <= 0f) return 0f;
        float max = maxOffset();
        return max / INITIAL_RESISTANCE * (1f / (1f - offset / max) - 1f);
    }
}
