package com.dutragusta.photohublogin;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Date;
import java.util.Locale;

/**
 * App companheiro do PhotoHub: abre a tela oficial de login do Google
 * (EmbeddedSetup) numa WebView própria, captura o cookie oauth_token de uso
 * único via CookieManager (ele é HttpOnly, JavaScript não enxerga) e entrega
 * direto para o PhotoHub local em 127.0.0.1:8788, que repassa ao gotohp-cli.
 *
 * Segurança:
 * - a senha do painel e o token nunca são gravados em disco por este app;
 * - o token só sai do aparelho se o envio local falhar e o usuário tocar em
 *   "Copiar token" para colar no Termux;
 * - cookies e cache da WebView são apagados ao concluir ou cancelar;
 * - HTTP sem TLS é permitido apenas para 127.0.0.1 (ver network_security_config).
 */
public class MainActivity extends Activity {

    private static final String EMBEDDED_SETUP_URL = "https://accounts.google.com/EmbeddedSetup";
    private static final String ACCOUNTS_ORIGIN = "https://accounts.google.com";
    private static final String PHOTOHUB_BASE = "http://127.0.0.1:8788";
    private static final long POLL_MS = 1000;
    private static final long TIMEOUT_MS = 15 * 60 * 1000;
    private static final int PICK_TEST_FILE = 42;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private LinearLayout homeLayout;
    private LinearLayout webLayout;
    private EditText passwordField;
    private TextView statusView;
    private Button loginButton;
    private Button retryButton;
    private Button copyButton;
    private Button standaloneLoginButton;
    private Button standaloneUploadButton;
    private WebView webView;

    // Painel nativo do servidor standalone
    private TextView serverStatusView;
    private TextView accountView;
    private Button serverToggleButton;
    private Button tunnelToggleButton;
    private EditText linkTitleField;
    private EditText linkAlbumField;
    private EditText linkDaysField;
    private EditText linkGbField;
    private LinearLayout linksLayout;
    private Button closedToggleButton;
    private LinearLayout closedLinksLayout;
    private boolean showClosedLinks;
    private LinearLayout jobsLayout;
    private final Runnable panelRefresh = new Runnable() {
        @Override
        public void run() {
            refreshPanel();
            handler.postDelayed(this, 5000);
        }
    };

    private String sessionKey;
    private String pendingToken;
    private boolean capturing;
    private boolean standaloneFlow;
    private long captureDeadline;

    private final Runnable pollCookies = new Runnable() {
        @Override
        public void run() {
            if (!capturing) return;
            String token = readOauthToken();
            if (token != null && token.length() >= 20) {
                onTokenCaptured(token);
                return;
            }
            if (System.currentTimeMillis() > captureDeadline) {
                stopCapture();
                showHome("Tempo esgotado no login do Google. Tente de novo.");
                return;
            }
            handler.postDelayed(this, POLL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildHome();
        buildWeb();
        setContentView(homeLayout);
    }

    // ---------- telas ----------

    private TextView text(String value, float sizeSp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(Color.rgb(32, 33, 36));
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        view.setPadding(0, dp(6), 0, dp(6));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void buildHome() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24), dp(32), dp(24), dp(24));

        column.addView(text("PhotoHub Login", 26, true));
        column.addView(text(
                "Conecta a conta Google Fotos ao PhotoHub rodando neste aparelho, "
                        + "sem precisar de computador.\n\n"
                        + "1. Deixe o PhotoHub rodando no Termux (bash start.sh).\n"
                        + "2. Digite a senha do painel (a mesma do http://127.0.0.1:8788).\n"
                        + "3. Entre com a conta Google dedicada e toque em \"I agree\".\n\n"
                        + "A senha não fica salva e o token de login vai direto para o "
                        + "PhotoHub local, sem passar por nenhum servidor.",
                15, false));

        passwordField = new EditText(this);
        passwordField.setHint("Senha do painel do PhotoHub");
        passwordField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordField.setSingleLine(true);
        column.addView(passwordField);

        loginButton = new Button(this);
        loginButton.setText("Entrar com Google");
        loginButton.setOnClickListener(v -> startFlow());
        column.addView(loginButton);

        retryButton = new Button(this);
        retryButton.setText("Tentar enviar de novo");
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> {
            if (pendingToken == null) return;
            if (standaloneFlow) sendTokenStandalone(pendingToken);
            else sendToken(pendingToken);
        });
        column.addView(retryButton);

        copyButton = new Button(this);
        copyButton.setText("Copiar token para colar no Termux");
        copyButton.setVisibility(View.GONE);
        copyButton.setOnClickListener(v -> copyToken());
        column.addView(copyButton);

        Button testButton = new Button(this);
        testButton.setText("Testar gotohp embutido");
        testButton.setOnClickListener(v -> testEmbeddedGotohp());
        column.addView(testButton);

        column.addView(text("Modo standalone (sem Termux)", 18, true));
        column.addView(text(
                "Protótipo: o gotohp embutido neste app faz o login e o upload "
                        + "direto, sem o PhotoHub rodando no Termux. A credencial "
                        + "fica na pasta privada do app, separada da conta do Termux.",
                15, false));

        standaloneLoginButton = new Button(this);
        standaloneLoginButton.setText("Entrar com Google (standalone)");
        standaloneLoginButton.setOnClickListener(v -> startStandaloneLogin());
        column.addView(standaloneLoginButton);

        standaloneUploadButton = new Button(this);
        standaloneUploadButton.setText("Enviar foto de teste (standalone)");
        standaloneUploadButton.setOnClickListener(v -> pickTestFile());
        column.addView(standaloneUploadButton);

        buildServerPanel(column);

        statusView = text("", 15, false);
        column.addView(statusView);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        homeLayout = new LinearLayout(this);
        homeLayout.setOrientation(LinearLayout.VERTICAL);
        homeLayout.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void buildWeb() {
        webLayout = new LinearLayout(this);
        webLayout.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        Button cancel = new Button(this);
        cancel.setText("✕ Cancelar");
        cancel.setOnClickListener(v -> {
            stopCapture();
            showHome("Login cancelado.");
        });
        bar.addView(cancel);
        TextView label = text("Entrar com Google", 16, true);
        label.setPadding(dp(12), dp(10), 0, 0);
        bar.addView(label);
        webLayout.addView(bar);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSaveFormData(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        // O EmbeddedSetup espera o sufixo " MinuteMaid" no User-Agent e a
        // ponte window.mm (mesmo mecanismo usado pelo microG).
        settings.setUserAgentString(settings.getUserAgentString() + " MinuteMaid");
        webView.addJavascriptInterface(new MmBridge(), "mm");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
        webLayout.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void showHome(String status) {
        setContentView(homeLayout);
        loginButton.setEnabled(true);
        if (status != null) statusView.setText(status);
    }

    // ---------- painel nativo do servidor standalone ----------

    private EditText field(LinearLayout parent, String hint, String value,
                           boolean numeric) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setText(value);
        edit.setSingleLine(true);
        if (numeric) edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        parent.addView(edit);
        return edit;
    }

    private void buildServerPanel(LinearLayout column) {
        column.addView(text("Servidor PhotoHub (sem Termux)", 18, true));
        column.addView(text(
                "Este aparelho vira o servidor: portal de convidados na porta "
                        + PortalServer.PORT + " (ou a próxima livre), fila de "
                        + "envio e álbuns no Google "
                        + "Fotos. Gere um link, mande para a pessoa e ela sobe as "
                        + "fotos pelo navegador. O aparelho precisa ficar ligado, "
                        + "na tomada e com internet.",
                15, false));
        accountView = text("", 15, false);
        column.addView(accountView);
        serverStatusView = text("", 15, false);
        column.addView(serverStatusView);

        serverToggleButton = new Button(this);
        serverToggleButton.setOnClickListener(v -> toggleServer());
        column.addView(serverToggleButton);

        tunnelToggleButton = new Button(this);
        tunnelToggleButton.setOnClickListener(v -> toggleTunnel());
        column.addView(tunnelToggleButton);

        column.addView(text("Novo link de envio", 16, true));
        linkTitleField = field(column, "Nome do evento (ex.: Natal em família; vazio = Envio de fotos)", "", false);
        linkAlbumField = field(column, "Álbum (vazio = sem álbum; para usar o nome do evento, repita o nome)", "", false);
        linkDaysField = field(column, "Validade em dias", "7", true);
        linkGbField = field(column, "Limite em GiB", "5", true);
        Button createButton = new Button(this);
        createButton.setText("Criar link");
        createButton.setOnClickListener(v -> createLink());
        column.addView(createButton);

        column.addView(text("Links de envio", 16, true));
        linksLayout = new LinearLayout(this);
        linksLayout.setOrientation(LinearLayout.VERTICAL);
        column.addView(linksLayout);

        closedToggleButton = new Button(this);
        closedToggleButton.setText("Links encerrados");
        closedToggleButton.setOnClickListener(v -> {
            showClosedLinks = !showClosedLinks;
            refreshPanel();
        });
        column.addView(closedToggleButton);
        closedLinksLayout = new LinearLayout(this);
        closedLinksLayout.setOrientation(LinearLayout.VERTICAL);
        closedLinksLayout.setVisibility(View.GONE);
        column.addView(closedLinksLayout);

        column.addView(text("Recebimentos recentes", 16, true));
        jobsLayout = new LinearLayout(this);
        jobsLayout.setOrientation(LinearLayout.VERTICAL);
        column.addView(jobsLayout);

        Button clearJobsButton = new Button(this);
        clearJobsButton.setText("Limpar recebimentos");
        clearJobsButton.setOnClickListener(v -> confirmClearJobs());
        column.addView(clearJobsButton);

        Button refreshButton = new Button(this);
        refreshButton.setText("Atualizar painel");
        refreshButton.setOnClickListener(v -> refreshPanel());
        column.addView(refreshButton);
    }

    private void confirmClearJobs() {
        new AlertDialog.Builder(this)
                .setTitle("Limpar recebimentos?")
                .setMessage("Apaga os registros e os arquivos locais dos "
                        + "recebimentos parados, com falha, em revisão e já "
                        + "confirmados. Envios na fila ou em andamento são "
                        + "preservados.\n\nAtenção: itens em \"revisar\" ainda "
                        + "não têm confirmação no Google Fotos — limpar apaga "
                        + "a cópia local deles.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Limpar", (dialog, which) -> new Thread(() -> {
                    int removed = HubEngine.get(this).clearRecebimentos();
                    runOnUiThread(() -> {
                        statusView.setText(removed == 0
                                ? "Nada para limpar: nenhum recebimento parado, "
                                        + "com falha, em revisão ou confirmado."
                                : "Recebimentos limpos: " + removed
                                        + (removed == 1 ? " item apagado."
                                                : " itens apagados."));
                        refreshPanel();
                    });
                }).start())
                .show();
    }

    private void toggleServer() {
        if (HubService.preferenceOn(this)) {
            HubService.stop(this);
            statusView.setText("Servidor desligado. Os links param de abrir "
                    + "até ligar de novo.");
        } else {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
            }
            HubService.start(this);
            statusView.setText("Servidor ligando… o status acima mostra a "
                    + "porta real quando o portal abrir.");
        }
        handler.postDelayed(this::refreshPanel, 800);
    }

    private void toggleTunnel() {
        if (TunnelManager.isRunning() || TunnelManager.isStarting()) {
            TunnelManager.stop();
            statusView.setText("Túnel público desligado. Links só funcionam "
                    + "na rede local.");
        } else if (!PortalServer.isPortalRunning()) {
            // O túnel precisa da porta real do portal: liga o servidor e
            // só chama o cloudflared depois que o socket abrir.
            HubService.start(this);
            statusView.setText("Ligando o servidor primeiro… o túnel entra "
                    + "em seguida, na porta real do portal.");
            handler.postDelayed(() -> {
                if (PortalServer.isPortalRunning()
                        && !TunnelManager.isRunning()
                        && !TunnelManager.isStarting()) {
                    String error = TunnelManager.start(this);
                    statusView.setText(error != null ? error
                            : "Ligando túnel público… a URL aparece no "
                                    + "status do servidor.");
                }
                refreshPanel();
            }, 2000);
        } else {
            String error = TunnelManager.start(this);
            statusView.setText(error != null ? error
                    : "Ligando túnel público… a URL aparece no status do "
                            + "servidor em alguns segundos.");
        }
        handler.postDelayed(this::refreshPanel, 1500);
    }

    private void createLink() {
        String title = linkTitleField.getText().toString().trim();
        if (title.isEmpty()) title = "Envio de fotos";
        String album = linkAlbumField.getText().toString().trim();
        int days;
        int gb;
        try {
            days = Integer.parseInt(linkDaysField.getText().toString().trim());
            gb = Integer.parseInt(linkGbField.getText().toString().trim());
        } catch (NumberFormatException e) {
            statusView.setText("Dias e GiB precisam ser números.");
            return;
        }
        if (title.length() > 80 || album.length() > 80
                || album.equalsIgnoreCase("AUTO") || days < 1 || days > 365
                || gb < 1 || gb > 100) {
            statusView.setText("Confira o link: nome até 80 caracteres, álbum "
                    + "diferente de AUTO, 1–365 dias e 1–100 GiB.");
            return;
        }
        HubDb.Link link = HubDb.get(this).createLink(title, album, days, gb);
        linkTitleField.setText("");
        linkAlbumField.setText("");
        String url = linkUrl(link);
        copyText(url);
        statusView.setText("Link criado e copiado:\n" + url
                + (!PortalServer.isPortalRunning()
                        ? "\n\n⚠️ O portal não está aberto agora, então o "
                                + "link ainda não abre. Ligue o servidor e "
                                + "confira a porta no status."
                        : TunnelManager.publicUrl().isEmpty()
                                ? "\n\nSem túnel, ele só abre na mesma rede "
                                        + "Wi-Fi. Ligue o túnel público para "
                                        + "mandar para qualquer pessoa."
                                : ""));
        refreshPanel();
        showQrCode(link);
    }

    /** QR code grande do link completo (base atual + fragmento com token). */
    private void showQrCode(HubDb.Link link) {
        String url = linkUrl(link);
        Bitmap bitmap;
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 2);
            BitMatrix matrix = new QRCodeWriter()
                    .encode(url, BarcodeFormat.QR_CODE, 720, 720, hints);
            bitmap = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 720; y++) {
                for (int x = 0; x < 720; x++) {
                    bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
        } catch (Exception e) {
            statusView.setText("Não consegui gerar o QR code deste link.");
            return;
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(8));
        ImageView image = new ImageView(this);
        image.setImageBitmap(bitmap);
        image.setAdjustViewBounds(true);
        content.addView(image);
        content.addView(text(link.title + " · " + (link.album.isEmpty() ? "sem álbum (biblioteca)" : "álbum: " + link.album)
                + "\nAponte a câmera para enviar fotos.\n" + url, 14, false));
        new AlertDialog.Builder(this)
                .setTitle("QR code do link")
                .setView(content)
                .setNegativeButton("Fechar", null)
                .setNeutralButton("Copiar link", (dialog, which) -> {
                    copyText(url);
                    statusView.setText("Link copiado:\n" + url);
                })
                .setPositiveButton("Compartilhar", (dialog, which) -> {
                    Intent intent = new Intent(Intent.ACTION_SEND);
                    intent.setType("text/plain");
                    intent.putExtra(Intent.EXTRA_TEXT,
                            "Envie suas fotos para \"" + link.title + "\": " + url);
                    startActivity(Intent.createChooser(intent, "Compartilhar link"));
                })
                .show();
    }

    private String formatBytes(long bytes) {
        if (bytes >= HubEngine.GIB) {
            return String.format(Locale.US, "%.2f GiB", bytes / (double) HubEngine.GIB);
        }
        return String.format(Locale.US, "%.2f MiB", bytes / 1048576.0);
    }

    private String baseUrl() {
        String tunnel = TunnelManager.publicUrl();
        if (!tunnel.isEmpty()) return tunnel;
        String ip = localIp();
        return "http://" + (ip.isEmpty() ? "127.0.0.1" : ip) + ":"
                + PortalServer.port();
    }

    private String linkUrl(HubDb.Link link) {
        return baseUrl() + "/#" + link.id;
    }

    private String localIp() {
        try {
            for (NetworkInterface iface :
                    Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!iface.isUp() || iface.isLoopback()) continue;
                for (java.net.InetAddress address :
                        Collections.list(iface.getInetAddresses())) {
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private void copyText(String value) {
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("PhotoHub", value));
    }

    private void refreshPanel() {
        if (serverStatusView == null) return;
        boolean on = HubService.preferenceOn(this);
        serverToggleButton.setText(on ? "Desligar servidor" : "Ligar servidor");
        boolean tunnelOn = TunnelManager.isRunning() || TunnelManager.isStarting();
        tunnelToggleButton.setText(tunnelOn
                ? "Desligar túnel público" : "Ligar túnel público");
        StringBuilder status = new StringBuilder();
        // Estado real do socket, nunca só a preferência salva.
        if (PortalServer.isPortalRunning()) {
            status.append("Servidor ligado · portal em ").append(baseUrl());
            if (PortalServer.usingFallbackPort()) {
                status.append("\n⚠️ Porta ").append(PortalServer.PORT)
                        .append(" ocupada (Termux rodando?), usando ")
                        .append(PortalServer.port())
                        .append(". Os links já saem com a porta certa.");
            }
        } else if (on && HubService.isRunning()
                && !HubService.portalError().isEmpty()) {
            status.append("⚠️ Servidor ligado, mas o portal NÃO abriu:\n")
                    .append(HubService.portalError());
        } else if (on) {
            status.append("Servidor ligando…");
        } else {
            status.append("Servidor desligado.");
        }
        if (TunnelManager.isStarting()) {
            status.append("\nTúnel ligando… (")
                    .append(TunnelManager.startingSeconds()).append("s)");
            String tail = TunnelManager.outputTail().trim();
            if (!tail.isEmpty()) {
                if (tail.length() > 600) {
                    tail = tail.substring(tail.length() - 600);
                }
                status.append("\n").append(tail);
            }
        } else if (!TunnelManager.publicUrl().isEmpty()) {
            status.append("\nTúnel público: ").append(TunnelManager.publicUrl());
        } else if (!TunnelManager.lastError().isEmpty()) {
            status.append("\n").append(TunnelManager.lastError());
        }
        serverStatusView.setText(status.toString());

        new Thread(() -> {
            String account = HubEngine.get(this).activeAccount();
            handler.post(() -> accountView.setText(account.isEmpty()
                    ? "⚠️ Nenhuma conta Google conectada no standalone: toque em "
                            + "\"Entrar com Google (standalone)\" antes de receber fotos."
                    : "Conta conectada: " + account));
        }).start();

        HubDb db = HubDb.get(this);
        linksLayout.removeAllViews();
        closedLinksLayout.removeAllViews();
        SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);
        int closedCount = 0;
        for (HubDb.Link link : db.listLinks()) {
            boolean active = link.active == 1 && link.expires > HubDb.now();
            long[] usage = db.linkUsage(link.id);
            String detail = link.title + " · " + (link.album.isEmpty() ? "sem álbum (biblioteca)" : "álbum: " + link.album) + "\n"
                    + usage[0] + " arquivo(s) · " + formatBytes(usage[1])
                    + " de " + link.cap / HubEngine.GIB + " GiB · "
                    + (active ? "até " + format.format(new Date(link.expires * 1000))
                            : "Encerrado");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (active) {
                linksLayout.addView(text(detail, 15, false));
                Button copy = new Button(this);
                copy.setText("Copiar link");
                copy.setOnClickListener(v -> {
                    copyText(linkUrl(link));
                    statusView.setText("Link copiado:\n" + linkUrl(link));
                });
                row.addView(copy);
                Button qr = new Button(this);
                qr.setText("QR code");
                qr.setOnClickListener(v -> showQrCode(link));
                row.addView(qr);
                Button share = new Button(this);
                share.setText("Compartilhar");
                share.setOnClickListener(v -> {
                    Intent intent = new Intent(Intent.ACTION_SEND);
                    intent.setType("text/plain");
                    intent.putExtra(Intent.EXTRA_TEXT,
                            "Envie suas fotos para \"" + link.title + "\": "
                                    + linkUrl(link));
                    startActivity(Intent.createChooser(intent, "Compartilhar link"));
                });
                row.addView(share);
                Button revoke = new Button(this);
                revoke.setText("Revogar");
                revoke.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle("Revogar link?")
                        .setMessage("Os envios param na hora e o link vai para "
                                + "\"Links encerrados\", onde dá para reativar "
                                + "ou excluir.")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Revogar", (dialog, which) -> {
                            db.revokeLink(link.id);
                            refreshPanel();
                        })
                        .show());
                row.addView(revoke);
                linksLayout.addView(row);
            } else {
                closedCount++;
                closedLinksLayout.addView(text(detail, 15, false));
                Button reactivate = new Button(this);
                reactivate.setText("Reativar");
                reactivate.setOnClickListener(v -> {
                    db.reactivateLink(link.id);
                    statusView.setText("Link reativado: " + link.title
                            + (link.expires > HubDb.now()
                                    ? " (vale pelo prazo restante)."
                                    : " (ganhou +7 dias)."));
                    refreshPanel();
                });
                row.addView(reactivate);
                Button delete = new Button(this);
                delete.setText("Excluir");
                delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle("Excluir link definitivamente?")
                        .setMessage("O link \"" + link.title + "\" some de vez "
                                + "e não dá para reativar. Os arquivos já "
                                + "recebidos não são apagados.")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Excluir", (dialog, which) -> {
                            db.deleteLink(link.id);
                            refreshPanel();
                        })
                        .show());
                row.addView(delete);
                closedLinksLayout.addView(row);
            }
        }
        if (linksLayout.getChildCount() == 0) {
            linksLayout.addView(text("Nenhum link ativo. Crie um acima.", 15, false));
        }
        closedToggleButton.setText("Links encerrados (" + closedCount + ") "
                + (showClosedLinks ? "▲" : "▼"));
        closedLinksLayout.setVisibility(showClosedLinks ? View.VISIBLE : View.GONE);
        if (closedCount == 0) {
            closedLinksLayout.addView(text("Nenhum link encerrado.", 15, false));
        }

        // Recebimentos agrupados por dispositivo: nome fixo derivado do
        // navegador + apelido editável ao lado (o nome fixo não muda).
        jobsLayout.removeAllViews();
        Map<String, String> nicknames = db.deviceNicknames();
        Map<String, List<HubDb.Job>> groups = new LinkedHashMap<>();
        Map<String, String> groupNames = new LinkedHashMap<>();
        for (HubDb.Job job : db.listJobs(50)) {
            String groupId = job.deviceId != null ? job.deviceId : "desconhecido";
            if (!groups.containsKey(groupId)) {
                groups.put(groupId, new ArrayList<>());
                groupNames.put(groupId, job.deviceName);
            }
            groups.get(groupId).add(job);
        }
        for (Map.Entry<String, List<HubDb.Job>> entry : groups.entrySet()) {
            String groupId = entry.getKey();
            String fixedName = groupNames.get(groupId);
            String nickname = nicknames.get(groupId);
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            TextView label = text((nickname != null ? nickname + " · " : "")
                    + fixedName + "  (" + entry.getValue().size() + ")", 16, true);
            label.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(label);
            if (!"desconhecido".equals(groupId)) {
                Button edit = new Button(this);
                edit.setText("Apelido");
                edit.setOnClickListener(v -> {
                    EditText input = new EditText(this);
                    input.setHint("Ex.: Celular da mãe");
                    input.setText(nickname != null ? nickname : "");
                    input.setSingleLine(true);
                    new AlertDialog.Builder(this)
                            .setTitle("Apelido do dispositivo")
                            .setMessage("Nome fixo: " + fixedName
                                    + "\nO apelido aparece ao lado dele.")
                            .setView(input)
                            .setNegativeButton("Cancelar", null)
                            .setPositiveButton("Salvar", (dialog, which) -> {
                                String value = input.getText().toString().trim();
                                if (value.length() > 60) value = value.substring(0, 60);
                                db.setDeviceNickname(groupId, value);
                                refreshPanel();
                            })
                            .show();
                });
                head.addView(edit);
            }
            jobsLayout.addView(head);
            for (HubDb.Job job : entry.getValue()) {
                HubDb.Link link = db.getLink(job.link);
                String note = "limpo".equals(job.note) ? "" : job.note;
                int percent = job.size > 0
                        ? (int) Math.min(100, job.off * 100 / job.size) : 100;
                String progressText;
                if ("recebendo".equals(job.state)) {
                    progressText = percent + "% recebido ("
                            + formatBytes(job.off) + " de " + formatBytes(job.size) + ")";
                } else if ("fila".equals(job.state)) {
                    progressText = "100% recebido · na fila para o Google Fotos";
                } else if ("enviando".equals(job.state)) {
                    progressText = "100% recebido · salvando no Google Fotos…";
                } else if ("confirmado".equals(job.state)) {
                    progressText = "100% · salvo no álbum";
                } else {
                    progressText = percent + "% · " + job.state;
                }
                jobsLayout.addView(text(job.name + "\n"
                        + (link != null ? link.title + " · " : "")
                        + formatBytes(job.size) + " · " + job.state
                        + " · tentativas " + job.tries
                        + (note.isEmpty() ? "" : " · " + note)
                        + "\n" + progressText, 15, false));
                ProgressBar bar = new ProgressBar(this, null,
                        android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                if ("enviando".equals(job.state)) {
                    bar.setIndeterminate(true);
                } else if ("recebendo".equals(job.state)) {
                    bar.setProgress(percent);
                } else {
                    bar.setProgress(100);
                }
                bar.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
                jobsLayout.addView(bar);
                if ("revisar".equals(job.state) || "falha".equals(job.state)) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    if ("revisar".equals(job.state)) {
                        Button confirm = new Button(this);
                        confirm.setText("Confirmar backup");
                        confirm.setOnClickListener(v -> {
                            ContentValues values = new ContentValues();
                            values.put("state", "confirmado");
                            values.put("note", "");
                            db.updateJob(job.id, values);
                            HubEngine.get(this).clean();
                            refreshPanel();
                        });
                        row.addView(confirm);
                    }
                    Button retry = new Button(this);
                    retry.setText("Reenviar");
                    retry.setOnClickListener(v -> {
                        ContentValues values = new ContentValues();
                        values.put("state", "fila");
                        values.put("tries", 0);
                        values.put("due", 0);
                        values.put("note", "");
                        db.updateJob(job.id, values);
                        refreshPanel();
                    });
                    row.addView(retry);
                    jobsLayout.addView(row);
                }
            }
        }
        if (jobsLayout.getChildCount() == 0) {
            jobsLayout.addView(text("Nenhum recebimento ainda.", 15, false));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(panelRefresh);
        handler.post(panelRefresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(panelRefresh);
        super.onPause();
    }

    // ---------- fluxo ----------

    private void startFlow() {
        standaloneFlow = false;
        String password = passwordField.getText().toString();
        if (password.isEmpty()) {
            statusView.setText("Digite a senha do painel do PhotoHub.");
            return;
        }
        loginButton.setEnabled(false);
        retryButton.setVisibility(View.GONE);
        copyButton.setVisibility(View.GONE);
        pendingToken = null;
        statusView.setText("Conferindo o PhotoHub local…");
        // Valida servidor e senha antes do login no Google: o oauth_token é de
        // uso único e vida curta, não pode ser desperdiçado com senha errada.
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("password", password);
                JSONObject response = postJson("/login", body, null);
                sessionKey = response.optString("key", "");
                if (sessionKey.isEmpty()) throw new Exception("sem sessão");
                handler.post(() -> {
                    passwordField.setText("");
                    openGoogleLogin();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    passwordField.setText("");
                    loginButton.setEnabled(true);
                    statusView.setText("Não consegui falar com o PhotoHub em 127.0.0.1:8788. "
                            + "Confira se ele está rodando no Termux (bash start.sh) "
                            + "e se a senha do painel está certa.");
                });
            }
        }).start();
    }

    private void openGoogleLogin() {
        setContentView(webLayout);
        capturing = true;
        captureDeadline = System.currentTimeMillis() + TIMEOUT_MS;
        CookieManager.getInstance().removeAllCookies(ignored -> {
            webView.clearCache(true);
            webView.clearHistory();
            webView.loadUrl(EMBEDDED_SETUP_URL);
            handler.postDelayed(pollCookies, POLL_MS);
        });
    }

    private String readOauthToken() {
        String header = CookieManager.getInstance().getCookie(ACCOUNTS_ORIGIN);
        if (header == null) return null;
        for (String part : header.split(";")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("oauth_token=")) {
                return trimmed.substring("oauth_token=".length());
            }
        }
        return null;
    }

    private void onTokenCaptured(String token) {
        stopCapture();
        pendingToken = token;
        if (standaloneFlow) {
            showHome("Login capturado. Entregando ao gotohp embutido…");
            sendTokenStandalone(token);
        } else {
            showHome("Login capturado. Enviando para o PhotoHub local…");
            sendToken(token);
        }
    }

    private void stopCapture() {
        capturing = false;
        handler.removeCallbacks(pollCookies);
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.clearCache(true);
            webView.clearHistory();
            webView.clearFormData();
        }
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
    }

    private void sendToken(String token) {
        retryButton.setVisibility(View.GONE);
        copyButton.setVisibility(View.GONE);
        statusView.setText("Enviando para o PhotoHub local…");
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("token", token);
                JSONObject response = postJson("/google-login", body, sessionKey);
                String account = response.optString("account", "");
                handler.post(() -> {
                    pendingToken = null;
                    showHome("Conta conectada"
                            + (account.isEmpty() ? "" : ": " + account)
                            + ".\n\nAgora teste no Termux com uma foto descartável:\n"
                            + "bash cli.sh upload \"$HOME/.photohub/teste.jpg\" -t 1\n"
                            + "Confira a foto e a cota no Google Fotos antes de ligar o backup da fila.");
                });
            } catch (Exception e) {
                handler.post(() -> {
                    retryButton.setVisibility(View.VISIBLE);
                    copyButton.setVisibility(View.VISIBLE);
                    showHome("O PhotoHub não aceitou o login agora. O token é de uso único "
                            + "e expira rápido: tente enviar de novo já, ou copie e cole no "
                            + "Termux com \"bash conta.sh\". Se expirar, entre de novo.");
                });
            }
        }).start();
    }

    private void copyToken() {
        if (pendingToken == null) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("oauth_token", pendingToken);
        if (Build.VERSION.SDK_INT >= 33) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        }
        clipboard.setPrimaryClip(clip);
        statusView.setText("Token copiado. Cole no Termux (bash conta.sh) e depois copie "
                + "qualquer outra coisa para limpar a área de transferência.");
    }


    // ---------- protótipo standalone: gotohp embutido no APK ----------

    private void testEmbeddedGotohp() {
        File binary = new File(getApplicationInfo().nativeLibraryDir, "libgotohp.so");
        if (!binary.exists()) {
            statusView.setText("Este APK não traz o gotohp embutido "
                    + "(libgotohp.so ausente). Compile com bash build-gotohp.sh "
                    + "antes do build-apk.sh.");
            return;
        }
        statusView.setText("Executando o gotohp embutido…");
        new Thread(() -> {
            StringBuilder report = new StringBuilder();
            report.append(runEmbedded(binary, new String[]{"creds", "list"}));
            report.append("\n");
            report.append(runEmbedded(binary, new String[]{"upload", "--help"}));
            String text = report.length() > 3000
                    ? report.substring(0, 3000) + "\n…(truncado)" : report.toString();
            handler.post(() -> statusView.setText(text));
        }).start();
    }

    private File embeddedBinary() {
        return new File(getApplicationInfo().nativeLibraryDir, "libgotohp.so");
    }

    private boolean requireEmbedded() {
        if (embeddedBinary().exists()) return true;
        statusView.setText("Este APK não traz o gotohp embutido "
                + "(libgotohp.so ausente). Compile com bash build-gotohp.sh "
                + "antes do build-apk.sh.");
        return false;
    }

    private void setStandaloneEnabled(boolean enabled) {
        if (standaloneLoginButton != null) standaloneLoginButton.setEnabled(enabled);
        if (standaloneUploadButton != null) standaloneUploadButton.setEnabled(enabled);
    }

    // ---------- standalone: login direto no gotohp embutido ----------

    private void startStandaloneLogin() {
        if (!requireEmbedded()) return;
        standaloneFlow = true;
        retryButton.setVisibility(View.GONE);
        copyButton.setVisibility(View.GONE);
        pendingToken = null;
        openGoogleLogin();
    }

    private void sendTokenStandalone(String token) {
        retryButton.setVisibility(View.GONE);
        copyButton.setVisibility(View.GONE);
        setStandaloneEnabled(false);
        statusView.setText("Conectando a conta no gotohp embutido…");
        new Thread(() -> {
            EmbeddedResult add = runEmbeddedResult(embeddedBinary(),
                    new String[]{"creds", "add", "-"}, token + "\n", 120);
            if (add.exitCode == 0 && !add.timedOut) {
                EmbeddedResult list = runEmbeddedResult(embeddedBinary(),
                        new String[]{"creds", "list"}, null, 60);
                String account = parseActiveAccount(list.output);
                handler.post(() -> {
                    pendingToken = null;
                    setStandaloneEnabled(true);
                    showHome("Conta conectada no modo standalone"
                            + (account.isEmpty() ? "" : ": " + account)
                            + ".\n\nAgora toque em \"Enviar foto de teste "
                            + "(standalone)\" e escolha uma foto descartável. "
                            + "Ela vai para o álbum \"PhotoHub Standalone\" "
                            + "no Google Fotos.");
                });
            } else {
                String rawDetail = add.output.replace(token, "[token]").trim();
                final String detail = rawDetail.length() > 800
                        ? rawDetail.substring(0, 800) + "…" : rawDetail;
                handler.post(() -> {
                    setStandaloneEnabled(true);
                    retryButton.setVisibility(View.VISIBLE);
                    copyButton.setVisibility(View.VISIBLE);
                    showHome("O gotohp embutido recusou o login"
                            + (add.timedOut ? " (timeout)" : " (exit " + add.exitCode + ")")
                            + ". O token é de uso único e expira rápido: tente "
                            + "enviar de novo já, copie para colar no Termux com "
                            + "\"bash conta.sh\", ou entre de novo."
                            + (detail.isEmpty() ? "" : "\n\n" + detail));
                });
            }
        }).start();
    }

    private String parseActiveAccount(String credsListOutput) {
        if (credsListOutput == null) return "";
        for (String line : credsListOutput.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("*")) {
                String account = trimmed.substring(1).trim();
                if (!account.isEmpty()) return account.split("\\s+")[0];
            }
        }
        return "";
    }

    // ---------- standalone: upload de foto de teste ----------

    private void pickTestFile() {
        if (!requireEmbedded()) return;
        setStandaloneEnabled(false);
        statusView.setText("Conferindo a conta standalone…");
        new Thread(() -> {
            EmbeddedResult list = runEmbeddedResult(embeddedBinary(),
                    new String[]{"creds", "list"}, null, 60);
            String account = parseActiveAccount(list.output);
            handler.post(() -> {
                setStandaloneEnabled(true);
                if (account.isEmpty()) {
                    statusView.setText("Nenhuma conta conectada no modo standalone. "
                            + "Toque em \"Entrar com Google (standalone)\" antes "
                            + "de enviar a foto de teste.");
                    return;
                }
                statusView.setText("Conta standalone: " + account
                        + ". Escolha a foto de teste.");
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"image/*", "video/*"});
                startActivityForResult(intent, PICK_TEST_FILE);
            });
        }).start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_TEST_FILE) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            statusView.setText("Envio de teste cancelado.");
            return;
        }
        uploadTestFile(data.getData());
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Exception ignored) {
        }
        return "teste.jpg";
    }

    private String sanitizeName(String name) {
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._-]", "_");
        while (base.startsWith(".")) base = base.substring(1);
        if (base.isEmpty()) base = "teste.jpg";
        if (base.length() > 120) base = base.substring(base.length() - 120);
        return base;
    }

    private void uploadTestFile(Uri uri) {
        setStandaloneEnabled(false);
        statusView.setText("Copiando o arquivo escolhido…");
        new Thread(() -> {
            File local = null;
            try {
                String name = sanitizeName(displayName(uri));
                File dir = new File(getFilesDir(), "teste");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("sem pasta de teste");
                local = new File(dir, name);
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(local)) {
                    if (in == null) throw new Exception("não consegui abrir o arquivo");
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                }
                handler.post(() -> statusView.setText(
                        "Enviando " + name + " pelo gotohp embutido… "
                        + "pode demorar conforme o tamanho e a rede."));
                HubDb hubDb = HubDb.get(this);
                String storedKey = hubDb.albumKeyFor("PhotoHub Standalone");
                EmbeddedResult result = runEmbeddedResult(embeddedBinary(),
                        new String[]{"upload", local.getAbsolutePath(),
                                "--threads", "4", "--no-tui",
                                "--album", storedKey != null
                                        ? storedKey : "PhotoHub Standalone"},
                        null, 600);
                // Guarda a key devolvida para não criar álbum novo a cada
                // envio; se a key falhar (álbum apagado), limpa e recria.
                String returnedKey = albumKeyFrom(result);
                if (returnedKey != null) {
                    hubDb.saveAlbumKey("PhotoHub Standalone", returnedKey);
                } else if (storedKey != null && albumFailed(result)) {
                    hubDb.deleteAlbumKey("PhotoHub Standalone");
                    result = runEmbeddedResult(embeddedBinary(),
                            new String[]{"upload", local.getAbsolutePath(),
                                    "--threads", "4", "--no-tui",
                                    "--album", "PhotoHub Standalone"},
                            null, 600);
                    returnedKey = albumKeyFrom(result);
                    if (returnedKey != null) {
                        hubDb.saveAlbumKey("PhotoHub Standalone", returnedKey);
                    }
                }
                String summary = summarizeUpload(result);
                boolean success = summary.startsWith("✅");
                if (success && local.exists()) local.delete();
                handler.post(() -> {
                    setStandaloneEnabled(true);
                    statusView.setText(summary);
                });
            } catch (Exception e) {
                handler.post(() -> {
                    setStandaloneEnabled(true);
                    statusView.setText("Falha no envio de teste: "
                            + e.getClass().getSimpleName() + " "
                            + String.valueOf(e.getMessage()));
                });
            }
        }).start();
    }

    private JSONObject uploadJson(EmbeddedResult result) {
        String output = result.output == null ? "" : result.output;
        int start = output.indexOf('{');
        int end = output.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            return new JSONObject(output.substring(start, end + 1));
        } catch (Exception e) {
            return null;
        }
    }

    private String albumKeyFrom(EmbeddedResult result) {
        JSONObject json = uploadJson(result);
        JSONObject album = json != null ? json.optJSONObject("album") : null;
        JSONArray keys = album != null ? album.optJSONArray("albumKeys") : null;
        return keys != null && keys.length() > 0 ? keys.optString(0, null) : null;
    }

    private boolean albumFailed(EmbeddedResult result) {
        JSONObject json = uploadJson(result);
        JSONObject album = json != null ? json.optJSONObject("album") : null;
        return result.exitCode != 0
                || (album != null && !album.optString("error", "").isEmpty());
    }

    private String summarizeUpload(EmbeddedResult result) {
        String output = result.output == null ? "" : result.output;
        int start = output.indexOf('{');
        int end = output.lastIndexOf('}');
        if (start >= 0 && end > start) {
            try {
                JSONObject json = new JSONObject(output.substring(start, end + 1));
                JSONArray results = json.optJSONArray("results");
                JSONObject first = results != null && results.length() > 0
                        ? results.optJSONObject(0) : null;
                JSONObject album = json.optJSONObject("album");
                boolean ok = first != null && first.optBoolean("success", false);
                boolean skipped = first != null && first.optBoolean("skipped", false);
                StringBuilder text = new StringBuilder();
                if (ok || skipped) {
                    text.append("✅ ").append(skipped
                            ? "A foto já estava no Google Fotos."
                            : "Foto de teste enviada pelo modo standalone.");
                    String mediaKey = first.optString("mediaKey", "");
                    if (!mediaKey.isEmpty()) text.append("\nmediaKey: ").append(mediaKey);
                    if (album != null) {
                        text.append("\nÁlbum: ").append(album.optString("name", ""));
                        if (album.has("itemsAdded")) {
                            text.append(" (+").append(album.optInt("itemsAdded")).append(")");
                        }
                        String albumError = album.optString("error", "");
                        if (!albumError.isEmpty()) {
                            text.append("\nErro no álbum: ").append(albumError);
                        }
                    }
                    text.append("\nConfira no Google Fotos: qualidade original "
                            + "e \"não consome espaço\". A cópia local foi apagada.");
                } else {
                    text.append("❌ O upload de teste falhou (exit ")
                            .append(result.exitCode).append(").");
                    if (first != null && !first.optString("error", "").isEmpty()) {
                        text.append("\n").append(first.optString("error"));
                    }
                    text.append("\nA cópia local foi mantida em files/teste/.");
                }
                return text.toString();
            } catch (Exception ignored) {
                // cai para a saída bruta abaixo
            }
        }
        String detail = output.trim();
        if (detail.length() > 1500) detail = detail.substring(0, 1500) + "…";
        return (result.timedOut ? "❌ Timeout no upload de teste (10 min)."
                : "❌ Upload de teste terminou com exit " + result.exitCode
                        + " sem JSON reconhecível.")
                + (detail.isEmpty() ? "" : "\n\n" + detail);
    }

    // ---------- execução do binário embutido ----------

    private static class EmbeddedResult {
        final int exitCode;
        final boolean timedOut;
        final String output;

        EmbeddedResult(int exitCode, boolean timedOut, String output) {
            this.exitCode = exitCode;
            this.timedOut = timedOut;
            this.output = output;
        }
    }

    private String runEmbedded(File binary, String[] args) {
        StringBuilder out = new StringBuilder();
        out.append("$ gotohp-cli");
        for (String arg : args) out.append(' ').append(arg);
        out.append("\n");
        EmbeddedResult result = runEmbeddedResult(binary, args, null, 30);
        out.append(result.output);
        if (result.timedOut) out.append("[timeout de 30s]\n");
        else out.append("[exit ").append(result.exitCode).append("]\n");
        return out.toString();
    }

    private EmbeddedResult runEmbeddedResult(File binary, String[] args,
                                             String stdin, long timeoutSeconds) {
        StringBuilder output = new StringBuilder();
        try {
            ProcessBuilder builder = new ProcessBuilder(
                    prepend(binary.getAbsolutePath(), args));
            builder.environment().put("HOME", getFilesDir().getAbsolutePath());
            builder.environment().put("TMPDIR", getCacheDir().getAbsolutePath());
            builder.redirectErrorStream(true);
            Process process = builder.start();
            Thread reader = new Thread(() -> {
                try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                        process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = lines.readLine()) != null) {
                        synchronized (output) {
                            if (output.length() < 65536) output.append(line).append("\n");
                        }
                    }
                } catch (Exception ignored) {
                }
            });
            reader.start();
            Thread writer = new Thread(() -> {
                try (OutputStream in = process.getOutputStream()) {
                    if (stdin != null) in.write(stdin.getBytes(StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                }
            });
            writer.start();
            boolean finished = process.waitFor(timeoutSeconds,
                    java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) process.destroyForcibly();
            reader.join(2000);
            writer.join(2000);
            synchronized (output) {
                return new EmbeddedResult(finished ? process.exitValue() : -1,
                        !finished, output.toString());
            }
        } catch (Exception e) {
            return new EmbeddedResult(-1, false,
                    "[erro: " + e.getClass().getSimpleName() + " "
                            + String.valueOf(e.getMessage()) + "]\n");
        }
    }

    private static String[] prepend(String first, String[] rest) {
        String[] all = new String[rest.length + 1];
        all[0] = first;
        System.arraycopy(rest, 0, all, 1, rest.length);
        return all;
    }

    // ---------- HTTP local ----------

    private JSONObject postJson(String path, JSONObject body, String key) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(PHOTOHUB_BASE + path).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(130000);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("X-PH", "1");
        if (key != null) connection.setRequestProperty("Authorization", key);
        connection.setDoOutput(true);
        try (OutputStream out = connection.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder text = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) text.append(line);
            }
        }
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + " " + text);
        return new JSONObject(text.toString());
    }

    // ---------- ponte window.mm esperada pelo EmbeddedSetup ----------

    private class MmBridge {
        @JavascriptInterface
        public String getAccounts() {
            return "[]";
        }

        @JavascriptInterface
        public String getAllowedDomains() {
            return "[]";
        }

        @JavascriptInterface
        public String getAndroidId() {
            String id = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ANDROID_ID);
            return id == null ? "" : id;
        }

        @JavascriptInterface
        public int getBuildVersionSdk() {
            return Build.VERSION.SDK_INT;
        }

        @JavascriptInterface
        public void getDroidGuardResult(String ignored) {
            // Sem DroidGuard real: responde vazio para a página não travar
            // esperando o resultado.
            handler.post(() -> webView.evaluateJavascript(
                    "try{window.setDgResult('')}catch(e){}", null));
        }

        @JavascriptInterface
        public String getFactoryResetChallenges() {
            return "[]";
        }

        @JavascriptInterface
        public String getPhoneNumber() {
            return null;
        }

        @JavascriptInterface
        public int getPlayServicesVersionCode() {
            return 240913000;
        }

        @JavascriptInterface
        public String getSimSerial() {
            return null;
        }

        @JavascriptInterface
        public int getSimState() {
            return 0; // SIM_STATE_UNKNOWN
        }

        @JavascriptInterface
        public void goBack() {
        }

        @JavascriptInterface
        public boolean hasPhoneNumber() {
            return false;
        }

        @JavascriptInterface
        public boolean hasTelephony() {
            return false;
        }

        @JavascriptInterface
        public void hideKeyboard() {
        }

        @JavascriptInterface
        public void launchEmergencyDialer() {
        }

        @JavascriptInterface
        public void notifyOnTermsOfServiceAccepted() {
        }

        @JavascriptInterface
        public void setBackButtonEnabled(boolean enabled) {
        }

        @JavascriptInterface
        public void setNewAccountCreated() {
        }

        @JavascriptInterface
        public void showKeyboard() {
        }

        @JavascriptInterface
        public void showView() {
        }

        @JavascriptInterface
        public void skipLogin() {
            handler.post(() -> {
                stopCapture();
                showHome("Login cancelado.");
            });
        }

        @JavascriptInterface
        public void startAfw() {
        }

        // Métodos observados em implementações recentes do fluxo:
        @JavascriptInterface
        public String getDeviceDataVersionInfo() {
            return "";
        }

        @JavascriptInterface
        public int getAccountManagementType() {
            return 0;
        }

        @JavascriptInterface
        public boolean isUserOwner() {
            return true;
        }
    }

    @Override
    public void onBackPressed() {
        if (capturing && webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        if (capturing) {
            stopCapture();
            showHome("Login cancelado.");
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        stopCapture();
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
