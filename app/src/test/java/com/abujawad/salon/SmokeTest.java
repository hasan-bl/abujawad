package com.abujawad.salon;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** Starts the real activity on a JVM and walks the screens that do not need a camera or a network.
 *  This is what catches a crash at launch, a missing button or a screen that never comes up. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SmokeTest {

    private static String allText(View v) {
        StringBuilder sb = new StringBuilder();
        collect(v, sb);
        return sb.toString();
    }

    private static void collect(View v, StringBuilder sb) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) sb.append(t).append('\n');
            CharSequence d = v.getContentDescription();
            if (d != null) sb.append(d).append('\n');
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    private static Button buttonWith(View root, String label) {
        return find(root, label);
    }

    private static Button find(View v, String label) {
        if (v instanceof Button) {
            CharSequence t = ((Button) v).getText();
            CharSequence d = v.getContentDescription();
            if ((t != null && t.toString().contains(label)) || (d != null && d.toString().contains(label))) {
                return (Button) v;
            }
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

    private static View content(Activity a) {
        return a.getWindow().getDecorView();
    }

    @Test
    public void homeScreenComesUpWithItsButtons() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        View root = content(a);
        String text = allText(root);
        assertTrue("home has the photo button", text.contains("صوّر الزبون"));
        assertTrue("home has the gallery button", text.contains("اختر صورة من الجهاز"));
        assertTrue("home has settings", text.contains("الإعدادات"));
        assertTrue("home names the app", text.contains("المعلم أبو جواد"));
    }

    @Test
    public void settingsAndKeyGuideAndTryOnScreensWork() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        View root = content(a);

        Button settings = buttonWith(root, "الإعدادات");
        assertNotNull("settings button exists", settings);
        settings.performClick();
        String settingsText = allText(content(a));
        assertTrue("settings mentions the own key", settingsText.contains("مفتاحك الخاص"));
        assertTrue("settings says the key stays on the device", settingsText.contains("يبقى على هذا الجهاز"));
        assertTrue("settings has speech speed", settingsText.contains("سرعة الكلام"));

        Button guide = buttonWith(content(a), "كيف أحصل على مفتاح");
        assertNotNull("key guide button exists", guide);
        guide.performClick();
        String guideText = allText(content(a));
        assertTrue("guide names AI Studio", guideText.contains("aistudio.google.com"));
        assertTrue("guide warns about billing", guideText.contains("الفاتورة"));
        assertTrue("guide says the key stays local", guideText.contains("لا نرسله"));

        Button back = buttonWith(content(a), "رجوع");
        assertNotNull("back button exists", back);
        back.performClick();
        assertTrue("back returns to settings", allText(content(a)).contains("مفتاحك الخاص"));

        Button back2 = buttonWith(content(a), "رجوع");
        back2.performClick();
        assertTrue("back returns home", allText(content(a)).contains("صوّر الزبون"));
    }

    @Test
    public void tryOnGateExplainsItselfWithNoKey() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        // Reach the gate the way a user does: results screen needs an analysis, so call the gate
        // through the public path used by the results screen button.
        a.showTryOnGateForTest();
        String text = allText(content(a));
        assertTrue("gate names the feature", text.contains("تجريب القصة على وجه الزبون"));
        assertTrue("gate says a key is needed", text.contains("مفتاحاً خاصاً بمحلك"));
        assertTrue("gate states the cost", text.contains("أربعة سنتات"));
        assertTrue("gate says the key stays on the device", text.contains("لا يُرسل إلى خدمتنا"));
        assertTrue("gate offers the guide", text.contains("كيف أحصل على مفتاح"));
    }
}
