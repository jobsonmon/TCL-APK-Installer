package com.example.tclapkreceiver;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ApplicationInfo;
import org.json.JSONArray;
import org.json.JSONObject;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

public class MainActivity extends Activity {
    private static final int PORT = 8765;
    private volatile boolean running = false;
    private ServerSocket server;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        startServer();
    }

    private void buildUi() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(36, 28, 36, 28);

        TextView title = new TextView(this);
        title.setText("TCL APK Receiver");
        title.setTextSize(28);
        layout.addView(title);

        status = new TextView(this);
        status.setTextSize(20);
        status.setPadding(0, 24, 0, 24);
        status.setText("Iniciando servidor...");
        layout.addView(status);

        TextView hint = new TextView(this);
        hint.setTextSize(16);
        hint.setText("Mantenha este aplicativo aberto enquanto envia um APK pelo Chrome. A instalação sempre precisará de confirmação nesta TV.");
        layout.addView(hint);

        Button settings = new Button(this);
        settings.setText("Permitir instalação por este app");
        settings.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(this, "Abra as configurações de segurança da TV.", Toast.LENGTH_LONG).show();
            }
        });
        layout.addView(settings);

        setContentView(layout);
    }

    private void startServer() {
        new Thread(() -> {
            try {
                server = new ServerSocket(PORT);
                running = true;
                String ip = getIpAddress();
                runOnUiThread(() -> status.setText(
                    "Servidor ativo\nhttp://" + ip + ":" + PORT +
                    "\n\nNo Chrome, informe este endereço e selecione um APK."));
                while (running) {
                    Socket client = server.accept();
                    new Thread(() -> handleClient(client)).start();
                }
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Falha ao iniciar servidor: " + e.getMessage()));
            }
        }).start();
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String requestLine = readLine(in);
            if (requestLine == null) return;
            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "";
            String path = parts.length > 1 ? parts[1] : "/";
            int contentLength = 0;
            String filename = "received.apk";
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String key = line.substring(0, colon).trim().toLowerCase();
                    String value = line.substring(colon + 1).trim();
                    if (key.equals("content-length")) contentLength = Integer.parseInt(value);
                    if (key.equals("x-filename")) {
                        try { filename = safeName(java.net.URLDecoder.decode(value, "UTF-8")); }
                        catch (Exception ignored) { filename = safeName(value); }
                    }
                }
            }

            if (method.equals("OPTIONS")) {
                send(s, 200, "text/plain", new byte[0]);
                return;
            }
            if (method.equals("GET") && path.equals("/")) {
                String page = "<!doctype html><html lang='pt-BR'><head><meta charset='utf-8'>" +
                    "<meta name='viewport' content='width=device-width, initial-scale=1'>" +
                    "<meta name='theme-color' content='#102044'><title>TCL APK Receiver</title>" +
                    "<style>*{box-sizing:border-box}body{margin:0;background:#0b1220;color:#f8fafc;font:16px system-ui,sans-serif;min-height:100vh;display:grid;place-items:center;padding:20px}" +
                    "main{width:min(100%,520px);background:#17233b;border:1px solid #334155;border-radius:22px;padding:26px;box-shadow:0 16px 50px #0006}" +
                    ".logo{width:62px;height:62px;border-radius:18px;background:#0ea5e9;display:grid;place-items:center;font-size:30px;margin-bottom:18px}" +
                    "h1{font-size:25px;margin:0 0 8px}p{color:#cbd5e1;line-height:1.5}.muted{font-size:13px;color:#94a3b8}" +
                    "input{display:block;width:100%;margin:22px 0;padding:14px;background:#0f172a;border:1px dashed #64748b;border-radius:12px;color:white}" +
                    "button{width:100%;border:0;border-radius:12px;padding:15px;background:#22c55e;color:#052e16;font-weight:800;font-size:16px}" +
                    "button:disabled{opacity:.5}progress{width:100%;height:12px;margin-top:18px;display:none}#status{margin-top:14px;overflow-wrap:anywhere}" +
                    "</style></head><body><main><div class='logo'>📺</div><h1>TCL APK Receiver</h1>" +
                    "<p>Envie um arquivo APK do celular para sua TV pela mesma rede Wi-Fi.</p>" +
                    "<form id='f'><input id='file' type='file' accept='.apk,application/vnd.android.package-archive' required>" +
                    "<button id='send' type='submit'>Enviar APK para a TV</button></form><progress id='progress' max='100' value='0'></progress>" +
                    "<p id='status' role='status'>Mantenha o TCL APK Receiver aberto na televisão.</p>" +
                    "<p class='muted'>A instalação será confirmada na TV. Use apenas arquivos APK de fontes confiáveis.</p></main>" +
                    "<script>const f=document.getElementById('f'),file=document.getElementById('file'),btn=document.getElementById('send'),p=document.getElementById('progress'),st=document.getElementById('status');" +
                    "f.addEventListener('submit',async e=>{e.preventDefault();const x=file.files[0];if(!x)return;if(!x.name.toLowerCase().endsWith('.apk')){st.textContent='Selecione um arquivo .apk.';return;}" +
                    "btn.disabled=true;p.style.display='block';p.value=0;st.textContent='Enviando '+x.name+'...';try{const r=await fetch('/upload',{method:'POST',headers:{'Content-Type':'application/vnd.android.package-archive','X-Filename':encodeURIComponent(x.name)},body:x});" +
                    "const t=await r.text();if(!r.ok)throw new Error('HTTP '+r.status+' '+t);p.value=100;st.textContent='APK enviado. Confirme a instalação na tela da TV.';" +
                    "}catch(err){st.textContent='Falha no envio: '+err.message;}finally{btn.disabled=false;}});</script></body></html>";
                send(s, 200, "text/html; charset=utf-8", page.getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (method.equals("GET") && path.equals("/apps")) {
                send(s, 200, "application/json; charset=utf-8", getLaunchableApps().toString().getBytes(StandardCharsets.UTF_8));
                return;
            }

            if (method.equals("POST") && (path.equals("/launch") || path.equals("/uninstall"))) {
                if (contentLength <= 0 || contentLength > 16384) {
                    send(s, 400, "application/json", "{\"ok\":false,\"error\":\"Corpo inválido\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                byte[] body = readBody(in, contentLength);
                JSONObject data = new JSONObject(new String(body, StandardCharsets.UTF_8));
                String packageName = data.optString("package", "").trim();
                if (packageName.isEmpty() || packageName.length() > 255) {
                    send(s, 400, "application/json", "{\"ok\":false,\"error\":\"Pacote inválido\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                if (path.equals("/launch")) {
                    Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
                    if (launch == null) {
                        send(s, 404, "application/json", "{\"ok\":false,\"error\":\"Aplicativo não encontrado ou sem tela inicial\"}".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    runOnUiThread(() -> {
                        try { startActivity(launch); }
                        catch (Exception e) { Toast.makeText(this, "Não foi possível abrir o aplicativo.", Toast.LENGTH_LONG).show(); }
                    });
                    send(s, 200, "application/json", "{\"ok\":true,\"message\":\"Comando de abertura enviado\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                } else {
                    if (packageName.equals(getPackageName())) {
                        send(s, 400, "application/json", "{\"ok\":false,\"error\":\"O receptor não pode desinstalar a si próprio\"}".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    Intent delete = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + packageName));
                    delete.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    runOnUiThread(() -> {
                        try { startActivity(delete); }
                        catch (Exception e) { Toast.makeText(this, "Não foi possível abrir a tela de desinstalação.", Toast.LENGTH_LONG).show(); }
                    });
                    send(s, 200, "application/json", "{\"ok\":true,\"message\":\"Confirme a desinstalação na TV\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
            }

            if (!method.equals("POST") || !path.equals("/upload") || contentLength <= 0 || contentLength > 500 * 1024 * 1024) {
                send(s, 400, "text/plain", "Pedido inválido".getBytes(StandardCharsets.UTF_8));
                return;
            }

            File dir = new File(getFilesDir(), "apks");
            if (!dir.exists()) dir.mkdirs();
            File apk = new File(dir, System.currentTimeMillis() + "_" + filename);
            try (FileOutputStream out = new FileOutputStream(apk)) {
                byte[] buffer = new byte[8192];
                int remaining = contentLength;
                while (remaining > 0) {
                    int n = in.read(buffer, 0, Math.min(buffer.length, remaining));
                    if (n < 0) throw new Exception("Upload incompleto");
                    out.write(buffer, 0, n);
                    remaining -= n;
                }
            }
            send(s, 200, "application/json", "{\"ok\":true,\"message\":\"APK recebido\"}".getBytes(StandardCharsets.UTF_8));
            final String receivedName = filename;
            runOnUiThread(() -> {
                status.setText("APK recebido: " + receivedName + "\nAbrindo instalador...");
                installApk(apk);
            });
        } catch (Exception e) {
            runOnUiThread(() -> status.setText("Erro no recebimento: " + e.getMessage()));
        }
    }

    private JSONArray getLaunchableApps() throws Exception {
        JSONArray result = new JSONArray();
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        java.util.List<ResolveInfo> matches = pm.queryIntentActivities(query, 0);
        java.util.Map<String, JSONObject> unique = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo info : matches) {
            String packageName = info.activityInfo.packageName;
            if (packageName == null || packageName.isEmpty()) continue;
            String label = String.valueOf(info.loadLabel(pm));
            JSONObject item = new JSONObject();
            item.put("name", label);
            item.put("package", packageName);
            unique.put(packageName, item);
        }
        for (JSONObject item : unique.values()) result.put(item);
        return result;
    }

    private static byte[] readBody(InputStream in, int length) throws Exception {
        byte[] body = new byte[length];
        int offset = 0;
        while (offset < length) {
            int n = in.read(body, offset, length - offset);
            if (n < 0) throw new Exception("Corpo da requisição incompleto");
            offset += n;
        }
        return body;
    }

    private void installApk(File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(this,
                "com.example.tclapkreceiver.files", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            status.setText("APK recebido, mas não foi possível abrir o instalador: " + e.getMessage());
        }
    }

    private static String readLine(InputStream in) throws Exception {
        StringBuilder b = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.append((char)c);
            if (b.length() > 8192) throw new Exception("Cabeçalho muito grande");
        }
        if (c == -1 && b.length() == 0) return null;
        return b.toString();
    }

    private static void send(Socket s, int code, String type, byte[] body) throws Exception {
        OutputStream out = s.getOutputStream();
        String reason = code == 200 ? "OK" : "Bad Request";
        String headers = "HTTP/1.1 " + code + " " + reason + "\r\n" +
            "Content-Type: " + type + "\r\n" +
            "Content-Length: " + body.length + "\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
            "Access-Control-Allow-Headers: Content-Type, X-Filename\r\n" +
            "Access-Control-Max-Age: 600\r\n" +
            "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    private static String safeName(String name) {
        String n = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!n.toLowerCase().endsWith(".apk")) n += ".apk";
        return n.length() > 100 ? n.substring(n.length() - 100) : n;
    }

    private static String getIpAddress() {
        try {
            Enumeration<NetworkInterface> nets = NetworkInterface.getNetworkInterfaces();
            while (nets.hasMoreElements()) {
                NetworkInterface ni = nets.nextElement();
                Enumeration<java.net.InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    java.net.InetAddress a = addrs.nextElement();
                    if (!a.isLoopbackAddress() && a instanceof Inet4Address) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "IP não encontrado";
    }

    @Override protected void onDestroy() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
