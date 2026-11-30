# KeuMusic IA Voice V2 — Cloudflare Worker

This Worker powers the KeuMusic IA chat and the official ElevenLabs speech output.
It is kept outside the Android APK so the ElevenLabs API key never ships to users.

## Required Cloudflare configuration

Add these as **Worker Secrets** (not plain-text variables):

- `ELEVENLABS_API_KEY`: the ElevenLabs API key for the account that owns the existing KeuMusic voice.
- `KEU_VOICE_ID`: `sexRxKxholSce3sSnQb` (the existing official KeuMusic male voice).

Keep the existing Workers AI binding named `AI` for `/v1/chat`. The optional rate limiter binding is `KEU_CHAT_LIMITER`.

## Deploy

1. Open the Cloudflare dashboard and select Worker `keumusic-ia-voice-v2`.
2. Open **Edit code** and replace the Worker script with `worker.js`.
3. Confirm both secrets above exist. Do not paste the API key into chat, source code, or GitHub.
4. Save and deploy.

## Verify the deployment

Open:

`https://keumusic-ia-voice-v2.cybertech-triunfo.workers.dev/health`

Expected JSON includes:

```json
{
  "service": "KeuMusic IA Voice V2",
  "status": "online",
  "speech_configured": true,
  "official_voice_configured": true
}
```

Then test speech from a terminal (replace the sample text if desired):

```sh
curl -i -X POST \
  'https://keumusic-ia-voice-v2.cybertech-triunfo.workers.dev/v1/speech' \
  -H 'Content-Type: application/json' \
  -H 'Accept: audio/mpeg' \
  --data '{"text":"Olá! Eu sou o KeuMusic. Estou pronto para conversar."}' \
  --output keumusic-test.mp3
```

A successful response is HTTP 200 with `Content-Type: audio/mpeg` and a playable MP3 file.

## What this fixes

- Validates the API key before constructing the `xi-api-key` HTTP header, preventing invalid control characters from reaching `fetch()`.
- Uses only the configured official voice ID; it does not switch to Google TTS, Piper, or another ElevenLabs voice.
- Checks ElevenLabs HTTP errors and MP3 content before returning audio to Android.
- Emits only fixed, known-valid response headers rather than forwarding arbitrary upstream header values.
- Provides `/health` to verify configuration without exposing the API key or voice ID.
- Preserves the existing `/v1/chat` endpoint and Workers AI binding.
