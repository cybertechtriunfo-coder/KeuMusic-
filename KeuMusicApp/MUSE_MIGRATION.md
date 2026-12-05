# Migração da Keu IA: Jarvis → Muse

Esta migração acontece exclusivamente na branch `rebuild/keumusic-ia-jarvis-adaptation`.
O aplicativo oficial e a branch principal não são alterados.

## Etapa concluída nesta primeira alteração

- O controlador de sessão `JarvisVoiceSession` foi substituído por `MuseVoiceSession`.
- Os eventos e estados agora pertencem ao pacote `ui.ai.muse`.
- A conversa da Keu IA passou a usar o novo controlador.
- Os testes de regressão foram transferidos para `MuseVoiceSessionTest` e o workflow foi atualizado para executá-los.
- A lógica de wake phrase, proteção contra eco, interrupção da fala e modo silencioso foi preservada para evitar regressões no comportamento do aplicativo.
- O helper de ganho adaptativo de microfone ainda contém implementação derivada do projeto J.A.R.V.I.S.; a atribuição e a licença MIT foram mantidas em `THIRD_PARTY_NOTICES.md`. Ele é um helper de áudio, não o agente/controlador de conversa.

## O que o repositório AI Muse realmente fornece

O repositório público `aimuseagent/kyutai-moshi` contém o Moshi, um modelo de diálogo falado full-duplex. A implementação PyTorch é executada por um servidor de inferência; a documentação informa que o modelo principal tem 7 bilhões de parâmetros e recomenda GPU com memória significativa (24 GB para o backend PyTorch descrito). A implementação MLX é voltada a dispositivos Apple, não a Android.

Por isso, não é seguro nem realista embutir o Moshi completo diretamente no APK do Poco X3. Também não existe neste repositório um endpoint Moshi hospedado e autenticado que o aplicativo possa chamar hoje.

## Etapa técnica adicional preparada

- O protocolo binário WebSocket oficial do servidor Moshi foi conferido no código upstream (`/api/chat`).
- Foi adicionado `MoshiWireProtocol`, que codifica pacotes Opus de entrada e decodifica handshake, áudio Opus, tokens de texto, controles, metadados, erros e ping.
- Foram adicionados testes unitários do protocolo e da correção do relógio monotônico usado pela proteção contra eco.
- Isso ainda não captura/empacota áudio Android, não abre o WebSocket de produção e não reproduz os pacotes Opus recebidos. O codec de protocolo isolado não é uma integração funcional.

## Próxima etapa necessária para a integração real

1. Disponibilizar uma instância Moshi em servidor GPU, com HTTPS e autenticação.
2. Definir e validar o protocolo de áudio em streaming entre Android e esse servidor.
3. Implementar o transporte Android e adaptar o ciclo de áudio para o formato/latência exigidos pelo Moshi.
4. Integrar as respostas ao roteador de comandos local do KeuMusic, sem perder navegação, busca, rádio e controles de reprodução.
5. Executar testes de rede, áudio, interrupção e memória no Android 13 antes de gerar APK para teste.

**Importante:** esta primeira etapa removeu a dependência do controlador de sessão Jarvis e preparou o ponto de integração Muse. Ela ainda não conecta o modelo Moshi a um servidor real; portanto, não deve ser apresentada como uma versão final com inteligência de voz Muse ativa.
