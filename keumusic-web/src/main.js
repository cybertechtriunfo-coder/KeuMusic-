import "./style.css";

const app = document.querySelector("#app");
if ("serviceWorker" in navigator && location.protocol.startsWith("http")) navigator.serviceWorker.register("/KeuMusic-/sw.js").catch(() => {});
window.addEventListener("offline", () => { const note=document.querySelector("#radio-error"); if(note) note.textContent="Você está sem conexão. O app mantém a interface disponível, mas as transmissões ao vivo precisam de internet."; });
window.addEventListener("online", () => { const note=document.querySelector("#radio-error"); if(note) note.textContent="Conexão restabelecida. Você pode tentar carregar as emissoras novamente."; });
const recognitionSupported = "SpeechRecognition" in window || "webkitSpeechRecognition" in window;
let recognition;
let busy = false;
let currentPage = "inicio";

const pages = {
  inicio: { title: "Início", subtitle: "Sua música, do seu jeito." },
  explorar: { title: "Explorar", subtitle: "Descubra música, rádio e vídeos." },
  music: { title: "Músicas", subtitle: "Pesquise e reproduza gravações disponíveis." },
  radio: { title: "Rádio KeuMusic Top", subtitle: "Estações e música ao vivo." },
  keutube: { title: "Keu Tube", subtitle: "Vídeos do YouTube · Pesquise e assista." },
  tv: { title: "KeuTV90", subtitle: "Sua televisão pela web." },
  keuia: { title: "Keu IA", subtitle: "Seu assistente musical." }
};

app.innerHTML = `
  <div class="app-shell">
    <header class="app-header">
      <button class="brand" data-page="inicio" aria-label="KeuMusic início">
        <span class="brand-symbol">K</span>
        <span><strong>KeuMusic</strong><small>EDIÇÃO 2027 · WEB</small></span>
      </button>
      <div class="header-actions"><span class="online-label"><i></i> VERSÃO WEB</span><button class="icon-button" data-page="explorar" aria-label="Pesquisar">⌕</button></div>
    </header>
    <main class="workspace">
      <section class="page-heading"><div><span class="overline">KEUMUSIC</span><h1 id="page-title">Início</h1><p id="page-subtitle">Sua música, do seu jeito.</p></div></section>
      <section id="page-inicio" class="page active">
        <article class="welcome-panel">
          <div class="welcome-copy"><span class="eyebrow">BEM-VINDO DE VOLTA</span><h2>O seu universo musical.</h2><p>Ouça, descubra e acompanhe seus conteúdos em um só lugar.</p><button class="primary-button" data-page="explorar">Explorar agora <span>→</span></button></div>
          <div class="sound-orbit" aria-hidden="true"><div class="orbit-ring"></div><div class="orbit-disc">♫</div><span class="orbit-dot"></span></div>
        </article>
        <a class="home-instagram-follow" href="https://www.instagram.com/qkeumusic/" target="_blank" rel="noopener noreferrer" aria-label="Acompanhe @qkeumusic no Instagram">
          <span class="home-instagram-caption">Acompanhe as novidades e fique por dentro de tudo!</span>
          <span class="home-instagram-handle"><span aria-hidden="true">◎</span> @qkeumusic</span>
        </a>
        <div class="section-title"><div><span class="overline">SEU KEUMUSIC</span><h2>Acesse seus espaços</h2></div></div>
        <div class="feature-grid">
          <button class="feature-card feature-radio" data-page="radio"><span class="feature-icon">◉</span><span class="feature-tag">AO VIVO</span><strong>Rádio KeuMusic Top</strong><small>Estações por estado e região</small><span class="card-arrow">↗</span></button>
          <button class="feature-card feature-music" data-page="music"><span class="feature-icon">♫</span><strong>Músicas</strong><small>Buscar gravações e ouvir no site</small><span class="card-arrow">↗</span></button>
          <button class="feature-card feature-video" data-page="keutube"><span class="feature-icon">▶</span><strong>Keu Tube</strong><small>Vídeos do YouTube · Pesquise e assista</small><span class="card-arrow">↗</span></button>
          <button class="feature-card feature-tv" data-page="tv"><span class="feature-icon">▣</span><strong>KeuTV90</strong><small>Entre na programação</small><span class="card-arrow">↗</span></button>
          <button class="feature-card feature-ai" data-page="keuia"><span class="feature-icon">✧</span><strong>Keu IA</strong><small>Converse com seu assistente</small><span class="card-arrow">↗</span></button>
        </div>
        <div class="section-title"><div><span class="overline">CONTINUE DESCOBRINDO</span><h2>Feito para você</h2></div></div>
        <div class="notice-panel"><span>♫</span><div><strong>Seu player está sendo conectado</strong><p>A interface do aplicativo está sendo adaptada. O catálogo e a reprodução serão ligados sem inventar faixas ou estações.</p></div></div>
      </section>
      <section id="page-music" class="page"></section>
      <section id="page-explorar" class="page">
        <div class="search-panel"><label for="global-search">O que você quer encontrar?</label><div class="search-field"><span>⌕</span><input id="global-search" placeholder="Buscar músicas, artistas e vídeos..."><button id="search-submit">Buscar</button></div><p id="search-feedback">A busca web de músicas será conectada ao catálogo do KeuMusic.</p></div>
        <div class="feature-grid compact">
          <button class="feature-card feature-radio" data-page="radio"><span class="feature-icon">◉</span><strong>Rádio KeuMusic Top</strong><small>Rádios por estado</small></button>
          <button class="feature-card feature-music" data-page="music"><span class="feature-icon">♫</span><strong>Músicas</strong><small>Ouvir gravações</small></button>
          <button class="feature-card feature-video" data-page="keutube"><span class="feature-icon">▶</span><strong>Keu Tube</strong><small>Pesquisar vídeos</small></button>
        </div>
      </section>
      <section id="page-radio" class="page">
        <div class="radio-hero"><div class="radio-cover"><span>♫</span><small>KEUMUSIC TOP</small></div><div><span class="eyebrow">RÁDIO OFICIAL</span><h2>Rádio KeuMusic Top</h2><p>Escolha sua região para encontrar as estações.</p></div></div>
        <div class="form-row"><label for="radio-state">Estado</label><select id="radio-state"><option value="">Todos os estados</option><option value="Acre">Acre</option><option value="Alagoas">Alagoas</option><option value="Amapá">Amapá</option><option value="Amazonas">Amazonas</option><option value="Bahia">Bahia</option><option value="Ceará">Ceará</option><option value="Distrito Federal">Distrito Federal</option><option value="Espírito Santo">Espírito Santo</option><option value="Goiás">Goiás</option><option value="Maranhão">Maranhão</option><option value="Mato Grosso">Mato Grosso</option><option value="Mato Grosso do Sul">Mato Grosso do Sul</option><option value="Minas Gerais">Minas Gerais</option><option value="Pará">Pará</option><option value="Paraíba">Paraíba</option><option value="Paraná">Paraná</option><option value="Pernambuco">Pernambuco</option><option value="Piauí">Piauí</option><option value="Rio de Janeiro">Rio de Janeiro</option><option value="Rio Grande do Norte">Rio Grande do Norte</option><option value="Rio Grande do Sul">Rio Grande do Sul</option><option value="Rondônia">Rondônia</option><option value="Roraima">Roraima</option><option value="Santa Catarina">Santa Catarina</option><option value="São Paulo">São Paulo</option><option value="Sergipe">Sergipe</option><option value="Tocantins">Tocantins</option></select></div>
        <div class="radio-controls">
          <div class="radio-filter"><label for="radio-search">Pesquisar emissora</label><input id="radio-search" placeholder="Nome da rádio, cidade ou estilo..."></div>
          <div class="radio-filter-row"><label class="radio-check"><input id="radio-popular" type="checkbox" checked> Mais ouvidas primeiro</label><span id="radio-count">Carregando emissoras...</span></div>
          <div id="radio-error" class="radio-feedback" role="status"></div><button id="radio-retry" class="radio-retry" type="button">Tentar carregar novamente</button>
          <div id="radio-stations" class="station-list"><div class="station-loading">Buscando rádios brasileiras...</div></div>
          <div class="web-player" id="web-radio-player">
            <div class="web-player-art">♫</div>
            <div class="web-player-info"><strong id="radio-now-title">Nenhuma rádio selecionada</strong><small id="radio-now-subtitle">Escolha uma emissora para começar</small></div>
            <button id="radio-expand" class="player-expand" aria-label="Abrir player completo" disabled>⛶</button>
            <button id="radio-play" class="player-toggle" aria-label="Reproduzir rádio" disabled>▶</button>
          </div>
          <section id="radio-fullscreen" class="radio-fullscreen" aria-hidden="true">
            <button id="radio-collapse" class="player-collapse" aria-label="Fechar player">⌄</button>
            <div class="full-player-art">♫<span>KEUMUSIC TOP</span></div>
            <span id="full-player-type" class="eyebrow">PLAYER KEUMUSIC</span>
            <h2 id="full-radio-title">Nenhuma rádio selecionada</h2>
            <p id="full-radio-subtitle">Escolha uma emissora para começar</p>
            <div id="full-player-status" class="live-indicator"><i></i> TOCANDO AGORA</div>
            <div class="full-player-controls"><button id="full-radio-play" class="player-toggle" aria-label="Reproduzir rádio" disabled>▶</button></div>
          </section>
        </div>
      </section>
      <section id="page-keutube" class="page">
        <div class="search-panel"><label for="youtube-search">Pesquisar no Keu Tube</label><div class="search-field"><span>▶</span><input id="youtube-search" placeholder="Digite o nome do vídeo..."><button id="youtube-submit">Pesquisar</button></div><p>A pesquisa abre os resultados do YouTube. Se já tiver o link de um vídeo, cole abaixo para assistir dentro do KeuMusic.</p></div>
        <div class="search-panel video-link-panel"><label for="youtube-link">Assistir vídeo pelo link</label><div class="search-field"><span>↗</span><input id="youtube-link" inputmode="url" placeholder="Cole um link do YouTube..."><button id="youtube-load">Assistir</button></div><p id="youtube-feedback" role="status">Aceita links youtube.com e youtu.be. O vídeo será aberto no player incorporado oficial.</p></div>
        <div id="youtube-player-wrap" class="youtube-player-wrap" hidden><div class="youtube-player-head"><strong id="youtube-playing-title">Keu Tube</strong><button id="youtube-close" type="button" aria-label="Fechar vídeo">✕</button></div><div class="youtube-player-frame"><iframe id="youtube-player" title="Player Keu Tube" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen></iframe></div></div>
        <div class="notice-panel"><span>▶</span><div><strong>Keu Tube</strong><p>O player incorporado funciona com um link direto de vídeo. A busca automática de resultados ainda depende de uma integração de catálogo/API.</p></div></div>
      </section>
      <section id="page-tv" class="page">
        <div class="tv-toolbar"><div><span class="eyebrow">TRANSMISSÃO WEB</span><h2>KeuTV90</h2></div><a class="primary-button link-button" href="https://keutv90.pages.dev/" target="_blank" rel="noopener">Abrir em nova guia ↗</a></div>
        <div class="tv-frame"><iframe src="https://keutv90.pages.dev/" title="KeuTV90" allow="autoplay; fullscreen; picture-in-picture" allowfullscreen loading="lazy"></iframe></div>
        <p class="helper-text">Se o site de TV bloquear a incorporação, use “Abrir em nova guia”.</p>
      </section>
      <section id="page-keuia" class="page">
        <section class="assistant-card">
          <div class="assistant-head"><div class="avatar"><span>KEU</span><i></i></div><div class="assistant-title"><h2>Keu IA</h2><p id="connection-state">Aguardando conexão segura</p></div><span class="status-dot"></span></div>
          <div class="conversation" id="conversation" aria-live="polite"><div class="message keu-message">Olá, senhor. Sou o Keu. Posso ajudar com sua experiência musical assim que o servidor seguro estiver conectado.</div></div>
          <form id="chat-form" class="composer"><input id="message" autocomplete="off" placeholder="Converse com o Keu..." aria-label="Mensagem para Keu IA"><button class="mic" id="mic" type="button" aria-label="Falar com Keu IA">🎙</button><button class="send" type="submit" aria-label="Enviar mensagem">➤</button></form>
          <p class="privacy-note">O microfone só é ativado quando você toca no botão. A IA ainda depende do servidor seguro.</p>
        </section>
      </section>
    </main>
    <nav class="bottom-nav" aria-label="Navegação principal">
      <button class="nav-item active" data-page="inicio"><span>⌂</span><small>Início</small></button>
      <button class="nav-item" data-page="explorar"><span>⌕</span><small>Explorar</small></button>
      <button class="nav-item" data-page="radio"><span>◉</span><small>Rádio</small></button>
      <button class="nav-item" data-page="music"><span>♫</span><small>Músicas</small></button>
      <button class="nav-item" data-page="keutube"><span>▶</span><small>Keu Tube</small></button>
      <button class="nav-item" data-page="tv"><span>▣</span><small>TV90</small></button>
      <button class="nav-item" data-page="keuia"><span>✧</span><small>Keu IA</small></button>
    </nav>
    <footer>KeuMusic (2026) | Modified work by MuwMix · ArchiveTune (2026) | Original work by © Rukamori</footer>
  </div>
`;

function showPage(page) {
  if (!pages[page]) return;
  currentPage = page;
  document.querySelectorAll(".page").forEach(el => el.classList.toggle("active", el.id === `page-${page}`));
  document.querySelectorAll("[data-page]").forEach(el => {
    if (el.classList.contains("nav-item")) el.classList.toggle("active", el.dataset.page === page);
  });
  document.querySelector("#page-title").textContent = pages[page].title;
  document.querySelector("#page-subtitle").textContent = pages[page].subtitle;
  window.scrollTo({ top: 0, behavior: "smooth" });
}
document.querySelectorAll("[data-page]").forEach(el => el.addEventListener("click", () => showPage(el.dataset.page)));

const musicPage = document.querySelector("#page-music");
musicPage.innerHTML = `
  <div class="search-panel"><label for="music-search">Buscar músicas e gravações</label><div class="search-field"><span>♫</span><input id="music-search" placeholder="Nome da música, artista ou estilo..."><button id="music-submit">Buscar</button></div><p>Acervo aberto do Wikimedia Commons. As faixas exibem seus créditos e licença.</p></div>
  <div id="music-feedback" class="music-feedback" role="status">Pesquise uma música para encontrar gravações disponíveis.</div>
  <div id="music-results" class="music-results"></div>
  <section class="music-player" id="music-player"><div class="music-player-art">♫</div><div class="music-player-meta"><strong id="music-now-title">KeuMusic</strong><small id="music-now-artist">Escolha uma gravação para ouvir</small></div><button id="music-play" type="button" disabled aria-label="Reproduzir">▶</button></section>`;
const musicAudio = new Audio();
let musicItems=[];
let activeMusic=null;
function renderMusicResults(items){
  const list=document.querySelector("#music-results");list.replaceChildren();
  if(!items.length){list.innerHTML='<div class="station-loading">Nenhuma gravação encontrada. Tente outro termo.</div>';return;}
  items.forEach(item=>{
    const row=document.createElement("article");row.className="music-result";
    const art=document.createElement("span");art.className="music-result-art";art.textContent="♫";
    const info=document.createElement("span");info.className="music-result-info";
    const title=document.createElement("strong");title.textContent=item.title.replace(/^File:/,"");
    const artist=document.createElement("small");artist.textContent=item.artist||"Artista não informado";
    const license=document.createElement("small");license.textContent=[item.license,item.terms].filter(Boolean).join(" · ")||"Consulte a página do arquivo";
    info.append(title,artist,license);
    if(item.page){const source=document.createElement("a");source.href=item.page;source.target="_blank";source.rel="noopener noreferrer";source.textContent="Créditos e licença";source.className="music-source-link";info.append(source);}
    const play=document.createElement("button");play.className="music-result-play";play.type="button";play.textContent="▶";play.setAttribute("aria-label","Ouvir "+title.textContent);
    play.addEventListener("click",()=>playMusic(item));
    row.append(art,info,play);list.append(row);
  });
}
async function searchMusic(){
  const q=document.querySelector("#music-search").value.trim();
  const feedback=document.querySelector("#music-feedback");
  if(!q){feedback.textContent="Digite o nome de uma música, artista ou estilo.";return;}
  feedback.textContent="Buscando gravações no acervo aberto…";
  document.querySelector("#music-results").replaceChildren();
  try{
    const params=new URLSearchParams({action:"query",generator:"search",gsrsearch:"filetype:audio "+q,gsrnamespace:"6",gsrlimit:"30",prop:"imageinfo",iiprop:"url|mime|extmetadata",iiextmetadatafilter:"Artist|Credit|LicenseShortName|UsageTerms",format:"json",origin:"*"});
    const response=await fetch("https://commons.wikimedia.org/w/api.php?"+params.toString());
    if(!response.ok)throw new Error("O acervo respondeu com erro ("+response.status+").");
    const data=await response.json();
    const pages=Object.values(data.query?.pages||{});
    musicItems=pages.map(p=>{
      const ii=p.imageinfo?.[0];const meta=ii?.extmetadata||{};
      const clean=v=>(v?.value||"").replace(/<[^>]*>/g," ").replace(/\s+/g," ").trim();
      return {title:p.title,url:ii?.url,mime:ii?.mime||"",artist:clean(meta.Artist)||clean(meta.Credit),license:clean(meta.LicenseShortName),terms:clean(meta.UsageTerms),page:ii?.descriptionurl};
    }).filter(x=>x.url&&x.mime.startsWith("audio/"));
    renderMusicResults(musicItems);
    feedback.textContent=musicItems.length+" gravações encontradas no Wikimedia Commons. Confira os créditos e a licença de cada arquivo.";
  }catch(error){feedback.textContent="Não foi possível buscar agora: "+(error.message||"falha de conexão")+". Tente novamente."; }
}
function playMusic(item){
  activeMusic=item;selectedRadio=null;musicAudio.src=item.url;musicAudio.load();
  const title=item.title.replace(/^File:/,"");
  const subtitle=[item.artist,item.license].filter(Boolean).join(" · ") || "Música";
  document.querySelector("#music-now-title").textContent=title;
  document.querySelector("#music-now-artist").textContent=subtitle;
  document.querySelector("#radio-now-title").textContent=title;
  document.querySelector("#radio-now-subtitle").textContent=subtitle;
  document.querySelector("#full-radio-title").textContent=title;
  document.querySelector("#full-radio-subtitle").textContent=subtitle;
  document.querySelector("#full-player-type").textContent="MÚSICA";
  document.querySelector("#full-player-status").innerHTML="<i></i> REPRODUZINDO";
  document.querySelector("#radio-expand").disabled=false;
  document.querySelector("#full-radio-play").disabled=false;
  document.querySelector("#radio-play").disabled=false;
  document.querySelector("#music-play").disabled=false;
  musicAudio.play().then(()=>{document.querySelector("#music-play").textContent="Ⅱ";}).catch(()=>{document.querySelector("#music-feedback").textContent="O navegador não conseguiu tocar este arquivo. Escolha outra gravação.";});
}
document.querySelector("#music-submit").addEventListener("click",searchMusic);
document.querySelector("#music-search").addEventListener("keydown",e=>{if(e.key==="Enter")searchMusic();});
document.querySelector("#music-play").addEventListener("click",async()=>{if(musicAudio.paused){try{await musicAudio.play();}catch{document.querySelector("#music-feedback").textContent="Não foi possível retomar a reprodução.";}}else musicAudio.pause();});
musicAudio.addEventListener("play",()=>document.querySelector("#music-play").textContent="Ⅱ");
musicAudio.addEventListener("pause",()=>document.querySelector("#music-play").textContent="▶");
musicAudio.addEventListener("error",()=>{document.querySelector("#music-feedback").textContent="Esta gravação não está disponível para reprodução direta. Escolha outra faixa.";});

function openYoutubeSearch() {
  const query = document.querySelector("#youtube-search").value.trim();
  if (!query) return;
  window.open("https://www.youtube.com/results?search_query=" + encodeURIComponent(query), "_blank", "noopener");
}
function getYoutubeVideoId(value) {
  try {
    const url = new URL(value.trim());
    const host = url.hostname.toLowerCase().replace(/^www\./, "");
    if (host === "youtu.be") return url.pathname.split("/").filter(Boolean)[0] || null;
    if (!["youtube.com","m.youtube.com","music.youtube.com","youtube-nocookie.com"].includes(host)) return null;
    if (url.pathname === "/watch") return url.searchParams.get("v");
    const parts = url.pathname.split("/").filter(Boolean);
    if (["embed","shorts","live"].includes(parts[0])) return parts[1] || null;
  } catch {}
  return null;
}
function loadYoutubeVideo() {
  const field = document.querySelector("#youtube-link");
  const feedback = document.querySelector("#youtube-feedback");
  const id = getYoutubeVideoId(field.value);
  if (!id || !/^[a-zA-Z0-9_-]{11}$/.test(id)) {
    feedback.textContent = "Link inválido. Cole um endereço de vídeo do YouTube (youtube.com ou youtu.be).";
    return;
  }
  const player = document.querySelector("#youtube-player");
  player.src = "https://www.youtube-nocookie.com/embed/" + id + "?autoplay=1&rel=0";
  document.querySelector("#youtube-playing-title").textContent = "Keu Tube · vídeo selecionado";
  document.querySelector("#youtube-player-wrap").hidden = false;
  feedback.textContent = "Vídeo carregado no player do KeuMusic.";
}
document.querySelector("#youtube-submit").addEventListener("click", openYoutubeSearch);
document.querySelector("#youtube-search").addEventListener("keydown", e => { if (e.key === "Enter") openYoutubeSearch(); });
document.querySelector("#youtube-load").addEventListener("click", loadYoutubeVideo);
document.querySelector("#youtube-link").addEventListener("keydown", e => { if (e.key === "Enter") loadYoutubeVideo(); });
document.querySelector("#youtube-close").addEventListener("click", () => {
  document.querySelector("#youtube-player").src = "";
  document.querySelector("#youtube-player-wrap").hidden = true;
});
document.querySelector("#search-submit").addEventListener("click", () => {
  const query = document.querySelector("#global-search").value.trim();
  if (!query) return;
  document.querySelector("#music-search").value = query;
  showPage("music");
  searchMusic();
});


const radioAudio = musicAudio;
const radioStationsEl = document.querySelector("#radio-stations");
const sharedPlayer = document.querySelector("#web-radio-player");
app.querySelector(".app-shell").insertBefore(sharedPlayer, app.querySelector(".bottom-nav"));
sharedPlayer.classList.add("shared-player");
const radioState = document.querySelector("#radio-state");
const radioSearch = document.querySelector("#radio-search");
const radioPopular = document.querySelector("#radio-popular");
const radioCount = document.querySelector("#radio-count");
const radioError = document.querySelector("#radio-error");
const radioRetry = document.querySelector("#radio-retry");
radioRetry.addEventListener("click", loadRadios);
const radioPlay = document.querySelector("#radio-play");
const radioExpand = document.querySelector("#radio-expand");
const radioFullscreen = document.querySelector("#radio-fullscreen");
const fullRadioPlay = document.querySelector("#full-radio-play");
function setRadioFullscreen(open) { radioFullscreen.classList.toggle("open", open); radioFullscreen.setAttribute("aria-hidden", String(!open)); document.body.classList.toggle("player-open", open); }
document.querySelector("#radio-collapse").addEventListener("click", () => setRadioFullscreen(false));
radioExpand.addEventListener("click", () => setRadioFullscreen(true));
fullRadioPlay.addEventListener("click", () => radioPlay.click());
let radioStations = [];
let selectedRadio = null;
let radioBusy = false;
function isHttpUrl(value) { try { const url = new URL(value); return url.protocol === "http:" || url.protocol === "https:"; } catch { return false; } }
const normalizeRadioText = value => (value || "").normalize("NFD").replace(/\p{M}/gu, "").toLocaleLowerCase("pt-BR").trim();
function filteredRadios() {
  const state = radioState.value;
  const q = normalizeRadioText(radioSearch.value);
  return radioStations.filter(s => {
    const stateOk = !state || normalizeRadioText(s.state) === normalizeRadioText(state);
    const queryOk = !q || normalizeRadioText([s.name,s.state,s.tags].join(" ")).includes(q);
    return stateOk && queryOk;
  }).sort((a,b) => radioPopular.checked ? Number(b.clickcount||0)-Number(a.clickcount||0) : a.name.localeCompare(b.name,"pt-BR"));
}
function renderRadios() {
  const list = filteredRadios();
  radioCount.textContent = list.length + " emissoras";
  if (!list.length) { radioStationsEl.innerHTML = '<div class="station-loading">Nenhuma emissora encontrada para esse filtro.</div>'; return; }
  radioStationsEl.replaceChildren();
  list.slice(0,160).forEach(station => {
    const button = document.createElement("button");
    button.className = "station-row" + (selectedRadio?.stationuuid === station.stationuuid ? " selected" : "");
    const art = document.createElement("span"); art.className = "station-art";
    if (isHttpUrl(station.favicon)) { const img=document.createElement("img"); img.src=station.favicon; img.alt=""; img.loading="lazy"; img.onerror=()=>{img.remove();art.textContent="♫";}; art.append(img); } else art.textContent="♫";
    const info=document.createElement("span"); info.className="station-info";
    const name=document.createElement("strong"); name.textContent=station.name;
    const meta=document.createElement("small"); meta.textContent=[station.state || "Brasil",(station.tags||"").split(",")[0]].filter(Boolean).join(" · ");
    info.append(name,meta);
    const action=document.createElement("span"); action.className="station-action"; action.textContent=selectedRadio?.stationuuid===station.stationuuid && !radioAudio.paused ? "Ⅱ" : "▶";
    button.append(art,info,action);
    button.addEventListener("click",()=>playRadio(station));
    radioStationsEl.append(button);
  });
}
async function loadRadios() {
  radioCount.textContent="Carregando emissoras...";
  radioError.textContent="";
  const servers=["https://de1.api.radio-browser.info","https://nl1.api.radio-browser.info","https://at1.api.radio-browser.info"];
  let lastError;
  for (const server of servers) {
    try {
      const controller=new AbortController();
      const timeout=setTimeout(()=>controller.abort(),12000);
      let response;
      try {
        response=await fetch(server+"/json/stations/bycountrycodeexact/BR?limit=5000&order=clickcount&reverse=true&hidebroken=true",{signal:controller.signal});
      } finally { clearTimeout(timeout); }
      if(!response.ok) throw new Error("Diretório indisponível ("+response.status+").");
      const data=await response.json();
      radioStations=data.filter(s=>s.name && isHttpUrl(s.url_resolved||s.url)).filter(s=>s.lastcheckok!==0);
      if(!radioStations.length) throw new Error("O diretório não retornou emissoras brasileiras.");
      renderRadios();
      return;
    } catch(error) { lastError=error; }
  }
  radioCount.textContent="Não foi possível carregar";
  radioError.textContent=(lastError?.name==="AbortError" ? "A busca de emissoras demorou demais." : lastError?.message||"Diretório de rádios indisponível.")+" Tente novamente quando a conexão estiver estável.";
  radioStationsEl.innerHTML='<div class="station-loading">As emissoras não puderam ser carregadas agora.</div>';
}
async function playRadio(station) {
  const stream=station.url_resolved||station.url;
  if(!stream) return;
  if(selectedRadio?.stationuuid===station.stationuuid && !radioAudio.paused) { radioAudio.pause(); return; }
  selectedRadio=station;
  document.querySelector("#music-now-title").textContent=station.name;
  document.querySelector("#music-now-artist").textContent=[station.state||"Brasil",(station.tags||"").split(",")[0],"Ao vivo"].filter(Boolean).join(" · ");
  document.querySelector("#radio-now-title").textContent=station.name;
  document.querySelector("#radio-now-subtitle").textContent=[station.state||"Brasil",(station.tags||"").split(",")[0]].filter(Boolean).join(" · ")+" · Ao vivo";
  document.querySelector("#full-radio-title").textContent=station.name;
  document.querySelector("#full-radio-subtitle").textContent=[station.state||"Brasil",(station.tags||"").split(",")[0]].filter(Boolean).join(" · ");
  document.querySelector("#full-player-type").textContent="RÁDIO AO VIVO";
  document.querySelector("#full-player-status").innerHTML="<i></i> TRANSMISSÃO AO VIVO";
  radioExpand.disabled=false; fullRadioPlay.disabled=false;
  radioAudio.src=stream;
  radioAudio.load();
  radioPlay.disabled=false;
  try { await radioAudio.play(); radioError.textContent=""; }
  catch { radioError.textContent="Não foi possível iniciar esta transmissão. Tente outra emissora."; }
  renderRadios();
}
radioAudio.addEventListener("play",()=>{radioPlay.textContent="Ⅱ";fullRadioPlay.textContent="Ⅱ";radioPlay.setAttribute("aria-label","Pausar rádio");fullRadioPlay.setAttribute("aria-label","Pausar rádio");});
radioAudio.addEventListener("pause",()=>{radioPlay.textContent="▶";fullRadioPlay.textContent="▶";radioPlay.setAttribute("aria-label","Reproduzir rádio");fullRadioPlay.setAttribute("aria-label","Reproduzir rádio");renderRadios();});
radioAudio.addEventListener("error",()=>{radioError.textContent="Esta emissora não está transmitindo no momento. Escolha outra.";});
radioAudio.addEventListener("waiting",()=>{radioError.textContent="Conectando à transmissão…";});
radioAudio.addEventListener("playing",()=>{radioError.textContent="";});
radioAudio.addEventListener("ended",()=>{radioError.textContent="A transmissão foi encerrada pela emissora.";});
radioPlay.addEventListener("click",async()=>{if(radioAudio.paused){try{await radioAudio.play();}catch{radioError.textContent="Não foi possível retomar a transmissão.";}}else radioAudio.pause();});
radioState.addEventListener("change",renderRadios);
radioSearch.addEventListener("input",renderRadios);
radioPopular.addEventListener("change",renderRadios);
loadRadios();

const conversation = document.querySelector("#conversation");
const input = document.querySelector("#message");
const state = document.querySelector("#connection-state");
function addMessage(text, kind) {
  const item = document.createElement("div");
  item.className = `message ${kind}`;
  item.textContent = text;
  conversation.append(item);
  conversation.scrollTop = conversation.scrollHeight;
}
async function sendMessage(text) {
  const question = text.trim();
  if (!question || busy) return;
  addMessage(question, "user-message");
  input.value = "";
  busy = true;
  try {
    const response = await fetch("/api/keu/chat", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ message: question, locale: "pt-BR" }) });
    if (!response.ok) throw new Error(response.status === 404 ? "O servidor seguro da Keu IA ainda não foi conectado." : "Não foi possível falar com o servidor da Keu IA.");
    const data = await response.json();
    if (typeof data.reply !== "string" || !data.reply.trim()) throw new Error("O servidor retornou uma resposta inválida.");
    addMessage(data.reply, "keu-message");
    if ("speechSynthesis" in window) { const utterance = new SpeechSynthesisUtterance(data.reply); utterance.lang = "pt-BR"; window.speechSynthesis.speak(utterance); }
  } catch (error) { addMessage(error.message || "Conexão indisponível. Tente novamente mais tarde.", "system-message"); }
  finally { busy = false; }
}
document.querySelector("#chat-form").addEventListener("submit", event => { event.preventDefault(); sendMessage(input.value); });
document.querySelector("#mic").addEventListener("click", () => {
  if (!recognitionSupported) { addMessage("Este navegador não oferece reconhecimento de voz. Você ainda pode digitar sua mensagem.", "system-message"); return; }
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
  recognition = new SpeechRecognition(); recognition.lang = "pt-BR"; recognition.interimResults = false; recognition.maxAlternatives = 1;
  recognition.onstart = () => { state.textContent = "Ouvindo…"; };
  recognition.onresult = event => { input.value = event.results[0][0].transcript; sendMessage(input.value); };
  recognition.onerror = () => { state.textContent = "Microfone pronto para nova tentativa"; };
  recognition.onend = () => { state.textContent = "Aguardando conexão segura"; };
  try { recognition.start(); } catch { state.textContent = "Não foi possível iniciar o microfone"; }
});
