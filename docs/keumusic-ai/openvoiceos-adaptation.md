# Keu IA — adaptação para OpenVoiceOS

## Estado

Esta branch prepara a migração do agente antigo para OpenVoiceOS sem alterar a branch oficial atual.

- Base: `041329bdcb0a0e1f9a43fb79f98002278c30bfce`
- Branch isolada: `feature/keu-ia-openvoiceos-adapter`
- Identidade mantida no Android: **Keu IA**
- Recursos protegidos: player, rádio, Keu Tube, KeuTV90, letras e filtros de conteúdo.

## Decisão de arquitetura

OpenVoiceOS não é uma biblioteca Android nem deve ser empacotado dentro do APK. Ele roda como serviço em um computador, mini-PC, Raspberry Pi ou servidor compatível. O KeuMusic será o cliente Android.

O OVOS MessageBus usa JSON sobre WebSocket e transmite as mensagens para todos os clientes conectados. A documentação upstream alerta que o barramento não possui autenticação/autorização e deve permanecer privado, vinculado a localhost. **O APK não deve conectar diretamente a uma porta MessageBus exposta na internet ou numa rede pública.**

Para acesso remoto, a arquitetura deve usar um gateway autenticado compatível com HiveMind (ou um gateway HTTPS/WSS próprio, com autenticação e TLS), mantendo o MessageBus privado no servidor.

## Fluxo proposto

1. O usuário ativa a única opção **Integração KeuMusic IA**.
2. O app verifica se o serviço/gateway OVOS está pareado e disponível.
3. O Android captura a fala localmente e envia somente a transcrição autorizada.
4. O gateway encaminha a mensagem ao pipeline de intents/skills do OVOS.
5. A resposta textual retorna ao app; a voz é reproduzida pelo mecanismo de fala configurado para Keu IA.
6. Comandos de música são executados por ferramentas Kotlin explícitas do KeuMusic, nunca por código arbitrário enviado pelo modelo.
7. O app mantém o estado de reprodução e evita interromper música/vídeo com falas longas.

## Mensagens e sessão

O protocolo OVOS usa mensagens JSON com `type`, `data` e `context`. O fluxo documentado para texto é `ovos.utterance.handle`; respostas faladas podem chegar como `ovos.utterance.speak`. A sessão do app deve ser persistida e devolvida em cada mensagem, e respostas devem ser filtradas pelo identificador de sessão do KeuMusic.

A implementação Kotlin deve ter:
- uma interface de transporte independente da UI;
- conexão WSS autenticada e reconexão com backoff;
- timeout, cancelamento e tratamento de desconexão;
- filtro de sessão para impedir misturar respostas de outros clientes;
- nenhum token/chave embutido no APK;
- testes unitários para serialização, sessão, timeout e reconexão.

## Papel do Rhasspy

Rhasspy pode ser avaliado como alternativa/componente de reconhecimento local, mas não será instalado como dependência Android sem uma integração suportada. A primeira etapa usa o pipeline de voz/STT do servidor OVOS; uma opção offline embarcada no telefone será avaliada separadamente para não aumentar o APK nem quebrar a captura de áudio existente.

## Migração segura do agente antigo

O módulo `jarvis-engine` e os fluxos atuais não serão apagados nesta etapa. Primeiro será criado e testado o adaptador OVOS. Depois de validar conexão, conversa, comandos locais e comportamento durante reprodução, o módulo antigo poderá ser removido em um commit separado. Ferramentas de letras, tradução e filtros de conteúdo não fazem parte do agente conversacional e devem permanecer.

## Bloqueio para integração ponta a ponta

Para concluir a conexão real é necessário um endpoint de gateway seguro (WSS/HTTPS) e o método de pareamento/token definido pelo servidor. Não usar `ws://<IP>:8181/core` exposto na rede: o MessageBus não autentica clientes.

## Referências upstream

- OpenVoiceOS MessageBus: https://github.com/OpenVoiceOS/ovos-messagebus
- Protocolo de mensagens e sessões: https://openvoiceos.github.io/beta-technical-manual/bus-service/
- Receitas de integração para clientes não Python: https://openvoiceos.github.io/beta-technical-manual/bus-recipes/
- HiveMind como camada de acesso remoto: https://github.com/OpenVoiceOS
