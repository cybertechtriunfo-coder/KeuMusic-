# KeuMusic Web

Cliente web independente em desenvolvimento, iniciado na branch `feature/keumusic-web-client`. O APK oficial não é alterado por este projeto.

## Desenvolvimento local

```bash
cd keumusic-web
npm install
npm run dev
```

## Estado atual

- Interface inicial responsiva em português.
- Tela de conversa da Keu IA.
- Captura de voz pelo reconhecimento de fala nativo do navegador, quando disponível.
- Leitura de respostas com síntese de voz do navegador.
- Integração preparada para `POST /api/keu/chat`.

## Integração pendente

O endpoint `/api/keu/chat` ainda precisa ser implementado no servidor seguro. Ele deverá autenticar a sessão e encaminhar apenas intenções permitidas ao gateway HiveMind/OpenVoiceOS. Não exponha o MessageBus do OVOS à internet e não coloque chaves de provedores no JavaScript do navegador.

O player, Rádio KeuMusic Top, Keu Tube e KeuTV90 aparecem como módulos planejados; ainda não estão funcionais nesta primeira base.
