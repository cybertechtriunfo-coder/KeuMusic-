# KeuMusic IA — adaptação do projeto J.A.R.V.I.S.

Upstream: https://github.com/adewaskar/jarvis
Upstream license: MIT (retain LICENSE and attribution when redistributing adapted source).
Upstream tree inspected: 9ae5ec846b6b20a17b2d264e699d6234c4284b23

## Objetivo

Portar o conjunto de experiências do J.A.R.V.I.S. para o KeuMusic IA sem substituir o aplicativo Android, sem adicionar o servidor desktop do upstream ao APK e sem alterar o KeuMusic oficial.

## Estratégia de portabilidade

| Upstream | Destino Android |
| --- | --- |
| src/scene (Three.js / React Three Fiber) | Compose Canvas/RenderEffect ou cena OpenGL ES isolada, dimensionada como holograma flutuante |
| src/ui (HUD, Panels, Boot, Effects) | Componentes Jetpack Compose e animações nativas |
| src/lib/voice.ts, vad.ts, audio.ts | Adaptadores para o reconhecimento offline já existente e pipeline Android; preservar voz ElevenLabs configurada no KeuMusic |
| src/lib/tts.ts, kokoro.ts | Camada TTS intercambiável; não trocar a voz oficial sem autorização |
| src/lib/brain.ts, capabilities.ts | Ferramentas do KeuMusic IA, com permissões Android explícitas |
| src/lib/music.ts | Integrar com player, rádio e KeuTube existentes |
| bridge/*, MCP, Chrome, filesystem, camera | NÃO portar para o APK; substituir por APIs Android com escopo mínimo e consentimento |
| scripts/*, Vite, package.json | Ferramentas exclusivas do upstream web/desktop; não entram no APK |

## Restrições obrigatórias

- Branch isolada: `rebuild/keumusic-ia-jarvis-adaptation`.
- Não fazer merge na main nem substituir o APK oficial.
- Preservar o applicationId separado da build IA.
- Manter o holograma compacto, arrastável, redimensionável e oculto durante vídeos.
- Manter reconhecimento offline em português e integração de voz existente.
- Não copiar segredos, credenciais, tokens, .env ou configurações locais.
- Não incluir bridge de controle do computador, execução arbitrária de shell, acesso amplo a arquivos ou servidores MCP no aplicativo.
- Preservar atribuições e licença MIT do upstream. Áudios upstream têm créditos/licença separados e não devem ser redistribuídos sem validar os termos individualmente.

## Fases

1. Mapear os componentes upstream e dependências Android existentes.
2. Portar primeiro HUD, reator, partículas e boot visual para Compose/Android.
3. Portar VAD/interrupção de fala para o pipeline Android sem substituir o reconhecimento offline.
4. Conectar comandos seguros ao player, rádio, KeuTube e navegação.
5. Testar em build separada e corrigir regressões antes de qualquer proposta de merge.

Este documento registra a arquitetura de adaptação; não afirma que o código upstream já foi portado ou validado no dispositivo.
