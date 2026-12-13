import "./style.css";

const app = document.querySelector("#app");
const recognitionSupported = "SpeechRecognition" in window || "webkitSpeechRecognition" in window;
let recognition;
let busy = false;

app.innerHTML = `
  <div class="shell">
    <header class="topbar">
      <div class="brand"><span class="brand-mark">K</span><div><strong>KeuMusic</strong><small>Seu som. Sua experiência.</small></div></div>
      <span class="web-tag">VERSÃO WEB · TESTES</span>
    </header>
    <main>
      <section class="hero">
        <div class="eyebrow"><span class="pulse"></span> EXPERIÊNCIA KEUMUSIC</div>
        <h1>Olá, senhor.</h1>
        <p>Estamos preparando a experiência KeuMusic para navegador, preservando a identidade do aplicativo.</p>
      </section>
      <section class="assistant-card" aria-labelledby="assistant-title">
        <div class="assistant-head">
          <div class="avatar" aria-hidden="true"><span>KEU</span><i></i></div>
          <div class="assistant-title"><h2 id="assistant-title">Keu IA</h2><p id="connection-state">Aguardando conexão segura</p></div>
          <span class="status-dot" aria-label="Desconectado"></span>
        </div>
        <div class="conversation" id="conversation" aria-live="polite">
          <div class="message keu-message">Olá, senhor. Sou o Keu. A interface web está pronta para iniciar os testes de voz e integração.</div>
        </div>
        <form id="chat-form" class="composer">
          <input id="message" autocomplete="off" placeholder="Converse com o Keu..." aria-label="Mensagem para Keu IA" />
          <button class="mic" id="mic" type="button" aria-label="Falar com Keu IA" title="Falar">🎙</button>
          <button class="send" type="submit" aria-label="Enviar mensagem">➤</button>
        </form>
        <p class="privacy-note">O microfone só é ativado quando você toca no botão. A conexão inteligente será habilitada pelo servidor seguro.</p>
      </section>
      <section class="modules">
        <div class="section-heading"><span>KEUMUSIC</span><small>MÓDULOS DA VERSÃO WEB</small></div>
        <div class="module-grid">
          <article class="module"><span class="module-icon">♫</span><div><strong>Player</strong><small>Em adaptação</small></div></article>
          <article class="module"><span class="module-icon">◉</span><div><strong>Rádio KeuMusic Top</strong><small>Em adaptação</small></div></article>
          <article class="module"><span class="module-icon">▶</span><div><strong>Keu Tube</strong><small>Em adaptação</small></div></article>
          <article class="module"><span class="module-icon">▣</span><div><strong>KeuTV90</strong><small>Em adaptação</small></div></article>
        </div>
      </section>
    </main>
    <footer>KeuMusic (2026) · Versão web independente do APK</footer>
  </div>
`;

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
    const response = await fetch("/api/keu/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ message: question, locale: "pt-BR" })
    });
    if (!response.ok) throw new Error(response.status === 404 ? "O servidor seguro da Keu IA ainda não foi conectado." : "Não foi possível falar com o servidor da Keu IA.");
    const data = await response.json();
    if (typeof data.reply !== "string" || !data.reply.trim()) throw new Error("O servidor retornou uma resposta inválida.");
    addMessage(data.reply, "keu-message");
    if ("speechSynthesis" in window) {
      const utterance = new SpeechSynthesisUtterance(data.reply);
      utterance.lang = "pt-BR";
      window.speechSynthesis.speak(utterance);
    }
  } catch (error) {
    addMessage(error.message || "Conexão indisponível. Tente novamente mais tarde.", "system-message");
  } finally {
    busy = false;
  }
}

document.querySelector("#chat-form").addEventListener("submit", event => {
  event.preventDefault();
  sendMessage(input.value);
});

document.querySelector("#mic").addEventListener("click", () => {
  if (!recognitionSupported) {
    addMessage("Este navegador não oferece reconhecimento de voz. Você ainda pode digitar sua mensagem.", "system-message");
    return;
  }
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
  recognition = new SpeechRecognition();
  recognition.lang = "pt-BR";
  recognition.interimResults = false;
  recognition.maxAlternatives = 1;
  recognition.onstart = () => { state.textContent = "Ouvindo…"; };
  recognition.onresult = event => {
    input.value = event.results[0][0].transcript;
    sendMessage(input.value);
  };
  recognition.onerror = () => { state.textContent = "Microfone pronto para nova tentativa"; };
  recognition.onend = () => { state.textContent = "Aguardando conexão segura"; };
  try { recognition.start(); } catch { state.textContent = "Não foi possível iniciar o microfone"; }
});
