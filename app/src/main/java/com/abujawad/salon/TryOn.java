package com.abujawad.salon;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** Try-on with the shop's own key, called straight from the phone to Google. Our server is never
 *  in this path and never sees the key. */
public final class TryOn {

    private static final String[] MODELS = {"gemini-3.1-flash-image", "gemini-2.5-flash-image"};
    private static final Map<String, String> PROMPTS = new HashMap<>();

    static {
        PROMPTS.put("fade_low", "a low fade: the back and sides cut very short with a smooth gradient starting just above the ears, blended up into about two centimetres of length on top");
        PROMPTS.put("fade_mid", "a mid fade: the back and sides cut short with the gradient starting at temple height, blended into a slightly longer textured top brushed up and forward");
        PROMPTS.put("fade_high", "a high fade: the back and sides cut very short with the gradient starting high on the head, a crisp line, with a short textured top");
        PROMPTS.put("skin_fade", "a skin fade: the sides taken down to the skin at the bottom and blended upward into a short top, very clean edges");
        PROMPTS.put("crew", "a short crew cut: even short hair all over, slightly longer at the front, combed forward, no parting");
        PROMPTS.put("buzz", "a single-length buzz cut, very short all over, following the shape of the head");
        PROMPTS.put("french_crop", "a French crop: short tapered sides with a short straight fringe brushed forward across the forehead");
        PROMPTS.put("side_part", "a classic side part: neatly combed, a clean parting on one side, about four centimetres on top, tapered sides");
        PROMPTS.put("pompadour", "a pompadour: the front lifted up and back in a smooth wave, short tapered sides, a light gloss");
        PROMPTS.put("quiff", "a textured quiff: the front lifted up and slightly back, the sides shorter, a soft matte texture");
        PROMPTS.put("slick_back", "slicked back hair: combed straight back from the forehead with a light shine, short at the sides");
        PROMPTS.put("textured_top", "a textured crop on top with short faded sides: choppy layered lengths on top for movement");
        PROMPTS.put("curly_top", "natural curls kept on top with the sides cut short: the curl pattern visible and shaped, not flattened");
        PROMPTS.put("wavy_medium", "medium-length wavy hair, about six centimetres, swept to one side with the sides tucked, natural waves");
        PROMPTS.put("undercut", "an undercut: the sides and back clipped very short with a hard disconnection from a longer top swept to one side");
        PROMPTS.put("cover_line", "hair kept long enough to cover a receding hairline: a soft forward fringe with the sides short, the hairline hidden");
    }

    private static final String HEAD =
            "Edit this photograph of a man. Keep his face exactly as it is: the same eyes, nose, mouth, jawline, "
                    + "skin, facial hair, expression, head angle, background, framing and lighting. Change only the hair "
                    + "on his head. The new hairstyle is ";
    private static final String TAIL =
            ". The result must look like a real photograph of the same man after a haircut, not a different person. "
                    + "Do not add glasses, earrings, hats or new clothing. Do not change his skin tone or his age.";

    private TryOn() {}

    public static Bitmap generate(String key, byte[] jpeg, Cut cut) throws Exception {
        String prompt = HEAD + (PROMPTS.containsKey(cut.id) ? PROMPTS.get(cut.id) : PROMPTS.get("fade_low")) + TAIL;
        String last = "no attempt";
        for (String model : MODELS) {
            JSONObject part1 = new JSONObject().put("text", prompt);
            JSONObject inline = new JSONObject().put("mime_type", "image/jpeg")
                    .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP));
            JSONObject part2 = new JSONObject().put("inline_data", inline);
            JSONArray parts = new JSONArray().put(part1).put(part2);
            JSONObject content = new JSONObject().put("parts", parts);
            JSONObject gen = new JSONObject().put("responseModalities", new JSONArray().put("IMAGE")).put("temperature", 0.4);
            JSONObject req = new JSONObject().put("contents", new JSONArray().put(content)).put("generationConfig", gen);

            Net.Reply reply = Net.postJsonWithKey(
                    "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent",
                    key, req.toString(), 90000);
            if (reply.code == 401 || reply.code == 403) {
                last = "unauthorized";
                continue;
            }
            if (reply.code == 429) {
                throw new QuotaException(reply.body);
            }
            if (reply.code != 200) {
                last = "http " + reply.code;
                continue;
            }
            JSONObject o = new JSONObject(reply.body);
            JSONArray cands = o.optJSONArray("candidates");
            if (cands == null || cands.length() == 0) {
                last = "no candidates";
                continue;
            }
            JSONObject cand = cands.optJSONObject(0);
            JSONObject c = cand == null ? null : cand.optJSONObject("content");
            JSONArray ps = c == null ? null : c.optJSONArray("parts");
            if (ps == null) {
                last = "no parts";
                continue;
            }
            for (int i = 0; i < ps.length(); i++) {
                JSONObject p = ps.optJSONObject(i);
                if (p == null) continue;
                JSONObject in = p.optJSONObject("inlineData");
                if (in == null) in = p.optJSONObject("inline_data");
                if (in == null) continue;
                String data = in.optString("data", "");
                if (data.length() == 0) continue;
                byte[] bytes = Base64.decode(data, Base64.DEFAULT);
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            }
            last = "no image in reply";
        }
        throw new Exception("try-on failed: " + last);
    }

    public static final class QuotaException extends Exception {
        QuotaException(String body) {
            super(body);
        }
    }

    /** Turns the failure into a sentence a shop owner understands. */
    public static String explain(Exception e) {
        if (e instanceof QuotaException) {
            return "مفتاحك وصل حدّه عند جوجل. هذا يعني أن حساب جوجل لا يملك رصيداً لتوليد الصور. "
                    + "فعّل الفاتورة في حساب جوجل، أو جرّب بعد يوم.";
        }
        String m = String.valueOf(e.getMessage());
        if (m.contains("unauthorized")) {
            return "جوجل رفضت المفتاح. تأكد أنك لصقت المفتاح كاملاً، وأنه مفتاح من Google AI Studio.";
        }
        return "ما قدرت أصنع الصورة. تأكد من الإنترنت ومن المفتاح، وجرّب مرة ثانية.";
    }
}
