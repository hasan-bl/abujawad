package com.abujawad.salon;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** One haircut the app can offer. Pure data and scoring, no Android classes. */
public final class Cut {
    public final String id;
    public final String name;
    public final Set<String> faces;
    public final Set<String> hairs;
    public final Set<String> volumes;
    public final Set<String> hairlines;
    public final String length;
    public final String why;
    public final String barber;
    public final String care;

    public Cut(String id, String name, String faces, String hairs, String volumes, String hairlines,
               String length, String why, String barber, String care) {
        this.id = id;
        this.name = name;
        this.faces = set(faces);
        this.hairs = set(hairs);
        this.volumes = set(volumes);
        this.hairlines = set(hairlines);
        this.length = length;
        this.why = why;
        this.barber = barber;
        this.care = care;
    }

    static Set<String> set(String csv) {
        Set<String> out = new HashSet<>();
        for (String part : csv.split(",")) {
            String p = part.trim();
            if (p.length() > 0) out.add(p);
        }
        return out;
    }

    /** Higher is a better fit. Face shape weighs most, then hairline and hair texture. */
    public int score(Profile p) {
        int s = 0;
        if (p.face != null && faces.contains(p.face)) s += 6;
        if (p.hair != null && hairs.contains(p.hair)) s += 4;
        else if ("curly".equals(p.hair)) s -= 5;
        if (p.volume != null && volumes.contains(p.volume)) s += 2;
        if (p.hairline != null && hairlines.contains(p.hairline)) s += 3;
        return s;
    }

    /** The reason, with the customer's own face shape named in it. */
    public String reasonFor(Profile p) {
        String faceName = Profile.faceAr(p.face);
        if (faceName.length() == 0) faceName = "هذا";
        return why.replace("{face}", faceName);
    }

    public String spoken() {
        return name + ". " + why.replace("{face}", "وجهك") + " " + care;
    }

    public String tagForPhoto() {
        return id.toLowerCase(Locale.ROOT);
    }
}
