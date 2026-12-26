package com.dutragusta.photohublogin;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.graphics.Bitmap;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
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
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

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
    private static final int PICK_BACKUP_GALLERY = 43;
    private static final int PICK_BACKUP_FILES = 44;
    private static final int DELETE_BACKUP = 45;
    private static final int PICK_AUTO_FOLDER = 46;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private LinearLayout homeLayout;
    // Barra de navegação inferior: páginas construídas uma vez e só
    // alternadas por visibilidade (estado, rolagem e seleção do backup
    // próprio se preservam ao trocar de aba).
    private final java.util.List<View> tabPages = new ArrayList<>();
    private final java.util.List<Button> tabButtons = new ArrayList<>();
    private int currentTab;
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
    private TextView warningView;
    private Button warningDismissButton;
    private String dismissedTunnelError = "";
    private TextView accountView;
    private Button serverToggleButton;
    private Button tunnelToggleButton;
    private EditText linkTitleField;
    private EditText linkAlbumField;
    private EditText linkShareField;
    private EditText linkDaysField;
    private EditText linkGbField;
    private LinearLayout linksLayout;
    private Button closedToggleButton;
    private LinearLayout closedLinksLayout;
    private boolean showClosedLinks;
    // Menu ••• de um link aberto: o refresh de 5s não reconstrói a
    // lista enquanto ele estiver na tela (senão o menu fecha sozinho).
    private boolean linkMenuOpen;
    private LinearLayout jobsLayout;
    private final Runnable panelRefresh = new Runnable() {
        @Override
        public void run() {
            refreshPanel();
            handler.postDelayed(this, 5000);
        }
    };

    // Backup próprio (fotos/vídeos deste aparelho na própria conta)
    private TextView backupAccountView;
    private EditText backupAlbumField;
    private LinearLayout backupListLayout;
    private TextView backupSummaryView;
    private TextView backupStatusView;
    private ProgressBar backupTotalBar;
    private Button backupPickGalleryButton;
    private Button backupPickFilesButton;
    private Button backupStartButton;
    private Button backupCancelButton;
    private Button backupRetryButton;
    private Button backupDeleteButton;
    private Button backupClearButton;
    private TextView autoBackupStatusView;
    private Button autoBackupPickButton;
    private Button autoBackupScanButton;
    private Button autoBackupOffButton;

    /** Aviso da conta secundária (rota não oficial), tela de login. */
    private static final String ACCOUNT_WARNING =
            "⚠️ Aviso importante: o PhotoHub usa uma rota não oficial do "
            + "Google Fotos. O Google pode limitar, deslogar ou até "
            + "encerrar a conta conectada a qualquer momento. Use sempre "
            + "uma conta Google secundária, criada só pra isso — nunca "
            + "sua conta principal, de trabalho ou de estudos. Mantenha "
            + "outra cópia das fotos importantes: não deixe o PhotoHub "
            + "ser o único lugar onde elas existem.";
    private final List<BackupItem> backupItems = new ArrayList<>();
    private final AtomicBoolean backupCancelFlag = new AtomicBoolean(false);
    private volatile boolean backupRunning;
    private List<BackupItem> pendingDeleteItems;

    private static final class BackupItem {
        Uri uri;
        String name;
        long size = -1;
        // aguardando, copiando, enviando, confirmado, falha, revisar,
        // cancelado, apagado
        String state = "aguardando";
        String note = "";
        int percent;
        File tempCopy;
        String mediaKey = "";
    }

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
        view.setTextColor(TEXT);
        view.setLineSpacing(dp(2), 1.08f);
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        view.setPadding(0, dp(6), 0, dp(6));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ---------- tema Dark premium (variação 2 + cards da variação 1) ----------
    private static final int BG = Color.rgb(7, 13, 10);
    private static final int CARD = Color.rgb(16, 28, 21);
    private static final int CARD2 = Color.rgb(22, 38, 28);
    private static final int STROKE = Color.rgb(35, 61, 45);
    private static final int ACCENT = Color.rgb(74, 222, 128);
    private static final int ACCENT_DARK = Color.rgb(5, 46, 22);
    private static final int TEXT = Color.rgb(240, 253, 244);
    private static final int MUTED = Color.rgb(167, 190, 175);
    private static final int DANGER = Color.rgb(248, 113, 113);
    private static final int DANGER_BG = Color.rgb(69, 26, 26);

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (stroke != 0) d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(CARD, STROKE, 20));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(10), 0, dp(10));
        c.setLayoutParams(lp);
        parent.addView(c);
        return c;
    }

    private TextView sectionTitle(LinearLayout parent, String value) {
        TextView t = text(value.toUpperCase(Locale.US), 13, true);
        t.setTextColor(ACCENT);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(4), dp(18), 0, dp(2));
        parent.addView(t);
        return t;
    }

    private void styleButton(Button b) {
        if ("help".equals(b.getTag())) return;
        String label = b.getText() == null ? "" : b.getText().toString();
        boolean primary = label.contains("Criar novo link")
                || label.startsWith("Entrar com Google")
                || label.startsWith("Ligar ") || label.startsWith("Iniciar backup");
        boolean danger = label.startsWith("Desligar")
                || label.startsWith("Apagar do aparelho")
                || label.startsWith("Limpar recebimentos");
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        b.setMinHeight(dp(56));
        b.setPadding(dp(18), dp(12), dp(18), dp(12));
        b.setTextColor(primary ? ACCENT_DARK : danger ? DANGER : TEXT);
        b.setBackground(rounded(primary ? ACCENT : danger ? DANGER_BG : CARD2,
                primary ? 0 : STROKE, 16));
        LinearLayout.LayoutParams lp = b.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) b.getLayoutParams()
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        if (lp.width == ViewGroup.LayoutParams.WRAP_CONTENT
                && !"•••".equals(label) && !"Apelido".equals(label)
                && !"✕ Cancelar".equals(label)) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        }
        lp.setMargins(lp.leftMargin, Math.max(lp.topMargin, dp(6)),
                lp.rightMargin, Math.max(lp.bottomMargin, dp(6)));
        b.setLayoutParams(lp);
    }

    private void styleField(EditText e) {
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(16);
        e.setMinHeight(dp(56));
        // Campo com ajuda: reserva o canto direito interno para a
        // bolinha "!" sobreposta, sem o texto passar por baixo dela.
        boolean withHelp = "help-field".equals(e.getTag());
        e.setPadding(dp(16), dp(12), dp(withHelp ? 56 : 16), dp(12));
        e.setBackground(rounded(BG, STROKE, 14));
        if (withHelp) return; // layout é do FrameLayout que envolve o campo
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        e.setLayoutParams(lp);
    }

    /** Aplica o tema a uma árvore já construída (inclusive itens dinâmicos). */
    private void applyTheme(View v) {
        if (v instanceof Button) styleButton((Button) v);
        else if (v instanceof EditText) styleField((EditText) v);
        else if (v instanceof ProgressBar) {
            ProgressBar bar = (ProgressBar) v;
            bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(CARD2));
            bar.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (t.getCurrentTextColor() == Color.rgb(32, 33, 36)) {
                t.setTextColor(TEXT);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyTheme(g.getChildAt(i));
        }
    }

    private LinearLayout tabPage(LinearLayout parent, String title) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(28), dp(20), dp(28));
        column.setBackgroundColor(BG);
        if (title != null) {
            TextView t = text(title, 28, true);
            t.setPadding(0, 0, 0, dp(4));
            column.addView(t);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(column);
        scroll.setVisibility(View.GONE);
        parent.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        tabPages.add(scroll);
        return column;
    }

    private void switchTab(int index) {
        currentTab = index;
        for (int i = 0; i < tabPages.size(); i++) {
            tabPages.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        for (int i = 0; i < tabButtons.size(); i++) {
            Button b = tabButtons.get(i);
            boolean active = i == index;
            b.setTextColor(active ? ACCENT : MUTED);
            b.setBackground(active ? rounded(CARD2, ACCENT, 16) : null);
            b.setSelected(active);
        }
    }

    private void buildHome() {
        homeLayout = new LinearLayout(this);
        homeLayout.setOrientation(LinearLayout.VERTICAL);
        homeLayout.setBackgroundColor(BG);

        // ----- Aba Início: conta standalone + servidor/túnel -----
        LinearLayout inicio = tabPage(homeLayout, null);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView logo = text("✦", 30, true);
        logo.setTextColor(ACCENT_DARK);
        logo.setGravity(android.view.Gravity.CENTER);
        logo.setBackground(rounded(ACCENT, 0, 14));
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        header.addView(logo);
        LinearLayout headerTexts = new LinearLayout(this);
        headerTexts.setOrientation(LinearLayout.VERTICAL);
        headerTexts.setPadding(dp(14), 0, 0, 0);
        TextView appTitle = text("PhotoHub", 30, true);
        appTitle.setPadding(0, 0, 0, 0);
        headerTexts.addView(appTitle);
        TextView appSub = text("Servidor de fotos neste aparelho", 14, false);
        appSub.setTextColor(MUTED);
        appSub.setPadding(0, 0, 0, 0);
        headerTexts.addView(appSub);
        header.addView(headerTexts);
        inicio.addView(header);

        sectionTitle(inicio, "Conta Google");
        LinearLayout standaloneCard = card(inicio);
        standaloneCard.addView(text("Modo standalone (sem Termux)", 19, true));
        standaloneCard.addView(text(
                "Protótipo: o gotohp embutido neste app faz o login e o upload "
                        + "direto, sem o PhotoHub rodando no Termux. A credencial "
                        + "fica na pasta privada do app, separada da conta do Termux.",
                15, false));

        TextView accountWarning = text(ACCOUNT_WARNING, 14, false);
        accountWarning.setTextColor(DANGER);
        accountWarning.setBackground(rounded(DANGER_BG, DANGER, 14));
        accountWarning.setPadding(dp(14), dp(12), dp(14), dp(12));
        standaloneCard.addView(accountWarning);

        standaloneLoginButton = new Button(this);
        standaloneLoginButton.setText("Entrar com Google (standalone)");
        standaloneLoginButton.setOnClickListener(v -> startStandaloneLogin());
        standaloneCard.addView(standaloneLoginButton);

        standaloneUploadButton = new Button(this);
        standaloneUploadButton.setText("Enviar foto de teste (standalone)");
        standaloneUploadButton.setOnClickListener(v -> pickTestFile());
        standaloneCard.addView(standaloneUploadButton);

        sectionTitle(inicio, "Servidor");
        buildServerStatus(card(inicio));
        applyTheme(inicio);

        // ----- Aba Links: criar + lista + encerrados -----
        LinearLayout links = tabPage(homeLayout, "Links de envio");
        buildLinksSection(card(links));
        applyTheme(links);

        // ----- Aba Recebidos -----
        LinearLayout recebidos = tabPage(homeLayout, "Recebimentos");
        buildJobsSection(card(recebidos));
        applyTheme(recebidos);

        // ----- Aba Backup próprio -----
        LinearLayout backup = tabPage(homeLayout, "Backup próprio");
        buildBackupSection(card(backup));
        applyTheme(backup);

        // ----- Aba Ajustes: login pelo Termux (avançado/legado) -----
        LinearLayout ajustes = tabPage(homeLayout, "Ajustes");
        sectionTitle(ajustes, "Conta Google");
        LinearLayout loginCard = card(ajustes);
        loginCard.addView(text("Entrar pelo Termux", 19, true));
        loginCard.addView(text(
                "Conecta a conta Google Fotos ao PhotoHub rodando neste aparelho, "
                        + "sem precisar de computador.\n\n"
                        + "1. Deixe o PhotoHub rodando no Termux (bash start.sh).\n"
                        + "2. Digite a senha do painel (a mesma do http://127.0.0.1:8788).\n"
                        + "3. Entre com a conta Google dedicada e toque em \"I agree\".\n\n"
                        + "A senha não fica salva e o token de login vai direto para o "
                        + "PhotoHub local, sem passar por nenhum servidor.",
                15, false));

        TextView termuxWarning = text(ACCOUNT_WARNING, 14, false);
        termuxWarning.setTextColor(DANGER);
        termuxWarning.setBackground(rounded(DANGER_BG, DANGER, 14));
        termuxWarning.setPadding(dp(14), dp(12), dp(14), dp(12));
        loginCard.addView(termuxWarning);

        passwordField = new EditText(this);
        passwordField.setHint("Senha do painel do PhotoHub");
        passwordField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordField.setSingleLine(true);
        addFieldWithHelp(loginCard, passwordField,
                "Senha do painel", HELP_SENHA);

        loginButton = new Button(this);
        loginButton.setText("Entrar com Google");
        loginButton.setOnClickListener(v -> startFlow());
        loginCard.addView(loginButton);

        retryButton = new Button(this);
        retryButton.setText("Tentar enviar de novo");
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(v -> {
            if (pendingToken == null) return;
            if (standaloneFlow) sendTokenStandalone(pendingToken);
            else sendToken(pendingToken);
        });
        loginCard.addView(retryButton);

        copyButton = new Button(this);
        copyButton.setText("Copiar token para colar no Termux");
        copyButton.setVisibility(View.GONE);
        copyButton.setOnClickListener(v -> copyToken());
        loginCard.addView(copyButton);

        Button testButton = new Button(this);
        testButton.setText("Testar gotohp embutido");
        testButton.setOnClickListener(v -> testEmbeddedGotohp());
        loginCard.addView(testButton);

        ajustes.addView(text(
                "O login standalone (sem Termux) fica na aba Início. "
                        + "Esta aba é para quem ainda roda o PhotoHub "
                        + "pelo Termux neste aparelho.",
                14, false));
        applyTheme(ajustes);

        // Mensagem de status global: visível em qualquer aba, logo
        // acima da barra de navegação.
        statusView = text("", 15, false);
        statusView.setTextColor(ACCENT);
        statusView.setMaxLines(6);
        statusView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusView.setPadding(dp(20), dp(8), dp(20), dp(8));
        statusView.setBackgroundColor(BG);
        homeLayout.addView(statusView);

        // ----- Barra de navegação inferior -----
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackground(rounded(CARD, STROKE, 0));
        nav.setPadding(dp(8), dp(8), dp(8), dp(10));
        String[][] tabs = {
                {"⌂", "Início"},
                {"🔗", "Links"},
                {"⬇", "Recebidos"},
                {"☁", "Backup"},
                {"⚙", "Ajustes"},
        };
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            Button b = new Button(this);
            b.setText(tabs[i][0] + "\n" + tabs[i][1]);
            b.setAllCaps(false);
            b.setTextSize(13);
            b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
            b.setMinHeight(dp(64));
            b.setPadding(dp(4), dp(8), dp(4), dp(8));
            b.setContentDescription("Aba " + tabs[i][1]);
            b.setOnClickListener(v -> switchTab(index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            nav.addView(b);
            tabButtons.add(b);
        }
        homeLayout.addView(nav);
        switchTab(0);
    }
    private void buildWeb() {
        webLayout = new LinearLayout(this);
        webLayout.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(BG);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        Button cancel = new Button(this);
        cancel.setText("✕ Cancelar");
        cancel.setOnClickListener(v -> {
            stopCapture();
            showHome("Login cancelado.");
        });
        styleButton(cancel);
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
        styleField(edit);
        parent.addView(edit);
        return edit;
    }

    // ---------- ajuda dos campos (botão "!" dentro da caixa, à direita) ----------

    private static final String HELP_EVENTO =
            "É o título que a pessoa vê ao abrir o link de envio.\n\n"
            + "Se preencher: a página mostra esse nome (ex.: \"Natal em "
            + "família\").\n"
            + "Se deixar vazio: vira \"Envio de fotos\".\n\n"
            + "O nome do evento não vai para o Google Fotos — ele só "
            + "aparece lá se você repetir o mesmo nome no campo Álbum. "
            + "Máximo de 80 caracteres.";
    private static final String HELP_ALBUM =
            "É o álbum do Google Fotos onde as fotos enviadas por este "
            + "link vão parar.\n\n"
            + "Se preencher: as fotos entram nesse álbum. Links "
            + "diferentes com o mesmo nome de álbum mandam para o "
            + "mesmo álbum.\n"
            + "Se deixar vazio: sem álbum — as fotos vão direto para "
            + "a biblioteca do Google Fotos.\n\n"
            + "Para o álbum ter o nome do evento, repita o nome aqui. "
            + "Máximo de 80 caracteres e não pode ser \"AUTO\".";
    private static final String HELP_SHARE =
            "Campo opcional: o endereço do álbum no Google Fotos, "
            + "para a pessoa ver as fotos depois de enviar.\n\n"
            + "Se deixar vazio: com o álbum preenchido, o botão "
            + "\"Ver suas fotos\" entra sozinho na página da pessoa "
            + "após o primeiro upload.\n"
            + "Se colar a URL longa do álbum "
            + "(photos.google.com/album/AF1Qip…): os envios caem "
            + "nesse álbum que já existe, e o botão usa esse link.\n"
            + "Link curto (photos.app.goo.gl) só serve para ver: ele "
            + "não identifica o álbum e o envio pode criar outro com "
            + "o mesmo nome.\n\n"
            + "Para a pessoa ver sem login, compartilhe o álbum uma "
            + "vez no Google Fotos.";
    private static final String HELP_DIAS =
            "Por quantos dias o link aceita envios, contando de hoje. "
            + "De 1 a 365 dias (o padrão é 7).\n\n"
            + "Quando o prazo acaba, o link para de aceitar fotos e "
            + "vai para \"Links encerrados\" — dá para reativar "
            + "depois. As fotos já enviadas não são afetadas.";
    private static final String HELP_DIAS_EDIT =
            "Por quantos dias o link volta a aceitar envios, contando "
            + "de hoje. De 1 a 365 dias.\n\n"
            + "Se deixar vazio: mantém a validade atual do link.\n"
            + "Se preencher num link já vencido: ele volta a valer "
            + "pelo novo prazo.";
    private static final String HELP_GIB =
            "O limite total de espaço que este link pode receber, "
            + "somando todas as pessoas. De 1 a 100 GiB (o padrão "
            + "é 5).\n\n"
            + "Exemplo: foto de celular tem uns 2–5 MB, então 5 GiB "
            + "aguenta mais de mil fotos. Quando o limite enche, o "
            + "link recusa envios novos. Além disso, cada link aceita "
            + "no máximo 3.000 arquivos e cada arquivo até 4 GiB.";
    private static final String HELP_BACKUP_ALBUM =
            "É o álbum do Google Fotos onde o backup deste aparelho "
            + "vai parar.\n\n"
            + "Se preencher: as fotos entram nesse álbum (se ele já "
            + "existir pelo app, é reaproveitado).\n"
            + "Se deixar vazio: sem álbum — vão direto para a sua "
            + "biblioteca do Google Fotos.\n\n"
            + "Não pode ser \"AUTO\".";
    private static final String HELP_SENHA =
            "A senha do painel do PhotoHub rodando no Termux neste "
            + "aparelho (a mesma do http://127.0.0.1:8788, criada "
            + "com o senha.sh). Não é a senha do Google nem a do "
            + "Termux.\n\n"
            + "Ela serve para o app confirmar que é você antes de "
            + "abrir o login do Google — assim o token de login não "
            + "é desperdiçado se a senha estiver errada. A senha não "
            + "fica salva no app.";
    private static final String HELP_APELIDO =
            "Um nome seu para reconhecer este aparelho na lista de "
            + "recebimentos (ex.: \"Celular da mãe\").\n\n"
            + "Se preencher: o apelido aparece ao lado do nome fixo "
            + "detectado automaticamente (ex.: \"iPhone · Safari\"), "
            + "que não muda.\n"
            + "Se deixar vazio: fica só o nome fixo.\n\n"
            + "O apelido vale só neste painel; a pessoa não vê.";

    /** Botão circular "!" que abre a explicação do campo. */
    private Button helpButton(String title, String body) {
        Button b = new Button(this);
        b.setTag("help");
        b.setText("!");
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        b.setTextColor(ACCENT);
        b.setBackground(rounded(CARD2, STROKE, 22));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setContentDescription("Ajuda: " + title);
        b.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(body)
                .setPositiveButton("Entendi", null)
                .show());
        // Sobreposto ao fundo do campo, no canto direito interno.
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(dp(42), dp(42));
        lp.gravity = android.view.Gravity.END
                | android.view.Gravity.CENTER_VERTICAL;
        lp.setMargins(0, 0, dp(7), 0);
        b.setLayoutParams(lp);
        return b;
    }

    /**
     * Campo com a bolinha "!" dentro da caixa, no final (canto direito
     * interno). O campo reserva padding direito para o texto não passar
     * por baixo da bolinha; tocar nela abre a ajuda, tocar no resto do
     * campo foca/edita normalmente.
     */
    private void addFieldWithHelp(LinearLayout parent, EditText edit,
                                  String title, String body) {
        edit.setTag("help-field");
        styleField(edit);
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        wrapLp.setMargins(0, dp(6), 0, dp(6));
        wrap.setLayoutParams(wrapLp);
        edit.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(edit);
        wrap.addView(helpButton(title, body)); // por cima do campo
        parent.addView(wrap);
    }

    private EditText fieldWithHelp(LinearLayout parent, String hint,
                                   String value, boolean numeric,
                                   String title, String body) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setText(value);
        edit.setSingleLine(true);
        if (numeric) edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        addFieldWithHelp(parent, edit, title, body);
        return edit;
    }

    private void buildServerStatus(LinearLayout column) {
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
        warningView = text("", 15, true);
        warningView.setTextColor(DANGER);
        warningView.setBackground(rounded(DANGER_BG, DANGER, 14));
        warningView.setPadding(dp(12), dp(10), dp(12), dp(10));
        warningView.setVisibility(View.GONE);
        column.addView(warningView);
        warningDismissButton = new Button(this);
        warningDismissButton.setText("Entendi (esconder aviso do túnel)");
        warningDismissButton.setVisibility(View.GONE);
        warningDismissButton.setOnClickListener(v -> {
            dismissedTunnelError = TunnelManager.lastError();
            refreshPanel();
        });
        column.addView(warningDismissButton);

        serverToggleButton = new Button(this);
        serverToggleButton.setOnClickListener(v -> toggleServer());
        column.addView(serverToggleButton);

        tunnelToggleButton = new Button(this);
        tunnelToggleButton.setOnClickListener(v -> toggleTunnel());
        column.addView(tunnelToggleButton);

    }

    private void buildLinksSection(LinearLayout column) {
        column.addView(text("Novo link de envio", 16, true));
        linkTitleField = fieldWithHelp(column, "Nome do evento (ex.: Natal em família; vazio = Envio de fotos)", "", false, "Nome do evento", HELP_EVENTO);
        linkAlbumField = fieldWithHelp(column, "Álbum (vazio = sem álbum; para usar o nome do evento, repita o nome)", "", false, "Álbum", HELP_ALBUM);
        linkShareField = fieldWithHelp(column, "Link do álbum compartilhado (opcional)", "", false, "Link do álbum compartilhado", HELP_SHARE);
        linkShareField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        column.addView(text(
                "Com o álbum preenchido, o link do álbum entra sozinho na "
                        + "página da pessoa assim que o álbum existir (após "
                        + "o primeiro upload) — o campo acima é opcional e "
                        + "tem prioridade. Para a pessoa ver sem login, "
                        + "compartilhe o álbum uma vez no Google Fotos "
                        + "(botão \"Abrir/compartilhar álbum\" na lista). "
                        + "Para as fotos caírem num álbum que já existe, "
                        + "cole a URL longa da página do álbum "
                        + "(photos.google.com/album/AF1Qip…). Link curto "
                        + "(photos.app.goo.gl) só serve para ver — não "
                        + "identifica o álbum e o envio pode criar outro "
                        + "com o mesmo nome.",
                13, false));
        linkDaysField = fieldWithHelp(column, "Validade em dias", "7", true, "Validade em dias", HELP_DIAS);
        linkGbField = fieldWithHelp(column, "Limite em GiB", "5", true, "Limite em GiB", HELP_GIB);
        Button createButton = new Button(this);
        createButton.setText("+  Criar novo link");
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

    }

    private void buildJobsSection(LinearLayout column) {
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
        String shareUrl = HubDb.normalizeShareUrl(
                linkShareField.getText().toString());
        if (shareUrl == null) {
            statusView.setText("Link do álbum compartilhado inválido: "
                    + "precisa ser um endereço https válido, sem espaços "
                    + "e com até 500 caracteres — ou deixe vazio.");
            return;
        }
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
        HubDb.Link link = HubDb.get(this)
                .createLink(title, album, days, gb, shareUrl);
        linkTitleField.setText("");
        linkAlbumField.setText("");
        linkShareField.setText("");
        String url = linkUrl(link);
        copyText(url);
        String shareWarning = link.notice;
        statusView.setText("Link criado e copiado:\n" + url
                + (shareWarning.isEmpty() ? "" : "\n\n" + shareWarning)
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

    private void copyLink(HubDb.Link link) {
        copyText(linkUrl(link));
        statusView.setText("Link copiado:\n" + linkUrl(link));
    }

    private void shareLink(HubDb.Link link) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT,
                "Envie suas fotos para \"" + link.title + "\": "
                        + linkUrl(link));
        startActivity(Intent.createChooser(intent, "Compartilhar link"));
    }

    /**
     * Abre o álbum no Google Fotos para o dono compartilhar uma vez
     * (o gotohp não compartilha sozinho). Sem key ainda — álbum só é
     * criado no primeiro upload — explica em vez de abrir.
     */
    private void openAlbum(HubDb.Link link) {
        String albumUrl = HubDb.get(this).albumUrlFor(link.album);
        if (albumUrl.isEmpty()) {
            statusView.setText("O álbum \"" + link.album + "\" ainda "
                    + "não foi criado no Google Fotos: esta opção fica "
                    + "disponível após o primeiro upload confirmado. "
                    + "Depois, abra o álbum e compartilhe uma vez no "
                    + "Google Fotos para a pessoa ver sem login.");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(albumUrl)));
        } catch (Exception e) {
            copyText(albumUrl);
            statusView.setText("Não consegui abrir o álbum; link "
                    + "copiado:\n" + albumUrl);
        }
    }

    private void confirmRevokeLink(HubDb.Link link) {
        new AlertDialog.Builder(this)
                .setTitle("Revogar link?")
                .setMessage("Os envios param na hora e o link vai para "
                        + "\"Links encerrados\", onde dá para reativar "
                        + "ou excluir.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Revogar", (dialog, which) -> {
                    HubDb.get(this).revokeLink(link.id);
                    refreshPanel();
                })
                .show();
    }

    private void confirmDeleteLink(HubDb.Link link) {
        new AlertDialog.Builder(this)
                .setTitle("Excluir link definitivamente?")
                .setMessage("O link \"" + link.title + "\" some de vez "
                        + "e não dá para reativar. Os arquivos já "
                        + "recebidos não são apagados.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Excluir", (dialog, which) -> {
                    HubDb.get(this).deleteLink(link.id);
                    refreshPanel();
                })
                .show();
    }

    private void reactivateLink(HubDb.Link link) {
        HubDb.get(this).reactivateLink(link.id);
        statusView.setText("Link reativado: " + link.title
                + (link.expires > HubDb.now()
                        ? " (vale pelo prazo restante)."
                        : " (ganhou +7 dias)."));
        refreshPanel();
    }

    /**
     * Menu de ações do link (•••). Antes eram 5–6 botões lado a lado:
     * estouravam a largura, os últimos espremiam e quebravam letra a
     * letra (EDI/TA/R), esticando a altura da linha e abrindo um vão
     * enorme entre um link e outro.
     */
    private void showLinkMenu(View anchor, HubDb.Link link, boolean active) {
        PopupMenu menu = new PopupMenu(this, anchor);
        android.view.Menu items = menu.getMenu();
        items.add(0, 1, 0, "Copiar link");
        items.add(0, 2, 1, "QR code");
        items.add(0, 3, 2, "Compartilhar");
        items.add(0, 4, 3, "Editar");
        if (!link.album.isEmpty()) {
            items.add(0, 5, 4, "Abrir/compartilhar álbum");
        }
        if (active) {
            items.add(0, 6, 5, "Revogar");
        } else {
            items.add(0, 7, 5, "Reativar");
            items.add(0, 8, 6, "Excluir");
        }
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: copyLink(link); break;
                case 2: showQrCode(link); break;
                case 3: shareLink(link); break;
                case 4: showEditLink(link); break;
                case 5: openAlbum(link); break;
                case 6: confirmRevokeLink(link); break;
                case 7: reactivateLink(link); break;
                case 8: confirmDeleteLink(link); break;
                default: return false;
            }
            return true;
        });
        linkMenuOpen = true;
        menu.setOnDismissListener(m -> linkMenuOpen = false);
        menu.show();
    }

    /**
     * Item compacto da lista de links: título, álbum e resumo curto à
     * esquerda; botão ••• à direita com todas as ações.
     */
    private View linkItemView(HubDb.Link link, boolean active,
                              long[] usage, long[] history,
                              SimpleDateFormat format) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(android.view.Gravity.CENTER_VERTICAL);
        item.setPadding(dp(16), dp(14), dp(10), dp(14));
        item.setBackground(rounded(CARD2, STROKE, 18));
        LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        itemLp.setMargins(0, dp(6), 0, dp(6));
        item.setLayoutParams(itemLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = text(link.title, 16, true);
        title.setPadding(0, 0, 0, 0);
        texts.addView(title);
        StringBuilder summary = new StringBuilder();
        summary.append(link.album.isEmpty()
                ? "Sem álbum (biblioteca)" : "Álbum: " + link.album);
        if (link.shareUrl != null && !link.shareUrl.isEmpty()) {
            summary.append(" · link do álbum salvo");
        }
        summary.append("\n")
                .append(usage[0]).append(" arquivo(s) · ")
                .append(history[0]).append(" confirmado(s) · ")
                .append(history[1]).append(" aparelho(s)")
                .append("\n")
                .append(formatBytes(usage[1])).append(" de ")
                .append(link.cap / HubEngine.GIB).append(" GiB");
        if (history[2] > 0 && history[2] != usage[1]) {
            summary.append(" · ").append(formatBytes(history[2]))
                    .append(" salvos");
        }
        summary.append(active
                ? " · até " + format.format(new Date(link.expires * 1000))
                : " · encerrado");
        if (history[3] > 0) {
            summary.append("\nÚltimo envio: ")
                    .append(format.format(new Date(history[3] * 1000)));
        }
        TextView detail = text(summary.toString(), 14, false);
        detail.setTextColor(MUTED);
        detail.setPadding(0, dp(2), dp(8), 0);
        texts.addView(detail);
        item.addView(texts);

        Button menuButton = new Button(this);
        menuButton.setText("•••");
        menuButton.setTextSize(18);
        menuButton.setContentDescription("Opções do link " + link.title);
        menuButton.setMinWidth(0);
        menuButton.setMinimumWidth(0);
        menuButton.setPadding(dp(10), dp(6), dp(10), dp(6));
        menuButton.setLayoutParams(new LinearLayout.LayoutParams(
                dp(56), dp(56)));
        menuButton.setOnClickListener(v -> showLinkMenu(v, link, active));
        item.addView(menuButton);
        return item;
    }

    private View linkSeparator() {
        View separator = new View(this);
        separator.setBackgroundColor(Color.TRANSPARENT);
        separator.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        return separator;
    }

    /**
     * Editar link já criado: título, álbum, validade (dias de hoje;
     * vazio mantém), cota e link do álbum compartilhado. O token não
     * muda, jobs antigos ficam e álbum novo vale para uploads futuros.
     */
    private void showEditLink(HubDb.Link link) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(8));
        EditText titleField = fieldWithHelp(content,
                "Nome do evento (vazio = Envio de fotos)", link.title, false,
                "Nome do evento", HELP_EVENTO);
        EditText albumField = fieldWithHelp(content,
                "Álbum (vazio = sem álbum)", link.album, false,
                "Álbum", HELP_ALBUM);
        EditText shareField = fieldWithHelp(content,
                "Link do álbum compartilhado (opcional)",
                link.shareUrl == null ? "" : link.shareUrl, false,
                "Link do álbum compartilhado", HELP_SHARE);
        shareField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        content.addView(text(
                "Com álbum preenchido, o link do álbum entra sozinho na "
                        + "página da pessoa após o primeiro upload; este "
                        + "campo é opcional e tem prioridade. URL longa "
                        + "(photos.google.com/album/AF1Qip…) faz os envios "
                        + "caírem nesse álbum. Renomear o álbum mantém o "
                        + "mesmo destino; o título no Google Fotos não "
                        + "muda sozinho.",
                13, false));
        EditText daysField = fieldWithHelp(content,
                "Validade em dias a partir de hoje (vazio = manter)",
                "", true, "Validade em dias", HELP_DIAS_EDIT);
        EditText gbField = fieldWithHelp(content, "Limite em GiB",
                String.valueOf(Math.max(1, link.cap / HubEngine.GIB)), true,
                "Limite em GiB", HELP_GIB);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        new AlertDialog.Builder(this)
                .setTitle("Editar link")
                .setMessage("O endereço do link não muda: quem já recebeu "
                        + "continua usando. Mudança de álbum vale para os "
                        + "próximos envios.")
                .setView(scroll)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", (dialog, which) -> {
                    String title = titleField.getText().toString().trim();
                    if (title.isEmpty()) title = "Envio de fotos";
                    String album = albumField.getText().toString().trim();
                    String shareUrl = HubDb.normalizeShareUrl(
                            shareField.getText().toString());
                    if (shareUrl == null) {
                        statusView.setText("Link do álbum compartilhado "
                                + "inválido: precisa ser um endereço https "
                                + "válido, sem espaços e com até 500 "
                                + "caracteres — ou deixe vazio. Nada foi "
                                + "alterado.");
                        return;
                    }
                    String daysText = daysField.getText().toString().trim();
                    Integer days = null;
                    int gb;
                    try {
                        if (!daysText.isEmpty()) {
                            days = Integer.parseInt(daysText);
                        }
                        gb = Integer.parseInt(
                                gbField.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        statusView.setText("Dias e GiB precisam ser "
                                + "números. Nada foi alterado.");
                        return;
                    }
                    if (title.length() > 80 || album.length() > 80
                            || album.equalsIgnoreCase("AUTO")
                            || (days != null && (days < 1 || days > 365))
                            || gb < 1 || gb > 100) {
                        statusView.setText("Confira o link: nome até 80 "
                                + "caracteres, álbum diferente de AUTO, "
                                + "1–365 dias (ou vazio para manter) e "
                                + "1–100 GiB. Nada foi alterado.");
                        return;
                    }
                    String warning = HubDb.get(this).updateLink(link.id,
                            title, album, days, gb, shareUrl);
                    statusView.setText(warning != null
                            ? "Link atualizado: " + title
                                    + " (o endereço continua o mesmo)."
                                    + (warning.isEmpty()
                                            ? "" : "\n\n" + warning)
                            : "Esse link não existe mais; nada foi alterado.");
                    refreshPanel();
                })
                .show();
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
        if (bytes < 0) return "tamanho desconhecido";
        if (bytes >= HubEngine.GIB) {
            return String.format(Locale.US, "%.2f GiB", bytes / (double) HubEngine.GIB);
        }
        if (bytes >= 1048576) {
            return String.format(Locale.US, "%.2f MiB", bytes / 1048576.0);
        }
        if (bytes >= 1024) {
            return String.format(Locale.US, "%.1f KiB", bytes / 1024.0);
        }
        return bytes + " B";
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
        boolean tunnelOn = TunnelManager.isRunning()
                || TunnelManager.isStarting()
                || TunnelManager.isReconnecting();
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
        }
        if (TunnelManager.isReconnecting()) {
            status.append("\n🔄 Túnel caiu; religando sozinho em ")
                    .append(TunnelManager.reconnectInSeconds())
                    .append("s (tentativa ")
                    .append(TunnelManager.retryAttempt()).append(").");
        } else if (!TunnelManager.reconnectNote().isEmpty()) {
            status.append("\n").append(TunnelManager.reconnectNote());
        }
        serverStatusView.setText(status.toString());
        serverStatusView.setTextColor(PortalServer.isPortalRunning() ? ACCENT : TEXT);
        styleButton(serverToggleButton);
        styleButton(tunnelToggleButton);
        refreshWarnings();

        new Thread(() -> {
            String account = HubEngine.get(this).activeAccount();
            handler.post(() -> {
                accountView.setText(account.isEmpty()
                        ? "⚠️ Nenhuma conta Google conectada no standalone: toque em "
                                + "\"Entrar com Google (standalone)\" antes de receber fotos."
                        : "Conta conectada: " + account);
                if (autoBackupStatusView != null) {
                    autoBackupStatusView.setText(
                            AutoBackup.statusLine(this));
                    boolean autoOn = AutoBackup.enabled(this);
                    autoBackupScanButton.setEnabled(autoOn);
                    autoBackupOffButton.setEnabled(autoOn);
                }
                if (backupAccountView != null) {
                    backupAccountView.setText(account.isEmpty()
                            ? "⚠️ Sem conta conectada: entre primeiro em "
                                    + "\"Entrar com Google (standalone)\" "
                                    + "para usar o backup próprio."
                            : "Conta do backup: " + account);
                }
            });
        }).start();

        if (linkMenuOpen) return;
        HubDb db = HubDb.get(this);
        linksLayout.removeAllViews();
        closedLinksLayout.removeAllViews();
        SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);
        int closedCount = 0;
        boolean firstActive = true;
        boolean firstClosed = true;
        for (HubDb.Link link : db.listLinks()) {
            boolean active = link.active == 1 && link.expires > HubDb.now();
            long[] usage = db.linkUsage(link.id);
            long[] history = db.linkHistory(link.id);
            View item = linkItemView(link, active, usage, history, format);
            if (active) {
                if (!firstActive) linksLayout.addView(linkSeparator());
                firstActive = false;
                linksLayout.addView(item);
            } else {
                closedCount++;
                if (!firstClosed) closedLinksLayout.addView(linkSeparator());
                firstClosed = false;
                closedLinksLayout.addView(item);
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
                    LinearLayout nickContent = new LinearLayout(this);
                    nickContent.setOrientation(LinearLayout.VERTICAL);
                    nickContent.setPadding(dp(20), dp(8), dp(20), dp(8));
                    addFieldWithHelp(nickContent, input,
                            "Apelido do dispositivo", HELP_APELIDO);
                    new AlertDialog.Builder(this)
                            .setTitle("Apelido do dispositivo")
                            .setMessage("Nome fixo: " + fixedName
                                    + "\nO apelido aparece ao lado dele.")
                            .setView(nickContent)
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
        applyTheme(linksLayout);
        applyTheme(closedLinksLayout);
        applyTheme(jobsLayout);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(panelRefresh);
        handler.post(panelRefresh);
        AutoBackup.scanSoon(this);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(panelRefresh);
        super.onPause();
    }

    // ---------- avisos destacados (túnel / espaço) ----------

    /**
     * Banner único (sem spam) atualizado no refresh do painel: túnel que
     * caiu ou deu erro e espaço livre baixo (<2 GiB ou <10% do total).
     * O aviso do túnel some ao religar, ao desligar de propósito ou no
     * "Entendi"; se cair de novo, aparece outra vez.
     */
    private void refreshWarnings() {
        if (warningView == null) return;
        if (TunnelManager.isRunning() || TunnelManager.isStarting()) {
            dismissedTunnelError = "";
        }
        StringBuilder warning = new StringBuilder();
        boolean tunnelWarning = false;
        String tunnelError = TunnelManager.lastError();
        if (!TunnelManager.isRunning() && !TunnelManager.isStarting()
                && !TunnelManager.isReconnecting()
                && !tunnelError.isEmpty()
                && !tunnelError.equals(dismissedTunnelError)) {
            tunnelWarning = true;
            warning.append(TunnelManager.hasDropped()
                    ? "⚠️ Túnel público caiu\n" : "⚠️ Túnel público com erro\n")
                    .append(tunnelError);
        }
        try {
            StatFs stat = new StatFs(
                    HubEngine.rootDir(this).getAbsolutePath());
            long free = stat.getAvailableBytes();
            long total = stat.getTotalBytes();
            if (total > 0 && (free < 2 * HubEngine.GIB || free * 10 < total)) {
                if (warning.length() > 0) warning.append("\n\n");
                warning.append("⚠️ Espaço livre baixo neste aparelho: restam ")
                        .append(formatBytes(free)).append(" de ")
                        .append(formatBytes(total)).append(" (")
                        .append(String.format(Locale.US, "%.1f",
                                free * 100.0 / total))
                        .append("% livre). Recebimentos e backup podem "
                                + "falhar; libere espaço.");
            }
        } catch (Exception ignored) {
            // Sem leitura de espaço, sem aviso (não inventar número).
        }
        warningView.setText(warning.toString());
        warningView.setVisibility(
                warning.length() > 0 ? View.VISIBLE : View.GONE);
        warningDismissButton.setVisibility(
                tunnelWarning ? View.VISIBLE : View.GONE);
    }

    // ---------- backup próprio ----------

    private void buildBackupSection(LinearLayout column) {
        column.addView(text("Backup próprio (deste aparelho)", 18, true));
        column.addView(text(
                "Envia fotos e vídeos deste aparelho para a sua própria "
                        + "conta Google Fotos, pelo gotohp embutido e sem "
                        + "servidor. Nada é apagado do aparelho sem "
                        + "confirmação do Google Fotos e sem você confirmar "
                        + "a exclusão no diálogo do sistema.",
                15, false));
        backupAccountView = text("", 15, false);
        column.addView(backupAccountView);
        backupAlbumField = fieldWithHelp(column,
                "Álbum do backup (vazio = biblioteca)", "", false,
                "Álbum do backup", HELP_BACKUP_ALBUM);
        backupPickGalleryButton = new Button(this);
        backupPickGalleryButton.setText("Selecionar da galeria");
        backupPickGalleryButton.setOnClickListener(v -> pickBackup(true));
        column.addView(backupPickGalleryButton);
        backupPickFilesButton = new Button(this);
        backupPickFilesButton.setText("Selecionar arquivos");
        backupPickFilesButton.setOnClickListener(v -> pickBackup(false));
        column.addView(backupPickFilesButton);

        backupSummaryView = text("Nenhum arquivo selecionado.", 15, false);
        column.addView(backupSummaryView);
        backupTotalBar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        backupTotalBar.setMax(100);
        backupTotalBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
        column.addView(backupTotalBar);
        backupListLayout = new LinearLayout(this);
        backupListLayout.setOrientation(LinearLayout.VERTICAL);
        column.addView(backupListLayout);

        backupStartButton = new Button(this);
        backupStartButton.setText("Iniciar backup");
        backupStartButton.setOnClickListener(v -> startBackup());
        column.addView(backupStartButton);
        backupCancelButton = new Button(this);
        backupCancelButton.setText("Cancelar fila");
        backupCancelButton.setOnClickListener(v -> {
            backupCancelFlag.set(true);
            backupStatusView.setText("Cancelando… o envio atual é "
                    + "interrompido sem confirmação; nada será marcado "
                    + "como salvo.");
            renderBackup();
        });
        column.addView(backupCancelButton);
        backupRetryButton = new Button(this);
        backupRetryButton.setText("Tentar de novo os que falharam");
        backupRetryButton.setOnClickListener(v -> retryBackup());
        column.addView(backupRetryButton);
        backupDeleteButton = new Button(this);
        backupDeleteButton.setText("Apagar do aparelho (só confirmados)");
        backupDeleteButton.setOnClickListener(v -> confirmDeleteBackup());
        column.addView(backupDeleteButton);
        backupClearButton = new Button(this);
        backupClearButton.setText("Limpar seleção");
        backupClearButton.setOnClickListener(v -> confirmClearBackup());
        column.addView(backupClearButton);
        backupStatusView = text("", 15, false);
        column.addView(backupStatusView);

        column.addView(text("Backup automático (pasta vigiada)", 18, true));
        column.addView(text(
                "Escolha uma pasta deste aparelho (ex.: DCIM/Camera) e o "
                        + "PhotoHub sobe foto e vídeo novo sozinho, sem "
                        + "selecionar na mão, para o álbum acima (vazio = "
                        + "biblioteca). Varredura a cada 15 min com o "
                        + "serviço ligado e ao abrir o app. O que já "
                        + "confirmou não sobe de novo e o original NUNCA "
                        + "é apagado automaticamente.",
                15, false));
        autoBackupStatusView = text(AutoBackup.statusLine(this), 15, false);
        column.addView(autoBackupStatusView);
        autoBackupPickButton = new Button(this);
        autoBackupPickButton.setText("Escolher pasta e ativar automático");
        autoBackupPickButton.setOnClickListener(v -> pickAutoFolder());
        column.addView(autoBackupPickButton);
        autoBackupScanButton = new Button(this);
        autoBackupScanButton.setText("Varrer pasta agora");
        autoBackupScanButton.setOnClickListener(v -> {
            AutoBackup.setAlbum(this,
                    backupAlbumField.getText().toString().trim());
            AutoBackup.scanSoon(this);
            autoBackupStatusView.setText(
                    "Varrendo a pasta vigiada… o status atualiza sozinho.");
        });
        column.addView(autoBackupScanButton);
        autoBackupOffButton = new Button(this);
        autoBackupOffButton.setText("Desativar backup automático");
        autoBackupOffButton.setOnClickListener(v -> {
            AutoBackup.setEnabled(this, false, null, null, null);
            autoBackupStatusView.setText(AutoBackup.statusLine(this));
            backupStatusView.setText("Backup automático desativado. "
                    + "O registro do que já confirmou foi mantido.");
        });
        column.addView(autoBackupOffButton);
        boolean autoOn = AutoBackup.enabled(this);
        autoBackupScanButton.setEnabled(autoOn);
        autoBackupOffButton.setEnabled(autoOn);
        renderBackup();
    }

    private void pickAutoFolder() {
        if (!requireEmbedded()) return;
        String album = backupAlbumField.getText().toString().trim();
        if (album.length() > 80 || album.equalsIgnoreCase("AUTO")) {
            backupStatusView.setText("Álbum inválido: até 80 caracteres "
                    + "e diferente de AUTO — ou deixe vazio.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_AUTO_FOLDER);
    }

    private void handleAutoFolderPick(Intent data) {
        Uri tree = data.getData();
        if (tree == null) return;
        try {
            getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            backupStatusView.setText("⚠️ O Android não concedeu acesso "
                    + "permanente a essa pasta; escolha de novo.");
            return;
        }
        String name = "pasta escolhida";
        try {
            String docId = DocumentsContract.getTreeDocumentId(tree);
            Uri doc = DocumentsContract
                    .buildDocumentUriUsingTree(tree, docId);
            try (Cursor cursor = getContentResolver().query(doc,
                    new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null)) {
                if (cursor != null && cursor.moveToFirst()
                        && cursor.getString(0) != null) {
                    name = cursor.getString(0);
                }
            }
        } catch (Exception ignored) {
        }
        String album = backupAlbumField.getText().toString().trim();
        AutoBackup.setEnabled(this, true, tree, name, album);
        // O automático roda com o serviço ligado (e religa no boot).
        if (!HubService.isRunning()) HubService.start(this);
        AutoBackup.scanSoon(this);
        autoBackupStatusView.setText(AutoBackup.statusLine(this));
        autoBackupScanButton.setEnabled(true);
        autoBackupOffButton.setEnabled(true);
        backupStatusView.setText("✅ Backup automático ativado para a "
                + "pasta " + name + ". A primeira varredura já começou; "
                + "arquivos com menos de 1 minuto entram na próxima.");
    }

    private void pickBackup(boolean gallery) {
        if (backupRunning) return;
        if (!requireEmbedded()) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        if (gallery) {
            intent.putExtra(Intent.EXTRA_MIME_TYPES,
                    new String[]{"image/*", "video/*"});
        }
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent,
                gallery ? PICK_BACKUP_GALLERY : PICK_BACKUP_FILES);
    }

    private void handleBackupPick(Intent data) {
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri uri = data.getClipData().getItemAt(i).getUri();
                if (uri != null) uris.add(uri);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        Set<String> known = new HashSet<>();
        for (BackupItem item : backupItems) known.add(item.uri.toString());
        int added = 0;
        int duplicates = 0;
        List<String> rejected = new ArrayList<>();
        for (Uri uri : uris) {
            if (!known.add(uri.toString())) {
                duplicates++;
                continue;
            }
            // Permissão persistente quando o seletor concede: a fila e o
            // "tentar de novo" continuam valendo com a tela aberta.
            if ((data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    != 0) {
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) {
                }
            }
            BackupItem item = new BackupItem();
            item.uri = uri;
            item.name = "arquivo";
            try (Cursor cursor = getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME,
                            OpenableColumns.SIZE},
                    null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameCol = cursor.getColumnIndex(
                            OpenableColumns.DISPLAY_NAME);
                    int sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE);
                    if (nameCol >= 0 && cursor.getString(nameCol) != null
                            && !cursor.getString(nameCol).isEmpty()) {
                        item.name = cursor.getString(nameCol);
                    }
                    if (sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                        item.size = cursor.getLong(sizeCol);
                    }
                }
            } catch (Exception ignored) {
            }
            if (!PortalServer.isSupportedMedia(item.name)) {
                rejected.add(item.name);
                continue;
            }
            if (item.size == 0) {
                rejected.add(item.name + " (vazio)");
                continue;
            }
            backupItems.add(item);
            added++;
        }
        StringBuilder message = new StringBuilder();
        message.append(added).append(added == 1
                ? " arquivo adicionado à fila de backup."
                : " arquivos adicionados à fila de backup.");
        if (duplicates > 0) {
            message.append(" ").append(duplicates)
                    .append(" já estava(m) na seleção.");
        }
        if (!rejected.isEmpty()) {
            message.append(" Formato não aceito (mesmas extensões do "
                    + "portal): ");
            for (int i = 0; i < Math.min(rejected.size(), 5); i++) {
                if (i > 0) message.append(", ");
                message.append(rejected.get(i));
            }
            if (rejected.size() > 5) {
                message.append(" e mais ").append(rejected.size() - 5);
            }
            message.append(".");
        }
        backupStatusView.setText(message.toString());
        renderBackup();
    }

    private String backupStateLabel(BackupItem item) {
        switch (item.state) {
            case "aguardando":
                return "aguardando";
            case "copiando":
                return "copiando " + (item.percent * 2) + "%";
            case "enviando":
                return "enviando ao Google Fotos…";
            case "confirmado":
                return "✅ confirmado no Google Fotos";
            case "falha":
                return "❌ falha";
            case "revisar":
                return "⚠️ revisar (sem confirmação segura)";
            case "cancelado":
                return "cancelado";
            case "apagado":
                return "apagado do aparelho";
            default:
                return item.state;
        }
    }

    private final Runnable renderBackupRunnable = this::renderBackup;

    /** Re-render com freio, para o progresso de cópia não travar a tela. */
    private void postRenderBackup() {
        handler.removeCallbacks(renderBackupRunnable);
        handler.postDelayed(renderBackupRunnable, 250);
    }

    private void renderBackup() {
        if (backupListLayout == null) return;
        int confirmed = 0, failed = 0, review = 0, cancelled = 0;
        int waiting = 0, deleted = 0, done = 0, percentSum = 0;
        long confirmedBytes = 0;
        for (BackupItem item : backupItems) {
            percentSum += item.percent;
            switch (item.state) {
                case "confirmado":
                    confirmed++;
                    done++;
                    if (item.size > 0) confirmedBytes += item.size;
                    break;
                case "falha":
                    failed++;
                    done++;
                    break;
                case "revisar":
                    review++;
                    done++;
                    break;
                case "cancelado":
                    cancelled++;
                    done++;
                    break;
                case "apagado":
                    deleted++;
                    done++;
                    break;
                case "aguardando":
                    waiting++;
                    break;
                default:
                    break;
            }
        }
        int total = backupItems.size();
        backupSummaryView.setText(total == 0
                ? "Nenhum arquivo selecionado."
                : "Confirmados: " + confirmed
                        + " · Falhas: " + failed
                        + " · Revisar: " + review
                        + " · Cancelados: " + cancelled
                        + (deleted > 0 ? " · Apagados do aparelho: " + deleted : "")
                        + " · Total: " + total
                        + "\n" + done + " de " + total + " concluídos"
                        + (confirmed > 0
                                ? " · " + formatBytes(confirmedBytes)
                                        + " confirmados" : ""));
        backupTotalBar.setProgress(total == 0 ? 0 : percentSum / total);
        backupListLayout.removeAllViews();
        for (BackupItem item : backupItems) {
            backupListLayout.addView(text(item.name + "\n"
                    + formatBytes(item.size) + " · "
                    + backupStateLabel(item)
                    + (item.note.isEmpty() ? "" : " · " + item.note),
                    15, false));
            ProgressBar bar = new ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            if ("enviando".equals(item.state)) bar.setIndeterminate(true);
            else bar.setProgress(item.percent);
            bar.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
            backupListLayout.addView(bar);
        }
        applyTheme(backupListLayout);
        backupPickGalleryButton.setEnabled(!backupRunning);
        backupPickFilesButton.setEnabled(!backupRunning);
        backupStartButton.setEnabled(!backupRunning && waiting > 0);
        backupCancelButton.setEnabled(
                backupRunning && !backupCancelFlag.get());
        backupRetryButton.setEnabled(
                !backupRunning && (failed > 0 || cancelled > 0));
        backupDeleteButton.setEnabled(!backupRunning && confirmed > 0);
        backupClearButton.setEnabled(!backupRunning && total > 0);
    }

    private void startBackup() {
        if (backupRunning) return;
        if (!requireEmbedded()) return;
        final String album = backupAlbumField.getText().toString().trim();
        if (album.length() > 80 || album.equalsIgnoreCase("AUTO")) {
            backupStatusView.setText("Álbum inválido: até 80 caracteres e "
                    + "diferente de AUTO — ou deixe vazio para a biblioteca.");
            return;
        }
        boolean anyWaiting = false;
        for (BackupItem item : backupItems) {
            if ("aguardando".equals(item.state)) anyWaiting = true;
        }
        if (!anyWaiting) {
            backupStatusView.setText("Nada aguardando: selecione fotos ou "
                    + "vídeos, ou use \"Tentar de novo os que falharam\".");
            return;
        }
        backupRunning = true;
        backupCancelFlag.set(false);
        backupStatusView.setText("Conferindo a conta standalone…");
        renderBackup();
        new Thread(() -> {
            String account = HubEngine.get(this).activeAccount();
            if (account.isEmpty()) {
                backupRunning = false;
                handler.post(() -> {
                    backupStatusView.setText("⚠️ Nenhuma conta Google "
                            + "conectada no standalone. Toque em \"Entrar "
                            + "com Google (standalone)\" primeiro e depois "
                            + "inicie o backup.");
                    renderBackup();
                });
                return;
            }
            handler.post(() -> backupStatusView.setText("Conta: " + account
                    + ". Backup em andamento — mantenha o app aberto."));
            String finalMessage = runBackupQueue(album);
            backupRunning = false;
            handler.post(() -> {
                backupStatusView.setText(finalMessage);
                renderBackup();
            });
        }, "photohub-backup").start();
    }

    private void retryBackup() {
        if (backupRunning) return;
        int reset = 0;
        for (BackupItem item : backupItems) {
            if ("falha".equals(item.state) || "cancelado".equals(item.state)) {
                item.state = "aguardando";
                item.note = "";
                item.percent = 0;
                reset++;
            }
        }
        if (reset == 0) {
            backupStatusView.setText("Nada para tentar de novo.");
            renderBackup();
            return;
        }
        backupStatusView.setText(reset
                + " item(ns) de volta à fila, sem precisar selecionar "
                + "de novo.");
        renderBackup();
        startBackup();
    }

    private void confirmClearBackup() {
        if (backupRunning || backupItems.isEmpty()) return;
        int confirmed = 0;
        for (BackupItem item : backupItems) {
            if ("confirmado".equals(item.state)) confirmed++;
        }
        new AlertDialog.Builder(this)
                .setTitle("Limpar seleção?")
                .setMessage("Remove a lista de backup e as cópias "
                        + "temporárias locais. Os arquivos originais não "
                        + "são apagados do aparelho."
                        + (confirmed > 0
                                ? "\n\n⚠️ Há " + confirmed + " confirmado(s) "
                                        + "que ainda não foram apagados do "
                                        + "aparelho; limpar perde o botão "
                                        + "de apagar só esses."
                                : ""))
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Limpar", (dialog, which) -> {
                    for (BackupItem item : backupItems) {
                        if (item.tempCopy != null) item.tempCopy.delete();
                    }
                    backupItems.clear();
                    backupStatusView.setText("Seleção de backup limpa.");
                    renderBackup();
                })
                .show();
    }

    /** Lotes de até 20, mantendo par Live Photo no mesmo lote. */
    private List<List<BackupItem>> backupBatches(List<BackupItem> pending) {
        List<List<BackupItem>> batches = new ArrayList<>();
        Set<BackupItem> used = new HashSet<>();
        List<BackupItem> batch = new ArrayList<>();
        for (BackupItem item : pending) {
            if (used.contains(item)) continue;
            List<BackupItem> partners = new ArrayList<>();
            if (HubEngine.pairable(item.name)) {
                for (BackupItem other : pending) {
                    if (other == item || used.contains(other)) continue;
                    if (HubEngine.pairable(other.name)
                            && HubEngine.stemOf(other.name)
                                    .equals(HubEngine.stemOf(item.name))) {
                        partners.add(other);
                    }
                }
                // Só puxa o grupo se houver par foto+vídeo de verdade.
                List<String> groupNames = new ArrayList<>();
                groupNames.add(item.name);
                for (BackupItem partner : partners) {
                    groupNames.add(partner.name);
                }
                if (!HubEngine.hasLivePhotoPair(groupNames)) {
                    partners.clear();
                }
            }
            if (batch.size() + 1 + partners.size() > 20
                    && !batch.isEmpty()) {
                batches.add(batch);
                batch = new ArrayList<>();
            }
            batch.add(item);
            used.add(item);
            for (BackupItem partner : partners) {
                if (batch.size() >= 20) break;
                batch.add(partner);
                used.add(partner);
            }
            if (batch.size() >= 20) {
                batches.add(batch);
                batch = new ArrayList<>();
            }
        }
        if (!batch.isEmpty()) batches.add(batch);
        return batches;
    }

    private String runBackupQueue(String album) {
        HubEngine engine = HubEngine.get(this);
        HubDb db = HubDb.get(this);
        List<BackupItem> pending = new ArrayList<>();
        for (BackupItem item : backupItems) {
            if ("aguardando".equals(item.state)) pending.add(item);
        }
        File dir = new File(getFilesDir(), "backup-proprio");
        if (!dir.exists() && !dir.mkdirs()) {
            return "❌ Não consegui criar a pasta privada do backup.";
        }
        for (List<BackupItem> batch : backupBatches(pending)) {
            if (backupCancelFlag.get()) break;
            // Espaço para as cópias temporárias do lote + margem.
            long needed = 0;
            for (BackupItem item : batch) {
                boolean reuse = item.tempCopy != null
                        && item.tempCopy.exists()
                        && (item.size <= 0
                                || item.tempCopy.length() == item.size);
                if (!reuse && item.size > 0) needed += item.size;
            }
            try {
                long free = new StatFs(dir.getAbsolutePath())
                        .getAvailableBytes();
                if (free < needed + 256L * 1024 * 1024) {
                    return "❌ Espaço insuficiente para a cópia temporária "
                            + "do próximo lote: restam " + formatBytes(free)
                            + " e o lote precisa de "
                            + formatBytes(needed) + " + margem. Libere "
                            + "espaço e inicie de novo; nada foi apagado.";
                }
            } catch (Exception ignored) {
            }
            boolean batchCancelled = false;
            for (BackupItem item : batch) {
                if (backupCancelFlag.get()) {
                    batchCancelled = true;
                    break;
                }
                if (!copyBackupItem(item, dir)) {
                    if ("cancelado".equals(item.state)) {
                        batchCancelled = true;
                        break;
                    }
                }
            }
            if (batchCancelled) break;
            List<BackupItem> ready = new ArrayList<>();
            for (BackupItem item : batch) {
                if (item.tempCopy != null && item.tempCopy.exists()) {
                    ready.add(item);
                }
            }
            if (ready.isEmpty()) continue;
            for (BackupItem item : ready) {
                item.state = "enviando";
                item.percent = 50;
                item.note = "";
            }
            handler.post(this::renderBackup);
            List<File> paths = new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (BackupItem item : ready) {
                paths.add(item.tempCopy);
                names.add(item.tempCopy.getName());
            }
            boolean hasPair = HubEngine.hasLivePhotoPair(names);
            String storedKey = album.isEmpty() ? null : db.albumKeyFor(album);
            HubEngine.UploadOutcome outcome = engine.runUploadCancellable(
                    paths,
                    album.isEmpty() ? null
                            : storedKey != null ? storedKey : album,
                    hasPair, backupCancelFlag);
            if (!outcome.cancelled && !album.isEmpty()
                    && storedKey != null
                    && (outcome.cliError || !outcome.albumError.isEmpty())) {
                // Key pode apontar para álbum apagado: limpa e tenta 1x
                // pelo nome, igual à fila do servidor.
                db.deleteAlbumKey(album);
                outcome = engine.runUploadCancellable(
                        paths, album, hasPair, backupCancelFlag);
            }
            applyBackupOutcome(engine, db, album, ready, outcome);
            handler.post(this::renderBackup);
            if (outcome.cancelled) break;
        }
        if (backupCancelFlag.get()) {
            for (BackupItem item : pending) {
                if ("aguardando".equals(item.state)
                        || "copiando".equals(item.state)) {
                    item.state = "cancelado";
                    item.note = "cancelado antes de enviar";
                }
            }
        }
        int confirmed = 0, failed = 0, review = 0, cancelled = 0;
        for (BackupItem item : backupItems) {
            switch (item.state) {
                case "confirmado": confirmed++; break;
                case "falha": failed++; break;
                case "revisar": review++; break;
                case "cancelado": cancelled++; break;
                default: break;
            }
        }
        return (backupCancelFlag.get()
                ? "Fila cancelada. " : "Backup concluído. ")
                + "Confirmados: " + confirmed
                + " · Falhas: " + failed
                + " · Revisar: " + review
                + " · Cancelados: " + cancelled
                + " · Total na seleção: " + backupItems.size() + "."
                + (confirmed > 0
                        ? "\nUse \"Apagar do aparelho\" para remover só os "
                                + "confirmados, com o diálogo do sistema."
                        : "")
                + (review > 0
                        ? "\n⚠️ Itens em \"revisar\" não têm confirmação "
                                + "segura: confira no Google Fotos antes "
                                + "de apagar qualquer coisa."
                        : "");
    }

    /** Copia para a pasta privada preservando o nome original. */
    private boolean copyBackupItem(BackupItem item, File dir) {
        if (item.tempCopy != null && item.tempCopy.exists()
                && (item.size <= 0 || item.tempCopy.length() == item.size)) {
            item.percent = 50;
            return true;
        }
        if (item.tempCopy != null) {
            item.tempCopy.delete();
            item.tempCopy = null;
        }
        String name = HubEngine.safeName(item.name);
        File dest = new File(dir, name);
        int n = 1;
        while (dest.exists()) {
            n++;
            int dot = name.lastIndexOf('.');
            dest = new File(dir, dot > 0
                    ? name.substring(0, dot) + "-" + n + name.substring(dot)
                    : name + "-" + n);
        }
        item.state = "copiando";
        item.percent = 0;
        item.note = "";
        handler.post(this::renderBackup);
        long copied = 0;
        try (InputStream in = getContentResolver().openInputStream(item.uri);
             FileOutputStream out = new FileOutputStream(dest)) {
            if (in == null) throw new Exception("sem acesso ao arquivo");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (backupCancelFlag.get()) {
                    out.close();
                    dest.delete();
                    item.state = "cancelado";
                    item.note = "cancelado durante a cópia";
                    handler.post(this::renderBackup);
                    return false;
                }
                out.write(buffer, 0, read);
                copied += read;
                item.percent = item.size > 0
                        ? (int) Math.min(50, copied * 50 / item.size) : 25;
                postRenderBackup();
            }
        } catch (Exception e) {
            dest.delete();
            item.state = "falha";
            item.note = "não consegui ler o arquivo do aparelho ("
                    + e.getClass().getSimpleName() + "); tente de novo";
            handler.post(this::renderBackup);
            return false;
        }
        if (item.size > 0 && copied != item.size) {
            dest.delete();
            item.state = "falha";
            item.note = "cópia incompleta (" + formatBytes(copied) + " de "
                    + formatBytes(item.size) + "); tente de novo";
            handler.post(this::renderBackup);
            return false;
        }
        if (item.size <= 0) item.size = copied;
        item.tempCopy = dest;
        item.percent = 50;
        return true;
    }

    private void applyBackupOutcome(HubEngine engine, HubDb db, String album,
                                    List<BackupItem> ready,
                                    HubEngine.UploadOutcome outcome) {
        if (outcome.cancelled) {
            for (BackupItem item : ready) {
                item.state = "cancelado";
                item.note = "cancelado durante o envio, sem confirmação — "
                        + "confira no Google Fotos antes de apagar";
            }
            return;
        }
        if (outcome.summary == null) {
            for (BackupItem item : ready) {
                if (outcome.cliError) {
                    item.state = "falha";
                    item.note = outcome.exitCode == -1
                            ? "tempo esgotado no envio; tente de novo"
                            : "o gotohp falhou (exit " + outcome.exitCode
                                    + "); confira a conexão e tente de novo";
                } else {
                    item.state = "revisar";
                    item.note = "envio sem confirmação no retorno; confira "
                            + "no Google Fotos antes de apagar";
                }
            }
            return;
        }
        if (!album.isEmpty() && outcome.albumError.isEmpty()
                && outcome.albumKey != null) {
            db.saveAlbumKey(album, outcome.albumKey);
        }
        JSONArray results = outcome.summary.optJSONArray("results");
        for (BackupItem item : ready) {
            JSONObject r = engine.resultFor(results,
                    item.tempCopy.getName());
            if (!outcome.albumError.isEmpty()) {
                item.state = "revisar";
                item.percent = 100;
                item.note = "enviado, mas o álbum falhou; confira no "
                        + "Google Fotos antes de apagar";
                if (r != null) {
                    item.mediaKey = r.optString("mediaKey", "");
                }
            } else if (r != null && r.optBoolean("success", false)
                    && !r.optString("mediaKey", "").isEmpty()) {
                item.state = "confirmado";
                item.percent = 100;
                item.mediaKey = r.optString("mediaKey");
                item.note = album.isEmpty()
                        ? "salvo no Google Fotos" : "salvo no álbum";
                item.tempCopy.delete();
                item.tempCopy = null;
            } else if (r != null && r.optBoolean("skipped", false)
                    && "remote-duplicate".equals(r.optString("skipCode", ""))) {
                item.state = "confirmado";
                item.percent = 100;
                item.mediaKey = r.optString("mediaKey", "");
                item.note = "já estava no Google Fotos";
                item.tempCopy.delete();
                item.tempCopy = null;
            } else {
                item.state = "falha";
                String error = r != null ? r.optString("error", "") : "";
                error = error.replaceAll("[\\u0000-\\u001f]", " ").trim();
                if (error.length() > 160) {
                    error = error.substring(0, 160) + "…";
                }
                item.note = "falha no envio"
                        + (error.isEmpty() ? "; tente de novo"
                                : ": " + error);
            }
        }
    }

    private void confirmDeleteBackup() {
        if (backupRunning) return;
        List<BackupItem> confirmed = new ArrayList<>();
        long bytes = 0;
        for (BackupItem item : backupItems) {
            if ("confirmado".equals(item.state)) {
                confirmed.add(item);
                if (item.size > 0) bytes += item.size;
            }
        }
        if (confirmed.isEmpty()) {
            backupStatusView.setText("Nenhum item confirmado para apagar. "
                    + "Só apago do aparelho o que o Google Fotos "
                    + "confirmou.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Apagar do aparelho?")
                .setMessage(confirmed.size()
                        + " arquivo(s) confirmado(s) no Google Fotos ("
                        + formatBytes(bytes) + ") serão apagados deste "
                        + "aparelho. Itens com falha, em revisão ou "
                        + "cancelados NÃO são apagados.\n\n"
                        + (Build.VERSION.SDK_INT >= 30
                                ? "O Android vai mostrar o diálogo oficial "
                                        + "de exclusão para você confirmar."
                                : "Neste Android a exclusão é manual; vou "
                                        + "mostrar a lista dos confirmados."))
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Continuar",
                        (dialog, which) -> deleteConfirmedBackup(confirmed))
                .show();
    }

    /**
     * URI do seletor de documentos do provedor de mídia vira URI do
     * MediaStore (image:123 / video:123), que é o que o
     * createDeleteRequest aceita. Outros provedores passam como estão e,
     * se o sistema recusar, cai para a instrução manual.
     */
    private Uri mediaStoreUri(Uri uri) {
        try {
            if ("com.android.providers.media.documents"
                    .equals(uri.getAuthority())) {
                String docId = DocumentsContract.getDocumentId(uri);
                String[] parts = docId.split(":");
                if (parts.length == 2) {
                    long id = Long.parseLong(parts[1]);
                    if ("image".equals(parts[0])) {
                        return ContentUris.withAppendedId(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                id);
                    }
                    if ("video".equals(parts[0])) {
                        return ContentUris.withAppendedId(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                id);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return uri;
    }

    private void deleteConfirmedBackup(List<BackupItem> confirmed) {
        if (Build.VERSION.SDK_INT < 30) {
            manualDeleteInstructions(confirmed,
                    "Este Android (antes do 11) não tem o diálogo oficial "
                            + "de exclusão em lote.");
            return;
        }
        List<Uri> uris = new ArrayList<>();
        for (BackupItem item : confirmed) uris.add(mediaStoreUri(item.uri));
        try {
            PendingIntent request = MediaStore.createDeleteRequest(
                    getContentResolver(), uris);
            pendingDeleteItems = confirmed;
            startIntentSenderForResult(request.getIntentSender(),
                    DELETE_BACKUP, null, 0, 0, 0);
        } catch (Exception e) {
            pendingDeleteItems = null;
            manualDeleteInstructions(confirmed,
                    "O sistema não aceitou excluir estes arquivos pelo "
                            + "diálogo oficial (" + e.getClass()
                                    .getSimpleName() + ").");
        }
    }

    private void manualDeleteInstructions(List<BackupItem> confirmed,
                                          String reason) {
        StringBuilder message = new StringBuilder(reason);
        message.append("\n\nEstes ").append(confirmed.size())
                .append(" arquivo(s) estão confirmados no Google Fotos; "
                        + "apague-os manualmente na galeria ou no "
                        + "gerenciador de arquivos:\n");
        for (int i = 0; i < Math.min(confirmed.size(), 15); i++) {
            message.append("\n• ").append(confirmed.get(i).name);
        }
        if (confirmed.size() > 15) {
            message.append("\n• … e mais ").append(confirmed.size() - 15);
        }
        new AlertDialog.Builder(this)
                .setTitle("Apagar manualmente")
                .setMessage(message.toString())
                .setPositiveButton("Entendi", null)
                .show();
        backupStatusView.setText("Exclusão manual: " + confirmed.size()
                + " confirmado(s) aguardando você apagar na galeria. "
                + "Nada foi apagado pelo app.");
    }

    private void handleDeleteResult(int resultCode) {
        List<BackupItem> items = pendingDeleteItems;
        pendingDeleteItems = null;
        if (items == null) return;
        if (resultCode == RESULT_OK) {
            for (BackupItem item : items) {
                if ("confirmado".equals(item.state)) {
                    item.state = "apagado";
                    item.note = "confirmado no Google Fotos e apagado "
                            + "do aparelho";
                }
            }
            backupStatusView.setText("✅ " + items.size()
                    + " arquivo(s) confirmado(s) apagado(s) do aparelho "
                    + "pelo diálogo do sistema.");
        } else {
            backupStatusView.setText("Exclusão cancelada no diálogo do "
                    + "sistema; nada foi apagado do aparelho.");
        }
        renderBackup();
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
        if (requestCode == PICK_BACKUP_GALLERY
                || requestCode == PICK_BACKUP_FILES) {
            if (resultCode != RESULT_OK || data == null) {
                backupStatusView.setText("Seleção de backup cancelada.");
                return;
            }
            handleBackupPick(data);
            return;
        }
        if (requestCode == PICK_AUTO_FOLDER) {
            if (resultCode != RESULT_OK || data == null) {
                backupStatusView.setText(
                        "Escolha da pasta cancelada.");
                return;
            }
            handleAutoFolderPick(data);
            return;
        }
        if (requestCode == DELETE_BACKUP) {
            handleDeleteResult(resultCode);
            return;
        }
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
