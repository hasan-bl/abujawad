package com.abujawad.salon;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** «المعلم أبو جواد» — photograph a man, read his face and hair, and show the cuts that suit him. */
public class MainActivity extends Activity {

    static final String BASE = "https://salon-proxy.hasanbelal2000.workers.dev";
    static final int REQ_CAMERA = 1001;
    static final int REQ_GALLERY = 1002;
    static final int PAGE = 3;

    private ScrollView scroll;
    private LinearLayout root;
    private Speech speech;
    private Prefs prefs;

    private Profile profile;
    private List<Cut> ranked;
    private int shown;
    private byte[] photoJpeg;
    private File pendingFile;
    private Runnable backAction;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        speech = new Speech(this);
        speech.setRate(prefs.speechRate());
        buildShell();
        showHome();
    }

    @Override
    protected void onDestroy() {
        if (speech != null) speech.shutdown();
        super.onDestroy();
    }

    // ---------- shell ----------

    private void buildShell() {
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.parseColor("#121212"));
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, dp(24), pad, dp(36));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private void clear() {
        root.removeAllViews();
        scroll.scrollTo(0, 0);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private TextView heading(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(29);
        t.setTextColor(Color.parseColor("#F5D9A0"));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(6), 0, dp(10));
        return t;
    }

    private TextView body(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(20);
        t.setTextColor(Color.WHITE);
        t.setLineSpacing(dp(6), 1f);
        t.setPadding(0, dp(4), 0, dp(10));
        return t;
    }

    private Button button(String label, String hint, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(21);
        b.setTextColor(Color.parseColor("#F3E3C3"));
        b.setBackgroundResource(com.abujawad.salon.R.drawable.btn_bg);
        b.setContentDescription(hint == null ? label : hint);
        b.setMinHeight(dp(60));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private ImageView picture(Bitmap bmp) {
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setContentDescription("صورة");
        iv.setImageBitmap(bmp);
        iv.setPadding(0, dp(6), 0, dp(10));
        return iv;
    }

    private void say(String text) {
        if (prefs.autoSpeak()) speech.speak(text);
    }

    private void announce(String text) {
        root.announceForAccessibility(text);
    }

    private void addAll(View... views) {
        for (View v : views) root.addView(v);
    }

    // ---------- home ----------

    /** A message the shop can read, not only hear. Speech follows the switch; the screen always shows it. */
    private void notice(final String text) {
        clear();
        addAll(heading("ملاحظة"), body(text),
                button("رجوع", "رجوع إلى الرئيسية", new View.OnClickListener() {
                    @Override public void onClick(View v) { showHome(); }
                }));
        say(text);
        announce(text);
    }

    private void showHome() {
        backAction = null;
        clear();
        addAll(heading("المعلم أبو جواد"),
                body("صوّر الزبون، وأقرأ له شكل وجهه وشعره، وأعرض عليه قصّات تناسبه، واحدة واحدة، وكل ما طلبت زيادة زدت."));
        addAll(button("صوّر الزبون", "صوّر الزبون بالكاميرا", new View.OnClickListener() {
                    @Override public void onClick(View v) { shoot(); }
                }),
                button("اختر صورة من الجهاز", "اختر صورة موجودة على الجهاز", new View.OnClickListener() {
                    @Override public void onClick(View v) { pick(); }
                }),
                button("الإعدادات", "الإعدادات: مفتاحك الخاص وسرعة الكلام", new View.OnClickListener() {
                    @Override public void onClick(View v) { showSettings(); }
                }),
                button("كيف يعمل التطبيق؟", "شرح طريقة عمل التطبيق", new View.OnClickListener() {
                    @Override public void onClick(View v) { showHelp(); }
                }));
        addAll(body("التحليل يحتاج إنترنت. إن انقطع الاتصال أقول لك بصراحة ولا أتركك أمام شاشة ساكتة."));
    }

    private void showHelp() {
        backAction = new Runnable() { @Override public void run() { showHome(); } };
        clear();
        addAll(heading("كيف يعمل"),
                body("١. صوّر وجه الزبون من الأمام، على مستوى العينين، في ضوء واضح، بلا قبعة."),
                body("٢. أرسل الصورة إلى خدمة التحليل، وأقرأ منها: شكل الوجه، وملمس الشعر وكثافته، وخط الشعر، واللحية."),
                body("٣. أعرض عليك أول ثلاث قصّات تناسب ما قرأته، لكل قصّة اسمها وسبب اختيارها مكتوباً على الشاشة."),
                body("٤. زر «زيدني قصّات» يعطيك ثلاثاً غيرها، حتى تنتهي القصّات المناسبة."),
                body("٥. في كل قصّة تجد ما تقوله للحلاق، وكيف تُعتنى."),
                body("ملاحظة صريحة: قراءة الوجه من صورة تقدير، وقد تحتاج عين الحلاق. التطبيق لا يستبدل الحلاق."),
                button("رجوع", "رجوع إلى الرئيسية", new View.OnClickListener() {
                    @Override public void onClick(View v) { showHome(); }
                }));
    }

    // ---------- capture ----------

    private void shoot() {
        try {
            File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (dir == null) dir = getCacheDir();
            if (!dir.exists()) dir.mkdirs();
            pendingFile = new File(dir, "zaeboon_" + System.currentTimeMillis() + ".jpg");
            Uri uri = FileProvider.getUriForFile(this, "com.abujawad.salon.files", pendingFile);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            announce("افتح الكاميرا. وجّه الهاتف إلى وجه الزبون من الأمام، على مستوى العينين.");
            startActivityForResult(i, REQ_CAMERA);
        } catch (Exception e) {
            notice("لم أستطع فتح الكاميرا على هذا الجهاز. جرّب زر اختيار صورة من الجهاز.");
        }
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "اختر صورة"), REQ_GALLERY);
        } catch (Exception e) {
            say("لا يوجد تطبيق لاختيار الصور على هذا الجهاز.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) {
            showHome();
            return;
        }
        try {
            Bitmap bmp;
            if (requestCode == REQ_CAMERA) {
                bmp = decodeScaled(pendingFile);
            } else if (requestCode == REQ_GALLERY && data != null && data.getData() != null) {
                InputStream in = getContentResolver().openInputStream(data.getData());
                Bitmap raw = BitmapFactory.decodeStream(in);
                if (in != null) in.close();
                bmp = scale(raw);
            } else {
                bmp = null;
            }
            if (bmp == null) {
                notice("لم أستطع قراءة الصورة. جرّب صورة أخرى.");
                return;
            }
            photoJpeg = toJpeg(bmp);
            startAnalysis(bmp);
        } catch (Exception e) {
            notice("صار خطأ في قراءة الصورة. جرّب صورة أخرى.");
        }
    }

    private Bitmap decodeScaled(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int sample = 1;
        int max = Math.max(o.outWidth, o.outHeight);
        while (max / sample > 1100) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
        return scale(bmp);
    }

    private Bitmap scale(Bitmap bmp) {
        if (bmp == null) return null;
        int max = Math.max(bmp.getWidth(), bmp.getHeight());
        if (max <= 1024) return bmp;
        float f = 1024f / max;
        return Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * f), Math.round(bmp.getHeight() * f), true);
    }

    private byte[] toJpeg(Bitmap bmp) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, bos);
        return bos.toByteArray();
    }

    // ---------- analysis ----------

    private void busy(String text) {
        clear();
        addAll(heading("لحظة"), body(text));
    }

    private void startAnalysis(final Bitmap bmp) {
        busy("أحلّل الوجه والشعر...");
        say("أحلّل الوجه.");
        new Thread(new Runnable() {
            @Override public void run() {
                String error = null;
                try {
                    String token = prefs.token();
                    if (token.length() == 0) {
                        String reg = Net.postJson(BASE + "/register", null, "{}", 20000).body;
                        JSONObject ro = new JSONObject(reg);
                        token = ro.optString("token", "");
                        prefs.setDevice(ro.optString("deviceId", ""), token);
                    }
                    JSONObject req = new JSONObject();
                    req.put("image", android.util.Base64.encodeToString(photoJpeg, android.util.Base64.NO_WRAP));
                    Net.Reply reply = Net.postJson(BASE + "/analyse", token, req.toString(), 45000);
                    if (reply.code != 200) {
                        error = arabicError(reply.body);
                    } else {
                        Profile read = Reading.parse(reply.body);
                        if (read == null) {
                            error = Reading.noFaceReason(reply.body);
                        } else {
                            profile = read;
                        }
                    }
                } catch (Exception e) {
                    error = "تعذّر الاتصال بالخدمة. تأكد من الإنترنت وجرّب مرة ثانية.";
                }
                final String err = error;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (err != null) {
                            showFailure(err);
                            return;
                        }
                        ranked = Recommender.ranked(profile);
                        shown = 0;
                        showResults(true);
                    }
                });
            }
        }).start();
    }

    private String arabicError(String body) {
        try {
            JSONObject o = new JSONObject(body);
            String t = o.optString("text", "");
            if (t.length() > 0) return t;
        } catch (Exception ignored) {
        }
        return "تعذّر التحليل الآن. جرّب بعد قليل.";
    }

    // ---------- results ----------

    private void showResults(boolean first) {
        final Runnable toResults = new Runnable() { @Override public void run() { showResults(false); } };
        backAction = new Runnable() { @Override public void run() { showHome(); } };
        clear();
        String summary = profile.spokenSummary();
        addAll(heading("النتيجة"), body(summary));
        if (profile.notes != null && profile.notes.length() > 0) {
            addAll(body(profile.notes));
        }
        addAll(heading("قصّات تناسبه"));
        addNext(false);
        addAll(button("زيدني قصّات", "أعطني ثلاث قصّات أخرى", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (shown >= ranked.size()) {
                            say("ما بقي قصّات أخرى مناسبة. جرّب صورة زبون ثاني.");
                            announce("انتهت القصّات المناسبة");
                            root.addView(body("ما بقي قصّات أخرى مناسبة لهذا الوجه. جرّب صورة زبون ثاني."));
                            return;
                        }
                        addNext(true);
                    }
                }),
                button("صورة زبون جديد", "صوّر زبوناً جديداً", new View.OnClickListener() {
                    @Override public void onClick(View v) { shoot(); }
                }),
                button("الإعدادات", "الإعدادات", new View.OnClickListener() {
                    @Override public void onClick(View v) { showSettings(); }
                }),
                button("تجريب القصّة على وجهه", "تجريب القصّة على صورة الزبون", new View.OnClickListener() {
                    @Override public void onClick(View v) { showTryOnGate(); }
                }));
        if (first) {
            say(summary + " أعرض عليك أول " + Math.min(PAGE, ranked.size()) + " قصّات.");
        }
    }

    private void addNext(boolean announceNew) {
        int before = root.getChildCount();
        List<Cut> page = Recommender.page(ranked, shown, PAGE);
        for (final Cut c : page) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(14), dp(14), dp(14));
            card.setBackgroundColor(Color.parseColor("#1D1D1D"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(14);
            card.setLayoutParams(lp);

            Photos.Pick thumb = Photos.forCut(this, c.id, profile);
            if (thumb != null) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setContentDescription("صورة قصّة " + c.name);
                iv.setImageBitmap(thumb.bmp);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(230));
                ip.bottomMargin = dp(10);
                iv.setLayoutParams(ip);
                card.addView(iv);
            }
            TextView name = heading(c.name);
            name.setTextSize(26);
            card.addView(name);
            TextView why = body(c.reasonFor(profile));
            card.addView(why);
            Button open = button("افتح القصّة", "شرح قصّة " + c.name, new View.OnClickListener() {
                @Override public void onClick(View v) { showDetail(c); }
            });
            card.addView(open);
            root.addView(card);
            shown++;
        }
        if (announceNew && page.size() > 0) {
            StringBuilder sb = new StringBuilder("زدت لك: ");
            for (Cut c : page) sb.append(c.name).append(". ");
            say(sb.toString());
            announce("أضيفت قصّات جديدة");
        }
        if (page.size() == 0 && shown == 0) {
            root.addView(body("لم أجد قصّة مناسبة بثقة. جرّب صورة أوضح، أو اختر للحلاق قصّة يحبها هو."));
        }
        if (shown >= ranked.size()) {
            root.addView(body("هذه كل القصّات المناسبة لهذا الوجه."));
        }
        // keep buttons at the bottom: move focus helper
        root.setFocusableInTouchMode(true);
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
        if (before >= 0 && root.getChildCount() > 0) {
            View last = root.getChildAt(root.getChildCount() - 1);
            last.setFocusable(true);
        }
    }

    private void showDetail(final Cut c) {
        backAction = new Runnable() { @Override public void run() { showResults(false); } };
        clear();
        addAll(heading(c.name));
        Photos.Pick pick = Photos.forCut(this, c.id, profile);
        if (pick != null) {
            addAll(picture(pick.bmp));
            addAll(body(pick.caption(c.name, profile)));
        } else {
            addAll(body("ما عندي صورة لهذه القصّة بعد، والوصف وحده يكفي للحلاق."));
        }
        addAll(body("لماذا تناسبه: " + c.reasonFor(profile)),
                body("قل للحلاق: " + c.barber),
                body("العناية: " + c.care));
        addAll(button("التالي", "القصّة التالية", new View.OnClickListener() {
                    @Override public void onClick(View v) { showNextAfter(c); }
                }),
                button("أعد الشرح", "أعد قراءة الشرح", new View.OnClickListener() {
                    @Override public void onClick(View v) { say(c.spoken()); }
                }),
                button("رجوع للقائمة", "رجوع إلى قائمة القصّات", new View.OnClickListener() {
                    @Override public void onClick(View v) { showResults(false); }
                }));
        say(c.spoken());
    }

    private void showNextAfter(Cut c) {
        int idx = ranked.indexOf(c);
        if (idx >= 0 && idx + 1 < ranked.size()) {
            showDetail(ranked.get(idx + 1));
        } else {
            say("هذه آخر قصّة مناسبة لهذا الوجه.");
            showResults(false);
        }
    }

    // ---------- try-on ----------

    /** Visible for the screenshot pass: settings, and the key guide on its own. */
    public void showSettingsForTest() {
        showSettings();
    }

    public void showKeyGuideForTest() {
        showKeyGuide();
    }

    /** Visible for the screenshot pass: the two failure screens, with their real text. */
    public void showFailureForTest(String message) {
        showFailure(message);
    }

    /** What the shop sees when the reading cannot be made: the reason, and the way forward. */
    private void showFailure(String message) {
        clear();
        backAction = new Runnable() { @Override public void run() { showHome(); } };
        addAll(heading("ما قدرت أكمل"), body(message),
                button("جرّب صورة أخرى", "جرّب صورة أخرى", new View.OnClickListener() {
                    @Override public void onClick(View v) { shoot(); }
                }),
                button("اختر صورة من الجهاز", "اختر صورة موجودة على الجهاز", new View.OnClickListener() {
                    @Override public void onClick(View v) { pick(); }
                }),
                button("رجوع", "رجوع إلى الرئيسية", new View.OnClickListener() {
                    @Override public void onClick(View v) { showHome(); }
                }));
        say(message);
        announce(message);
    }

    /** Visible for the screenshot pass: the "reading the face" screen. */
    public void showBusyForTest() {
        busy("أحلّل الوجه والشعر...");
    }

    /** Visible for the JVM smoke test: the results screen with a known reading. */
    public void showResultsForTest(String face, String hair, String volume, String hairline) {
        profile = new Profile();
        profile.face = face;
        profile.hair = hair;
        profile.volume = volume;
        profile.hairline = hairline;
        profile.beard = "short";
        profile.hairLength = "short";
        ranked = Recommender.ranked(profile);
        shown = 0;
        showResults(false);
    }

    /** Visible for the JVM smoke test: open one cut's detail screen. */
    public void openCutForTest(int index) {
        showDetail(ranked.get(index));
    }

    /** Visible for the JVM smoke test: the gate the results screen opens. */
    public void showTryOnGateForTest() {
        profile = new Profile();
        profile.face = "oval";
        ranked = Recommender.ranked(profile);
        showTryOnGate();
    }

    private void showTryOnGate() {
        backAction = new Runnable() { @Override public void run() { showResults(false); } };
        clear();
        if (!prefs.hasOwnKey()) {
            addAll(heading("تجريب القصّة على وجه الزبون"),
                    body("هذه الميزة تحتاج مفتاحاً خاصاً بمحلك من جوجل."),
                    body("جوجل لا تعطي توليد الصور مجاناً: المفتاح المجاني لا يصنع صورة. لكن إذا أدخلت مفتاحاً عليه رصيد، يصير التجريب متاحاً هنا."),
                    body("المفتاح يبقى على جهازك أنت، ولا يُرسل إلى خدمتنا. والدفع يكون لحسابك أنت عند جوجل، لا لنا."),
                    body("التكلفة عند جوجل: كل صورة تجريب تكلف تقريباً أربعة سنتات (٠.٠٣٩ دولار) على الموديل السريع، وقد تزيد مع الموديل الأفضل."),
                    button("كيف أحصل على مفتاح؟", "شرح خطوات الحصول على مفتاح", new View.OnClickListener() {
                        @Override public void onClick(View v) { showKeyGuide(); }
                    }),
                    button("افتح الإعدادات", "فتح الإعدادات لإدخال المفتاح", new View.OnClickListener() {
                        @Override public void onClick(View v) { showSettings(); }
                    }),
                    button("رجوع", "رجوع إلى القصّات", new View.OnClickListener() {
                        @Override public void onClick(View v) { showResults(false); }
                    }));
            say("تجريب القصّة على وجه الزبون يحتاج مفتاحاً خاصاً بمحلك وفيه رصيد من جوجل. اضغط كيف أحصل على مفتاح، وأشرح لك الخطوات.");
            return;
        }
        addAll(heading("تجريب القصّة على وجه الزبون"),
                body("مفتاحك موجود على هذا الجهاز. اختر قصّة، وأصنع لك صورة الزبون بها."));
        int count = 0;
        for (final Cut c : ranked) {
            if (count >= 4) break;
            addAll(button("جرّب: " + c.name, "تجريب قصّة " + c.name, new View.OnClickListener() {
                @Override public void onClick(View v) { runTryOn(c); }
            }));
            count++;
        }
        addAll(button("رجوع", "رجوع", new View.OnClickListener() {
            @Override public void onClick(View v) { showResults(false); }
        }));
    }

    private void runTryOn(final Cut c) {
        busy("أصنع الصورة... قد تأخذ نصف دقيقة.");
        say("أصنع الصورة. قد تأخذ نصف دقيقة.");
        new Thread(new Runnable() {
            @Override public void run() {
                String error = null;
                Bitmap result = null;
                try {
                    result = TryOn.generate(prefs.ownKey(), photoJpeg, c);
                    if (result == null) error = "لم تصل صورة من جوجل. جرّب مرة ثانية، أو جرّب قصّة أخرى.";
                } catch (Exception e) {
                    error = TryOn.explain(e);
                }
                final Bitmap bmp = result;
                final String err = error;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        clear();
                        if (err != null) {
                            addAll(heading("ما قدرت أصنع الصورة"), body(err),
                                    button("رجوع", "رجوع", new View.OnClickListener() {
                                        @Override public void onClick(View v) { showResults(false); }
                                    }));
                            say(err);
                            return;
                        }
                        addAll(heading("الزبون بقصّة " + c.name), picture(bmp),
                                body("هذه صورة الزبون نفسه بعد القصّة. احفظها إن أردت."),
                                button("احفظ الصورة في الجهاز", "احفظ الصورة", new View.OnClickListener() {
                                    @Override public void onClick(View v) { saveBitmap(bmp, c); }
                                }),
                                button("قصّة أخرى", "جرّب قصّة أخرى", new View.OnClickListener() {
                                    @Override public void onClick(View v) { showTryOnGate(); }
                                }),
                                button("رجوع", "رجوع إلى القصّات", new View.OnClickListener() {
                                    @Override public void onClick(View v) { showResults(false); }
                                }));
                        say("هذه صورة الزبون بقصّة " + c.name + ". الصورة على الشاشة.");
                    }
                });
            }
        }).start();
    }

    private void saveBitmap(Bitmap bmp, Cut c) {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "AbuJawad");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "abujawad_" + c.id + "_" + System.currentTimeMillis() + ".jpg");
            FileOutputStream fos = new FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            fos.close();
            notice("حفظت الصورة في مجلد الصور، باسم أبو جواد.");
        } catch (Exception e) {
            notice("ما قدرت أحفظ الصورة. قد يحتاج التطبيق إذن التخزين.");
        }
    }

    // ---------- settings ----------

    private void showSettings() {
        backAction = new Runnable() { @Override public void run() { showHome(); } };
        clear();
        addAll(heading("الإعدادات"));

        addAll(body("مفتاحك الخاص (اختياري)"));
        addAll(body("مفتاح من جوجل لمحلك. يُستخدم فقط لتجريب القصّة على صورة الزبون. يبقى على هذا الجهاز ولا يُرسل إلى خدمتنا."));
        final EditText key = new EditText(this);
        key.setHint("الصق المفتاح هنا");
        key.setText(prefs.ownKey());
        key.setTextSize(16);
        key.setTextColor(Color.WHITE);
        key.setHintTextColor(Color.parseColor("#9E9E9E"));
        key.setBackgroundResource(com.abujawad.salon.R.drawable.btn_bg);
        key.setPadding(dp(14), dp(12), dp(14), dp(12));
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        key.setContentDescription("مفتاحك الخاص");
        root.addView(key);
        addAll(body("اضغط على المربع أعلاه والصق المفتاح، ثم اضغط «احفظ المفتاح»."));
        addAll(button("احفظ المفتاح", "حفظ المفتاح على هذا الجهاز", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.setOwnKey(key.getText().toString());
                        say(prefs.hasOwnKey() ? "حفظت المفتاح على هذا الجهاز. صار التجريب متاحاً." : "المفتاح فارغ. لم أحفظ شيئاً.");
                        showSettings();
                    }
                }),
                button("كيف أحصل على مفتاح؟", "شرح خطوات الحصول على مفتاح", new View.OnClickListener() {
                    @Override public void onClick(View v) { showKeyGuide(); }
                }),
                button("امسح المفتاح من الجهاز", "حذف المفتاح", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.setOwnKey("");
                        say("مسحت المفتاح من الجهاز.");
                        showSettings();
                    }
                }));

        addAll(body("سرعة الكلام: " + prefs.speechRate() + " بالمئة"));
        addAll(button("أسرع", "زد سرعة الكلام", new View.OnClickListener() {
                    @Override public void onClick(View v) { changeRate(20); }
                }),
                button("أبطأ", "خفّض سرعة الكلام", new View.OnClickListener() {
                    @Override public void onClick(View v) { changeRate(-20); }
                }));

        addAll(body("التطبيق ساكت في الأصل. شغّل «نطق الوصف» إذا أردت أن يقرأ الشرح بصوت مسموع."));
        addAll(button(prefs.autoSpeak() ? "نطق الوصف: مفعّل" : "نطق الوصف: متوقف",
                "تشغيل أو إيقاف نطق الوصف", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.setAutoSpeak(!prefs.autoSpeak());
                        showSettings();
                    }
                }));

        addAll(button("حصتي اليوم", "اقرأ حصة التحليل المتبقية اليوم", new View.OnClickListener() {
                    @Override public void onClick(View v) { readQuota(); }
                }),
                button("رجوع", "رجوع إلى الرئيسية", new View.OnClickListener() {
                    @Override public void onClick(View v) { showHome(); }
                }));
    }

    private void changeRate(int delta) {
        int r = Math.max(60, Math.min(200, prefs.speechRate() + delta));
        prefs.setSpeechRate(r);
        speech.setRate(r);
        say("سرعة الكلام صارت " + r + " بالمئة.");
        showSettings();
    }

    private void readQuota() {
        new Thread(new Runnable() {
            @Override public void run() {
                String text;
                try {
                    Net.Reply r = Net.get(BASE + "/quota", prefs.token(), 20000);
                    JSONObject o = new JSONObject(r.body);
                    text = o.optString("text", "ما قدرت أقرأ حصتك الآن. تأكد من الإنترنت وجرّب مرة ثانية.");
                } catch (Exception e) {
                    text = "تعذّر قراءة الحصة. تأكد من الإنترنت.";
                }
                final String t = text;
                runOnUiThread(new Runnable() {
                    @Override public void run() { notice(t); }
                });
            }
        }).start();
    }

    private void showKeyGuide() {
        backAction = new Runnable() { @Override public void run() { showSettings(); } };
        clear();
        addAll(heading("كيف تحصل على مفتاح"),
                body("اتبع هذه الخطوات على هاتفك، واحدة واحدة. سأسمّي كل شاشة كما تظهر لك."),
                body("١. افتح المتصفح، واكتب في شريط العنوان: aistudio.google.com"),
                body("٢. اضغط زر «Sign in»، واختر حسابك في جوجل."),
                body("٣. من القائمة العلوية اضغط على «Get API key»."),
                body("٤. اضغط «Create API key»، ثم اختر «Create API key in new project»."),
                body("٥. سيظهر مفتاح يبدأ بالحرفين AIza. اضغط زر «Copy» بجانبه."),
                body("٦. ارجع إلى هذا التطبيق، افتح الإعدادات، والصق المفتاح في خانة «مفتاحك الخاص»، ثم اضغط «احفظ المفتاح»."),
                body("٧. مهم: توليد الصور عند جوجل يحتاج تفعيل الفاتورة في حساب جوجل. بدون ذلك يظهر لك التجريب معطّلاً، وهذا ليس خطأً في التطبيق."),
                body("٨. التكلفة عند جوجل تقريباً أربعة سنتات للصورة على الموديل السريع. الدفع لجوجل، لا لنا."),
                body("مفتاحك يبقى على هذا الجهاز فقط. لا نرسله إلى أي خدمة لنا."),
                button("رجوع", "رجوع إلى الإعدادات", new View.OnClickListener() {
                    @Override public void onClick(View v) { showSettings(); }
                }));
        say("شرح الحصول على مفتاح. الخطوة الأولى: افتح المتصفح واكتب في شريط العنوان: أي آي ستوديو دوت جوجل دوت كوم. ثم اضغط Sign in.");
    }

    @Override
    public void onBackPressed() {
        // One step back, never out of the app in the middle of the work.
        if (backAction != null) {
            Runnable r = backAction;
            backAction = null;
            r.run();
            return;
        }
        super.onBackPressed();
    }
}
