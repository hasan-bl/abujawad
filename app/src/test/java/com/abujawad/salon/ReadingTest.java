package com.abujawad.salon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Feeds the app's parser the exact shape the live service returned on a real photo, plus the
 *  awkward answers (no face, near-synonyms, unknown fields). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ReadingTest {

    // captured from the live salon-proxy on a real photograph, 1 Jan 2027
    static final String LIVE = "{\"face\":{\"face_shape\":\"oval\",\"hair_texture\":\"wavy\","
            + "\"hair_volume\":\"medium\",\"hair_length\":\"medium\",\"hairline\":\"normal\","
            + "\"beard\":\"stubble\",\"age_band\":\"older\","
            + "\"notes\":\"رجل كبير السن بوجه بيضاوي وشعر رمادي متوسط الطول ولحية خفيفة.\"},"
            + "\"model\":\"gemini-3.5-flash-lite\",\"remaining\":57,\"limit\":60,\"ms\":984}";

    @Test
    public void liveAnswerParses() {
        Profile p = Reading.parse(LIVE);
        assertNotNull(p);
        assertEquals("oval", p.face);
        assertEquals("wavy", p.hair);
        assertEquals("medium", p.volume);
        assertEquals("normal", p.hairline);
        assertEquals("stubble", p.beard);
        assertTrue(p.notes.contains("بيضاوي"));
        assertTrue(p.spokenSummary().contains("بيضاوي"));
    }

    @Test
    public void noFaceIsNotAFace() {
        String noFace = "{\"face\":{\"face_shape\":\"none\",\"hair_texture\":\"unknown\","
                + "\"hair_volume\":\"unknown\",\"hair_length\":\"unknown\",\"hairline\":\"unknown\","
                + "\"beard\":\"unknown\",\"age_band\":\"unknown\",\"notes\":\"الصورة لغرفة فارغة.\"}}";
        assertNull(Reading.parse(noFace));
        assertTrue(Reading.noFaceReason(noFace).contains("لم أجد وجهاً"));
        assertTrue(Reading.noFaceReason(noFace).contains("غرفة"));
    }

    @Test
    public void synonymsAndBrokenBodiesAreHandled() {
        Profile p = Reading.parse("{\"face\":{\"face_shape\":\"Rectangular\",\"hair_texture\":\"coily\","
                + "\"hair_volume\":\"dense\",\"hair_length\":\"short\",\"hairline\":\"receding hairline\","
                + "\"beard\":\"clean shaven\",\"age_band\":\"adult\",\"notes\":\"\"}}");
        assertNotNull(p);
        assertEquals("rectangle", p.face);
        assertEquals("curly", p.hair);
        assertEquals("thick", p.volume);
        assertEquals("receding", p.hairline);
        assertEquals("none", p.beard);
        assertNull(Reading.parse("not json"));
        assertNull(Reading.parse("{\"error\":\"quota\",\"text\":\"خلصت حصتك\"}"));
    }
}
