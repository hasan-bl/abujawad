package com.abujawad.salon;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** The app's own voice. It speaks the content only (what the face reading says and what each cut
 *  means). Buttons and navigation are left to the screen reader. */
public final class Speech {

    private TextToSpeech tts;
    private boolean ready;
    private int rate = 100;

    public Speech(Context ctx) {
        tts = new TextToSpeech(ctx.getApplicationContext(), new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status != TextToSpeech.SUCCESS || tts == null) return;
                int res = tts.setLanguage(new Locale("ar"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                tts.setSpeechRate(rate / 100f);
                ready = true;
            }
        });
    }

    public void setRate(int percent) {
        rate = percent;
        if (tts != null) tts.setSpeechRate(percent / 100f);
    }

    public void speak(String text) {
        if (text == null || text.trim().length() == 0) return;
        if (!ready || tts == null) return;
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "abujawad");
    }

    public void stop() {
        if (tts != null) tts.stop();
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
    }
}
