const $ = id => document.getElementById(id);
const address = $("address"), message = $("message"), connection = $("connection"), progress = $("progress");
chrome.storage.local.get(["receiver"], data => { if (data.receiver) address.value = data.receiver; });

function baseUrl() {
  const value = address.value.trim().replace(/\/+$/, "");
  const u = new URL(value);
  if (u.protocol !== "http:" || !u.port) throw new Error("Informe o endereço HTTP completo exibido na TV, incluindo :8765.");
  return u.origin;
}

async function request(path, options = {}) {
  const base = baseUrl();
  const response = await fetch(base + path, {cache: "no-store", ...options});
  const text = await response.text();
  let data;
  try { data = text ? JSON.parse(text) : {}; } catch { data = {message: text}; }
  if (!response.ok) throw new Error(data.error || data.message || `HTTP ${response.status}`);
  return data;
}

async function check() {
  const base = baseUrl();
  await chrome.storage.local.set({receiver: base});
  const r = await fetch(base + "/", {cache:"no-store"});
  if (!r.ok) throw new Error("Resposta HTTP " + r.status);
  const t = await r.text();
  if (!t.includes("TCL APK Receiver")) throw new Error("O endereço não parece ser o TCL APK Receiver.");
  connection.textContent = "Conectado ao receptor da TV.";
  return true;
}

$("check").addEventListener("click", async () => {
  connection.textContent = "Testando...";
  try { await check(); await loadApps(); } catch(e) { connection.textContent = "Falha: " + e.message; }
});

async function loadApps() {
  const box = $("appsList");
  $("appsStatus").textContent = "Consultando aplicativos da TV...";
  box.replaceChildren();
  try {
    const apps = await request("/apps");
    if (!Array.isArray(apps) || apps.length === 0) {
      $("appsStatus").textContent = "Nenhum aplicativo com ícone de inicialização foi encontrado.";
      return;
    }
    $("appsStatus").textContent = `${apps.length} aplicativo(s) encontrado(s).`;
    apps.sort((a,b) => (a.name || "").localeCompare(b.name || "", "pt-BR"));
    for (const app of apps) {
      const card = document.createElement("div");
      card.className = "app-card";
      const info = document.createElement("div");
      info.className = "app-info";
      const name = document.createElement("div");
      name.className = "app-name";
      name.textContent = app.name || app.package;
      const pkg = document.createElement("div");
      pkg.className = "app-package";
      pkg.textContent = app.package;
      info.append(name, pkg);
      const actions = document.createElement("div");
      actions.className = "app-actions";
      const open = document.createElement("button");
      open.className = "small";
      open.textContent = "Abrir";
      open.addEventListener("click", () => appAction("/launch", app, "Abrindo " + (app.name || app.package) + "..."));
      const remove = document.createElement("button");
      remove.className = "small danger";
      remove.textContent = "Desinstalar";
      remove.addEventListener("click", () => {
        if (confirm(`Solicitar a desinstalação de ${app.name || app.package}? Você precisará confirmar na TV.`)) {
          appAction("/uninstall", app, "Abrindo confirmação na TV...");
        }
      });
      actions.append(open, remove);
      card.append(info, actions);
      box.append(card);
    }
  } catch(e) {
    $("appsStatus").textContent = "Não foi possível listar: " + e.message;
  }
}

async function appAction(path, app, pendingText) {
  $("appsStatus").textContent = pendingText;
  try {
    const result = await request(path, {
      method: "POST",
      headers: {"Content-Type": "application/json"},
      body: JSON.stringify({package: app.package})
    });
    $("appsStatus").textContent = result.message || "Comando enviado à TV.";
    if (path === "/uninstall") setTimeout(loadApps, 5000);
  } catch(e) {
    $("appsStatus").textContent = "Erro: " + e.message;
  }
}

$("refreshApps").addEventListener("click", loadApps);

$("send").addEventListener("click", async () => {
  message.textContent = "";
  progress.value = 0;
  const file = $("apk").files[0];
  if (!file) { message.textContent = "Selecione um arquivo APK."; return; }
  if (!file.name.toLowerCase().endsWith(".apk")) { message.textContent = "O arquivo precisa terminar em .apk."; return; }
  try {
    const base = baseUrl();
    await chrome.storage.local.set({receiver: base});
    progress.style.display = "block";
    message.textContent = "Enviando " + file.name + "...";
    const xhr = new XMLHttpRequest();
    xhr.open("POST", base + "/upload");
    xhr.setRequestHeader("Content-Type", "application/vnd.android.package-archive");
    xhr.setRequestHeader("X-Filename", encodeURIComponent(file.name));
    xhr.upload.onprogress = ev => { if (ev.lengthComputable) progress.value = Math.round(ev.loaded / ev.total * 100); };
    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        progress.value = 100;
        message.textContent = "APK enviado. Confirme a instalação na tela da TV.";
      } else {
        message.textContent = "Falha no envio: HTTP " + xhr.status + " — " + xhr.responseText;
      }
    };
    xhr.onerror = () => { message.textContent = "Falha de rede. Confira se o receptor está aberto e os dois aparelhos estão no mesmo Wi-Fi."; };
    xhr.send(file);
  } catch(e) {
    message.textContent = "Erro: " + e.message;
  }
});
