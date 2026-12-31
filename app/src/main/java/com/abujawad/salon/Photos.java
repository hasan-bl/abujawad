package com.abujawad.salon;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** The photograph library: real photographs of men, each tagged with the face shape, hair type and
 *  view it shows, so the customer sees the cut on a man built like him. Source and licence for
 *  every photo are recorded in assets/photos/manifest.json and in LICENSES.md. */
public final class Photos {

    /** One chosen photo, with what it actually shows, so the app can say it honestly. */
    public static final class Pick {
        public final Bitmap bmp;
        public final String face;
        public final String hair;
        public final String view;

        Pick(Bitmap bmp, String face, String hair, String view) {
            this.bmp = bmp;
            this.face = face;
            this.hair = hair;
            this.view = view;
        }

        /** A sentence that never pretends the photo is of this customer. */
        public String caption(String cutName, Profile p) {
            StringBuilder sb = new StringBuilder();
            sb.append("الصورة لرجل ");
            if (face != null && face.length() > 0) sb.append("بوجه ").append(Profile.faceAr(face)).append(" ");
            if (hair != null && hair.length() > 0) sb.append("وشعر ").append(Profile.hairAr(hair)).append(" ");
            sb.append("بقصّة ").append(cutName).append("، وليست صورة الزبون. ");
            boolean faceSame = p != null && p.face != null && p.face.length() > 0 && p.face.equals(face);
            boolean hairSame = p != null && p.hair != null && p.hair.length() > 0 && p.hair.equals(hair);
            if (faceSame && hairSame) {
                sb.append("وهو بنفس شكل وجه الزبون ونفس نوع شعره.");
            } else if (faceSame) {
                sb.append("ووجهه بنفس شكل وجه الزبون.");
            } else if (hairSame) {
                sb.append("وشعره بنفس نوع شعر الزبون.");
            } else {
                sb.append("وهذه أقرب صورة متوفرة.");
            }
            if ("profile".equals(view)) sb.append(" والصورة جانبية تُظهر القصّة من الجنب.");
            if ("back".equals(view)) sb.append(" والصورة من الخلف تُظهر القصّة من ورا.");
            return sb.toString();
        }
    }

    private static JSONArray cache;

    private Photos() {}

    private static JSONArray manifest(Context ctx) {
        if (cache != null) return cache;
        try {
            AssetManager am = ctx.getAssets();
            InputStream in = am.open("photos/manifest.json");
            byte[] buf = new byte[Math.max(in.available(), 1)];
            int read = in.read(buf);
            in.close();
            String text = new String(buf, 0, Math.max(read, 0), "UTF-8");
            cache = new JSONObject(text).optJSONArray("photos");
        } catch (Exception e) {
            cache = new JSONArray();
        }
        return cache;
    }

    /** Best photo for this cut: same face shape first, then same hair type, then a front view. */
    public static Pick forCut(Context ctx, String cutId, Profile p) {
        JSONArray all = manifest(ctx);
        JSONObject best = null;
        int bestScore = -1;
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            if (!cutId.equals(o.optString("cut", ""))) continue;
            int s = 0;
            String face = o.optString("face", "");
            String hair = o.optString("hair", "");
            if (p != null && p.face != null && p.face.length() > 0 && p.face.equals(face)) s += 3;
            if (p != null && p.hair != null && p.hair.length() > 0 && p.hair.equals(hair)) s += 2;
            if ("front".equals(o.optString("view", ""))) s += 1;
            if (s > bestScore) {
                bestScore = s;
                best = o;
            }
        }
        if (best == null) return null;
        try {
            InputStream in = ctx.getAssets().open("photos/" + best.optString("file", ""));
            Bitmap bmp = BitmapFactory.decodeStream(in);
            in.close();
            if (bmp == null) return null;
            return new Pick(bmp, best.optString("face", ""), best.optString("hair", ""), best.optString("view", ""));
        } catch (Exception e) {
            return null;
        }
    }

    /** Every cut that has at least one photograph, for the harness and for the "no photo" line. */
    public static List<String> cutsWithPhotos(Context ctx) {
        JSONArray all = manifest(ctx);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            String cut = o.optString("cut", "");
            if (cut.length() > 0 && !out.contains(cut)) out.add(cut);
        }
        return out;
    }
}
