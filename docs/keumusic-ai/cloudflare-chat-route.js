/*
 * KeuMusic IA — route for the existing Cloudflare Worker.
 *
 * Merge this handler into the existing KeuMusic Voice V2 Worker.
 * IMPORTANT: do not replace the current Worker entry point: it already serves
 * /v1/speech through ElevenLabs. Add the route below before the existing
 * /v1/speech routing so the speech endpoint and its secrets remain untouched.
 *
 * Required Cloudflare binding:
 *   Workers AI binding name: AI
 *
 * Optional protection:
 *   Rate limiting binding name: KEU_CHAT_LIMITER
 *
 * The Android app calls:
 *   POST /v1/chat
 *   { "message": "...", "history": ["Você: ...", "KeuMusic: ..."], "language": "pt-BR" }
 *
 * Successful response:
 *   { "answer": "..." }
 */

export async function handleKeuChatRequest(request, env) {
  const corsHeaders = {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  };

  const json = (payload, status = 200) =>
    new Response(JSON.stringify(payload), { status, headers: corsHeaders });

  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }
  if (request.method !== "POST") {
    return json({ error: "method_not_allowed" }, 405);
  }
  if (!env.AI || typeof env.AI.run !== "function") {
    return json({ error: "workers_ai_binding_missing" }, 503);
  }

  try {
    const raw = await request.text();
    if (raw.length > 12_000) return json({ error: "request_too_large" }, 413);

    const body = JSON.parse(raw);
    const message = typeof body.message === "string" ? body.message.trim() : "";
    if (!message) return json({ error: "message_required" }, 400);
    if (message.length > 2_000) return json({ error: "message_too_long" }, 413);

    // Optional Cloudflare Rate Limiting binding. Configure a modest per-IP
    // limit in the dashboard before exposing the Worker publicly.
    if (env.KEU_CHAT_LIMITER && typeof env.KEU_CHAT_LIMITER.limit === "function") {
      const ip = request.headers.get("CF-Connecting-IP") || "unknown";
      const decision = await env.KEU_CHAT_LIMITER.limit({ key: ip });
      if (!decision.success) return json({ error: "rate_limited" }, 429);
    }

    const history = Array.isArray(body.history)
      ? body.history
          .filter((line) => typeof line === "string")
          .slice(-8)
          .map((line) => line.slice(0, 500))
      : [];

    const messages = [
      {
        role: "system",
        content:
          "Você é KeuMusic, também chamado de Keu, assistente virtual do aplicativo KeuMusic, criado por Cleudeson Soares. " +
          "Responda sempre em português brasileiro, de forma natural, rápida, clara e objetiva. " +
          "Seu foco principal é ajudar a pessoa a usar o KeuMusic: explicar recursos, orientar pelas abas, " +
          "ajudar com músicas, playlists, rádio, vídeos, pesquisa e configurações. Você também pode responder " +
          "perguntas gerais sobre ciência, tecnologia, história, cultura e assuntos cotidianos. " +
          "Não afirme que executou ações no aparelho: comandos de reprodução são tratados localmente pelo app. " +
          "Se não souber algo, diga isso com honestidade. Responda em texto simples, adequado para leitura em voz alta.",
      },
      ...history.map((line) => {
        const isAssistant = /^(keumusic|keu)\s*:/i.test(line);
        return {
          role: isAssistant ? "assistant" : "user",
          content: line.replace(/^(keumusic|keu|voce|você)\s*:\s*/i, "").slice(0, 500),
        };
      }),
      { role: "user", content: message },
    ];

    const result = await env.AI.run("@cf/meta/llama-3.3-70b-instruct-fp8-fast", {
      messages,
      max_tokens: 650,
      temperature: 0.45,
    });

    const answer =
      typeof result?.response === "string"
        ? result.response.trim()
        : typeof result?.result?.response === "string"
          ? result.result.response.trim()
          : "";

    if (!answer) return json({ error: "empty_ai_response" }, 502);
    return json({ answer });
  } catch (error) {
    return json(
      { error: "chat_unavailable", message: String(error?.message || error).slice(0, 180) },
      502,
    );
  }
}

/*
 * Add this branch inside the existing Worker fetch(request, env, ctx):
 *
 * const url = new URL(request.url);
 * if (url.pathname === "/v1/chat") {
 *   return handleKeuChatRequest(request, env);
 * }
 *
 * Keep the existing /v1/speech branch exactly as it is.
 */
