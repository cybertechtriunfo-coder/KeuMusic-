# KeuMusic IA — reconstrução limpa

## Isolamento obrigatório

- Base desta linha: `9b3b22203228518a1e077da0284b8ac64149efa6` (base do PR #15), sem herdar as alterações experimentais de áudio/roteamento do PR.
- Branch exclusiva: `rebuild/keumusic-ia-clean-20261130`.
- O APK Release desta branch usa o applicationId `re.muwmix.yumaplayer.ia-rebuild`.
- O APK Debug desta branch usa o applicationId `re.muwmix.yumaplayer.ia-rebuild.debug`.
- A `main`, o APK oficial e os dados da instalação oficial não são modificados.
- Nenhum APK intermediário deve ser distribuído como versão pronta.

## Princípio

Reimplementar o núcleo de IA em Kotlin/Android. OpenJarvis é referência arquitetural; seu runtime Python não será embutido no Android e não será copiado como se fosse uma biblioteca Android.

## Arquitetura-alvo (interfaces substituíveis)

1. **Intelligence** — catálogo de modelos e política de seleção baseada em capacidade, memória disponível, latência e custo.
2. **Engine** — contrato único de inferência (geração, streaming, disponibilidade e cancelamento). Um backend local Android será validado antes de ser declarado funcional; Whisper/Piper são voz, não um LLM.
3. **Agents** — agente conversacional simples primeiro; orquestração e especialistas só depois que o fluxo básico estiver confiável.
4. **Tools & Memory** — ferramentas tipadas para navegação e player; memória local pesquisável, desligável e com gravação somente mediante autorização do usuário.
5. **Learning** — métricas locais de rota/latência/sucesso sem gravar conversas ou áudio por padrão.

## Voz: fluxo que precisa passar de ponta a ponta

Microfone → reconhecimento pt-BR → texto → motor de resposta → texto final → TTS → decodificação/saída de áudio → confirmação de término.

A voz oficial masculina ElevenLabs permanece a voz preferencial já configurada. Piper pt-BR é fallback offline. Não trocar a identidade vocal sem teste comparativo. O caminho de reprodução será isolado e instrumentado: HTTP/status, tipo e tamanho do payload, arquivo temporário, preparação do decoder, início, conclusão e erro. A resposta textual deve continuar visível mesmo quando o áudio falhar.

## Portões de qualidade

- Testes unitários do roteador, memória, ferramentas, cancelamento e política de fallback.
- Teste de contrato para respostas TTS vazias, HTTP não-2xx, MP3 inválido, preparação falha, conclusão e cancelamento.
- Build Debug e Release ARM64 com identificadores de pacote exclusivos.
- Teste real no Android 13/Poco X3 antes de declarar microfone, áudio ou comandos funcionais.
- A compilação verde, isoladamente, não comprova reprodução de áudio no aparelho.

## Ordem de implementação

1. Isolamento do pacote e CI (feito nesta primeira etapa).
2. Núcleo Kotlin limpo e testes unitários sem dependência da UI.
3. Pipeline de saída de áudio confiável e observável.
4. Reconhecimento pt-BR e integração da voz oficial.
5. Motor local de linguagem avaliado para o hardware-alvo; fallback remoto opcional.
6. Memória, ferramentas e agentes, cada um com permissões e testes.
7. Integração com o holograma e com os comandos do player sem reescrever o player.
