package com.abujawad.salon;

import org.json.JSONObject;

/** Turns the service's JSON into a Profile. Kept apart from Profile so the pure classes stay free of
 *  Android and can be tested on a desktop JVM, while this part is tested on the JVM too. */
public final class Reading {

    private Reading() {}

    /** Returns null when the reading carries no usable face. */
    public static Profile parse(String body) {
        try {
            JSONObject whole = new JSONObject(body);
            JSONObject f = whole.optJSONObject("face");
            if (f == null) return null;
            Profile p = new Profile();
            p.face = Profile.normalizeFace(f.optString("face_shape", ""));
            p.hair = Profile.normalizeHair(f.optString("hair_texture", ""));
            p.volume = Profile.normalizeVolume(f.optString("hair_volume", ""));
            p.hairLength = f.optString("hair_length", "").trim().toLowerCase();
            p.hairline = Profile.normalizeHairline(f.optString("hairline", ""));
            p.beard = Profile.normalizeBeard(f.optString("beard", ""));
            p.age = f.optString("age_band", "").trim().toLowerCase();
            p.notes = f.optString("notes", "").trim();
            if (p.hairLength.equals("unknown")) p.hairLength = "";
            return p.hasFace() ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** The Arabic line to say when there is no face in the picture. */
    public static String noFaceReason(String body) {
        try {
            JSONObject whole = new JSONObject(body);
            JSONObject f = whole.optJSONObject("face");
            if (f != null) {
                String notes = f.optString("notes", "").trim();
                if (notes.length() > 0) return "لم أجد وجهاً واضحاً في الصورة. " + notes;
            }
        } catch (Exception ignored) {
        }
        return "لم أجد وجهاً واضحاً في الصورة. جرّب صورة من الأمام وفي ضوء أفضل.";
    }
}
