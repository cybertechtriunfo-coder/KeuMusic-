# KeuMusic Web — portabilidade fiel do aplicativo Android

## Regra do projeto

A versão Web deve reproduzir o aplicativo KeuMusic, não criar uma interface alternativa. O código Android é a fonte de verdade para telas, navegação, estados, recursos visuais e comportamento. Não redesenhar componentes nem substituir funções reais por demonstrações.

A branch Android de referência nesta etapa é `fix/keumusic-home-handle-radio-player-20261212`, commit `cddd7a3c22d7374b29eaa2ab979570a12fe997f8`. A branch de trabalho é `feature/keumusic-web-client`. Nenhuma alteração deve ser enviada à branch Android oficial.

## Situação encontrada

O site atual em `src/main.js` e `src/style.css` é um protótipo independente: tem navegação simplificada, catálogo experimental de áudio, rádio baseada em diretório público, incorporação de YouTube e interface de IA sem backend funcional. Ele não é uma conversão do APK e não deve ser tratado como implementação final.

A branch Web foi sincronizada com a referência Android atual por um commit de integração que preserva os arquivos Web e incorpora a base Android atualizada. Isso mantém a branch de trabalho alinhada sem modificar a branch Android.

## Mapa de portabilidade

| Área do APK | Fonte Android de referência | Requisito Web |
|---|---|---|
| Inicialização e tema | `MainActivity.kt`, `YumaApp.kt`, `ArchiveTuneTheme` | Reproduzir splash, tema, cores, tipografia e preferências visuais |
| Estrutura e navegação | `ui/scaffold/ScaffoldShell.kt`, `ui/navigation/NavigationHost.kt`, `NavigationBuilder.kt` | Mesmas rotas, abas, menus, estados e hierarquia |
| Início | `ui/screens/home/HomeScreen.kt`, `HomeScreenContent.kt`, `HomeScreenComponents.kt` | Portar a composição real da Home, não os cards genéricos atuais |
| Estado da Home | `home/HomeViewModel.kt` e modelos/use cases associados | Preservar conteúdo, carregamento, paginação, filtros e estados de erro |
| Player de música | `ui/PlayerViewModel.kt`, `playback/`, `ui/player/` | Reimplementar a mesma experiência e estados com APIs de mídia Web |
| Rádio KeuMusic Top | `ui/screens/radio/RadioTopScreen.kt` | Preservar filtros por estado/cidade, busca, estações e player integrado |
| KeuTV90 | `ui/screens/search/KeuTv90Screen.kt` | Abrir `https://keutv90.pages.dev/` dentro da aba, com retorno e fullscreen |
| Keu Tube | Rotas e componentes de vídeo/InnerTube do APK | Portar a busca e reprodução reais compatíveis com navegador |
| Keu IA | `ai/KeuMusicAiBrain.kt` e módulos `ai/` | Integrar lógica e serviço reais; não deixar chat visual fingindo que responde |
| Preferências e dados | `db/`, `data/`, `settings/` | Definir persistência Web equivalente para cada recurso |

## Ordem de implementação

1. Extrair o inventário de rotas, abas, componentes, recursos gráficos e dimensões do shell Android.
2. Recriar o shell Web com correspondência visual mensurável: cabeçalho, navegação, conteúdo, mini-player e player expandido.
3. Portar a Home real e seus componentes, removendo o conteúdo genérico do protótipo.
4. Portar o player e o estado de reprodução; validar controles, fila, progresso, minimizar/expandir e continuidade entre rotas.
5. Portar Rádio KeuMusic Top usando os mesmos critérios e dados do APK.
6. Portar Keu Tube, KeuTV90 e Keu IA.
7. Validar em celular e desktop, incluindo estados vazios, carregamento, falhas, fullscreen e navegação voltar.

## Limites de equivalência

APIs Android nativas (Media3/ExoPlayer, serviços em segundo plano, banco Room, permissões e APIs de áudio) precisam de implementações Web equivalentes. A interface e o comportamento observável devem permanecer iguais sempre que o navegador permitir. Qualquer incompatibilidade real deve ser documentada antes de aceitar uma diferença.

## Critério de conclusão

Uma tela só é considerada portada quando sua estrutura visual e seus estados correspondem à tela Android de referência e suas ações funcionam. Build verde ou site publicado, por si só, não significa que o APK foi convertido.
