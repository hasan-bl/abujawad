import com.abujawad.salon.*;
import java.util.*;

public class Harness {
    static int fails = 0;
    static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what);
        if (!ok) fails++;
    }
    public static void main(String[] a) {
        List<Cut> all = CutLibrary.all();
        check(all.size() == 16, "sixteen cuts in the library: " + all.size());

        Set<String> faces = new HashSet<>(Arrays.asList("oval","round","square","rectangle","heart"));
        Set<String> hairs = new HashSet<>(Arrays.asList("curly","wavy","straight"));
        Set<String> vols = new HashSet<>(Arrays.asList("thick","medium","thin"));
        Set<String> lines = new HashSet<>(Arrays.asList("normal","receding","high"));
        boolean tagsOk = true, textOk = true, latinOk = true;
        Set<String> ids = new HashSet<>();
        for (Cut c : all) {
            if (!ids.add(c.id)) { tagsOk = false; System.out.println("dup id " + c.id); }
            for (String f : c.faces) if (!faces.contains(f)) { tagsOk = false; System.out.println("bad face " + f + " in " + c.id); }
            for (String h : c.hairs) if (!hairs.contains(h)) { tagsOk = false; System.out.println("bad hair " + h + " in " + c.id); }
            for (String v : c.volumes) if (!vols.contains(v)) { tagsOk = false; System.out.println("bad volume " + v + " in " + c.id); }
            for (String l : c.hairlines) if (!lines.contains(l)) { tagsOk = false; System.out.println("bad hairline " + l + " in " + c.id); }
            if (c.name.isEmpty() || c.why.isEmpty() || c.barber.isEmpty() || c.care.isEmpty()) {
                textOk = false; System.out.println("empty text in " + c.id);
            }
            for (String t : new String[]{c.name, c.why.replace("{face}", "وجهك"), c.barber, c.care}) {
                if (t.matches(".*[A-Za-z].*")) { latinOk = false; System.out.println("latin text in " + c.id + ": " + t); }
            }
            if (!c.why.contains("{face}")) System.out.println("note: no {face} in " + c.id);
        }
        check(tagsOk, "every tag is from the known sets");
        check(textOk, "every cut has name, why, barber line and care");
        check(latinOk, "no Latin letters in anything the app speaks");

        Profile round = new Profile();
        round.face = "round"; round.hair = "straight"; round.volume = "thick";
        round.hairLength = "short"; round.hairline = "normal"; round.beard = "short";
        List<Cut> ranked = Recommender.ranked(round);
        check(ranked.size() == 16, "ranking keeps all cuts");
        check(ranked.get(0).faces.contains("round"), "top cut suits a round face: " + ranked.get(0).id);
        int scoreTop = ranked.get(0).score(round);
        boolean monotone = true;
        for (int i = 1; i < ranked.size(); i++) if (ranked.get(i).score(round) > scoreTop) monotone = false;
        check(monotone, "ranking is ordered by score");

        Profile curly = new Profile();
        curly.face = "oval"; curly.hair = "curly"; curly.volume = "thick"; curly.hairline = "normal";
        List<Cut> cr = Recommender.ranked(curly);
        int curlyIdx = -1, straightIdx = -1;
        for (int i = 0; i < cr.size(); i++) {
            if (cr.get(i).id.equals("curly_top")) curlyIdx = i;
            if (cr.get(i).id.equals("slick_back")) straightIdx = i;
        }
        check(curlyIdx >= 0 && straightIdx >= 0 && curlyIdx < straightIdx,
                "for curly hair the curly cut ranks above the slicked-back one (" + curlyIdx + " < " + straightIdx + ")");

        Profile rec = new Profile();
        rec.face = "rectangle"; rec.hair = "straight"; rec.volume = "thin"; rec.hairline = "receding";
        List<Cut> rr = Recommender.ranked(rec);
        int coverIdx = -1;
        for (int i = 0; i < rr.size(); i++) if (rr.get(i).id.equals("cover_line")) coverIdx = i;
        check(coverIdx >= 0 && coverIdx <= 1, "receding hairline puts the covering cut at the top (index " + coverIdx + ")");

        // paging: three at a time, no repeats, ends exactly at the library size
        Set<String> seen = new HashSet<>();
        int from = 0, pages = 0;
        while (from < rr.size()) {
            List<Cut> page = Recommender.page(rr, from, 3);
            for (Cut c : page) {
                if (!seen.add(c.id)) { System.out.println("repeat in paging: " + c.id); fails++; }
            }
            from += page.size(); pages++;
            if (page.isEmpty()) break;
        }
        check(seen.size() == 16, "paging reaches all sixteen cuts once: " + seen.size());
        check(pages == 6, "six pages of three: " + pages);

        String reason = all.get(0).reasonFor(round);
        check(!reason.contains("{face}"), "reason names the face instead of leaving a placeholder");
        check(reason.contains("دائري"), "reason names a round face in Arabic: " + reason.substring(0, 40));

        String sum = round.spokenSummary();
        check(sum.contains("دائري") && sum.contains("ناعم") && sum.contains("كثيف"), "spoken summary carries face, hair and volume: " + sum);

        // an unread face must not produce a bogus reason
        Profile unknown = new Profile();
        check(!unknown.hasFace(), "empty reading is not treated as a face");
        check(unknown.spokenSummary().isEmpty(), "no summary for an empty reading");
        String fallback = all.get(0).reasonFor(unknown);
        check(!fallback.contains("{face}") && fallback.contains("هذا"), "reason falls back cleanly with no face shape");


        // the reading can come back with near-synonyms; it must still land on a usable shape
        check("oval".equals(Profile.normalizeFace("Oval face")), "normalize oval");
        check("rectangle".equals(Profile.normalizeFace("rectangular")), "normalize rectangular");
        check("round".equals(Profile.normalizeFace("roundish")), "normalize roundish");
        check("heart".equals(Profile.normalizeFace("heart-shaped")), "normalize heart-shaped");
        check("".equals(Profile.normalizeFace("unknown")), "unknown face reads as no face");
        check("curly".equals(Profile.normalizeHair("coily curls")), "normalize curly");
        check("straight".equals(Profile.normalizeHair("Straight")), "normalize straight");
        check("receding".equals(Profile.normalizeHairline("receding hairline")), "normalize receding");
        check("thin".equals(Profile.normalizeVolume("thin hair")), "normalize thin");
        check("stubble".equals(Profile.normalizeBeard("stubble")), "normalize stubble");

        System.out.println(fails == 0 ? "\nALL TESTS PASSED" : "\n" + fails + " FAILURES");
        if (fails > 0) System.exit(1);
    }
}
