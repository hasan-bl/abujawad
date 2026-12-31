package com.abujawad.salon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Walks the results and detail screens on a JVM: three cuts at first, three more on request,
 *  a photograph on the detail screen, and the Arabic reason naming the customer's own face shape. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class FlowTest {

    private static void collect(View v, StringBuilder sb) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) sb.append(t).append('\n');
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    private static String text(Activity a) {
        StringBuilder sb = new StringBuilder();
        collect(a.getWindow().getDecorView(), sb);
        return sb.toString();
    }

    private static int countButtons(View v, String label) {
        int n = 0;
        if (v instanceof Button) {
            CharSequence t = ((Button) v).getText();
            if (t != null && t.toString().contains(label)) n++;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countButtons(g.getChildAt(i), label);
        }
        return n;
    }

    private static Button find(View v, String label) {
        if (v instanceof Button) {
            CharSequence t = ((Button) v).getText();
            if (t != null && t.toString().contains(label)) return (Button) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                Button b = find(g.getChildAt(i), label);
                if (b != null) return b;
            }
        }
        return null;
    }

    private static boolean hasImage(View v) {
        if (v instanceof ImageView && ((ImageView) v).getDrawable() != null) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasImage(g.getChildAt(i))) return true;
        }
        return false;
    }

    @Test
    public void resultsShowThreeCutsThenThreeMore() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.showResultsForTest("round", "straight", "thick", "normal");
        String first = text(a);
        assertTrue("the reading is spoken on screen", first.contains("شكل الوجه: دائري"));
        assertTrue("a round face is named", first.contains("دائري"));
        assertEquals("three cuts at first", 3, countButtons(a.getWindow().getDecorView(), "اسمع الشرح كاملاً"));

        Button more = find(a.getWindow().getDecorView(), "زيدني قصصاً");
        assertNotNull("the more button is there", more);
        more.performClick();
        assertEquals("three more cuts after one tap", 6, countButtons(a.getWindow().getDecorView(), "اسمع الشرح كاملاً"));

        for (int i = 0; i < 4; i++) {
            Button again = find(a.getWindow().getDecorView(), "زيدني قصصاً");
            if (again != null) again.performClick();
        }
        int all = countButtons(a.getWindow().getDecorView(), "اسمع الشرح كاملاً");
        assertTrue("paging never repeats: at most sixteen cuts", all <= 16);
        assertTrue("paging keeps adding", all >= 15);
    }

    @Test
    public void detailScreenHasAPhotoAndTheReasonAndTheBarberLine() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.showResultsForTest("round", "curly", "thick", "normal");
        Button open = find(a.getWindow().getDecorView(), "اسمع الشرح كاملاً");
        assertNotNull(open);
        open.performClick();
        String t = text(a);
        assertTrue("the reason is on the detail screen", t.contains("لماذا تناسبه"));
        assertTrue("the barber instruction is there", t.contains("قل للحلاق"));
        assertTrue("the care line is there", t.contains("العناية"));
        assertTrue("a photograph is shown", hasImage(a.getWindow().getDecorView()));
        assertTrue("the photo is honestly captioned", t.contains("وليست صورة الزبون"));
    }

    @Test
    public void everyCutHasAPhotograph() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        java.util.List<String> withPhotos = Photos.cutsWithPhotos(a);
        for (Cut c : CutLibrary.all()) {
            assertTrue("photo for cut " + c.id, withPhotos.contains(c.id));
        }
        Profile p = new Profile();
        p.face = "round";
        p.hair = "curly";
        for (Cut c : CutLibrary.all()) {
            Photos.Pick pick = Photos.forCut(a, c.id, p);
            assertNotNull("pick for " + c.id, pick);
            assertNotNull("bitmap for " + c.id, pick.bmp);
            assertTrue("caption for " + c.id, pick.caption(c.name, p).contains("بقصة " + c.name));
        }
    }
}
