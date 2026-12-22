package com.dutragusta.photohublogin;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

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

    private final Handler handler = new Handler(Looper.getMainLooper());

    private LinearLayout homeLayout;
    private LinearLayout webLayout;
    private EditText passwordField;
    private TextView statusView;
    private Button loginButton;
    private Button retryButton;
    private Button copyButton;
    private WebView webView;

    private String sessionKey;
    private String pendingToken;
    private boolean capturing;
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
            if (pendingToken != null) sendToken(pendingToken);
        });
        column.addView(retryButton);

        copyButton = new Button(this);
        copyButton.setText("Copiar token para colar no Termux");
        copyButton.setVisibility(View.GONE);
        copyButton.setOnClickListener(v -> copyToken());
        column.addView(copyButton);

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

    // ---------- fluxo ----------

    private void startFlow() {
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
        showHome("Login capturado. Enviando para o PhotoHub local…");
        sendToken(token);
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
