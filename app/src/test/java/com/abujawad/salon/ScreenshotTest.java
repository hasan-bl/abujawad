package com.abujawad.salon;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/** Draws the real screens to real pixels at phone size, so they can be looked at before the app
 *  reaches a barber who has no screen reader to fall back on. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, qualifiers = "w411dp-h891dp-xxhdpi")
public class ScreenshotTest {

    private static final int W = 1080;
    private static final int H = 2280;

    private static void shoot(Activity a, String name) throws Exception {
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(0xFF121212);
        v.draw(canvas);
        File dir = new File("/tmp/shots");
        dir.mkdirs();
        File out = new File(dir, name + ".png");
        FileOutputStream fos = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        assertTrue("wrote " + out, out.length() > 5000);
        System.out.println("SHOT " + out.getAbsolutePath() + " " + out.length() + " bytes");
    }

    private static android.widget.ScrollView findScroll(View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView s = findScroll(g.getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }

    @Test
    public void everyScreenAsPixels() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();

        shoot(a, "1-home");
        a.showBusyForTest();
        shoot(a, "2-reading");
        a.showResultsForTest("round", "straight", "thick", "normal");
        shoot(a, "3-results");
        // the same screen scrolled to its end, so the «زيدني قصّات» button is visible too
        android.view.View rootView = a.getWindow().getDecorView();
        android.widget.ScrollView sv = findScroll(rootView);
        if (sv != null) {
            sv.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
            sv.layout(0, 0, W, H);
            sv.scrollTo(0, sv.getChildAt(0).getHeight());
        }
        shoot(a, "3b-results-end");
        a.openCutForTest(0);
        shoot(a, "4-cut-detail");
        a.showSettingsForTest();
        shoot(a, "5-settings");
        a.showTryOnGateForTest();
        shoot(a, "6-try-on-explanation");
        a.showKeyGuideForTest();
        shoot(a, "7-key-guide");
        a.showFailureForTest("لم أجد وجهاً واضحاً في الصورة. جرّب صورة من الأمام وفي ضوء أفضل.");
        shoot(a, "8-error-no-face");
        a.showFailureForTest("تعذّر الاتصال بالخدمة. تأكد من الإنترنت وجرّب مرة ثانية.");
        shoot(a, "9-error-no-connection");
    }
}
