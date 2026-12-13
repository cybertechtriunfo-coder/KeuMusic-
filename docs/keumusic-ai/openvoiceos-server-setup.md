# Servidor Keu IA — OpenVoiceOS + HiveMind

Este guia prepara o servidor que atenderá o KeuMusic Android. O servidor deve rodar em uma máquina Linux separada (mini-PC, computador ou Raspberry Pi). O telefone Android é o cliente, não o host recomendado.

## Caminho recomendado

Use o instalador oficial `ovos-installer`. Ele configura o ambiente e oferece instalação guiada para Linux e Raspberry Pi. O projeto oficial lista Debian/Ubuntu e derivados, Fedora, Arch, openSUSE e outros sistemas testados.

No Linux que será o servidor:

```bash
sudo apt update
sudo apt install -y curl git sudo
sudo sh -c "$(curl -fsSL https://raw.githubusercontent.com/OpenVoiceOS/ovos-installer/main/installer.sh)"
```

O instalador é interativo. Selecione:
- Idioma: Português (Brasil), se disponível no perfil escolhido.
- Perfil: OVOS completo para o primeiro teste; perfil server/headless se a máquina não tiver microfone/alto-falante.
- Método: virtualenv para instalação simples; containers se a máquina suportar Docker/Podman e você preferir isolamento.
- Canal: stable para priorizar previsibilidade; testing apenas se precisar de recursos mais recentes.
- Telemetria: desative os envios opcionais se preferir.

As opções reais podem variar conforme sistema, arquitetura e versão do instalador. Siga as opções exibidas no próprio instalador.

## Requisitos de hardware sugeridos

- Linux 64-bit atualizado.
- Rede local estável.
- 4 GB RAM como ponto de partida para um servidor leve; mais memória é recomendada se habilitar reconhecimento e síntese locais.
- Armazenamento livre para dependências e modelos de voz. Modelos offline podem ocupar centenas de MB a vários GB.
- Microfone e alto-falante no servidor somente se ele também for atuar como dispositivo de voz físico.

Não instalar OVOS no Termux do Android como se fosse um APK. O ambiente móvel não substitui uma instalação Linux suportada.

## Acesso remoto seguro: HiveMind

O KeuMusic não deve acessar diretamente o MessageBus do OVOS. O MessageBus padrão não tem autenticação nem criptografia; nunca o exponha em `0.0.0.0`, roteador ou internet.

Instale/configure HiveMind pelo fluxo/documentação oficial do instalador. HiveMind é a camada para clientes remotos: autentica dispositivos e encaminha mensagens ao agente OVOS.

- Mantenha o MessageBus em localhost (padrão `127.0.0.1:8181`).
- Crie uma identidade/credencial exclusiva para o KeuMusic.
- Conceda somente as permissões necessárias ao cliente.
- Use TLS/WSS ou o transporte seguro documentado pelo HiveMind quando atravessar redes não confiáveis.
- Não coloque access keys, tokens ou senhas no código-fonte, APK, logs ou Git.
- Não abra a porta 8181 no roteador.

O protocolo HiveMind inclui URL de conexão, handshake com access key, envelope de mensagens e reconexão. O adaptador Android precisa seguir a especificação oficial atual, não improvisar um WebSocket genérico.

## Configuração para o KeuMusic

Depois que o servidor estiver instalado e HiveMind estiver ativo:
1. Registrar um cliente/satélite dedicado ao KeuMusic.
2. Gerar credencial exclusiva e armazená-la no armazenamento seguro do Android (Android Keystore).
3. Configurar no app apenas o endereço do gateway e o pareamento; nunca o endereço público do MessageBus.
4. Testar ida e volta de texto antes de habilitar microfone e voz.
5. Integrar comandos permitidos do app: pesquisar música, tocar/pausar, controlar volume, abrir Rádio KeuMusic Top, Keu Tube e KeuTV90.
6. Exigir confirmação para ações destrutivas ou que alterem configurações sensíveis.
7. Manter fala curta e não interromper reprodução de áudio/vídeo.

## Voz offline e privacidade

O instalador oferece combinações de reconhecimento e síntese locais ou serviços públicos conforme o perfil, canal e hardware. Verifique a seleção efetiva e os modelos instalados; não presuma que qualquer perfil é totalmente offline. Para uso privado, escolha processamento local quando o hardware suportar e confirme que não há fallback público habilitado.

Rhasspy fica como avaliação opcional futura, não como dependência obrigatória do servidor OVOS.

## Testes de aceitação

- OVOS inicia após reinicialização.
- HiveMind aceita somente o cliente pareado.
- MessageBus continua inacessível pela rede.
- Cliente recebe resposta de texto e respeita session ID.
- Reconexão funciona após queda de Wi-Fi.
- Comandos de música só executam ações explicitamente permitidas.
- Reprodução continua sem interrupções indevidas.
- Desativar a chave Integração KeuMusic IA encerra a sessão e o microfone.

## Referências oficiais

- Downloads e guia de início: https://www.openvoiceos.org/downloads
- Instalador: https://github.com/OpenVoiceOS/ovos-installer
- Manual do instalador: https://openvoiceos.github.io/beta-technical-manual/ovos-installer/
- HiveMind e agentes: https://openvoiceos.github.io/beta-technical-manual/hivemind-agents/
- Segurança: https://openvoiceos.github.io/beta-technical-manual/privacy-security/
- Docker e HiveMind: https://openvoiceos.github.io/ovos-docker/
