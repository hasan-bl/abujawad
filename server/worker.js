/**
 * Cloudflare Worker: salon-proxy — the image half of «المعلم أبو جواد» (the barbershop app).
 *
 * Separate from nawal-proxy on purpose: this app can spend image quota, and it must never be able
 * to take the description budget away from Ibsar. It shares the nawal D1 database only for the
 * device table and the daily counters, and every counter it writes is prefixed with "salon".
 *
 * Routes
 *   GET  /                      -> { ok: true }
 *   POST /register  {}          -> { deviceId, token, unitsPerDay, text }
 *   GET  /quota     Bearer      -> { limit, used, remaining, resetsInSeconds, text }
 *   POST /style     Bearer      -> { image, mime, model, remaining, limit, ms }
 *                                  body: { image: "<base64 jpeg>", cut: "<cut id>" }
 *   POST /models    Bearer      -> { models: [...] }   (which image models this key can reach)
 *
 * Secrets: GEMINI_API_KEY (wrangler secret put / dashboard). Never in the app.
 */

const CONFIG = {
  // One image generation per request. A device gets a small number a day so one shop cannot
  // empty the shared key, and the whole worker has a ceiling of its own.
  salonPerDay: 12,
  salonPerMinute: 2,
  salonGlobalPerDay: 200,
  registrationsPerIpDay: 5,
  registrationsPerDay: 200,
  analysePerDay: 60,
  // The whole app can never take more than this much of the shared key's daily budget, so a busy
  // barbershop cannot starve Ibsar. The rest of the project's quota stays with Ibsar.
  analyseGlobalPerDay: 120,
  analysePerMinute: 8,
  analyseMs: 25_000,
  analyseModelMs: 20_000,
  salonMaxBytes: 4 * 1024 * 1024,
  salonMs: 60_000,
  salonModelMs: 50_000,
};

const ANALYSE_MODELS = [
  "gemini-3.5-flash-lite",
  "gemini-3.8-flash",
  "gemini-flash-latest",
];

const ANALYSE_PROMPT =
  "أنت خبير حلاقة رجالية. انظر إلى صورة وجه هذا الرجل وأجب بمعلومات دقيقة فقط.\n" +
  "شكل الوجه: اختر واحداً فقط من: oval (بيضاوي), round (دائري), square (مربع), rectangle (مستطيل), heart (قلب).\n" +
  "ملمس الشعر: curly (مموج ملتف) أو wavy (مموج خفيف) أو straight (ناعم مستقيم).\n" +
  "كثافة الشعر: thick أو medium أو thin.\n" +
  "طول الشعر الآن: short أو medium أو long.\n" +
  "خط الشعر: normal أو receding (متراجع) أو high (جبهة عالية).\n" +
  "اللحية: none أو stubble أو short أو full.\n" +
  "الفئة العمرية: young أو adult أو older.\n" +
  "إن لم يكن في الصورة وجه رجل واضح، اجعل face_shape يساوي none، والحقول الأخرى unknown، واكتب في notes سبباً قصيراً بالعربية.\n" +
  "اكتب notes جملة عربية واحدة قصيرة تصف ما تراه في الوجه والشعر، بلا مبالغة ولا تخمين.";

const ANALYSE_SCHEMA = {
  type: "object",
  properties: {
    face_shape: { type: "string", enum: ["oval", "round", "square", "rectangle", "heart", "none"] },
    hair_texture: { type: "string", enum: ["curly", "wavy", "straight", "unknown"] },
    hair_volume: { type: "string", enum: ["thick", "medium", "thin", "unknown"] },
    hair_length: { type: "string", enum: ["short", "medium", "long", "unknown"] },
    hairline: { type: "string", enum: ["normal", "receding", "high", "unknown"] },
    beard: { type: "string", enum: ["none", "stubble", "short", "full", "unknown"] },
    age_band: { type: "string", enum: ["young", "adult", "older", "unknown"] },
    notes: { type: "string" },
  },
  required: ["face_shape", "hair_texture", "hair_volume", "hair_length", "hairline", "beard", "age_band", "notes"],
};

const SALON_MODELS = [
  "gemini-3.1-flash-image",
  "gemini-3.1-flash-lite-image",
  "gemini-2.5-flash-image",
  "gemini-3.1-flash-image-preview",
  "gemini-3-pro-image",
];

// The prompt lives on the server: the wording can be improved without shipping a new APK.
// One sentence per cut, English, describing only the hair.
const SALON_CUTS = {
  low_fade: "a low fade: the back and sides cut very short with a smooth gradient starting just above the ears, blended up into about two centimetres of length on top, natural matte finish",
  mid_fade: "a mid fade: the back and sides cut short with the gradient starting at temple height, blended into a slightly longer textured top brushed up and forward",
  high_fade: "a high fade: the back and sides cut very short with the gradient starting high on the head, a crisp line, with a short textured top",
  skin_fade: "a skin fade: the sides taken down to the skin at the bottom and blended upward into a short top, very clean edges",
  crew: "a short crew cut: even short hair all over, slightly longer at the front, combed forward, no parting",
  buzz: "a single-length buzz cut, very short all over, following the shape of the head",
  french_crop: "a French crop: short tapered sides with a short straight fringe brushed forward across the forehead",
  side_part: "a classic side part: neatly combed, a clean parting on one side, about four centimetres on top, tapered sides",
  pompadour: "a pompadour: the front lifted up and back in a smooth wave, short tapered sides, a light gloss",
  quiff: "a textured quiff: the front lifted up and slightly back, the sides shorter, a soft matte texture",
  slick_back: "slicked back hair: combed straight back from the forehead with a light shine, short at the sides",
  textured_top: "a textured crop on top with short faded sides: choppy layered lengths on top for movement",
  curly_top: "natural curls kept on top with the sides cut short: the curl pattern visible and shaped, not flattened",
  wavy_medium: "medium-length wavy hair, about six centimetres, swept to one side with the sides tucked, natural waves",
  undercut: "an undercut: the sides and back clipped very short with a hard disconnection from a longer top swept to one side",
  cover_line: "hair kept long enough to cover a receding hairline: a soft forward fringe with the sides short, the hairline hidden",
};

const SALON_PROMPT_HEAD =
  "Edit this photograph of a man. Keep his face exactly as it is: the same eyes, nose, mouth, " +
  "jawline, skin, facial hair, expression, head angle, background, framing and lighting. " +
  "Change only the hair on his head. The new hairstyle is ";
const SALON_PROMPT_TAIL =
  ". The result must look like a real photograph of the same man after a haircut, not a different person. " +
  "Do not add glasses, earrings, hats or new clothing. Do not change his skin tone or his age.";

function cfg(env, key) {
  const name = String(key).replace(/([A-Z])/g, "_$1").toUpperCase();
  const n = Number(env ? env[name] : undefined);
  return Number.isFinite(n) && n > 0 ? n : CONFIG[key];
}

function json(value, status, headers) {
  return new Response(JSON.stringify(value), {
    status: status || 200,
    headers: Object.assign({ "content-type": "application/json; charset=utf-8", "cache-control": "no-store" }, headers || {}),
  });
}

async function sha256Hex(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function randomHex(bytes) {
  const buf = new Uint8Array(bytes);
  crypto.getRandomValues(buf);
  return [...buf].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function damascusParts(date) {
  const fmt = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Damascus",
    hour12: false,
    year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", second: "2-digit",
  });
  const parts = {};
  for (const part of fmt.formatToParts(date)) parts[part.type] = part.value;
  return parts;
}

function damascusDay(date) {
  const p = damascusParts(date);
  return `${p.year}-${p.month}-${p.day}`;
}

function minuteBucket(date) {
  const p = damascusParts(date);
  return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}`;
}

function secondsToMidnight(date) {
  const p = damascusParts(date);
  const h = Number(p.hour) % 24;
  const elapsed = h * 3600 + Number(p.minute) * 60 + Number(p.second);
  return Math.max(60, 86400 - elapsed);
}

function arabicWait(seconds) {
  const total = Math.max(60, Math.floor(seconds));
  const hours = Math.floor(total / 3600);
  const minutes = Math.round((total % 3600) / 60);
  if (hours && minutes) return `${hours} ساعة و${minutes} دقيقة`;
  if (hours) return `${hours} ساعة`;
  return `${minutes} دقيقة`;
}

function bearerToken(request) {
  const auth = request.headers.get("authorization") || "";
  return auth.replace(/^Bearer\s+/i, "").trim();
}

function apiKeys(env) {
  const sources = [env.GEMINI_API_KEY, env.GEMINI_API_KEYS];
  for (let i = 1; i <= 8; i += 1) sources.push(env["GEMINI_API_KEY_" + i]);
  const keys = [];
  for (const source of sources) {
    if (!source) continue;
    for (const part of String(source).split(/[\s,]+/)) {
      const key = part.trim();
      if (key && !keys.includes(key)) keys.push(key);
    }
  }
  return keys;
}

async function deviceFromToken(env, token) {
  if (!token || !env.DB) return null;
  const hash = await sha256Hex(token);
  const row = await env.DB.prepare(
    "SELECT id, units_per_day, units_until, revoked_at FROM devices WHERE token_hash = ?",
  ).bind(hash).first();
  if (!row || row.revoked_at) return null;
  return { deviceId: row.id };
}

async function counterValue(env, day, key) {
  const row = await env.DB.prepare("SELECT count FROM reg_daily WHERE day = ? AND key = ?").bind(day, key).first();
  return row ? Number(row.count) || 0 : 0;
}

async function bumpCounter(env, day, key, limit) {
  const res = await env.DB.prepare(
    "INSERT INTO reg_daily (day, key, count) VALUES (?, ?, 1) ON CONFLICT(day, key) DO UPDATE SET count = count + 1 WHERE count < ?",
  ).bind(day, key, limit).run();
  return res.meta && res.meta.changes > 0;
}

function salonTooMany(text, retryAfter, remaining, limit) {
  const headers = {
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
    "x-quota-remaining": String(Math.max(0, remaining)),
    "x-quota-limit": String(limit),
  };
  if (retryAfter) headers["retry-after"] = String(Math.max(1, Math.floor(retryAfter)));
  return new Response(
    JSON.stringify({
      error: "quota",
      text,
      retryAfterSeconds: retryAfter ? Math.floor(retryAfter) : null,
      remaining: Math.max(0, remaining),
    }),
    { status: 429, headers },
  );
}

async function callGeminiImage(version, key, model, payload, budgetMs) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), Math.max(1_000, budgetMs));
  try {
    const response = await fetch(
      `https://generativelanguage.googleapis.com/${version}/models/${model}:generateContent`,
      {
        method: "POST",
        headers: { "content-type": "application/json", "x-goog-api-key": key },
        body: payload,
        signal: controller.signal,
      },
    );
    const raw = await response.text();
    if (!response.ok) return { ok: false, status: response.status, detail: raw.slice(0, 4000) };
    let data;
    try {
      data = JSON.parse(raw);
    } catch (error) {
      return { ok: false, status: 502, detail: raw.slice(0, 500) };
    }
    const parts = (data && data.candidates && data.candidates[0] && data.candidates[0].content && data.candidates[0].content.parts) || [];
    const imagePart = parts.find((part) => part.inlineData || part.inline_data);
    const inline = imagePart ? (imagePart.inlineData || imagePart.inline_data) : null;
    if (!inline || !inline.data) {
      const said = parts.map((part) => part.text || "").join(" ").slice(0, 400);
      const finish = (data && data.candidates && data.candidates[0] && data.candidates[0].finishReason) || "";
      return { ok: false, status: 502, detail: ("no image; finish=" + finish + "; " + said).slice(0, 4000) };
    }
    return {
      ok: true,
      image: inline.data,
      mime: inline.mimeType || inline.mime_type || "image/png",
      usage: (data && data.usageMetadata) || {},
    };
  } catch (error) {
    const aborted = error && error.name === "AbortError";
    return { ok: false, status: aborted ? 504 : 502, detail: String(error).slice(0, 300) };
  } finally {
    clearTimeout(timer);
  }
}

async function registerDevice(request, env) {
  if (!env.DB) return json({ error: "unavailable", text: "الخدمة غير مهيأة بعد." }, 503);
  const now = new Date();
  const day = damascusDay(now);
  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  const ipOk = await bumpCounter(env, day, "salon:ip:" + ip, cfg(env, "registrationsPerIpDay"));
  if (!ipOk) {
    return salonTooMany("جرّبت تسجيل أجهزة كثيرة من نفس الشبكة اليوم. جرّب بكرا.", secondsToMidnight(now), 0, cfg(env, "salonPerDay"));
  }
  const totalOk = await bumpCounter(env, day, "salon:all", cfg(env, "registrationsPerDay"));
  if (!totalOk) {
    return salonTooMany("التسجيل متوقف اليوم. جرّب بكرا.", secondsToMidnight(now), 0, cfg(env, "salonPerDay"));
  }
  const deviceId = randomHex(16);
  const token = randomHex(32);
  const tokenHash = await sha256Hex(token);
  await env.DB.prepare(
    "INSERT INTO devices (id, token_hash, created_at, units_per_day, units_until) VALUES (?, ?, ?, ?, NULL)",
  ).bind(deviceId, tokenHash, now.toISOString(), cfg(env, "salonPerDay")).run();
  return json({
    deviceId,
    token,
    unitsPerDay: cfg(env, "salonPerDay"),
    text: `تم التسجيل. حصتك ${cfg(env, "salonPerDay")} صورة يومياً.`,
  }, 200);
}

async function serveQuota(request, env) {
  const device = await deviceFromToken(env, bearerToken(request));
  if (!device) return json({ error: "unauthorized", text: "الجهاز غير مسجّل." }, 401);
  const now = new Date();
  const day = damascusDay(now);
  const limit = cfg(env, "salonPerDay");
  const used = await counterValue(env, day, "salon:" + device.deviceId);
  const remaining = Math.max(0, limit - used);
  return json({
    limit,
    used,
    remaining,
    resetsInSeconds: secondsToMidnight(now),
    text: remaining > 0
      ? `باقي لك ${remaining} صورة اليوم من ${limit}.`
      : `خلصت حصتك اليومية (${limit} صورة). بتتجدد بعد ${arabicWait(secondsToMidnight(now))}.`,
  }, 200, { "x-quota-remaining": String(remaining), "x-quota-limit": String(limit) });
}

async function listImageModels(env) {
  const keys = apiKeys(env);
  if (!keys.length) return { ok: false, detail: "no key configured" };
  let last = "no attempt";
  for (const version of ["v1beta", "v1"]) {
    const response = await fetch(
      `https://generativelanguage.googleapis.com/${version}/models?pageSize=1000`,
      { headers: { "x-goog-api-key": keys[0] } },
    );
    const raw = await response.text();
    if (!response.ok) {
      last = version + " " + response.status + " " + raw.slice(0, 300);
      continue;
    }
    let data;
    try {
      data = JSON.parse(raw);
    } catch (error) {
      last = version + " bad json";
      continue;
    }
    const found = [];
    for (const model of data.models || []) {
      const name = String(model.name || "").replace(/^models\//, "");
      const methods = model.supportedGenerationMethods || [];
      if (!/image/i.test(name)) continue;
      if (!methods.includes("generateContent")) continue;
      found.push(name);
    }
    if (found.length) return { ok: true, version, models: found };
    last = version + " no image model in list (" + String((data.models || []).length) + " models)";
  }
  return { ok: false, detail: last };
}

async function serveStyle(request, env) {
  if (!env.DB) return json({ error: "unavailable", text: "الخدمة غير مهيأة بعد. جرّب بعد قليل." }, 503);
  const device = await deviceFromToken(env, bearerToken(request));
  if (!device) return json({ error: "unauthorized", text: "الجهاز غير مسجّل. أعد تشغيل التطبيق." }, 401);

  let body;
  try {
    body = await request.json();
  } catch (error) {
    return json({ error: "bad_json", text: "الطلب غير مقبول." }, 400);
  }

  if (body.mode === "models") {
    const listed = await listImageModels(env);
    return json(listed, listed.ok ? 200 : 502);
  }

  const cutId = String(body.cut || "").trim();
  if (cutId && !SALON_CUTS[cutId]) {
    return json({ error: "bad_cut", text: "القصة غير معروفة.", cuts: Object.keys(SALON_CUTS) }, 400);
  }
  const rawImage = typeof body.image === "string" ? body.image : "";
  const image = rawImage.replace(/^data:[^,]*,/, "").replace(/\s+/g, "");
  if (!image) return json({ error: "bad_image", text: "لم تصل صورة." }, 400);
  if (image.length > cfg(env, "salonMaxBytes") * 1.4) {
    return json({ error: "too_large", text: "الصورة كبيرة. جرّب تصويراً أقرب." }, 413);
  }

  const now = new Date();
  const day = damascusDay(now);
  const limit = cfg(env, "salonPerDay");
  const counterKey = "salon:" + device.deviceId;
  const usedBefore = await counterValue(env, day, counterKey);
  const remainingBefore = Math.max(0, limit - usedBefore);

  const rateKey = "salonrate:" + device.deviceId;
  const bucket = minuteBucket(now);
  await env.DB.prepare(
    "INSERT INTO rate_minute (bucket, device_id, count) VALUES (?, ?, 0) ON CONFLICT(bucket, device_id) DO NOTHING",
  ).bind(bucket, rateKey).run();
  const rate = await env.DB.prepare(
    "UPDATE rate_minute SET count = count + 1 WHERE bucket = ? AND device_id = ? RETURNING count",
  ).bind(bucket, rateKey).first();
  if (rate && Number(rate.count) > cfg(env, "salonPerMinute")) {
    return salonTooMany("طلبات كثيرة بسرعة. استنى دقيقة وجرّب.", 60, remainingBefore, limit);
  }

  const globalKey = "salon:global";
  const globalUsed = await counterValue(env, day, globalKey);
  if (globalUsed >= cfg(env, "salonGlobalPerDay")) {
    return salonTooMany(
      `وصلت الخدمة حدّها اليومي. بترجع بعد ${arabicWait(secondsToMidnight(now))}.`,
      secondsToMidnight(now), remainingBefore, limit,
    );
  }

  const allowed = await bumpCounter(env, day, counterKey, limit);
  if (!allowed) {
    return salonTooMany(
      `خلصت حصتك اليومية من تجريب القصص (${limit} صورة). بتتجدد بعد ${arabicWait(secondsToMidnight(now))}.`,
      secondsToMidnight(now), 0, limit,
    );
  }
  await bumpCounter(env, day, globalKey, cfg(env, "salonGlobalPerDay"));
  const remaining = Math.max(0, limit - (usedBefore + 1));

  const prompt = SALON_PROMPT_HEAD + (SALON_CUTS[cutId] || SALON_CUTS.low_fade) + SALON_PROMPT_TAIL;
  const payload = JSON.stringify({
    contents: [{ parts: [
      { text: prompt },
      { inline_data: { mime_type: "image/jpeg", data: image } },
    ] }],
    generationConfig: { responseModalities: ["IMAGE"], temperature: 0.4 },
  });
  const plainPayload = JSON.stringify({
    contents: [{ parts: [
      { text: prompt },
      { inline_data: { mime_type: "image/jpeg", data: image } },
    ] }],
  });

  const keys = apiKeys(env);
  if (!keys.length) return json({ error: "unconfigured", text: "الخدمة غير مهيأة بعد." }, 503);

  const started = Date.now();
  const left = () => cfg(env, "salonMs") - (Date.now() - started);
  const attempts = [];
  let last = "no attempt";

  for (const model of SALON_MODELS) {
    for (const version of ["v1beta", "v1"]) {
      if (left() < 3_000) break;
      for (const key of keys) {
        if (left() < 3_000) break;
        const budget = Math.min(cfg(env, "salonModelMs"), left());
        let attempt = await callGeminiImage(version, key, model, payload, budget);
        if (!attempt.ok && attempt.status === 400) {
          attempt = await callGeminiImage(version, key, model, plainPayload, budget);
        }
        if (attempt.ok) {
          return json(
            { image: attempt.image, mime: attempt.mime, model, remaining, limit, ms: Date.now() - started },
            200,
            {
              "x-quota-remaining": String(remaining),
              "x-quota-limit": String(limit),
              "x-salon-ms": String(Date.now() - started),
            },
          );
        }
        last = model + " " + version + " " + attempt.status + ": " + (attempt.detail || "");
        attempts.push({ model, version, status: attempt.status, detail: String(attempt.detail || "").slice(0, 3000) });
        if (attempt.status === 400) break;
        if (attempt.status === 404) break;
        if (attempt.status === 429) continue;
      }
    }
  }

  return json(
    { error: "upstream", text: "تعذّر تجهيز الصورة الآن. جرّب بعد قليل.", detail: last, attempts, remaining, limit },
    502,
    { "x-quota-remaining": String(remaining), "x-quota-limit": String(limit) },
  );
}


async function callGeminiText(version, key, model, payload, budgetMs) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), Math.max(1_000, budgetMs));
  try {
    const response = await fetch(
      `https://generativelanguage.googleapis.com/${version}/models/${model}:generateContent`,
      { method: "POST", headers: { "content-type": "application/json", "x-goog-api-key": key }, body: payload, signal: controller.signal },
    );
    const raw = await response.text();
    if (!response.ok) return { ok: false, status: response.status, detail: raw.slice(0, 600) };
    let data;
    try {
      data = JSON.parse(raw);
    } catch (error) {
      return { ok: false, status: 502, detail: raw.slice(0, 600) };
    }
    const text = ((data.candidates && data.candidates[0] && data.candidates[0].content && data.candidates[0].content.parts) || [])
      .map((part) => part.text || "").join("").trim();
    if (!text) return { ok: false, status: 502, detail: "empty" };
    return { ok: true, text };
  } catch (error) {
    const aborted = error && error.name === "AbortError";
    return { ok: false, status: aborted ? 504 : 502, detail: String(error).slice(0, 300) };
  } finally {
    clearTimeout(timer);
  }
}

async function serveAnalyse(request, env) {
  if (!env.DB) return json({ error: "unavailable", text: "الخدمة غير مهيأة بعد. جرّب بعد قليل." }, 503);
  const device = await deviceFromToken(env, bearerToken(request));
  if (!device) return json({ error: "unauthorized", text: "الجهاز غير مسجّل. أعد تشغيل التطبيق." }, 401);

  let body;
  try {
    body = await request.json();
  } catch (error) {
    return json({ error: "bad_json", text: "الطلب غير مقبول." }, 400);
  }
  const rawImage = typeof body.image === "string" ? body.image : "";
  const image = rawImage.replace(/^data:[^,]*,/, "").replace(/\s+/g, "");
  if (!image) return json({ error: "bad_image", text: "لم تصل صورة." }, 400);
  if (image.length > cfg(env, "salonMaxBytes") * 1.4) {
    return json({ error: "too_large", text: "الصورة كبيرة. جرّب صورة أصغر." }, 413);
  }

  const now = new Date();
  const day = damascusDay(now);
  const limit = cfg(env, "analysePerDay");
  const counterKey = "analyse:" + device.deviceId;
  const usedBefore = await counterValue(env, day, counterKey);

  const rateKey = "analyserate:" + device.deviceId;
  const bucket = minuteBucket(now);
  await env.DB.prepare(
    "INSERT INTO rate_minute (bucket, device_id, count) VALUES (?, ?, 0) ON CONFLICT(bucket, device_id) DO NOTHING",
  ).bind(bucket, rateKey).run();
  const rate = await env.DB.prepare(
    "UPDATE rate_minute SET count = count + 1 WHERE bucket = ? AND device_id = ? RETURNING count",
  ).bind(bucket, rateKey).first();
  if (rate && Number(rate.count) > cfg(env, "analysePerMinute")) {
    return salonTooMany("طلبات كثيرة بسرعة. استنى دقيقة وجرّب.", 60, Math.max(0, limit - usedBefore), limit);
  }
  const globalKey = "analyse:global";
  const globalUsed = await counterValue(env, day, globalKey);
  if (globalUsed >= cfg(env, "analyseGlobalPerDay")) {
    return salonTooMany(
      `وصلت خدمة التحليل حدّها اليومي. بترجع بعد ${arabicWait(secondsToMidnight(now))}.`,
      secondsToMidnight(now), Math.max(0, limit - usedBefore), limit,
    );
  }
  const allowed = await bumpCounter(env, day, counterKey, limit);
  if (!allowed) {
    return salonTooMany(
      `خلصت حصتك اليومية من التحليل (${limit} صورة). بتتجدد بعد ${arabicWait(secondsToMidnight(now))}.`,
      secondsToMidnight(now), 0, limit,
    );
  }
  await bumpCounter(env, day, globalKey, cfg(env, "analyseGlobalPerDay"));
  const remaining = Math.max(0, limit - (usedBefore + 1));

  const payload = JSON.stringify({
    contents: [{ parts: [{ text: ANALYSE_PROMPT }, { inline_data: { mime_type: "image/jpeg", data: image } }] }],
    generationConfig: {
      temperature: 0,
      maxOutputTokens: 400,
      responseMimeType: "application/json",
      responseSchema: ANALYSE_SCHEMA,
    },
  });

  const keys = apiKeys(env);
  if (!keys.length) return json({ error: "unconfigured", text: "الخدمة غير مهيأة بعد." }, 503);
  const started = Date.now();
  const attempts = [];
  let last = "no attempt";
  for (const model of ANALYSE_MODELS) {
    for (const version of ["v1beta", "v1"]) {
      if (Date.now() - started > cfg(env, "analyseMs") - 1_500) break;
      for (const key of keys) {
        const budget = Math.min(cfg(env, "analyseModelMs"), cfg(env, "analyseMs") - (Date.now() - started));
        if (budget < 1_500) break;
        const attempt = await callGeminiText(version, key, model, payload, budget);
        if (attempt.ok) {
          let parsed = null;
          try {
            parsed = JSON.parse(attempt.text);
          } catch (error) {
            parsed = null;
          }
          if (parsed) {
            return json({ face: parsed, model, remaining, limit, ms: Date.now() - started }, 200, {
              "x-quota-remaining": String(remaining), "x-quota-limit": String(limit),
            });
          }
          last = "unparsable: " + attempt.text.slice(0, 200);
          continue;
        }
        last = model + " " + version + " " + attempt.status + ": " + String(attempt.detail || "").slice(0, 200);
        attempts.push({ model, version, status: attempt.status, detail: String(attempt.detail || "").slice(0, 200) });
        if (attempt.status === 400) break;
        if (attempt.status === 404) break;
      }
    }
  }
  return json({ error: "upstream", text: "تعذّر تحليل الصورة الآن. جرّب بعد قليل.", detail: last, attempts, remaining, limit }, 502);
}


// ---- release download for the barbershop app (its own path; /nawal/ is untouched) ----
// The APK itself lives on the app's GitHub release; this only hands it to a phone that cannot take
// a file over WhatsApp. The path can never collide with Ibsar's releases.
// The asset name is fixed on every release (AbuJawad.apk), so this route follows the newest release
// by itself and never needs redeploying when a version ships.
const APP_REPO = "hasan-bl/abujawad";
const APP_APK = "AbuJawad.apk";

async function serveApp(request, url) {
  const name = (url.pathname.split("/").pop() || "").trim();
  let file;
  if (name === "latest.apk") file = APP_APK;
  else if (/^AbuJawad(-[0-9]{1,3}(\.[0-9]{1,3}){1,3})?\.apk$/.test(name)) file = APP_APK;
  else return json({ error: "not_found", text: "الملف غير موجود." }, 404);

  const source = `https://github.com/${APP_REPO}/releases/latest/download/${file}`;
  const headers = {};
  const range = request.headers.get("range");
  if (range) headers["range"] = range;
  const upstream = await fetch(source, { headers, redirect: "follow" });
  if (upstream.status !== 200 && upstream.status !== 206) {
    return json({ error: "unavailable", text: "الملف غير متوفر الآن. جرّب بعد قليل." }, 502);
  }
  const out = new Headers();
  out.set("content-type", "application/vnd.android.package-archive");
  out.set("content-disposition", `attachment; filename="${file}"`);
  out.set("cache-control", "public, max-age=60");
  const length = upstream.headers.get("content-length");
  if (length) out.set("content-length", length);
  const contentRange = upstream.headers.get("content-range");
  if (contentRange) out.set("content-range", contentRange);
  out.set("accept-ranges", "bytes");
  return new Response(upstream.body, { status: upstream.status, headers: out });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" || request.method === "HEAD") {
      if (url.pathname.startsWith("/abujawad/")) return serveApp(request, url);
      if (url.pathname === "/quota") return serveQuota(request, env);
      return json({ ok: true });
    }
    if (request.method !== "POST") return json({ error: "method" }, 405);
    if (url.pathname === "/register") return registerDevice(request, env);
    if (url.pathname === "/style") return serveStyle(request, env);
    if (url.pathname === "/analyse") return serveAnalyse(request, env);
    if (url.pathname === "/models") {
      const device = await deviceFromToken(env, bearerToken(request));
      if (!device) return json({ error: "unauthorized", text: "الجهاز غير مسجّل." }, 401);
      const listed = await listImageModels(env);
      return json(listed, listed.ok ? 200 : 502);
    }
    return json({ error: "not_found" }, 404);
  },
};
