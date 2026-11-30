/**
 * KeuMusic IA Voice V2 — Cloudflare Worker
 * Speech output uses only the existing official ElevenLabs voice.
 *
 * Required Worker secrets:
 *   ELEVENLABS_API_KEY
 *   KEU_VOICE_ID = sexRxKxholSce3sSnQb
 *
 * Required binding for /v1/chat:
 *   AI (Workers AI)
 *
 * Never put ELEVENLABS_API_KEY in the Android app or this repository.
 */

const OFFICIAL_VOICE_ID = "sexRxKxholSce3sSnQb";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
  "Cache-Control": "no-store",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8" },
  });
}

function isSafeHeaderValue(value) {
  // HTTP header values must not contain control characters, CR/LF, or Unicode.
  return typeof value === "string" && value.length > 0 &&
    /^[\x21-\x7E]+$/.test(value);
}

function getSpeechConfig(env) {
  const apiKey = typeof env.ELEVENLABS_API_KEY === "string"
    ? env.ELEVENLABS_API_KEY.trim()
    : "";
  const voiceId = typeof env.KEU_VOICE_ID === "string"
    ? env.KEU_VOICE_ID.trim()
    : "";

  return {
    apiKey,
    voiceId,
    apiKeyValid: isSafeHeaderValue(apiKey),
    voiceIdValid: voiceId === OFFICIAL_VOICE_ID,
  };
}

function isMp3(bytes) {
  if (!bytes || bytes.byteLength < 256) return false;
  const b = new Uint8Array(bytes, 0, Math.min(3, bytes.byteLength));
  const id3 = b[0] === 0x49 && b[1] === 0x44 && b[2] === 0x33;
  const frame = b[0] === 0xff && (b[1] & 0xe0) === 0xe0;
  return id3 || frame;
}

async function handleSpeech(request, env) {
  if (request.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  const config = getSpeechConfig(env);
  if (!config.apiKeyValid) {
    return json({ error: "elevenlabs_api_key_missing_or_invalid" }, 503);
  }
  if (!config.voiceIdValid) {
    return json({ error: "official_voice_id_missing_or_invalid" }, 503);
  }

  let body;
  try {
    const raw = await request.text();
    if (raw.length > 16_000) return json({ error: "request_too_large" }, 413);
    body = JSON.parse(raw);
  } catch {
    return json({ error: "invalid_json" }, 400);
  }

  const text = typeof body.text === "string" ? body.text.trim() : "";
  if (!text) return json({ error: "text_required" }, 400);
  if (text.length > 4_000) return json({ error: "text_too_long" }, 413);

  let upstreamHeaders;
  try {
    // Construct headers only after strict validation, preventing Cloudflare's
    // "TypeError: Invalid header value" from reaching fetch().
    upstreamHeaders = new Headers();
    upstreamHeaders.set("xi-api-key", config.apiKey);
    upstreamHeaders.set("Content-Type", "application/json");
    upstreamHeaders.set("Accept", "audio/mpeg");
  } catch {
    return json({ error: "invalid_elevenlabs_header_configuration" }, 503);
  }

  let upstream;
  try {
    const url = "https://api.elevenlabs.io/v1/text-to-speech/" +
      encodeURIComponent(config.voiceId) +
      "/stream?output_format=mp3_44100_128";

    upstream = await fetch(url, {
      method: "POST",
      headers: upstreamHeaders,
      body: JSON.stringify({
        text,
        model_id: "eleven_flash_v2_5",
      }),
    });
  } catch {
    return json({ error: "elevenlabs_connection_failed" }, 502);
  }

  if (!upstream.ok) {
    const detail = (await upstream.text().catch(() => "")).slice(0, 220);
    return json({
      error: "elevenlabs_upstream_error",
      upstream_status: upstream.status,
      detail,
    }, 502);
  }

  const upstreamType = (upstream.headers.get("content-type") || "")
    .split(";")[0].trim().toLowerCase();
  if (upstreamType && !["audio/mpeg", "audio/mp3", "application/octet-stream"].includes(upstreamType)) {
    const detail = (await upstream.text().catch(() => "")).slice(0, 160);
    return json({
      error: "elevenlabs_returned_non_audio",
      upstream_content_type: upstreamType,
      detail,
    }, 502);
  }

  const audio = await upstream.arrayBuffer();
  if (!isMp3(audio)) {
    return json({ error: "elevenlabs_returned_invalid_mp3" }, 502);
  }

  // Only static, known-valid response headers are emitted. Do not forward
  // untrusted upstream header values into the Response constructor.
  return new Response(audio, {
    status: 200,
    headers: {
      ...CORS,
      "Content-Type": "audio/mpeg",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

async function handleChat(request, env) {
  if (request.method !== "POST") return json({ error: "method_not_allowed" }, 405);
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

    if (env.KEU_CHAT_LIMITER && typeof env.KEU_CHAT_LIMITER.limit === "function") {
      const ip = request.headers.get("CF-Connecting-IP") || "unknown";
      const decision = await env.KEU_CHAT_LIMITER.limit({ key: ip });
      if (!decision.success) return json({ error: "rate_limited" }, 429);
    }

    const history = Array.isArray(body.history)
      ? body.history.filter((line) => typeof line === "string")
          .slice(-8).map((line) => line.slice(0, 500))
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
      ...history.map((line) => ({
        role: /^(keumusic|keu)\s*:/i.test(line) ? "assistant" : "user",
        content: line.replace(/^(keumusic|keu|voce|você)\s*:\s*/i, "").slice(0, 500),
      })),
      { role: "user", content: message },
    ];

    const result = await env.AI.run("@cf/meta/llama-3.3-70b-instruct-fp8-fast", {
      messages,
      max_tokens: 650,
      temperature: 0.45,
    });
    const answer = typeof result?.response === "string"
      ? result.response.trim()
      : typeof result?.result?.response === "string"
        ? result.result.response.trim()
        : "";
    if (!answer) return json({ error: "empty_ai_response" }, 502);
    return json({ answer });
  } catch {
    return json({ error: "chat_unavailable" }, 502);
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }
    if (url.pathname === "/" || url.pathname === "/health") {
      if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
      const config = getSpeechConfig(env);
      return json({
        service: "KeuMusic IA Voice V2",
        status: "online",
        speech_configured: config.apiKeyValid && config.voiceIdValid,
        official_voice_configured: config.voiceIdValid,
      });
    }
    if (url.pathname === "/v1/speech") return handleSpeech(request, env);
    if (url.pathname === "/v1/chat") return handleChat(request, env);
    return json({ error: "not_found" }, 404);
  },
};
