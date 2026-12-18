export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (url.pathname !== "/api/assistant") return env.ASSETS.fetch(req);
    if (req.method !== "POST") return new Response("Method Not Allowed", { status: 405 });
    if (!env.OPENROUTER_API_KEY) return Response.json({ answer: "API key not set" }, { status: 500 });

    let message = "";
    try { ({ message } = await req.json()); }
    catch { return Response.json({ answer: "Bad request" }, { status: 400 }); }

    const r = await fetch("https://openrouter.ai/api/v1/chat/completions", {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + env.OPENROUTER_API_KEY,
        "Content-Type": "application/json",
        "X-Title": "Project Zest",
      },
      body: JSON.stringify({
        model: env.OPENROUTER_MODEL || "openrouter/auto",
        max_tokens: 800,
        messages: [{ role: "user", content: String(message).slice(0, 4000) }],
      }),
    });

    const d = await r.json().catch(() => ({}));
    if (!r.ok) {
      const why = d?.error?.message || ("HTTP " + r.status);
      return Response.json({ answer: "AI error: " + why }, { status: 502 });
    }
    return Response.json({ answer: d.choices?.[0]?.message?.content ?? "AI error: empty reply" });
  },
};
