export async function onRequestGet() {
  return new Response(JSON.stringify({ ok: true, app: "SEMSEM AI", version: "1.0.0" }), {
    headers: { "Content-Type": "application/json; charset=utf-8", "Access-Control-Allow-Origin": "*" }
  });
}
