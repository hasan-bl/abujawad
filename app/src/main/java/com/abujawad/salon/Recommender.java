package com.abujawad.salon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Orders the cuts for one customer. Stable and testable: same profile, same order. */
public final class Recommender {

    private Recommender() {}

    public static List<Cut> ranked(Profile p) {
        List<Cut> list = new ArrayList<>(CutLibrary.all());
        final Profile profile = p;
        Collections.sort(list, new Comparator<Cut>() {
            @Override
            public int compare(Cut a, Cut b) {
                int sa = a.score(profile);
                int sb = b.score(profile);
                if (sa != sb) return sb - sa;
                return a.id.compareTo(b.id);
            }
        });
        return list;
    }

    /** The next slice of recommendations, never repeating what was already shown. */
    public static List<Cut> page(List<Cut> ranked, int from, int count) {
        List<Cut> out = new ArrayList<>();
        for (int i = from; i < ranked.size() && out.size() < count; i++) {
            out.add(ranked.get(i));
        }
        return out;
    }
}
