package com.abujawad.salon;

import android.content.Context;
import android.content.SharedPreferences;

/** Everything this app remembers on the device. The optional Gemini key never leaves the phone. */
public final class Prefs {
    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getSharedPreferences("abujawad", Context.MODE_PRIVATE);
    }

    public String token() { return sp.getString("token", ""); }
    public void setToken(String v) { sp.edit().putString("token", v).apply(); }
    public String deviceId() { return sp.getString("deviceId", ""); }

    public void setDevice(String id, String token) {
        sp.edit().putString("deviceId", id).putString("token", token).apply();
    }

    /** The shop's own Google AI Studio key. Used only for try-on, only from this device. */
    public String ownKey() { return sp.getString("ownKey", ""); }
    public void setOwnKey(String v) { sp.edit().putString("ownKey", v.trim()).apply(); }
    public boolean hasOwnKey() { return ownKey().length() > 20; }

    public int speechRate() { return sp.getInt("speechRate", 100); }
    public void setSpeechRate(int v) { sp.edit().putInt("speechRate", v).apply(); }

    public boolean autoSpeak() { return sp.getBoolean("autoSpeak", false); }
    public void setAutoSpeak(boolean v) { sp.edit().putBoolean("autoSpeak", v).apply(); }
}
