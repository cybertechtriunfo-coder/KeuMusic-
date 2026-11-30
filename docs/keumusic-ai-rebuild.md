# KeuMusic IA — reconstrução limpa

Esta implementação é isolada na branch rebuild/keumusic-ai-core-20261130. A branch oficial de música, rádio e vídeo é a base de referência e não recebe alterações.

## Princípios

- Construir o KeuMusic IA por módulos pequenos, com contratos explícitos e testes antes da integração visual.
- Manter a identidade e a voz masculina oficial ElevenLabs: voice ID sexRxKxholSce3sSnQb, idioma pt-BR.
- Nunca colocar API keys ou segredos ElevenLabs no APK. O aplicativo conversa apenas com um gateway HTTPS controlado.
- Não usar Android TextToSpeech, Google TTS ou Piper como substituição automática da voz oficial.
- Preservar o reconhecimento offline em português como requisito obrigatório; verificar modelo, licença, tamanho e empacotamento antes de integrá-lo.
- Não acoplar a IA ao ciclo de vida do player. Comandos de música serão executados por uma interface de ações limitada e autorizada.
- Não criar o novo holograma/avatar nesta etapa. A UI será feita depois, usando a foto de referência que o criador enviar.
- Nenhuma mudança será mesclada na branch oficial sem validação no aparelho e autorização específica.

## Arquitetura por camadas

1. Domínio (ai/core) — mensagens, requisições, respostas, falhas tipadas e contratos de provedores.
2. Roteamento de IA — ordem explícita de provedores, fallback apenas para falhas recuperáveis e mensagens seguras para o usuário.
3. Gateway remoto — contrato HTTP versionado para conversa e síntese de voz; segredos ficam no Worker/backend.
4. Voz — síntese ElevenLabs oficial, validação de áudio, foco/roteamento de áudio Android, cancelamento e estado de reprodução.
5. Entrada de voz — reconhecimento offline pt-BR, permissões, ciclo de vida e proteção contra ouvir a própria fala.
6. Ações KeuMusic — comandos permitidos para tocar, pausar, avançar, voltar, volume e navegação, com confirmação quando necessário.
7. Memória e contexto — armazenamento local mínimo, consentimento e controles para apagar dados.
8. Interface/holograma — somente após os módulos anteriores passarem nos testes; avatar será substituível e virá de referência fornecida pelo criador.

## Portões de validação

- Cada módulo deve ter testes unitários e erros observáveis.
- O gateway deve ser testado sem consumir créditos ElevenLabs; o teste real de fala exige autorização/execução controlada.
- Build verde é necessário, mas não prova áudio funcionando.
- A validação final de voz exige reprodução real no Android, incluindo rota de alto-falante/fone e interrupção.
- Nenhum APK experimental será apresentado como versão oficial.
