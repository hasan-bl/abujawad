package com.abujawad.salon;

/** What the photo reading says about the customer. Pure data: no Android classes, so it can be
 *  tested on a desktop JVM. */
public final class Profile {
    public String face = "";
    public String hair = "";
    public String volume = "";
    public String hairLength = "";
    public String hairline = "";
    public String beard = "";
    public String age = "";
    public String notes = "";


    /** The reading can come back with a near-synonym; settle it on the five shapes we use. */
    public static String normalizeFace(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase();
        if (v.startsWith("oval") || v.contains("بيضاو")) return "oval";
        if (v.startsWith("round") || v.startsWith("circle") || v.contains("دائر")) return "round";
        if (v.startsWith("square") || v.contains("مربع")) return "square";
        if (v.startsWith("rect") || v.startsWith("oblong") || v.contains("مستطيل")) return "rectangle";
        if (v.startsWith("heart") || v.startsWith("triang") || v.contains("قلب")) return "heart";
        return "";
    }

    public static String normalizeHair(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase();
        if (v.startsWith("curly") || v.startsWith("coily") || v.startsWith("kinky")) return "curly";
        if (v.startsWith("wavy") || v.startsWith("wave")) return "wavy";
        if (v.startsWith("straight") || v.startsWith("smooth")) return "straight";
        return "";
    }

    public static String normalizeVolume(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase();
        if (v.startsWith("thick") || v.startsWith("dense") || v.startsWith("full")) return "thick";
        if (v.startsWith("thin") || v.startsWith("sparse")) return "thin";
        if (v.startsWith("medium") || v.startsWith("normal")) return "medium";
        return "";
    }

    public static String normalizeHairline(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase();
        if (v.startsWith("reced") || v.startsWith("bald")) return "receding";
        if (v.startsWith("high")) return "high";
        if (v.startsWith("normal") || v.startsWith("straight") || v.startsWith("regular")) return "normal";
        return "";
    }

    public static String normalizeBeard(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase();
        if (v.startsWith("none") || v.startsWith("clean")) return "none";
        if (v.startsWith("stub")) return "stubble";
        if (v.startsWith("short")) return "short";
        if (v.startsWith("full") || v.startsWith("long")) return "full";
        return "";
    }

    public boolean hasFace() {
        return face != null && face.length() > 0;
    }

    public static String faceAr(String key) {
        if ("oval".equals(key)) return "بيضاوي";
        if ("round".equals(key)) return "دائري";
        if ("square".equals(key)) return "مربع";
        if ("rectangle".equals(key)) return "مستطيل";
        if ("heart".equals(key)) return "قلب";
        return "";
    }

    public static String hairAr(String key) {
        if ("curly".equals(key)) return "مجعّد";
        if ("wavy".equals(key)) return "مموّج";
        if ("straight".equals(key)) return "ناعم مستقيم";
        return "";
    }

    public static String volumeAr(String key) {
        if ("thick".equals(key)) return "كثيف";
        if ("medium".equals(key)) return "متوسط";
        if ("thin".equals(key)) return "خفيف";
        return "";
    }

    public static String hairlineAr(String key) {
        if ("normal".equals(key)) return "طبيعي";
        if ("receding".equals(key)) return "متراجع";
        if ("high".equals(key)) return "جبهة عالية";
        return "";
    }

    public static String beardAr(String key) {
        if ("none".equals(key)) return "بلا لحية";
        if ("stubble".equals(key)) return "ذقن خفيف";
        if ("short".equals(key)) return "لحية قصيرة";
        if ("full".equals(key)) return "لحية كاملة";
        return "";
    }

    public static String lengthAr(String key) {
        if ("short".equals(key)) return "قصير";
        if ("medium".equals(key)) return "متوسط";
        if ("long".equals(key)) return "طويل";
        return "";
    }

    /** One spoken sentence describing what was read, in plain Arabic. */
    public String spokenSummary() {
        StringBuilder sb = new StringBuilder();
        if (hasFace()) {
            sb.append("شكل الوجه: ").append(faceAr(face)).append(". ");
        }
        if (hair.length() > 0) {
            sb.append("الشعر: ").append(hairAr(hair));
            if (volume.length() > 0) sb.append("، ").append(volumeAr(volume));
            if (hairLength.length() > 0) sb.append("، طوله الآن ").append(lengthAr(hairLength));
            sb.append(". ");
        }
        if (hairline.length() > 0) sb.append("خط الشعر: ").append(hairlineAr(hairline)).append(". ");
        if (beard.length() > 0) sb.append("اللحية: ").append(beardAr(beard)).append(". ");
        return sb.toString().trim();
    }
}
