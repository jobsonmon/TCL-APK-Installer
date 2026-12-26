const $ = id => document.getElementById(id);
const address = $("address"), message = $("message"), connection = $("connection"), progress = $("progress");
chrome.storage.local.get(["receiver"], data => { if (data.receiver) address.value = data.receiver; });

function baseUrl() {
  const value = address.value.trim().replace(/\/+$/, "");
  const u = new URL(value);
  if (u.protocol !== "http:" || !u.port) throw new Error("Informe o endereço HTTP completo exibido na TV, incluindo :8765.");
  return u.origin;
}

async function check() {
  const base = baseUrl();
  await chrome.storage.local.set({receiver: base});
  const r = await fetch(base + "/", {cache:"no-store"});
  if (!r.ok) throw new Error("Resposta HTTP " + r.status);
  const t = await r.text();
  if (!t.includes("TCL APK Receiver")) throw new Error("O endereço respondeu, mas não parece ser o TCL APK Receiver.");
  connection.textContent = "Conectado ao receptor da TV.";
}

$("check").addEventListener("click", async () => {
  connection.textContent = "Testando...";
  try { await check(); } catch(e) { connection.textContent = "Falha: " + e.message; }
});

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
