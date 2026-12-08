package com.hippo.ehviewer.widget;

import static org.junit.Assert.assertEquals;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.View.MeasureSpec;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import androidx.appcompat.view.ContextThemeWrapper;
import com.hippo.ehviewer.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34, qualifiers = "mdpi")
public class DrawerOutlineTest {

    private static final int OUTLINE = 0xff262626;

    @Test public void blackThemeOutlinesOnlyTheEdgeFacingTheContent() {
        Context black = theme(R.style.AppTheme_Main_Black);

        int[] right = render(new EhDrawerView(black));
        assertEquals(OUTLINE, right[0]);
        assertEquals(Color.BLACK, right[1]);
        assertEquals(Color.BLACK, right[2]);

        int[] left = render(new EhNavigationView(black));
        assertEquals(Color.BLACK, left[0]);
        assertEquals(Color.BLACK, left[1]);
        assertEquals(OUTLINE, left[2]);
    }

    @Test public void fullWidthRightDrawerHasNoOutline() {
        EhDrawerView drawer = new EhDrawerView(theme(R.style.AppTheme_Main_Black));
        drawer.setFullWidth(true);
        assertEquals(Color.BLACK, render(drawer)[0]);
    }

    @Test public void otherThemesDrawNoOutline() {
        for (int theme : new int[]{R.style.AppTheme_Main, R.style.AppTheme_Main_Dark}) {
            Context context = theme(theme);
            for (View drawer : new View[]{new EhDrawerView(context), new EhNavigationView(context)}) {
                int[] pixels = render(drawer);
                assertEquals(Color.BLACK, pixels[0]);
                assertEquals(Color.BLACK, pixels[2]);
            }
        }
    }

    @Test public void pulledPageOutlinesOnlyItsLeftEdge() {
        DrawerOutline outline = DrawerOutline.from(theme(R.style.AppTheme_Main_Black));
        org.junit.Assert.assertNotNull(outline);
        View page = new View(theme(R.style.AppTheme_Main_Black));
        page.setForeground(outline.newLeftEdgeDrawable());
        int[] pixels = render(page);
        assertEquals(OUTLINE, pixels[0]);
        assertEquals(Color.BLACK, pixels[1]);
        assertEquals(Color.BLACK, pixels[2]);
    }

    private static Context theme(int theme) {
        return new ContextThemeWrapper(RuntimeEnvironment.getApplication(), theme);
    }

    /** Lays the drawer out over a black background; returns its left, middle and right pixels. */
    private static int[] render(View drawer) {
        drawer.setBackgroundColor(Color.BLACK);
        if (drawer instanceof LinearLayout layout) {
            layout.addView(new View(drawer.getContext()), new LinearLayout.LayoutParams(1, 1));
        }
        FrameLayout parent = new FrameLayout(drawer.getContext());
        parent.addView(drawer, new FrameLayout.LayoutParams(100, 50));
        // A full width drawer reads the parent's measured width, so measure a second time.
        for (int i = 0; i < 2; i++) {
            parent.measure(MeasureSpec.makeMeasureSpec(100, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(50, MeasureSpec.EXACTLY));
        }
        parent.layout(0, 0, 100, 50);
        Bitmap bitmap = Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888);
        try {
            drawer.draw(new Canvas(bitmap));
            int y = 40;
            return new int[]{bitmap.getPixel(0, y), bitmap.getPixel(50, y), bitmap.getPixel(99, y)};
        } finally {
            bitmap.recycle();
        }
    }
}
