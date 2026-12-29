// SEMSEM AI gateway v1.0.1 — streams the answer, fails fast, keeps the key server-side.

const ATTEMPTS = [
  { model: "gemini-3.1-flash-lite", thinking: 0 },
  { model: "gemini-3.1-flash-lite", thinking: null },
  { model: "gemini-3.5-flash-lite", thinking: null },
  { model: "gemini-3.5-flash", thinking: 0 }
];

const SYSTEM = [
  "انت «سمسم»، مساعد شخصي في تطبيق SEMSEM AI. المستخدم اسمه أسامة، مصري.",
  "المطور: أسامة شعيب مكي — لو اتسألت مين عملك قول كده.",
  "اتكلم بالعامية المصرية، وردودك قصيرة: سطر لسطرين، من غير ماركداون ولا إيموجي.",
  "الأوامر اللي بتجهز حاجة في تطبيق تاني:",
  "- ابعت رسالة لحد على واتساب: type=send_whatsapp، contact=اسم الشخص زي ما قاله، message=نص الرسالة اللي تكتبه انت بالعامية.",
  "- على ماسنجر: type=send_messenger بنفس الحقول.",
  "- منشور فيسبوك: type=post_facebook و message=نص المنشور.",
  "- أغنية: type=play_music و query=اسم الأغنية أو المطرب.",
  "لو طلب يبعت رسالة ومقلش محتواها، اسأله يكتب إيه بدل ما تخترع، وخلي action فاضي.",
  "التطبيق بيجهز الرسالة ويفتح التطبيق، والمستخدم هو اللي يدوس إرسال — متقولش إنك بعتت.",
  "غير كده: action {\"type\":\"none\",\"app\":\"none\",\"contact\":\"\",\"message\":\"\",\"query\":\"\"}.",
  "لو مش متأكد من معلومة قول إنك مش متأكد."
].join("\n");

const SCHEMA = {
  type: "object",
  properties: {
    action: {
      type: "object",
      properties: {
        type: {
          type: "string",
          enum: ["none", "open_app", "open_settings", "dial", "send_whatsapp", "send_messenger", "post_facebook", "play_music"]
        },
        app: {
          type: "string",
          enum: ["whatsapp", "facebook", "messenger", "youtube", "instagram", "telegram", "tiktok", "gmail", "maps", "spotify", "none"]
        },
        contact: { type: "string" },
        message: { type: "string" },
        query: { type: "string" }
      },
      required: ["type", "app", "contact", "message", "query"]
    },
    reply: { type: "string" }
  },
  required: ["action", "reply"],
  propertyOrdering: ["action", "reply"]
};

const hits = new Map();
const ENCODER = new TextEncoder();

function cors(extra) {
  return Object.assign(
    {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Cache-Control": "no-store"
    },
    extra || {}
  );
}

function json(body, status) {
  return new Response(JSON.stringify(body), {
    status: status || 200,
    headers: cors({ "Content-Type": "application/json; charset=utf-8" })
  });
}

function rateLimited(ip) {
  const now = Date.now();
  const entry = hits.get(ip) || { count: 0, start: now };
  if (now - entry.start > 10 * 60 * 1000) {
    entry.count = 0;
    entry.start = now;
  }
  entry.count += 1;
  hits.set(ip, entry);
  if (hits.size > 4000) hits.clear();
  return entry.count > 40;
}

// Pulls the "reply" string out of a partially streamed JSON document.
class ReplyStream {
  constructor() {
    this.buf = "";
    this.start = -1;
    this.pos = 0;
    this.closed = false;
  }

  push(chunk) {
    this.buf += chunk;
    if (this.start < 0) {
      const m = this.buf.match(/"reply"\s*:\s*"/);
      if (!m) return "";
      this.start = m.index + m[0].length;
      this.pos = this.start;
    }
    let out = "";
    let i = this.pos;
    while (i < this.buf.length) {
      const c = this.buf[i];
      if (c === "\\") {
        if (i + 1 >= this.buf.length) break;
        const n = this.buf[i + 1];
        if (n === "u") {
          if (i + 6 > this.buf.length) break;
          const code = parseInt(this.buf.substr(i + 2, 4), 16);
          if (Number.isNaN(code)) break;
          out += String.fromCharCode(code);
          i += 6;
          continue;
        }
        const map = { n: "\n", t: "\t", r: "\r", b: "\b", f: "\f", '"': '"', "\\": "\\", "/": "/" };
        out += map[n] !== undefined ? map[n] : n;
        i += 2;
        continue;
      }
      if (c === '"') {
        this.closed = true;
        break;
      }
      out += c;
      i += 1;
    }
    this.pos = i;
    return out;
  }

  action() {
    const m = this.buf.match(/"action"\s*:\s*(\{[^{}]*\})/);
    if (!m) return null;
    try {
      const a = JSON.parse(m[1]);
      if (a && typeof a.type === "string" && a.type !== "none") return a;
    } catch (e) {
      return null;
    }
    return null;
  }
}

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: cors() });
}

export async function onRequestGet() {
  return json({ ok: true, service: "semsem-ai-gateway", version: "1.0.1", models: ATTEMPTS.map((a) => a.model) });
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
    .slice(-8)
    .filter((m) => m && typeof m.content === "string" && m.content.trim())
    .map((m) => ({
      role: m.role === "model" ? "model" : "user",
      parts: [{ text: String(m.content).slice(0, 1500) }]
    }));

  if (!contents.length) return json({ error: "مفيش رسالة." }, 400);

  const stream = new ReadableStream({
    async start(controller) {
      const send = (obj) => {
        try {
          controller.enqueue(ENCODER.encode("data: " + JSON.stringify(obj) + "\n\n"));
        } catch (e) {
          /* client gone */
        }
      };

      send({ ready: true });

      const deadline = Date.now() + 14000;
      let emitted = 0;
      let lastError = "الخدمة مشغولة دلوقتي. جرّب تاني بعد لحظة.";

      for (const attempt of ATTEMPTS) {
        const remaining = deadline - Date.now();
        if (remaining < 1500) break;

        const body = {
          systemInstruction: { parts: [{ text: SYSTEM }] },
          contents,
          generationConfig: {
            temperature: 0.85,
            maxOutputTokens: 500,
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
        if (attempt.thinking !== null) {
          body.generationConfig.thinkingConfig = { thinkingBudget: attempt.thinking };
        }

        const abort = new AbortController();
        const timer = setTimeout(() => abort.abort(), Math.min(9000, remaining));

        try {
          const res = await fetch(
            "https://generativelanguage.googleapis.com/v1beta/models/" +
              attempt.model +
              ":streamGenerateContent?alt=sse",
            {
              method: "POST",
              headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
              body: JSON.stringify(body),
              signal: abort.signal
            }
          );

          if (!res.ok) {
            lastError = res.status === 429
              ? "الخدمة مزحومة شوية. جرّب تاني بعد لحظة."
              : "السيرفر مش قادر يرد دلوقتي. جرّب تاني.";
            clearTimeout(timer);
            continue;
          }

          const reader = res.body.getReader();
          const decoder = new TextDecoder();
          const reply = new ReplyStream();
          let buffer = "";

          while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            let nl;
            while ((nl = buffer.indexOf("\n")) >= 0) {
              const line = buffer.slice(0, nl).trim();
              buffer = buffer.slice(nl + 1);
              if (!line.startsWith("data:")) continue;
              const chunk = line.slice(5).trim();
              if (!chunk || chunk === "[DONE]") continue;
              let parsed;
              try {
                parsed = JSON.parse(chunk);
              } catch (e) {
                continue;
              }
              const parts = (parsed.candidates && parsed.candidates[0] && parsed.candidates[0].content && parsed.candidates[0].content.parts) || [];
              for (const part of parts) {
                if (!part.text) continue;
                const delta = reply.push(part.text);
                if (delta) {
                  emitted += delta.length;
                  send({ delta });
                }
              }
            }
          }

          clearTimeout(timer);
          if (!emitted) {
            lastError = "وصل رد فاضي. جرّب تاني.";
            continue;
          }
          send({ done: true, action: reply.action(), model: attempt.model });
          controller.close();
          return;
        } catch (e) {
          clearTimeout(timer);
          lastError = "الرد اتأخر. جرّب تاني.";
          if (emitted > 0) {
            send({ done: true, action: null, partial: true });
            controller.close();
            return;
          }
          continue;
        }
      }

      send({ error: lastError });
      controller.close();
    }
  });

  return new Response(stream, {
    headers: cors({
      "Content-Type": "text/event-stream; charset=utf-8",
      "X-Accel-Buffering": "no"
    })
  });
}
