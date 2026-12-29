// SEMSEM AI gateway: keeps the Gemini key on the server and returns a
// small JSON contract the Android app understands: { reply, action }.

const MODELS = ["gemini-3.5-flash", "gemini-flash-latest", "gemini-3.5-flash-lite"];

const SYSTEM = [
  "انت «سمسم»، المساعد الشخصي الذكي جوه تطبيق SEMSEM AI. المستخدم اسمه أسامة، مصري.",
  "- اتكلم دايمًا بالعامية المصرية الطبيعية، بأسلوب ودود ومحترم ومختصر.",
  "- خلي الرد في حدود سطرين لثلاثة أسطر إلا لو المستخدم طلب تفصيل.",
  "- متستخدمش ماركداون (نجوم أو هاشتاج) ولا إيموجي كتير. الرد بيتم قريته بصوت عالي.",
  "- لو مش متأكد من معلومة، قول إنك مش متأكد بدل ما تخترع.",
  "- معندكش وصول للنت ولا للجهاز، لكن تقدر تطلب فتح تطبيق أو الإعدادات أو لوحة الاتصال، وبعد موافقة المستخدم التطبيق هو اللي ينفّذ.",
  "- لو المستخدم طلب يفتح تطبيق من المدعومين، املأ action بـ open_app و app بالاسم الصح.",
  "- لو طلب حاجة محتاجة تنفيذ على الموبايل ومش مدعومة، اعتذر ببساطة وقول إنها لسه مش متاحة.",
  "- لو مش طلب تنفيذ، خلي action = {\"type\":\"none\",\"app\":\"none\"}.",
  "- متقولش أبدًا إنك بعتت رسالة أو عملت مكالمة أو نفذت حاجة بنفسك."
].join("\n");

const SCHEMA = {
  type: "object",
  properties: {
    reply: { type: "string" },
    action: {
      type: "object",
      properties: {
        type: { type: "string", enum: ["none", "open_app", "open_settings", "dial"] },
        app: {
          type: "string",
          enum: ["whatsapp", "facebook", "messenger", "youtube", "instagram", "telegram", "tiktok", "gmail", "maps", "none"]
        }
      },
      required: ["type", "app"]
    }
  },
  required: ["reply", "action"]
};

const hits = new Map();

function cors() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
    "Content-Type": "application/json; charset=utf-8"
  };
}

function json(body, status) {
  return new Response(JSON.stringify(body), { status: status || 200, headers: cors() });
}

function rateLimited(ip) {
  const now = Date.now();
  const windowMs = 10 * 60 * 1000;
  const entry = hits.get(ip) || { count: 0, start: now };
  if (now - entry.start > windowMs) {
    entry.count = 0;
    entry.start = now;
  }
  entry.count += 1;
  hits.set(ip, entry);
  if (hits.size > 4000) hits.clear();
  return entry.count > 40;
}

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: cors() });
}

export async function onRequestGet() {
  return json({ ok: true, service: "semsem-ai-gateway", models: MODELS });
}

export async function onRequestPost(context) {
  const { request, env } = context;
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  if (rateLimited(ip)) return json({ error: "استخدمت التطبيق كتير في وقت قصير. استنى شوية وجرّب تاني." }, 429);

  if (!env.GEMINI_API_KEY) return json({ error: "السيرفر مش متظبط. جرّب بعد شوية." }, 500);

  let payload;
  try {
    payload = await request.json();
  } catch (e) {
    return json({ error: "الطلب مش مفهوم." }, 400);
  }

  const incoming = Array.isArray(payload && payload.messages) ? payload.messages : [];
  const contents = incoming
    .slice(-10)
    .filter((m) => m && typeof m.content === "string" && m.content.trim())
    .map((m) => ({
      role: m.role === "model" ? "model" : "user",
      parts: [{ text: String(m.content).slice(0, 2000) }]
    }));

  if (!contents.length) return json({ error: "مفيش رسالة." }, 400);

  const body = {
    systemInstruction: { parts: [{ text: SYSTEM }] },
    contents,
    generationConfig: {
      temperature: 0.85,
      maxOutputTokens: 900,
      responseMimeType: "application/json",
      responseSchema: SCHEMA
    },
    safetySettings: [
      { category: "HARM_CATEGORY_HARASSMENT", threshold: "BLOCK_MEDIUM_AND_ABOVE" },
      { category: "HARM_CATEGORY_HATE_SPEECH", threshold: "BLOCK_MEDIUM_AND_ABOVE" },
      { category: "HARM_CATEGORY_SEXUALLY_EXPLICIT", threshold: "BLOCK_MEDIUM_AND_ABOVE" },
      { category: "HARM_CATEGORY_DANGEROUS_CONTENT", threshold: "BLOCK_MEDIUM_AND_ABOVE" }
    ]
  };

  let lastError = "";
  for (const model of MODELS) {
    try {
      const res = await fetch(
        "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent",
        {
          method: "POST",
          headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
          body: JSON.stringify(body)
        }
      );

      if (!res.ok) {
        lastError = "gemini " + res.status;
        if (res.status === 429 || res.status >= 500) continue;
        const text = await res.text();
        return json({ error: "الموديل رفض الطلب (" + res.status + "). " + text.slice(0, 120) }, 502);
      }

      const data = await res.json();
      const candidate = data && data.candidates && data.candidates[0];
      const parts = (candidate && candidate.content && candidate.content.parts) || [];
      const raw = parts.map((p) => p.text || "").join("").trim();
      if (!raw) {
        lastError = "empty";
        continue;
      }

      let reply = raw;
      let action = { type: "none", app: "none" };
      try {
        const parsed = JSON.parse(raw);
        if (parsed && typeof parsed.reply === "string" && parsed.reply.trim()) reply = parsed.reply.trim();
        if (parsed && parsed.action && typeof parsed.action.type === "string") action = parsed.action;
      } catch (e) {
        // Model ignored the JSON shape; the plain text is still a usable reply.
      }

      return json({
        reply,
        action: action.type && action.type !== "none" ? action : null,
        model
      });
    } catch (e) {
      lastError = String(e && e.message ? e.message : e);
    }
  }

  return json({ error: "الخدمة مشغولة دلوقتي. جرّب تاني بعد لحظة." }, 503);
}
