package com.example.tclapkreceiver;

import android.app.Activity;
import android.content.Intent;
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
            if (method.equals("OPTIONS")) {
                send(s, 200, "text/plain", new byte[0]);
                return;
            }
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

            if (method.equals("GET") && path.equals("/")) {
                send(s, 200, "text/plain; charset=utf-8", "TCL APK Receiver online".getBytes(StandardCharsets.UTF_8));
                return;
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
            // Cliente pode fechar a conexão; a próxima tentativa continua disponível.
            runOnUiThread(() -> status.setText("Erro no recebimento: " + e.getMessage()));
        }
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
