/*
 * MainActivity restaurado da 2.10.5 em 31/12/2026: descompilado com
 * CFR 0.152 a partir dos .class preservados do build 2.10.5
 * (tmp2105/out/classes), com correções manuais de tipos/variáveis
 * do descompilador. Interface idêntica à 2.10.5 (redesign 2.11.0
 * rejeitado pelo Gustavo; arquivado em tmp2110/redesign-rejeitado).
 *
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  android.app.Activity
 *  android.app.PendingIntent
 *  android.content.ClipData
 *  android.content.ClipboardManager
 *  android.content.ContentResolver
 *  android.content.ContentUris
 *  android.content.ContentValues
 *  android.content.Context
 *  android.content.DialogInterface
 *  android.content.Intent
 *  android.content.res.ColorStateList
 *  android.database.Cursor
 *  android.graphics.Bitmap
 *  android.graphics.Bitmap$Config
 *  android.graphics.Color
 *  android.graphics.drawable.Drawable
 *  android.graphics.drawable.GradientDrawable
 *  android.graphics.drawable.ShapeDrawable
 *  android.net.Uri
 *  android.os.Build$VERSION
 *  android.os.Bundle
 *  android.os.Handler
 *  android.os.Looper
 *  android.os.PersistableBundle
 *  android.os.StatFs
 *  android.provider.DocumentsContract
 *  android.provider.MediaStore
 *  android.provider.MediaStore$Images$Media
 *  android.provider.MediaStore$Video$Media
 *  android.provider.Settings$Secure
 *  android.text.TextUtils$TruncateAt
 *  android.view.ContextThemeWrapper
 *  android.view.Menu
 *  android.view.View
 *  android.view.ViewGroup
 *  android.view.ViewGroup$LayoutParams
 *  android.webkit.CookieManager
 *  android.webkit.JavascriptInterface
 *  android.webkit.WebChromeClient
 *  android.webkit.WebSettings
 *  android.webkit.WebView
 *  android.webkit.WebViewClient
 *  android.widget.Button
 *  android.widget.EditText
 *  android.widget.FrameLayout
 *  android.widget.FrameLayout$LayoutParams
 *  android.widget.ImageView
 *  android.widget.LinearLayout
 *  android.widget.LinearLayout$LayoutParams
 *  android.widget.PopupMenu
 *  android.widget.ProgressBar
 *  android.widget.ScrollView
 *  android.widget.TextView
 *  androidx.activity.OnBackPressedCallback
 *  androidx.appcompat.app.AppCompatActivity
 *  androidx.dynamicanimation.animation.DynamicAnimation
 *  androidx.dynamicanimation.animation.FloatPropertyCompat
 *  androidx.dynamicanimation.animation.SpringAnimation
 *  androidx.dynamicanimation.animation.SpringForce
 *  androidx.graphics.shapes.RoundedPolygon
 *  androidx.lifecycle.LifecycleOwner
 *  com.google.android.material.bottomnavigation.BottomNavigationView
 *  com.google.android.material.button.MaterialButton
 *  com.google.android.material.card.MaterialCardView
 *  com.google.android.material.chip.Chip
 *  com.google.android.material.color.DynamicColors
 *  com.google.android.material.dialog.MaterialAlertDialogBuilder
 *  com.google.android.material.loadingindicator.LoadingIndicator
 *  com.google.android.material.navigation.NavigationBarView
 *  com.google.android.material.progressindicator.LinearProgressIndicator
 *  com.google.android.material.shape.MaterialShapes
 *  com.google.android.material.shape.ShapeAppearanceModel$Builder
 *  com.google.android.material.textfield.TextInputEditText
 *  com.google.android.material.textfield.TextInputLayout
 *  com.google.zxing.BarcodeFormat
 *  com.google.zxing.EncodeHintType
 *  com.google.zxing.common.BitMatrix
 *  com.google.zxing.qrcode.QRCodeWriter
 *  org.json.JSONArray
 *  org.json.JSONObject
 */
package com.dutragusta.photohublogin;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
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
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.graphics.shapes.RoundedPolygon;
import androidx.lifecycle.LifecycleOwner;
import com.dutragusta.photohublogin.AdminServer;
import com.dutragusta.photohublogin.AlbumEnsure;
import com.dutragusta.photohublogin.AutoBackup;
import com.dutragusta.photohublogin.HubDb;
import com.dutragusta.photohublogin.HubEngine;
import com.dutragusta.photohublogin.HubService;
import com.dutragusta.photohublogin.PortalServer;
import com.dutragusta.photohublogin.TunnelManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.loadingindicator.LoadingIndicator;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.shape.MaterialShapes;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity
extends AppCompatActivity {
    private static final String EMBEDDED_SETUP_URL = "https://accounts.google.com/EmbeddedSetup";
    private static final String ACCOUNTS_ORIGIN = "https://accounts.google.com";
    private static final String PHOTOHUB_BASE = "http://127.0.0.1:8788";
    private static final long POLL_MS = 1000L;
    private static final long TIMEOUT_MS = 900000L;
    private static final int PICK_TEST_FILE = 42;
    private static final int PICK_BACKUP_GALLERY = 43;
    private static final int PICK_BACKUP_FILES = 44;
    private static final int DELETE_BACKUP = 45;
    private static final int PICK_AUTO_FOLDER = 46;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout homeLayout;
    private FrameLayout rootLayout;
    private final List<View> tabPages = new ArrayList<View>();
    private final List<View> tabHeaders = new ArrayList<View>();
    private final List<SpringAnimation> tabIconAnimations = new ArrayList<SpringAnimation>();
    private NavigationBarView navView;
    private MaterialCardView navCard;
    private final NavShrink navShrink = new NavShrink();
    private boolean navShrunk;
    private int navExpandedHeight;
    private ValueAnimator navAnimator;
    private Chip serverChip;
    private LoadingIndicator tunnelLoading;
    private static final int[] TAB_IDS = new int[]{2131231179, 2131231180, 2131231181, 2131231178, 2131231177};
    private int currentTab;
    private LinearLayout webLayout;
    private EditText passwordField;
    private TextView statusView;
    // Pop-up de status flutuante acima da cápsula (estilo Snackbar M3):
    // fila de mensagens, some sozinho ou ao tocar; erro importante fica
    // até dispensar. Regras de duração/importância em StatusPopup.
    private LinearLayout statusPopup;
    private final ArrayDeque<String> statusQueue = new ArrayDeque<String>();
    private boolean statusShowing;
    private boolean statusInternalSet;
    private String currentStatusMessage = "";
    private final Runnable statusDismissRunnable = () -> this.dismissStatusPopup(true);
    private Button loginButton;
    private Button retryButton;
    private Button copyButton;
    private Button standaloneLoginButton;
    private Button standaloneUploadButton;
    private TextView adminStatusView;
    private Button adminPairButton;
    private Button adminUnpairButton;
    private WebView webView;
    private TextView serverStatusView;
    private TextView warningView;
    private Button warningDismissButton;
    private String dismissedTunnelError = "";
    private TextView accountView;
    private static final int TAB_PERFIL = 5;
    private TextView profileAvatar;
    private TextView profileInitialView;
    private TextView profileEmailView;
    private TextView profileStateView;
    private TextView profileCheckedView;
    private volatile String cachedAccount = "";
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
    private boolean linkMenuOpen;
    private LinearLayout jobsLayout;
    private final Runnable panelRefresh = new Runnable(){

        @Override
        public void run() {
            MainActivity.this.refreshPanel();
            MainActivity.this.handler.postDelayed((Runnable)this, 5000L);
        }
    };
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
    private static final String ACCOUNT_WARNING = "\u26a0\ufe0f Aviso importante: o PhotoHub usa uma rota n\u00e3o oficial do Google Fotos. O Google pode limitar, deslogar ou at\u00e9 encerrar a conta conectada a qualquer momento. Use sempre uma conta Google secund\u00e1ria, criada s\u00f3 pra isso \u2014 nunca sua conta principal, de trabalho ou de estudos. Mantenha outra c\u00f3pia das fotos importantes: n\u00e3o deixe o PhotoHub ser o \u00fanico lugar onde elas existem.";
    private final List<BackupItem> backupItems = new ArrayList<BackupItem>();
    private final AtomicBoolean backupCancelFlag = new AtomicBoolean(false);
    private volatile boolean backupRunning;
    private List<BackupItem> pendingDeleteItems;
    private String sessionKey;
    private String pendingToken;
    private boolean capturing;
    private boolean standaloneFlow;
    private long captureDeadline;
    private final Runnable pollCookies = new Runnable(){

        @Override
        public void run() {
            if (!MainActivity.this.capturing) {
                return;
            }
            String string = MainActivity.this.readOauthToken();
            if (string != null && string.length() >= 20) {
                MainActivity.this.onTokenCaptured(string);
                return;
            }
            if (System.currentTimeMillis() > MainActivity.this.captureDeadline) {
                MainActivity.this.stopCapture();
                MainActivity.this.showHome("Tempo esgotado no login do Google. Tente de novo.");
                return;
            }
            MainActivity.this.handler.postDelayed((Runnable)this, 1000L);
        }
    };
    private static final int BG = Color.rgb((int)243, (int)246, (int)238);
    private static final int CARD = Color.rgb((int)255, (int)255, (int)255);
    private static final int CARD2 = Color.rgb((int)233, (int)242, (int)226);
    private static final int STROKE = Color.rgb((int)196, (int)212, (int)190);
    private static final int ACCENT = Color.rgb((int)20, (int)108, (int)46);
    private static final int ACCENT_DARK = Color.rgb((int)255, (int)255, (int)255);
    private static final int TEXT = Color.rgb((int)22, (int)33, (int)26);
    private static final int MUTED = Color.rgb((int)74, (int)90, (int)78);
    private static final int DANGER = Color.rgb((int)179, (int)38, (int)30);
    private static final int DANGER_BG = Color.rgb((int)249, (int)222, (int)220);
    private static final int PRIMARY_CONTAINER = Color.rgb((int)183, (int)239, (int)196);
    private static final int ON_PRIMARY_CONTAINER = Color.rgb((int)6, (int)61, (int)28);
    private static final int SECONDARY = Color.rgb((int)91, (int)75, (int)196);
    private static final int SECONDARY_CONTAINER = Color.rgb((int)227, (int)220, (int)255);
    private static final int ON_SECONDARY_CONTAINER = Color.rgb((int)43, (int)27, (int)105);
    private static final int TERTIARY_CONTAINER = Color.rgb((int)255, (int)223, (int)184);
    private static final int ON_TERTIARY_CONTAINER = Color.rgb((int)90, (int)50, (int)0);
    private static final String HELP_EVENTO = "\u00c9 o t\u00edtulo que a pessoa v\u00ea ao abrir o link de envio.\n\nSe preencher: a p\u00e1gina mostra esse nome (ex.: \"Natal em fam\u00edlia\").\nSe deixar vazio: vira \"Envio de fotos\".\n\nO nome do evento n\u00e3o vai para o Google Fotos \u2014 ele s\u00f3 aparece l\u00e1 se voc\u00ea repetir o mesmo nome no campo \u00c1lbum. M\u00e1ximo de 80 caracteres.";
    private static final String HELP_ALBUM = "\u00c9 o \u00e1lbum do Google Fotos onde as fotos enviadas por este link v\u00e3o parar.\n\nSe preencher: as fotos entram nesse \u00e1lbum. Links diferentes com o mesmo nome de \u00e1lbum mandam para o mesmo \u00e1lbum.\nSe deixar vazio: sem \u00e1lbum \u2014 as fotos v\u00e3o direto para a biblioteca do Google Fotos.\n\nO \u00e1lbum \u00e9 criado j\u00e1 ao criar o link. Se o Google recusar criar o \u00e1lbum vazio, o PhotoHub cria o \u00e1lbum com uma imagem inicial remov\u00edvel (\"\u00c1lbum criado pelo PhotoHub\") \u2014 pode apag\u00e1-la manualmente no Google Fotos, o \u00e1lbum continua existindo.\n\nPara o \u00e1lbum ter o nome do evento, repita o nome aqui. M\u00e1ximo de 80 caracteres e n\u00e3o pode ser \"AUTO\".";
    private static final String HELP_SHARE = "Campo opcional: o link P\u00daBLICO do \u00e1lbum compartilhado (photos.app.goo.gl/\u2026), para a pessoa ver as fotos sem login.\n\nSe deixar vazio: com o \u00e1lbum preenchido, o PhotoHub cria e compartilha o \u00e1lbum automaticamente ao criar o link, e o bot\u00e3o \"Ver \u00e1lbum\" entra na p\u00e1gina da pessoa sem passo manual. Colabora\u00e7\u00f5es, coment\u00e1rios/rea\u00e7\u00f5es e localiza\u00e7\u00e3o nascem ligados. Se o compartilhamento autom\u00e1tico falhar, compartilhe uma vez no Google Fotos e cole o link p\u00fablico aqui (menu do link \u2192 \"Colar link de compartilhamento\").\nURL longa (photos.google.com/album/AF1Qip\u2026) \u00e9 o endere\u00e7o PRIVADO do \u00e1lbum: ela s\u00f3 serve aqui para apontar um \u00e1lbum que j\u00e1 existe (os envios caem nele); ela nunca vai para o convidado, porque sem login ela d\u00e1 erro.\nLink curto (photos.app.goo.gl) s\u00f3 serve para ver: ele n\u00e3o identifica o \u00e1lbum \u2014 cole-o depois que o \u00e1lbum deste link j\u00e1 existir, sen\u00e3o o envio pode criar outro com o mesmo nome.";
    private static final String HELP_DIAS = "Por quantos dias o link aceita envios, contando de hoje. De 1 a 365 dias (o padr\u00e3o \u00e9 7).\n\nQuando o prazo acaba, o link para de aceitar fotos e vai para \"Links encerrados\" \u2014 d\u00e1 para reativar depois. As fotos j\u00e1 enviadas n\u00e3o s\u00e3o afetadas.";
    private static final String HELP_DIAS_EDIT = "Por quantos dias o link volta a aceitar envios, contando de hoje. De 1 a 365 dias.\n\nSe deixar vazio: mant\u00e9m a validade atual do link.\nSe preencher num link j\u00e1 vencido: ele volta a valer pelo novo prazo.";
    private static final String HELP_GIB = "O limite total de espa\u00e7o que este link pode receber, somando todas as pessoas. De 1 a 100 GiB (o padr\u00e3o \u00e9 5).\n\nExemplo: foto de celular tem uns 2\u20135 MB, ent\u00e3o 5 GiB aguenta mais de mil fotos. Quando o limite enche, o link recusa envios novos. Al\u00e9m disso, cada link aceita no m\u00e1ximo 3.000 arquivos e cada arquivo at\u00e9 4 GiB.";
    private static final String HELP_BACKUP_ALBUM = "\u00c9 o \u00e1lbum do Google Fotos onde o backup deste aparelho vai parar.\n\nSe preencher: as fotos entram nesse \u00e1lbum (se ele j\u00e1 existir pelo app, \u00e9 reaproveitado).\nSe deixar vazio: sem \u00e1lbum \u2014 v\u00e3o direto para a sua biblioteca do Google Fotos.\n\nN\u00e3o pode ser \"AUTO\".";
    private static final String HELP_SENHA = "A senha do painel do PhotoHub rodando no Termux neste aparelho (a mesma do http://127.0.0.1:8788, criada com o senha.sh). N\u00e3o \u00e9 a senha do Google nem a do Termux.\n\nEla serve para o app confirmar que \u00e9 voc\u00ea antes de abrir o login do Google \u2014 assim o token de login n\u00e3o \u00e9 desperdi\u00e7ado se a senha estiver errada. A senha n\u00e3o fica salva no app.";
    private static final String HELP_APELIDO = "Um nome seu para reconhecer este aparelho na lista de recebimentos (ex.: \"Celular da m\u00e3e\").\n\nSe preencher: o apelido aparece ao lado do nome fixo detectado automaticamente (ex.: \"iPhone \u00b7 Safari\"), que n\u00e3o muda.\nSe deixar vazio: fica s\u00f3 o nome fixo.\n\nO apelido vale s\u00f3 neste painel; a pessoa n\u00e3o v\u00ea.";
    private final Runnable renderBackupRunnable = this::renderBackup;

    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        DynamicColors.applyToActivityIfAvailable((Activity)this);
        if (AdminServer.isPaired((Context)this)) {
            AdminServer.ensureStarted((Context)this);
            HubService.ensureRunning((Context)this);
        }
        this.buildHome();
        this.buildWeb();
        this.setContentView((View)this.rootLayout);
        this.getOnBackPressedDispatcher().addCallback((LifecycleOwner)this, new OnBackPressedCallback(true){

            public void handleOnBackPressed() {
                if (MainActivity.this.currentTab == 5) {
                    MainActivity.this.switchTab(0);
                } else {
                    this.setEnabled(false);
                    MainActivity.this.getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private TextView text(String string, float f, boolean bl) {
        TextView textView = new TextView((Context)this);
        textView.setText((CharSequence)string);
        textView.setTextSize(f);
        textView.setTextColor(TEXT);
        textView.setLineSpacing((float)this.dp(2), 1.08f);
        if (bl) {
            textView.setTypeface(textView.getTypeface(), 1);
        }
        textView.setPadding(0, this.dp(6), 0, this.dp(6));
        return textView;
    }

    private int dp(int n) {
        return Math.round((float)n * this.getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int n, int n2, int n3) {
        return this.rounded(n, n2, n3, n3, n3, n3);
    }

    private GradientDrawable rounded(int n, int n2, int n3, int n4, int n5, int n6) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(n);
        gradientDrawable.setCornerRadii(new float[]{this.dp(n3), this.dp(n3), this.dp(n4), this.dp(n4), this.dp(n5), this.dp(n5), this.dp(n6), this.dp(n6)});
        if (n2 != 0) {
            gradientDrawable.setStroke(Math.max(1, this.dp(1)), n2);
        }
        return gradientDrawable;
    }

    private TextView display(String string, float f) {
        TextView textView = this.text(string, f, true);
        textView.setLetterSpacing(-0.015f);
        textView.setLineSpacing(0.0f, 1.02f);
        textView.setPadding(0, this.dp(2), 0, this.dp(2));
        return textView;
    }

    private TextView shapeBadge(RoundedPolygon roundedPolygon, int n, String string, int n2, int n3) {
        TextView textView = new TextView((Context)this);
        textView.setText((CharSequence)string);
        textView.setTextColor(n2);
        textView.setTextSize((float)n3 * 0.36f);
        textView.setTypeface(textView.getTypeface(), 1);
        textView.setGravity(17);
        ShapeDrawable shapeDrawable = MaterialShapes.createShapeDrawable((RoundedPolygon)roundedPolygon);
        shapeDrawable.getPaint().setColor(n);
        textView.setBackground((Drawable)shapeDrawable);
        textView.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(n3), this.dp(n3)));
        return textView;
    }

    private LinearLayout card(LinearLayout linearLayout) {
        return this.card(linearLayout, CARD, 28, 28, 28, 28);
    }

    private LinearLayout card(LinearLayout linearLayout, int n, int n2, int n3, int n4, int n5) {
        MaterialCardView materialCardView = new MaterialCardView((Context)this);
        materialCardView.setCardBackgroundColor(n);
        materialCardView.setStrokeColor(STROKE);
        materialCardView.setStrokeWidth(n == CARD ? Math.max(1, this.dp(1)) : 0);
        materialCardView.setShapeAppearanceModel(new ShapeAppearanceModel.Builder().setTopLeftCorner(0, (float)this.dp(n2)).setTopRightCorner(0, (float)this.dp(n3)).setBottomRightCorner(0, (float)this.dp(n4)).setBottomLeftCorner(0, (float)this.dp(n5)).build());
        materialCardView.setCardElevation(n == CARD ? (float)this.dp(1) : 0.0f);
        LinearLayout linearLayout2 = new LinearLayout((Context)this);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(this.dp(20), this.dp(18), this.dp(20), this.dp(18));
        materialCardView.addView((View)linearLayout2);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, this.dp(8), 0, this.dp(8));
        materialCardView.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        linearLayout.addView((View)materialCardView);
        return linearLayout2;
    }

    private TextView sectionTitle(LinearLayout linearLayout, String string) {
        TextView textView = this.text(string.toUpperCase(Locale.US), 13.0f, true);
        textView.setTextColor(ACCENT);
        textView.setLetterSpacing(0.08f);
        textView.setPadding(this.dp(6), this.dp(22), 0, this.dp(2));
        linearLayout.addView((View)textView);
        return textView;
    }

    private void styleButton(Button button) {
        MaterialButton materialButton;
        if ("help".equals(button.getTag())) {
            return;
        }
        String string = button.getText() == null ? "" : button.getText().toString();
        boolean bl = string.contains("Criar novo link") || string.startsWith("Entrar com Google") || string.startsWith("Ligar ") || string.startsWith("Iniciar backup");
        boolean bl2 = string.startsWith("Desligar") || string.startsWith("Apagar do aparelho") || string.startsWith("Limpar recebimentos");
        button.setAllCaps(false);
        button.setTextSize(16.0f);
        button.setTypeface(button.getTypeface(), 1);
        button.setMinHeight(bl ? this.dp(60) : this.dp(56));
        button.setPadding(this.dp(18), this.dp(12), this.dp(18), this.dp(12));
        button.setTextColor(bl ? ACCENT_DARK : (bl2 ? DANGER : TEXT));
        if (button instanceof MaterialButton) {
            materialButton = (MaterialButton)button;
            materialButton.setCornerRadius(this.dp(28));
            materialButton.setBackgroundTintList(ColorStateList.valueOf((int)(bl ? ACCENT : (bl2 ? DANGER_BG : CARD2))));
            materialButton.setStrokeColor(ColorStateList.valueOf((int)STROKE));
            materialButton.setStrokeWidth(bl ? 0 : Math.max(1, this.dp(1)));
            materialButton.setCornerSpringForce(new SpringForce().setStiffness(420.0f).setDampingRatio(0.72f));
            materialButton.setInsetTop(this.dp(4));
            materialButton.setInsetBottom(this.dp(4));
        } else {
            button.setBackground((Drawable)this.rounded(bl ? ACCENT : (bl2 ? DANGER_BG : CARD2), bl ? 0 : STROKE, 28));
        }
        LinearLayout.LayoutParams materialButton2 = button.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams)button.getLayoutParams() : new LinearLayout.LayoutParams(-1, -2);
        if (!(materialButton2.width != -2 || "\u2022\u2022\u2022".equals(string) || "Apelido".equals(string) || "\u2715 Cancelar".equals(string))) {
            materialButton2.width = -1;
        }
        materialButton2.setMargins(materialButton2.leftMargin, Math.max(materialButton2.topMargin, this.dp(6)), materialButton2.rightMargin, Math.max(materialButton2.bottomMargin, this.dp(6)));
        button.setLayoutParams((ViewGroup.LayoutParams)materialButton2);
    }

    private void styleField(EditText editText) {
        editText.setTextColor(TEXT);
        editText.setHintTextColor(MUTED);
        editText.setTextSize(16.0f);
        editText.setMinHeight(this.dp(56));
        boolean bl = "help-field".equals(editText.getTag());
        editText.setPadding(this.dp(16), this.dp(14), this.dp(bl ? 56 : 16), this.dp(14));
        editText.setBackground(null);
    }

    private void applyTheme(View view) {
        ProgressBar progressBar;
        if (view instanceof NavigationBarView) {
            return;
        }
        if (view instanceof Button) {
            this.styleButton((Button)view);
        } else if (view instanceof EditText) {
            this.styleField((EditText)view);
        } else if (view instanceof ProgressBar) {
            progressBar = (ProgressBar)view;
            progressBar.setProgressTintList(ColorStateList.valueOf((int)ACCENT));
            progressBar.setProgressBackgroundTintList(ColorStateList.valueOf((int)CARD2));
            progressBar.setIndeterminateTintList(ColorStateList.valueOf((int)ACCENT));
        } else if (view instanceof TextView && ((TextView)view).getCurrentTextColor() == Color.rgb((int)32, (int)33, (int)36)) {
            ((TextView)view).setTextColor(TEXT);
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup)view;
            for (int i = 0; i < viewGroup.getChildCount(); ++i) {
                this.applyTheme(viewGroup.getChildAt(i));
            }
        }
    }

    private LinearLayout tabPage(LinearLayout linearLayout, String string) {
        return this.tabPage(linearLayout, string, null);
    }

    private LinearLayout tabPage(LinearLayout linearLayout, String string, String string2) {
        ScrollView scrollView;
        LinearLayout linearLayout2 = new LinearLayout((Context)this);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(this.dp(20), this.dp(26), this.dp(20), this.dp(120));
        linearLayout2.setBackgroundColor(BG);
        View header = null;
        if (string != null) {
            LinearLayout headerLayout = new LinearLayout((Context)this);
            headerLayout.setOrientation(1);
            headerLayout.addView((View)this.display(string, 36.0f));
            if (string2 != null) {
                TextView textView = this.text(string2, 16.0f, false);
                textView.setTextColor(MUTED);
                textView.setPadding(0, 0, 0, this.dp(10));
                headerLayout.addView((View)textView);
            }
            linearLayout2.addView((View)headerLayout);
            header = headerLayout;
        }
        this.tabHeaders.add(header);
        final int tabIndex = this.tabPages.size();
        scrollView = new ScrollView((Context)this);
        scrollView.setFillViewport(true);
        scrollView.setOnScrollChangeListener((view, scrollX, scrollY, oldScrollX, oldScrollY) -> this.onTabScroll(tabIndex, scrollY, scrollY - oldScrollY));
        scrollView.addView((View)linearLayout2);
        scrollView.setVisibility(8);
        linearLayout.addView((View)scrollView, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.tabPages.add((View)scrollView);
        return linearLayout2;
    }

    private void switchTab(int n) {
        boolean bl = this.navView != null && n != this.currentTab;
        this.currentTab = n;
        this.navShrink.reset();
        this.setNavShrunk(false);
        for (int i = 0; i < this.tabPages.size(); ++i) {
            this.tabPages.get(i).setVisibility(i == n ? 0 : 8);
        }
        if (bl) {
            View view = this.tabPages.get(n);
            view.setAlpha(0.0f);
            view.setTranslationY((float)this.dp(28));
            view.animate().alpha(1.0f).setDuration(220L).start();
            SpringAnimation springAnimation = new SpringAnimation((Object)view, (FloatPropertyCompat)DynamicAnimation.TRANSLATION_Y, 0.0f);
            springAnimation.getSpring().setStiffness(320.0f);
            springAnimation.getSpring().setDampingRatio(0.78f);
            springAnimation.setStartVelocity(0.0f);
            springAnimation.start();
        }
        if (this.navView != null && n < TAB_IDS.length && this.navView.getSelectedItemId() != TAB_IDS[n]) {
            this.navView.setSelectedItemId(TAB_IDS[n]);
        }
        if (bl && n < TAB_IDS.length) {
            this.animateTabIcon(n);
        }
    }

    /**
     * Rolagem de uma aba: alimenta a barra que encolhe (opção 1) e o título
     * que encolhe (opção 9), da mesma fonte, sem gesto disputando.
     */
    private void onTabScroll(int tabIndex, int scrollY, int dy) {
        this.applyTitleShrink(tabIndex, scrollY);
        if (tabIndex == this.currentTab) {
            this.setNavShrunk(this.navShrink.onScroll(scrollY, dy));
        }
    }

    /**
     * Título que encolhe (opção 9 do reel): escala e opacidade contínuas
     * conforme a rolagem sai do topo, via transform — sem mudar o layout,
     * então o conteúdo não pula. Volta ao tamanho cheio ao retornar ao topo.
     */
    private void applyTitleShrink(int tabIndex, int scrollY) {
        if (tabIndex < 0 || tabIndex >= this.tabHeaders.size()) {
            return;
        }
        View header = this.tabHeaders.get(tabIndex);
        if (header == null) {
            return;
        }
        float fraction = NavShrink.titleFraction(scrollY, this.dp(120));
        float scale = NavShrink.titleScale(fraction);
        header.setPivotX(0.0f);
        header.setPivotY(0.0f);
        header.setScaleX(scale);
        header.setScaleY(scale);
        header.setAlpha(NavShrink.titleAlpha(fraction));
        header.setTranslationY(fraction * (float)this.dp(6));
    }

    /**
     * Ícone que anima (opção 5 do reel): ao trocar de aba, o ícone da aba
     * selecionada dá um pulso elástico curto (spring Material 3 Expressive).
     * Respeita a redução de movimento do sistema (escala de animação zero).
     */
    private void animateTabIcon(int tabIndex) {
        if (this.navView == null || !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        if (Settings.Global.getFloat(this.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f) == 0.0f) {
            return;
        }
        this.navView.post(() -> {
            for (SpringAnimation animation : this.tabIconAnimations) {
                animation.cancel();
            }
            this.tabIconAnimations.clear();
            View item = this.navView.findViewById(TAB_IDS[tabIndex]);
            ImageView icon = MainActivity.findIconView(item);
            if (icon == null) {
                return;
            }
            icon.setScaleX(0.72f);
            icon.setScaleY(0.72f);
            for (FloatPropertyCompat property : new FloatPropertyCompat[]{(FloatPropertyCompat)DynamicAnimation.SCALE_X, (FloatPropertyCompat)DynamicAnimation.SCALE_Y}) {
                SpringAnimation spring = new SpringAnimation((Object)icon, property, 1.0f);
                spring.getSpring().setStiffness(520.0f);
                spring.getSpring().setDampingRatio(0.55f);
                spring.setStartVelocity(2.2f);
                spring.start();
                this.tabIconAnimations.add(spring);
            }
        });
    }

    private static ImageView findIconView(View view) {
        if (view instanceof ImageView) {
            return (ImageView)view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); ++i) {
                ImageView found = MainActivity.findIconView(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * Encolhe/expande a barra de menu inferior ao rolar (opção 1 do reel
     * "10 barras de menu que não parecem feitas por IA"). Encolhida, a barra
     * vira pílula compacta centralizada: mais baixa, mais estreita (margens
     * laterais maiores), ícones menores e sem rótulos — como a tab bar
     * minimizada do iOS. Expandida, volta ao tamanho e aos rótulos de sempre.
     */
    private void setNavShrunk(boolean shrunk) {
        if (this.navCard == null || this.navView == null || shrunk == this.navShrunk) {
            return;
        }
        this.navShrunk = shrunk;
        // LABEL_VISIBILITY_UNLABELED = 2 (só ícones), LABELED = 1.
        // O valor 3 não existe: os rótulos ficavam visíveis e cortados
        // pela altura menor (defeito visto no Moto em 01/01/2027).
        this.navView.setLabelVisibilityMode(shrunk ? 2 : 1);
        int fromHeight = this.navCard.getHeight();
        int expanded = this.navExpandedHeight > 0 ? this.navExpandedHeight : fromHeight;
        // Expandida a barra mede ~64dp neste aparelho: alvo de 64dp não
        // encolhia nada, só os rótulos sumiam. Encolhida: 52dp de altura,
        // margens laterais de 56dp (pílula estreita centralizada) e ícones
        // de 20dp, tudo animado junto para o encolhimento ser óbvio.
        int toHeight = shrunk ? this.dp(52) : expanded;
        FrameLayout.LayoutParams current = (FrameLayout.LayoutParams)this.navCard.getLayoutParams();
        int fromMargin = current.leftMargin;
        int toMargin = shrunk ? this.dp(56) : this.dp(16);
        // Largura explícita animada: com MATCH_PARENT a margem lateral não
        // estreitou a barra no aparelho (validado em 01/01/2027).
        int parentWidth = this.homeLayout != null ? this.homeLayout.getWidth() : 0;
        int fromWidth = this.navCard.getWidth();
        int toWidth = parentWidth > 0 ? parentWidth - 2 * toMargin : fromWidth;
        int fromBottom = current.bottomMargin;
        int toBottom = shrunk ? this.dp(18) : this.dp(14);
        int fromIcon = this.navView.getItemIconSize();
        int toIcon = shrunk ? this.dp(20) : this.dp(24);
        if (this.navAnimator != null) {
            this.navAnimator.cancel();
        }
        if (fromHeight <= 0) {
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(0.0f, 1.0f);
        animator.setDuration(260L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(valueAnimator -> {
            float fraction = ((Float)valueAnimator.getAnimatedValue()).floatValue();
            FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams)this.navCard.getLayoutParams();
            layoutParams.height = Math.round(fromHeight + (toHeight - fromHeight) * fraction);
            layoutParams.width = Math.round(fromWidth + (toWidth - fromWidth) * fraction);
            layoutParams.gravity = 81; // BOTTOM | CENTER_HORIZONTAL
            int margin = Math.round(fromMargin + (toMargin - fromMargin) * fraction);
            layoutParams.leftMargin = margin;
            layoutParams.rightMargin = margin;
            layoutParams.bottomMargin = Math.round(fromBottom + (toBottom - fromBottom) * fraction);
            this.navCard.setLayoutParams(layoutParams);
            this.navView.setItemIconSize(Math.round(fromIcon + (toIcon - fromIcon) * fraction));
            // O pop-up de status acompanha a cápsula ao encolher/expandir.
            if (this.statusShowing) {
                FrameLayout.LayoutParams popupParams = (FrameLayout.LayoutParams)this.statusPopup.getLayoutParams();
                popupParams.bottomMargin = layoutParams.bottomMargin + layoutParams.height + this.dp(10);
                this.statusPopup.setLayoutParams((ViewGroup.LayoutParams)popupParams);
            }
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!MainActivity.this.navShrunk) {
                    ViewGroup.LayoutParams layoutParams = MainActivity.this.navCard.getLayoutParams();
                    layoutParams.height = -2;
                    MainActivity.this.navCard.setLayoutParams(layoutParams);
                }
            }
        });
        this.navAnimator = animator;
        animator.start();
    }

    /**
     * Enfileira uma mensagem de status para o pop-up acima da cápsula.
     * Se nada estiver na tela, mostra já; senão espera a vez (a atual não
     * é cortada no meio). Repetição da mensagem visível é ignorada.
     */
    private void enqueueStatusMessage(String message) {
        if (this.statusPopup == null || message == null || message.trim().isEmpty()) {
            return;
        }
        if (this.statusShowing && message.equals(this.currentStatusMessage)) {
            return;
        }
        if (!this.statusQueue.contains(message)) {
            this.statusQueue.addLast(message);
        }
        if (!this.statusShowing) {
            this.showNextStatusPopup();
        }
    }

    private void showNextStatusPopup() {
        String message = this.statusQueue.pollFirst();
        if (message == null || this.statusPopup == null) {
            this.statusShowing = false;
            return;
        }
        this.statusShowing = true;
        this.currentStatusMessage = message;
        this.statusInternalSet = true;
        this.statusView.setText((CharSequence)message);
        this.statusInternalSet = false;
        this.updateStatusPopupPosition();
        this.statusPopup.animate().cancel();
        this.statusPopup.setVisibility(0);
        this.statusPopup.setAlpha(0.0f);
        this.statusPopup.setTranslationY((float)this.dp(16));
        this.statusPopup.animate().alpha(1.0f).translationY(0.0f)
            .setDuration(240L).setInterpolator(new DecelerateInterpolator()).start();
        this.handler.removeCallbacks(this.statusDismissRunnable);
        long duration = StatusPopup.durationMs(message);
        if (duration > 0L) {
            this.handler.postDelayed(this.statusDismissRunnable, duration);
        }
    }

    /** Dispensa o pop-up atual (toque, × ou tempo esgotado) e mostra o próximo da fila. */
    private void dismissStatusPopup(boolean animate) {
        if (!this.statusShowing || this.statusPopup == null) {
            return;
        }
        this.handler.removeCallbacks(this.statusDismissRunnable);
        this.statusShowing = false;
        if (!animate || this.statusPopup.getVisibility() != 0) {
            this.statusPopup.setVisibility(8);
            this.showNextStatusPopup();
            return;
        }
        this.statusPopup.animate().cancel();
        this.statusPopup.animate().alpha(0.0f).translationY((float)this.dp(12))
            .setDuration(200L).setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> {
                this.statusPopup.setVisibility(8);
                this.statusPopup.setAlpha(1.0f);
                this.statusPopup.setTranslationY(0.0f);
                this.showNextStatusPopup();
            }).start();
    }

    /**
     * Mantém o pop-up logo acima da cápsula, acompanhando a altura dela
     * (expandida ou encolhida), sem cobri-la.
     */
    private void updateStatusPopupPosition() {
        if (this.statusPopup == null || this.navCard == null) {
            return;
        }
        FrameLayout.LayoutParams navParams = (FrameLayout.LayoutParams)this.navCard.getLayoutParams();
        int navHeight = this.navCard.getHeight() > 0 ? this.navCard.getHeight()
            : (this.navExpandedHeight > 0 ? this.navExpandedHeight : this.dp(64));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams)this.statusPopup.getLayoutParams();
        int bottom = navParams.bottomMargin + navHeight + this.dp(10);
        if (params.bottomMargin != bottom) {
            params.bottomMargin = bottom;
            this.statusPopup.setLayoutParams((ViewGroup.LayoutParams)params);
        }
    }

    private void buildHome() {
        this.homeLayout = new LinearLayout((Context)this);
        this.homeLayout.setOrientation(1);
        this.homeLayout.setBackgroundColor(BG);
        LinearLayout linearLayout = this.tabPage(this.homeLayout, null);
        LinearLayout linearLayout2 = new LinearLayout((Context)this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.addView((View)this.shapeBadge(MaterialShapes.FLOWER, ACCENT, "\u2726", ACCENT_DARK, 58));
        LinearLayout linearLayout3 = new LinearLayout((Context)this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(this.dp(14), 0, 0, 0);
        int n = Calendar.getInstance().get(11);
        String string = n < 6 ? "Boa madrugada, Gu" : (n < 12 ? "Bom dia, Gu" : (n < 18 ? "Boa tarde, Gu" : "Boa noite, Gu"));
        linearLayout3.addView((View)this.display(string, 32.0f));
        String string2 = new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "BR")).format(new Date());
        TextView textView = this.text("PhotoHub \u00b7 " + string2, 15.0f, false);
        textView.setTextColor(MUTED);
        textView.setPadding(0, 0, 0, 0);
        linearLayout3.addView((View)textView);
        linearLayout2.addView((View)linearLayout3, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.profileAvatar = this.avatarView(52, 22.0f);
        this.profileAvatar.setContentDescription((CharSequence)"Perfil");
        this.profileAvatar.setOnClickListener(view -> this.openProfile());
        linearLayout2.addView((View)this.profileAvatar);
        linearLayout.addView((View)linearLayout2);
        this.tabHeaders.set(0, (View)linearLayout3);
        this.sectionTitle(linearLayout, "Servidor");
        LinearLayout linearLayout4 = this.card(linearLayout, PRIMARY_CONTAINER, 36, 36, 36, 14);
        linearLayout4.setPadding(this.dp(22), this.dp(20), this.dp(22), this.dp(20));
        this.buildServerStatus(linearLayout4);
        this.sectionTitle(linearLayout, "Conta Google");
        LinearLayout linearLayout5 = this.card(linearLayout, SECONDARY_CONTAINER, 36, 14, 36, 36);
        linearLayout5.addView((View)this.display("Modo standalone", 24.0f));
        linearLayout5.addView((View)this.text("Sem Termux: o gotohp embutido neste app faz o login e o upload direto. A credencial fica na pasta privada do app, separada da conta do Termux.", 15.0f, false));
        TextView textView2 = this.text(ACCOUNT_WARNING, 14.0f, false);
        textView2.setTextColor(DANGER);
        textView2.setBackground((Drawable)this.rounded(DANGER_BG, 0, 20, 20, 20, 8));
        textView2.setPadding(this.dp(14), this.dp(12), this.dp(14), this.dp(12));
        linearLayout5.addView((View)textView2);
        this.standaloneLoginButton = new MaterialButton((Context)this);
        this.standaloneLoginButton.setText((CharSequence)"Entrar com Google (standalone)");
        this.standaloneLoginButton.setOnClickListener(view -> this.startStandaloneLogin());
        linearLayout5.addView((View)this.standaloneLoginButton);
        this.standaloneUploadButton = new MaterialButton((Context)this);
        this.standaloneUploadButton.setText((CharSequence)"Enviar foto de teste (standalone)");
        this.standaloneUploadButton.setOnClickListener(view -> this.pickTestFile());
        linearLayout5.addView((View)this.standaloneUploadButton);
        this.applyTheme((View)linearLayout);
        LinearLayout linearLayout6 = this.tabPage(this.homeLayout, "Links", "Gere um link e receba fotos pelo navegador");
        this.buildLinksSection(linearLayout6);
        this.applyTheme((View)linearLayout6);
        LinearLayout linearLayout7 = this.tabPage(this.homeLayout, "Recebidos", "Quem enviou e o que j\u00e1 salvou no Google Fotos");
        this.buildJobsSection(linearLayout7);
        this.applyTheme((View)linearLayout7);
        LinearLayout linearLayout8 = this.tabPage(this.homeLayout, "Backup", "Suas fotos direto pra sua conta");
        this.buildBackupSection(linearLayout8);
        this.applyTheme((View)linearLayout8);
        LinearLayout linearLayout9 = this.tabPage(this.homeLayout, "Ajustes", "Conta, Termux e op\u00e7\u00f5es avan\u00e7adas");
        this.sectionTitle(linearLayout9, "Controle pelo iPhone");
        this.buildAdminCard(linearLayout9);
        this.sectionTitle(linearLayout9, "Conta Google");
        LinearLayout linearLayout10 = this.card(linearLayout9, TERTIARY_CONTAINER, 36, 36, 14, 36);
        linearLayout10.addView((View)this.display("Entrar pelo Termux", 24.0f));
        linearLayout10.addView((View)this.text("Conecta a conta Google Fotos ao PhotoHub rodando neste aparelho, sem precisar de computador.\n\n1. Deixe o PhotoHub rodando no Termux (bash start.sh).\n2. Digite a senha do painel (a mesma do http://127.0.0.1:8788).\n3. Entre com a conta Google dedicada e toque em \"I agree\".\n\nA senha n\u00e3o fica salva e o token de login vai direto para o PhotoHub local, sem passar por nenhum servidor.", 15.0f, false));
        TextView textView3 = this.text(ACCOUNT_WARNING, 14.0f, false);
        textView3.setTextColor(DANGER);
        textView3.setBackground((Drawable)this.rounded(DANGER_BG, 0, 20, 20, 20, 8));
        textView3.setPadding(this.dp(14), this.dp(12), this.dp(14), this.dp(12));
        linearLayout10.addView((View)textView3);
        this.passwordField = new TextInputEditText((Context)this);
        this.passwordField.setHint((CharSequence)"Senha do painel do PhotoHub");
        this.passwordField.setInputType(129);
        this.passwordField.setSingleLine(true);
        this.addFieldWithHelp(linearLayout10, this.passwordField, "Senha do painel", HELP_SENHA);
        this.loginButton = new MaterialButton((Context)this);
        this.loginButton.setText((CharSequence)"Entrar com Google");
        this.loginButton.setOnClickListener(view -> this.startFlow());
        linearLayout10.addView((View)this.loginButton);
        this.retryButton = new MaterialButton((Context)this);
        this.retryButton.setText((CharSequence)"Tentar enviar de novo");
        this.retryButton.setVisibility(8);
        this.retryButton.setOnClickListener(view -> {
            if (this.pendingToken == null) {
                return;
            }
            if (this.standaloneFlow) {
                this.sendTokenStandalone(this.pendingToken);
            } else {
                this.sendToken(this.pendingToken);
            }
        });
        linearLayout10.addView((View)this.retryButton);
        this.copyButton = new MaterialButton((Context)this);
        this.copyButton.setText((CharSequence)"Copiar token para colar no Termux");
        this.copyButton.setVisibility(8);
        this.copyButton.setOnClickListener(view -> this.copyToken());
        linearLayout10.addView((View)this.copyButton);
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setText((CharSequence)"Testar gotohp embutido");
        materialButton.setOnClickListener(view -> this.testEmbeddedGotohp());
        linearLayout10.addView((View)materialButton);
        linearLayout9.addView((View)this.text("O login standalone (sem Termux) fica na aba In\u00edcio. Esta aba \u00e9 para quem ainda roda o PhotoHub pelo Termux neste aparelho.", 14.0f, false));
        this.applyTheme((View)linearLayout9);
        LinearLayout linearLayout11 = this.tabPage(this.homeLayout, "Perfil", "Conta Google conectada ao PhotoHub");
        this.buildProfileSection(linearLayout11);
        this.applyTheme((View)linearLayout11);
        // Pop-up de status flutuante acima da cápsula (estilo Snackbar do
        // Material 3): superfície escura, cantos arredondados, sombra,
        // entra/sai com animação, some sozinho após alguns segundos (erro
        // importante fica até tocar), fila se vierem várias mensagens e
        // nunca empurra o conteúdo nem cobre a cápsula. Os textos e
        // gatilhos continuam os mesmos: quem chama statusView.setText(...)
        // só enfileira a mensagem; a apresentação é do pop-up.
        this.statusView = this.text("", 15.0f, false);
        this.statusView.setTextColor(Color.WHITE);
        this.statusView.setMaxLines(6);
        this.statusView.setEllipsize(TextUtils.TruncateAt.END);
        this.statusView.setPadding(this.dp(18), this.dp(12), this.dp(6), this.dp(12));
        this.statusView.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView statusClose = this.text("\u00d7", 20.0f, true);
        statusClose.setTextColor(Color.WHITE);
        statusClose.setGravity(17);
        statusClose.setContentDescription((CharSequence)"Fechar mensagem");
        statusClose.setPadding(this.dp(10), this.dp(8), this.dp(14), this.dp(8));
        statusClose.setOnClickListener(view -> this.dismissStatusPopup(true));
        this.statusPopup = new LinearLayout((Context)this);
        this.statusPopup.setOrientation(0);
        this.statusPopup.setGravity(16); // CENTER_VERTICAL
        this.statusPopup.setBackground((Drawable)this.rounded(Color.rgb(24, 38, 28), 0, 20));
        this.statusPopup.setElevation((float)this.dp(10));
        this.statusPopup.addView((View)this.statusView);
        this.statusPopup.addView((View)statusClose);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, -2);
        layoutParams.gravity = 80; // BOTTOM
        layoutParams.setMargins(this.dp(16), this.dp(4), this.dp(16), this.dp(96));
        this.statusPopup.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        this.statusPopup.setVisibility(8);
        this.statusPopup.setOnClickListener(view -> this.dismissStatusPopup(true));
        this.statusView.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {}
            public void onTextChanged(CharSequence cs, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {
                if (MainActivity.this.statusInternalSet) {
                    return;
                }
                String message = e == null ? "" : e.toString().trim();
                if (message.isEmpty()) {
                    return;
                }
                // O setText externo já trocou o texto na tela: se outra
                // mensagem está visível, restaura a atual e enfileira a
                // nova para não cortar a leitura no meio.
                if (MainActivity.this.statusShowing
                        && !message.equals(MainActivity.this.currentStatusMessage)) {
                    MainActivity.this.statusInternalSet = true;
                    MainActivity.this.statusView.setText(
                        (CharSequence)MainActivity.this.currentStatusMessage);
                    MainActivity.this.statusInternalSet = false;
                }
                MainActivity.this.enqueueStatusMessage(message);
            }
        });
        this.navView = new BottomNavigationView((Context)this);
        this.navView.inflateMenu(2131558400);
        this.navView.setBackgroundColor(0);
        this.navView.setItemActiveIndicatorColor(ColorStateList.valueOf((int)PRIMARY_CONTAINER));
        this.navView.setItemIconTintList(new ColorStateList((int[][])new int[][]{{0x10100A0}, new int[0]}, new int[]{ACCENT, MUTED}));
        this.navView.setItemTextColor(new ColorStateList((int[][])new int[][]{{0x10100A0}, new int[0]}, new int[]{ACCENT, MUTED}));
        this.navView.setLabelVisibilityMode(1);
        this.navView.setOnItemSelectedListener(menuItem -> {
            for (int i = 0; i < TAB_IDS.length; ++i) {
                if (menuItem.getItemId() != TAB_IDS[i]) continue;
                if (i != this.currentTab) {
                    this.switchTab(i);
                }
                return true;
            }
            return false;
        });
        MaterialCardView materialCardView = new MaterialCardView((Context)this);
        materialCardView.setCardBackgroundColor(CARD);
        materialCardView.setStrokeColor(STROKE);
        materialCardView.setStrokeWidth(Math.max(1, this.dp(1)));
        materialCardView.setShapeAppearanceModel(new ShapeAppearanceModel.Builder().setAllCorners(0, (float)this.dp(36)).build());
        materialCardView.setCardElevation((float)this.dp(8));
        materialCardView.setClipToPadding(false);
        materialCardView.addView((View)this.navView);
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(-1, -2);
        layoutParams2.gravity = 81; // BOTTOM | CENTER_HORIZONTAL
        layoutParams2.setMargins(this.dp(16), this.dp(6), this.dp(16), this.dp(14));
        materialCardView.setLayoutParams((ViewGroup.LayoutParams)layoutParams2);
        this.navCard = materialCardView;
        // Cápsula flutuante de verdade: raiz transparente em sobreposição,
        // conteúdo da aba rolando atrás e ao redor da cápsula (sem faixa
        // opaca reservada atrás dela). Só a cápsula tem fundo.
        this.rootLayout = new FrameLayout((Context)this);
        this.rootLayout.setBackgroundColor(0);
        this.rootLayout.addView((View)this.homeLayout, (ViewGroup.LayoutParams)new FrameLayout.LayoutParams(-1, -1));
        this.rootLayout.addView((View)this.statusPopup);
        this.rootLayout.addView((View)materialCardView);
        materialCardView.post(() -> {
            if (materialCardView.getHeight() > 0) {
                this.navExpandedHeight = materialCardView.getHeight();
            }
        });
        this.switchTab(0);
    }

    private TextView avatarView(int n, float f) {
        TextView textView = new TextView((Context)this);
        textView.setText((CharSequence)MainActivity.initialFor(this.cachedAccount));
        textView.setTextColor(ACCENT_DARK);
        textView.setTextSize(f);
        textView.setTypeface(textView.getTypeface(), 1);
        textView.setGravity(17);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setShape(1);
        gradientDrawable.setColor(ACCENT);
        gradientDrawable.setStroke(Math.max(1, this.dp(1)), STROKE);
        textView.setBackground((Drawable)gradientDrawable);
        textView.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(n), this.dp(n)));
        return textView;
    }

    private static String initialFor(String string) {
        if (string == null || string.isEmpty()) {
            return "?";
        }
        return string.substring(0, 1).toUpperCase(Locale.US);
    }

    private void buildProfileSection(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = this.card(linearLayout, PRIMARY_CONTAINER, 36, 36, 36, 14);
        linearLayout2.setGravity(1);
        this.profileInitialView = this.avatarView(84, 36.0f);
        linearLayout2.addView((View)this.profileInitialView);
        this.profileEmailView = this.display("Verificando a conta\u2026", 22.0f);
        this.profileEmailView.setGravity(17);
        linearLayout2.addView((View)this.profileEmailView);
        this.profileStateView = this.text("", 15.0f, false);
        this.profileStateView.setGravity(17);
        linearLayout2.addView((View)this.profileStateView);
        this.profileCheckedView = this.text("", 14.0f, false);
        this.profileCheckedView.setTextColor(MUTED);
        this.profileCheckedView.setGravity(17);
        linearLayout2.addView((View)this.profileCheckedView);
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setText((CharSequence)"Entrar com Google (standalone)");
        materialButton.setOnClickListener(view -> this.startStandaloneLogin());
        linearLayout.addView((View)materialButton);
        linearLayout.addView((View)this.text("Reconectar ou trocar de conta usa o mesmo fluxo de login da aba In\u00edcio. A credencial fica na pasta privada do app.", 14.0f, false));
        MaterialButton materialButton2 = new MaterialButton((Context)this);
        materialButton2.setText((CharSequence)"Voltar");
        materialButton2.setOnClickListener(view -> this.switchTab(0));
        linearLayout.addView((View)materialButton2);
    }

    private void openProfile() {
        this.switchTab(5);
        this.updateProfileViews(this.cachedAccount);
        new Thread(() -> {
            String string = HubEngine.get((Context)this).activeAccount();
            this.handler.post(() -> {
                this.updateProfileViews(string);
                if (this.profileCheckedView != null) {
                    this.profileCheckedView.setText((CharSequence)("\u00daltima verifica\u00e7\u00e3o: " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date())));
                }
            });
        }, "photohub-perfil").start();
    }

    private void updateProfileViews(String string) {
        this.cachedAccount = string == null ? "" : string;
        String string2 = MainActivity.initialFor(this.cachedAccount);
        if (this.profileAvatar != null) {
            this.profileAvatar.setText((CharSequence)string2);
        }
        if (this.profileInitialView != null) {
            this.profileInitialView.setText((CharSequence)string2);
        }
        if (this.profileEmailView != null) {
            this.profileEmailView.setText((CharSequence)(this.cachedAccount.isEmpty() ? "Nenhuma conta conectada" : this.cachedAccount));
        }
        if (this.profileStateView != null) {
            this.profileStateView.setText((CharSequence)(this.cachedAccount.isEmpty() ? "\u26a0\ufe0f Sem conta Google conectada: use o bot\u00e3o abaixo para conectar pelo fluxo standalone." : "\u2705 Conectada ao Google Fotos (gotohp embutido, modo standalone)"));
        }
    }

    private void buildWeb() {
        this.webLayout = new LinearLayout((Context)this);
        this.webLayout.setOrientation(1);
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(0);
        linearLayout.setBackgroundColor(BG);
        linearLayout.setPadding(this.dp(8), this.dp(8), this.dp(8), this.dp(8));
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setText((CharSequence)"\u2715 Cancelar");
        materialButton.setOnClickListener(view -> {
            this.stopCapture();
            this.showHome("Login cancelado.");
        });
        this.styleButton((Button)materialButton);
        linearLayout.addView((View)materialButton);
        TextView textView = this.text("Entrar com Google", 16.0f, true);
        textView.setPadding(this.dp(12), this.dp(10), 0, 0);
        linearLayout.addView((View)textView);
        this.webLayout.addView((View)linearLayout);
        this.webView = new WebView((Context)this);
        WebSettings webSettings = this.webView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setSaveFormData(false);
        webSettings.setAllowFileAccess(false);
        webSettings.setAllowContentAccess(false);
        webSettings.setSupportMultipleWindows(false);
        webSettings.setJavaScriptCanOpenWindowsAutomatically(false);
        webSettings.setUserAgentString(webSettings.getUserAgentString() + " MinuteMaid");
        this.webView.addJavascriptInterface((Object)new MmBridge(), "mm");
        this.webView.setWebChromeClient(new WebChromeClient());
        this.webView.setWebViewClient(new WebViewClient());
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(this.webView, true);
        this.webLayout.addView((View)this.webView, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, 0, 1.0f));
    }

    private void showHome(String string) {
        this.setContentView((View)this.rootLayout);
        this.loginButton.setEnabled(true);
        if (string != null) {
            this.statusView.setText((CharSequence)string);
        }
    }

    private TextInputLayout inputLayout(EditText editText) {
        TextInputLayout textInputLayout = new TextInputLayout((Context)this, null, 2130904342);
        CharSequence charSequence = editText.getHint();
        textInputLayout.setHint(charSequence);
        editText.setHint(null);
        textInputLayout.setBoxCornerRadii((float)this.dp(20), (float)this.dp(20), (float)this.dp(20), (float)this.dp(8));
        textInputLayout.setBoxBackgroundColor(CARD);
        textInputLayout.setBoxStrokeColor(ACCENT);
        textInputLayout.setHintTextColor(ColorStateList.valueOf((int)MUTED));
        textInputLayout.addView((View)editText, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, -2));
        return textInputLayout;
    }

    private EditText field(LinearLayout linearLayout, String string, String string2, boolean bl) {
        TextInputEditText textInputEditText = new TextInputEditText((Context)this);
        textInputEditText.setHint((CharSequence)string);
        textInputEditText.setText((CharSequence)string2);
        textInputEditText.setSingleLine(true);
        if (bl) {
            textInputEditText.setInputType(2);
        }
        this.styleField((EditText)textInputEditText);
        TextInputLayout textInputLayout = this.inputLayout((EditText)textInputEditText);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, this.dp(6), 0, this.dp(6));
        textInputLayout.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        linearLayout.addView((View)textInputLayout);
        return textInputEditText;
    }

    private Button helpButton(String string, String string2) {
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setTag((Object)"help");
        materialButton.setText((CharSequence)"!");
        materialButton.setAllCaps(false);
        materialButton.setTextSize(17.0f);
        materialButton.setTypeface(materialButton.getTypeface(), 1);
        materialButton.setTextColor(ON_TERTIARY_CONTAINER);
        materialButton.setBackground((Drawable)this.rounded(TERTIARY_CONTAINER, 0, 22));
        materialButton.setMinWidth(0);
        materialButton.setMinimumWidth(0);
        materialButton.setMinHeight(0);
        materialButton.setMinimumHeight(0);
        materialButton.setPadding(0, 0, 0, 0);
        materialButton.setContentDescription((CharSequence)("Ajuda: " + string));
        materialButton.setOnClickListener(view -> new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)string).setMessage((CharSequence)string2).setPositiveButton((CharSequence)"Entendi", null).show());
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(this.dp(42), this.dp(42));
        layoutParams.gravity = 8388629;
        layoutParams.setMargins(0, 0, this.dp(7), 0);
        materialButton.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        return materialButton;
    }

    private void addFieldWithHelp(LinearLayout linearLayout, EditText editText, String string, String string2) {
        editText.setTag((Object)"help-field");
        this.styleField(editText);
        FrameLayout frameLayout = new FrameLayout((Context)this);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, this.dp(6), 0, this.dp(6));
        frameLayout.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        TextInputLayout textInputLayout = this.inputLayout(editText);
        textInputLayout.setLayoutParams((ViewGroup.LayoutParams)new FrameLayout.LayoutParams(-1, -2));
        frameLayout.addView((View)textInputLayout);
        frameLayout.addView((View)this.helpButton(string, string2));
        linearLayout.addView((View)frameLayout);
    }

    private EditText fieldWithHelp(LinearLayout linearLayout, String string, String string2, boolean bl, String string3, String string4) {
        TextInputEditText textInputEditText = new TextInputEditText((Context)this);
        textInputEditText.setHint((CharSequence)string);
        textInputEditText.setText((CharSequence)string2);
        textInputEditText.setSingleLine(true);
        if (bl) {
            textInputEditText.setInputType(2);
        }
        this.addFieldWithHelp(linearLayout, (EditText)textInputEditText, string3, string4);
        return textInputEditText;
    }

    private void buildServerStatus(LinearLayout linearLayout) {
        linearLayout.addView((View)this.display("Servidor neste aparelho", 28.0f));
        linearLayout.addView((View)this.text("Este aparelho vira o servidor: portal de convidados na porta 8787 (ou a pr\u00f3xima livre), fila de envio e \u00e1lbuns no Google Fotos. Gere um link, mande para a pessoa e ela sobe as fotos pelo navegador. O aparelho precisa ficar ligado, na tomada e com internet.", 15.0f, false));
        this.serverChip = new Chip((Context)this);
        this.serverChip.setText((CharSequence)"Servidor desligado");
        this.serverChip.setCheckable(false);
        this.serverChip.setChipBackgroundColor(ColorStateList.valueOf((int)CARD));
        this.serverChip.setTextColor(MUTED);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.setMargins(0, this.dp(8), 0, this.dp(4));
        this.serverChip.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        linearLayout.addView((View)this.serverChip);
        this.tunnelLoading = new LoadingIndicator((Context)this);
        this.tunnelLoading.setVisibility(8);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(this.dp(48), this.dp(48));
        layoutParams2.setMargins(0, this.dp(4), 0, this.dp(4));
        this.tunnelLoading.setLayoutParams((ViewGroup.LayoutParams)layoutParams2);
        linearLayout.addView((View)this.tunnelLoading);
        this.accountView = this.text("", 15.0f, false);
        linearLayout.addView((View)this.accountView);
        this.serverStatusView = this.text("", 15.0f, false);
        linearLayout.addView((View)this.serverStatusView);
        this.warningView = this.text("", 15.0f, true);
        this.warningView.setTextColor(DANGER);
        this.warningView.setBackground((Drawable)this.rounded(DANGER_BG, 0, 20, 20, 20, 8));
        this.warningView.setPadding(this.dp(12), this.dp(10), this.dp(12), this.dp(10));
        this.warningView.setVisibility(8);
        linearLayout.addView((View)this.warningView);
        this.warningDismissButton = new MaterialButton((Context)this);
        this.warningDismissButton.setText((CharSequence)"Entendi (esconder aviso do t\u00fanel)");
        this.warningDismissButton.setVisibility(8);
        this.warningDismissButton.setOnClickListener(view -> {
            this.dismissedTunnelError = TunnelManager.lastError();
            this.refreshPanel();
        });
        linearLayout.addView((View)this.warningDismissButton);
        this.serverToggleButton = new MaterialButton((Context)this);
        this.serverToggleButton.setOnClickListener(view -> this.toggleServer());
        linearLayout.addView((View)this.serverToggleButton);
        this.tunnelToggleButton = new MaterialButton((Context)this);
        this.tunnelToggleButton.setOnClickListener(view -> this.toggleTunnel());
        linearLayout.addView((View)this.tunnelToggleButton);
    }

    private void buildLinksSection(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = this.card(linearLayout);
        linearLayout2.addView((View)this.display("Novo link de envio", 22.0f));
        this.linkTitleField = this.fieldWithHelp(linearLayout2, "Nome do evento (ex.: Natal em fam\u00edlia; vazio = Envio de fotos)", "", false, "Nome do evento", HELP_EVENTO);
        this.linkAlbumField = this.fieldWithHelp(linearLayout2, "\u00c1lbum (vazio = sem \u00e1lbum; para usar o nome do evento, repita o nome)", "", false, "\u00c1lbum", HELP_ALBUM);
        this.linkShareField = this.fieldWithHelp(linearLayout2, "Link do \u00e1lbum compartilhado (opcional)", "", false, "Link do \u00e1lbum compartilhado", HELP_SHARE);
        this.linkShareField.setInputType(17);
        linearLayout2.addView((View)this.text("Com o \u00e1lbum preenchido, o PhotoHub cria e compartilha o \u00e1lbum no Google Fotos ao criar o link, e o bot\u00e3o de ver o \u00e1lbum entra na p\u00e1gina da pessoa sem passo manual (Colabora\u00e7\u00f5es, coment\u00e1rios e localiza\u00e7\u00e3o nascem ligados). Se o compartilhamento autom\u00e1tico falhar, compartilhe uma vez no Google Fotos, copie o link photos.app.goo.gl e cole no menu do link, em \"Colar link de compartilhamento\" \u2014 ou j\u00e1 cole aqui acima. A URL longa (photos.google.com/album/AF1Qip\u2026) \u00e9 privada: aqui ela s\u00f3 aponta um \u00e1lbum que j\u00e1 existe para os envios ca\u00edrem nele; ela nunca vai para o convidado.", 13.0f, false));
        this.linkDaysField = this.fieldWithHelp(linearLayout2, "Validade em dias", "7", true, "Validade em dias", HELP_DIAS);
        this.linkGbField = this.fieldWithHelp(linearLayout2, "Limite em GiB", "5", true, "Limite em GiB", HELP_GIB);
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setText((CharSequence)"+  Criar novo link");
        materialButton.setOnClickListener(view -> this.createLink());
        linearLayout2.addView((View)materialButton);
        LinearLayout linearLayout3 = this.card(linearLayout, SECONDARY_CONTAINER, 36, 36, 14, 36);
        linearLayout3.addView((View)this.display("Seus links", 22.0f));
        linearLayout2 = linearLayout3;
        this.linksLayout = new LinearLayout((Context)this);
        this.linksLayout.setOrientation(1);
        linearLayout2.addView((View)this.linksLayout);
        this.closedToggleButton = new MaterialButton((Context)this);
        this.closedToggleButton.setText((CharSequence)"Links encerrados");
        this.closedToggleButton.setOnClickListener(view -> {
            this.showClosedLinks = !this.showClosedLinks;
            this.refreshPanel();
        });
        linearLayout2.addView((View)this.closedToggleButton);
        this.closedLinksLayout = new LinearLayout((Context)this);
        this.closedLinksLayout.setOrientation(1);
        this.closedLinksLayout.setVisibility(8);
        linearLayout2.addView((View)this.closedLinksLayout);
    }

    private void buildJobsSection(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = this.card(linearLayout);
        linearLayout2.addView((View)this.display("Recebimentos recentes", 22.0f));
        this.jobsLayout = new LinearLayout((Context)this);
        this.jobsLayout.setOrientation(1);
        linearLayout2.addView((View)this.jobsLayout);
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setText((CharSequence)"Limpar recebimentos");
        materialButton.setOnClickListener(view -> this.confirmClearJobs());
        linearLayout2.addView((View)materialButton);
        MaterialButton materialButton2 = new MaterialButton((Context)this);
        materialButton2.setText((CharSequence)"Atualizar painel");
        materialButton2.setOnClickListener(view -> this.refreshPanel());
        linearLayout2.addView((View)materialButton2);
    }

    private void confirmClearJobs() {
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Limpar recebimentos?").setMessage((CharSequence)"Apaga os registros e os arquivos locais dos recebimentos parados, com falha, em revis\u00e3o e j\u00e1 confirmados. Envios na fila ou em andamento s\u00e3o preservados.\n\nAten\u00e7\u00e3o: itens em \"revisar\" ainda n\u00e3o t\u00eam confirma\u00e7\u00e3o no Google Fotos \u2014 limpar apaga a c\u00f3pia local deles.").setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Limpar", (dialogInterface, n) -> new Thread(() -> {
            int cleared = HubEngine.get((Context)this).clearRecebimentos();
            this.runOnUiThread(() -> {
                this.statusView.setText((CharSequence)(cleared == 0 ? "Nada para limpar: nenhum recebimento parado, com falha, em revis\u00e3o ou confirmado." : "Recebimentos limpos: " + cleared + (cleared == 1 ? " item apagado." : " itens apagados.")));
                this.refreshPanel();
            });
        }).start()).show();
    }

    private void toggleServer() {
        if (HubService.preferenceOn((Context)this)) {
            HubService.stop((Context)this);
            this.statusView.setText((CharSequence)"Servidor desligado. Os links param de abrir at\u00e9 ligar de novo.");
        } else {
            if (Build.VERSION.SDK_INT >= 33 && this.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
                this.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
            }
            HubService.start((Context)this);
            this.statusView.setText((CharSequence)"Servidor ligando\u2026 o status acima mostra a porta real quando o portal abrir.");
        }
        this.handler.postDelayed(this::refreshPanel, 800L);
    }

    private void toggleTunnel() {
        if (TunnelManager.isRunning() || TunnelManager.isStarting()) {
            TunnelManager.stop();
            this.statusView.setText((CharSequence)"T\u00fanel p\u00fablico desligado. Links s\u00f3 funcionam na rede local.");
        } else if (!PortalServer.isPortalRunning()) {
            HubService.start((Context)this);
            this.statusView.setText((CharSequence)"Ligando o servidor primeiro\u2026 o t\u00fanel entra em seguida, na porta real do portal.");
            this.handler.postDelayed(() -> {
                if (PortalServer.isPortalRunning() && !TunnelManager.isRunning() && !TunnelManager.isStarting()) {
                    String string = TunnelManager.start((Context)this);
                    this.statusView.setText((CharSequence)(string != null ? string : "Ligando t\u00fanel p\u00fablico\u2026 a URL aparece no status do servidor."));
                }
                this.refreshPanel();
            }, 2000L);
        } else {
            String string = TunnelManager.start((Context)this);
            this.statusView.setText((CharSequence)(string != null ? string : "Ligando t\u00fanel p\u00fablico\u2026 a URL aparece no status do servidor em alguns segundos."));
        }
        this.handler.postDelayed(this::refreshPanel, 1500L);
    }

    private void createLink() {
        int n;
        int n2;
        String string = this.linkTitleField.getText().toString().trim();
        if (string.isEmpty()) {
            string = "Envio de fotos";
        }
        String string2 = this.linkAlbumField.getText().toString().trim();
        String string3 = HubDb.normalizeShareUrl(this.linkShareField.getText().toString());
        if (string3 == null) {
            this.statusView.setText((CharSequence)"Link do \u00e1lbum compartilhado inv\u00e1lido: precisa ser um endere\u00e7o https v\u00e1lido, sem espa\u00e7os e com at\u00e9 500 caracteres \u2014 ou deixe vazio.");
            return;
        }
        try {
            n2 = Integer.parseInt(this.linkDaysField.getText().toString().trim());
            n = Integer.parseInt(this.linkGbField.getText().toString().trim());
        }
        catch (NumberFormatException numberFormatException) {
            this.statusView.setText((CharSequence)"Dias e GiB precisam ser n\u00fameros.");
            return;
        }
        if (string.length() > 80 || string2.length() > 80 || string2.equalsIgnoreCase("AUTO") || n2 < 1 || n2 > 365 || n < 1 || n > 100) {
            this.statusView.setText((CharSequence)"Confira o link: nome at\u00e9 80 caracteres, \u00e1lbum diferente de AUTO, 1\u2013365 dias e 1\u2013100 GiB.");
            return;
        }
        HubDb.Link link = HubDb.get((Context)this).createLink(string, string2, n2, n, string3);
        HubEngine.get((Context)this).ensureAlbumAsync(link.album, true);
        this.linkTitleField.setText((CharSequence)"");
        this.linkAlbumField.setText((CharSequence)"");
        this.linkShareField.setText((CharSequence)"");
        String string4 = this.linkUrl(link);
        this.copyText(string4);
        String string5 = link.notice;
        this.statusView.setText((CharSequence)("Link criado e copiado:\n" + string4 + (String)(string5.isEmpty() ? "" : "\n\n" + string5) + (!PortalServer.isPortalRunning() ? "\n\n\u26a0\ufe0f O portal n\u00e3o est\u00e1 aberto agora, ent\u00e3o o link ainda n\u00e3o abre. Ligue o servidor e confira a porta no status." : (TunnelManager.publicUrl().isEmpty() ? "\n\nSem t\u00fanel, ele s\u00f3 abre na mesma rede Wi-Fi. Ligue o t\u00fanel p\u00fablico para mandar para qualquer pessoa." : ""))));
        this.refreshPanel();
        this.showQrCode(link);
    }

    private void copyLink(HubDb.Link link) {
        this.copyText(this.linkUrl(link));
        this.statusView.setText((CharSequence)("Link copiado:\n" + this.linkUrl(link)));
    }

    private void shareLink(HubDb.Link link) {
        Intent intent = new Intent("android.intent.action.SEND");
        intent.setType("text/plain");
        intent.putExtra("android.intent.extra.TEXT", "Envie suas fotos para \"" + link.title + "\": " + this.linkUrl(link));
        this.startActivity(Intent.createChooser((Intent)intent, (CharSequence)"Compartilhar link"));
    }

    private void openAlbum(HubDb.Link link) {
        HubEngine hubEngine = HubEngine.get((Context)this);
        String string = hubEngine.ownerAlbumUrl(link);
        if (!string.isEmpty()) {
            try {
                this.startActivity(new Intent("android.intent.action.VIEW", Uri.parse((String)string)));
            }
            catch (Exception exception) {
                this.copyText(string);
                this.statusView.setText((CharSequence)("N\u00e3o consegui abrir o \u00e1lbum; endere\u00e7o privado copiado (s\u00f3 abre para voc\u00ea logado):\n" + string));
            }
            return;
        }
        String string2 = hubEngine.albumState(link);
        String string3 = hubEngine.albumError(link);
        if ("error".equals(string2)) {
            hubEngine.ensureAlbumAsync(link.album, true);
            this.statusView.setText((CharSequence)("O \u00e1lbum \"" + link.album + "\" ainda n\u00e3o foi criado: " + (string3.isEmpty() ? "falha na cria\u00e7\u00e3o" : string3) + "\nTentando de novo agora \u2014 o link continua v\u00e1lido para enviar fotos, e o \u00e1lbum tamb\u00e9m nasce no primeiro envio se a cria\u00e7\u00e3o antecipada falhar. Se o Google recusar o \u00e1lbum vazio, o PhotoHub cria o \u00e1lbum com uma imagem inicial remov\u00edvel."));
        } else {
            hubEngine.ensureAlbumAsync(link.album, false);
            this.statusView.setText((CharSequence)("Criando o \u00e1lbum \"" + link.album + "\" no Google Fotos\u2026 em alguns segundos d\u00e1 para abrir e compartilhar. Se o Google recusar o \u00e1lbum vazio, ele nasce com uma imagem inicial do PhotoHub, que voc\u00ea pode apagar depois. Depois, compartilhe o \u00e1lbum e cole o link photos.app.goo.gl em \"Colar link de compartilhamento\" para o bot\u00e3o aparecer no convite."));
        }
        this.handler.postDelayed(this::refreshPanel, 4000L);
    }

    private void copyAlbumLink(HubDb.Link link) {
        String string = HubEngine.get((Context)this).albumShareUrl(link);
        if (string.isEmpty()) {
            this.showPasteShareLink(link);
            return;
        }
        this.copyText(string);
        this.statusView.setText((CharSequence)("Link p\u00fablico do \u00e1lbum copiado:\n" + string + "\n\n\u00c9 esse link que o convidado v\u00ea no bot\u00e3o do \u00e1lbum. O envio recomendado \u00e9 pela p\u00e1gina do PhotoHub, sem consumir a cota da pessoa."));
    }

    private void showPasteShareLink(HubDb.Link link) {
        Object object;
        ClipboardManager clipboardManager;
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(this.dp(20), this.dp(8), this.dp(20), this.dp(8));
        linearLayout.addView((View)this.text("1. Abra o \u00e1lbum \"" + link.album + "\" no Google Fotos (menu do link \u2192 \"Abrir \u00e1lbum no Google Fotos (para compartilhar)\").\n2. Toque em Compartilhar e crie o link.\n3. Colabora\u00e7\u00f5es, coment\u00e1rios/rea\u00e7\u00f5es e localiza\u00e7\u00e3o podem ficar ligados. O envio recomendado \u00e9 pela p\u00e1gina do PhotoHub, sem consumir a cota da pessoa.\n4. Copie o link photos.app.goo.gl e cole aqui embaixo.", 14.0f, false));
        String string = "";
        try {
            clipboardManager = (ClipboardManager)this.getSystemService("clipboard");
            if (clipboardManager != null && clipboardManager.hasPrimaryClip() && clipboardManager.getPrimaryClip().getItemCount() > 0 && (object = clipboardManager.getPrimaryClip().getItemAt(0).coerceToText((Context)this)) != null && AlbumEnsure.isPublicShareUrl(object.toString().trim())) {
                string = object.toString().trim();
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
        EditText editText = this.field(linearLayout, "Link p\u00fablico (https://photos.app.goo.gl/\u2026)", string, false);
        editText.setInputType(17);
        ScrollView scrollView = new ScrollView((Context)this);
        scrollView.addView((View)linearLayout);
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Colar link de compartilhamento").setView((View)scrollView).setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Salvar", (arg_0, arg_1) -> this.lambdaShowPasteShareLink25(editText, link, arg_0, arg_1)).show();
    }

    private void confirmRevokeLink(HubDb.Link link) {
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Revogar link?").setMessage((CharSequence)"Os envios param na hora e o link vai para \"Links encerrados\", onde d\u00e1 para reativar ou excluir.").setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Revogar", (dialogInterface, n) -> {
            HubDb.get((Context)this).revokeLink(link.id);
            this.refreshPanel();
        }).show();
    }

    private void confirmDeleteLink(HubDb.Link link) {
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Excluir link definitivamente?").setMessage((CharSequence)("O link \"" + link.title + "\" some de vez e n\u00e3o d\u00e1 para reativar. Os arquivos j\u00e1 recebidos n\u00e3o s\u00e3o apagados.")).setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Excluir", (dialogInterface, n) -> {
            HubDb.get((Context)this).deleteLink(link.id);
            this.refreshPanel();
        }).show();
    }

    private void reactivateLink(HubDb.Link link) {
        HubDb.get((Context)this).reactivateLink(link.id);
        this.statusView.setText((CharSequence)("Link reativado: " + link.title + (link.expires > HubDb.now() ? " (vale pelo prazo restante)." : " (ganhou +7 dias).")));
        this.refreshPanel();
    }

    private void showLinkMenu(View view, HubDb.Link link, boolean bl) {
        PopupMenu popupMenu2 = new PopupMenu((Context)this, view);
        Menu menu2 = popupMenu2.getMenu();
        menu2.add(0, 1, 0, (CharSequence)"Copiar link");
        menu2.add(0, 2, 1, (CharSequence)"QR code");
        menu2.add(0, 3, 2, (CharSequence)"Compartilhar");
        menu2.add(0, 4, 3, (CharSequence)"Editar");
        if (!link.album.isEmpty()) {
            boolean bl2;
            String string = HubEngine.get((Context)this).albumState(link);
            boolean bl3 = bl2 = "ready".equals(string) || "unshared".equals(string);
            menu2.add(0, 5, 4, (CharSequence)(bl2 ? "Abrir \u00e1lbum no Google Fotos (para compartilhar)" : ("error".equals(string) ? "Tentar criar \u00e1lbum de novo" : "\u00c1lbum sendo criado\u2026")));
            menu2.add(0, 10, 4, (CharSequence)"Colar link de compartilhamento");
            if (!HubEngine.get((Context)this).albumShareUrl(link).isEmpty()) {
                menu2.add(0, 9, 4, (CharSequence)"Copiar link do \u00e1lbum");
            }
        }
        if (bl) {
            menu2.add(0, 6, 5, (CharSequence)"Revogar");
        } else {
            menu2.add(0, 7, 5, (CharSequence)"Reativar");
            menu2.add(0, 8, 6, (CharSequence)"Excluir");
        }
        popupMenu2.setOnMenuItemClickListener(menuItem -> {
            switch (menuItem.getItemId()) {
                case 1: {
                    this.copyLink(link);
                    break;
                }
                case 2: {
                    this.showQrCode(link);
                    break;
                }
                case 3: {
                    this.shareLink(link);
                    break;
                }
                case 4: {
                    this.showEditLink(link);
                    break;
                }
                case 5: {
                    this.openAlbum(link);
                    break;
                }
                case 10: {
                    this.showPasteShareLink(link);
                    break;
                }
                case 9: {
                    this.copyAlbumLink(link);
                    break;
                }
                case 6: {
                    this.confirmRevokeLink(link);
                    break;
                }
                case 7: {
                    this.reactivateLink(link);
                    break;
                }
                case 8: {
                    this.confirmDeleteLink(link);
                    break;
                }
                default: {
                    return false;
                }
            }
            return true;
        });
        this.linkMenuOpen = true;
        popupMenu2.setOnDismissListener(popupMenu -> {
            this.linkMenuOpen = false;
        });
        popupMenu2.show();
    }

    private View linkItemView(HubDb.Link link, boolean bl, long[] lArray, long[] lArray2, SimpleDateFormat simpleDateFormat) {
        String string;
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setPadding(this.dp(14), this.dp(14), this.dp(10), this.dp(14));
        int[] nArray = new int[]{CARD, CARD2, TERTIARY_CONTAINER};
        linearLayout.setBackground((Drawable)this.rounded(nArray[Math.abs(link.title.hashCode()) % nArray.length], 0, 24, 24, 24, 8));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(0, this.dp(6), 0, this.dp(6));
        linearLayout.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        LinearLayout linearLayout2 = new LinearLayout((Context)this);
        linearLayout2.setOrientation(1);
        linearLayout2.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, -2, 1.0f));
        RoundedPolygon[] roundedPolygonArray = new RoundedPolygon[]{MaterialShapes.COOKIE_6, MaterialShapes.CLOVER_4, MaterialShapes.SUNNY, MaterialShapes.FLOWER, MaterialShapes.COOKIE_9};
        int[] nArray2 = new int[]{ACCENT, SECONDARY, Color.rgb((int)156, (int)90, (int)0)};
        TextView textView = this.shapeBadge(roundedPolygonArray[Math.abs(link.title.hashCode()) % roundedPolygonArray.length], nArray2[Math.abs(link.title.hashCode()) % nArray2.length], link.title.isEmpty() ? "?" : link.title.substring(0, 1).toUpperCase(Locale.US), -1, 46);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(this.dp(46), this.dp(46));
        layoutParams2.setMargins(0, 0, this.dp(12), 0);
        textView.setLayoutParams((ViewGroup.LayoutParams)layoutParams2);
        linearLayout.addView((View)textView);
        TextView textView2 = this.text(link.title, 17.0f, true);
        textView2.setPadding(0, 0, 0, 0);
        linearLayout2.addView((View)textView2);
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append((String)(link.album.isEmpty() ? "Sem \u00e1lbum (biblioteca)" : "\u00c1lbum: " + link.album));
        if (AlbumEnsure.isPublicShareUrl(link.shareUrl)) {
            stringBuilder.append(" \u00b7 link p\u00fablico do \u00e1lbum salvo");
        } else if (link.shareUrl != null && !link.shareUrl.isEmpty()) {
            stringBuilder.append(" \u00b7 URL privada do \u00e1lbum salva (convidado n\u00e3o v\u00ea)");
        }
        if (!link.album.isEmpty()) {
            string = HubEngine.get((Context)this).albumState(link);
            stringBuilder.append("ready".equals(string) ? " \u00b7 \u00e1lbum pronto e compartilhado" : ("unshared".equals(string) ? " \u00b7 \u00e1lbum criado, falta colar o link p\u00fablico" : ("error".equals(string) ? " \u00b7 \u26a0\ufe0f \u00e1lbum n\u00e3o criado ainda" : " \u00b7 criando \u00e1lbum\u2026")));
        }
        stringBuilder.append("\n").append(lArray[0]).append(" arquivo(s) \u00b7 ").append(lArray2[0]).append(" confirmado(s) \u00b7 ").append(lArray2[1]).append(" aparelho(s)").append("\n").append(this.formatBytes(lArray[1])).append(" de ").append(link.cap / 0x40000000L).append(" GiB");
        if (lArray2[2] > 0L && lArray2[2] != lArray[1]) {
            stringBuilder.append(" \u00b7 ").append(this.formatBytes(lArray2[2])).append(" salvos");
        }
        stringBuilder.append((String)(bl ? " \u00b7 at\u00e9 " + simpleDateFormat.format(new Date(link.expires * 1000L)) : " \u00b7 encerrado"));
        if (lArray2[3] > 0L) {
            stringBuilder.append("\n\u00daltimo envio: ").append(simpleDateFormat.format(new Date(lArray2[3] * 1000L)));
        }
        TextView textView3 = this.text(stringBuilder.toString(), 14.0f, false);
        textView3.setTextColor(MUTED);
        textView3.setPadding(0, this.dp(2), this.dp(8), 0);
        linearLayout2.addView((View)textView3);
        linearLayout.addView((View)linearLayout2);
        MaterialButton materialButton = new MaterialButton((Context)this);
        materialButton.setText((CharSequence)"\u2022\u2022\u2022");
        materialButton.setTextSize(18.0f);
        materialButton.setContentDescription((CharSequence)("Op\u00e7\u00f5es do link " + link.title));
        materialButton.setMinWidth(0);
        materialButton.setMinimumWidth(0);
        materialButton.setPadding(this.dp(10), this.dp(6), this.dp(10), this.dp(6));
        materialButton.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(56), this.dp(56)));
        materialButton.setOnClickListener(view -> this.showLinkMenu(view, link, bl));
        linearLayout.addView((View)materialButton);
        return linearLayout;
    }

    private View linkSeparator() {
        View view = new View((Context)this);
        view.setBackgroundColor(0);
        view.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, Math.max(1, this.dp(1))));
        return view;
    }

    private void showEditLink(HubDb.Link link) {
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(this.dp(20), this.dp(8), this.dp(20), this.dp(8));
        EditText editText = this.fieldWithHelp(linearLayout, "Nome do evento (vazio = Envio de fotos)", link.title, false, "Nome do evento", HELP_EVENTO);
        EditText editText2 = this.fieldWithHelp(linearLayout, "\u00c1lbum (vazio = sem \u00e1lbum)", link.album, false, "\u00c1lbum", HELP_ALBUM);
        EditText editText3 = this.fieldWithHelp(linearLayout, "Link do \u00e1lbum compartilhado (opcional)", link.shareUrl == null ? "" : link.shareUrl, false, "Link do \u00e1lbum compartilhado", HELP_SHARE);
        editText3.setInputType(17);
        linearLayout.addView((View)this.text("Com \u00e1lbum preenchido, o PhotoHub cria e compartilha o \u00e1lbum ao salvar, e o bot\u00e3o de ver o \u00e1lbum entra na p\u00e1gina da pessoa automaticamente. Link P\u00daBLICO colado aqui ou pelo menu do link tem prioridade. URL longa (photos.google.com/album/AF1Qip\u2026) \u00e9 privada: aqui ela s\u00f3 faz os envios ca\u00edrem nesse \u00e1lbum existente; ela nunca vai para o convidado. Renomear o \u00e1lbum mant\u00e9m o mesmo destino; o t\u00edtulo no Google Fotos n\u00e3o muda sozinho.", 13.0f, false));
        EditText editText4 = this.fieldWithHelp(linearLayout, "Validade em dias a partir de hoje (vazio = manter)", "", true, "Validade em dias", HELP_DIAS_EDIT);
        EditText editText5 = this.fieldWithHelp(linearLayout, "Limite em GiB", String.valueOf(Math.max(1L, link.cap / 0x40000000L)), true, "Limite em GiB", HELP_GIB);
        ScrollView scrollView = new ScrollView((Context)this);
        scrollView.addView((View)linearLayout);
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Editar link").setMessage((CharSequence)"O endere\u00e7o do link n\u00e3o muda: quem j\u00e1 recebeu continua usando. Mudan\u00e7a de \u00e1lbum vale para os pr\u00f3ximos envios.").setView((View)scrollView).setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Salvar", (dialogInterface, n) -> {
            int n2;
            String string = editText.getText().toString().trim();
            if (string.isEmpty()) {
                string = "Envio de fotos";
            }
            String string2 = editText2.getText().toString().trim();
            String string3 = HubDb.normalizeShareUrl(editText3.getText().toString());
            if (string3 == null) {
                this.statusView.setText((CharSequence)"Link do \u00e1lbum compartilhado inv\u00e1lido: precisa ser um endere\u00e7o https v\u00e1lido, sem espa\u00e7os e com at\u00e9 500 caracteres \u2014 ou deixe vazio. Nada foi alterado.");
                return;
            }
            String string4 = editText4.getText().toString().trim();
            Integer n3 = null;
            try {
                if (!string4.isEmpty()) {
                    n3 = Integer.parseInt(string4);
                }
                n2 = Integer.parseInt(editText5.getText().toString().trim());
            }
            catch (NumberFormatException numberFormatException) {
                this.statusView.setText((CharSequence)"Dias e GiB precisam ser n\u00fameros. Nada foi alterado.");
                return;
            }
            if (string.length() > 80 || string2.length() > 80 || string2.equalsIgnoreCase("AUTO") || n3 != null && (n3 < 1 || n3 > 365) || n2 < 1 || n2 > 100) {
                this.statusView.setText((CharSequence)"Confira o link: nome at\u00e9 80 caracteres, \u00e1lbum diferente de AUTO, 1\u2013365 dias (ou vazio para manter) e 1\u2013100 GiB. Nada foi alterado.");
                return;
            }
            String string5 = HubDb.get((Context)this).updateLink(link.id, string, string2, n3, n2, string3);
            if (string5 != null) {
                HubEngine.get((Context)this).ensureAlbumAsync(string2, true);
            }
            this.statusView.setText((CharSequence)(string5 != null ? "Link atualizado: " + string + " (o endere\u00e7o continua o mesmo)." + (String)(string5.isEmpty() ? "" : "\n\n" + string5) : "Esse link n\u00e3o existe mais; nada foi alterado."));
            this.refreshPanel();
        }).show();
    }

    private void buildAdminCard(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = this.card(linearLayout, PRIMARY_CONTAINER, 36, 36, 14, 36);
        linearLayout2.addView((View)this.display("Parear iPhone", 24.0f));
        linearLayout2.addView((View)this.text("Escaneie o QR code com o app PhotoHub no iPhone para controlar este aparelho: status, links, recebidos, servidor e t\u00fanel. O pareamento vale na rede Wi-Fi de casa e continua funcionando mesmo com o portal desligado.", 15.0f, false));
        this.adminStatusView = this.text("", 14.0f, false);
        linearLayout2.addView((View)this.adminStatusView);
        this.adminPairButton = new MaterialButton((Context)this);
        this.adminPairButton.setOnClickListener(view -> this.showPairingQr());
        linearLayout2.addView((View)this.adminPairButton);
        this.adminUnpairButton = new MaterialButton((Context)this);
        this.adminUnpairButton.setText((CharSequence)"Desparear iPhone");
        this.adminUnpairButton.setOnClickListener(view -> this.confirmUnpair());
        linearLayout2.addView((View)this.adminUnpairButton);
        this.refreshAdminCard();
    }

    private void refreshAdminCard() {
        if (this.adminStatusView == null) {
            return;
        }
        boolean bl = AdminServer.isPaired((Context)this);
        this.adminPairButton.setText((CharSequence)(bl ? "Mostrar novo QR de pareamento" : "Parear iPhone (mostrar QR)"));
        this.adminUnpairButton.setVisibility(bl ? 0 : 8);
        if (!bl) {
            this.adminStatusView.setText((CharSequence)"Nenhum iPhone pareado ainda. Sem pareamento, o controle remoto fica recusando tudo.");
        } else if (AdminServer.isRunning()) {
            String string = AdminServer.localIp();
            this.adminStatusView.setText((CharSequence)("Pareado \u00b7 controle escutando em " + (string.isEmpty() ? "rede local" : string) + ":" + AdminServer.port() + ". Gerar um QR novo invalida o pareamento anterior."));
        } else {
            this.adminStatusView.setText((CharSequence)("Pareado, mas o controle n\u00e3o abriu" + (String)(AdminServer.bindError().isEmpty() ? "." : ": " + AdminServer.bindError())));
        }
    }

    private void showPairingQr() {
        String string;
        if (AdminServer.localIp().isEmpty()) {
            this.statusView.setText((CharSequence)"Este aparelho n\u00e3o est\u00e1 numa rede Wi-Fi agora. Conecte no Wi-Fi de casa e tente de novo \u2014 o QR precisa do endere\u00e7o local do Moto.");
            return;
        }
        try {
            string = AdminServer.rotateTokenAndPairingPayload((Context)this);
        }
        catch (Exception exception) {
            this.statusView.setText((CharSequence)("N\u00e3o consegui gerar o pareamento: " + exception.getClass().getSimpleName() + " " + exception.getMessage()));
            return;
        }
        HubService.ensureRunning((Context)this);
        Bitmap bitmap = this.qrBitmap(string);
        if (bitmap == null) {
            this.statusView.setText((CharSequence)"N\u00e3o consegui gerar o QR code de pareamento.");
            return;
        }
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(this.dp(20), this.dp(8), this.dp(20), this.dp(8));
        ImageView imageView = new ImageView((Context)this);
        imageView.setImageBitmap(bitmap);
        imageView.setAdjustViewBounds(true);
        linearLayout.addView((View)imageView);
        linearLayout.addView((View)this.text("Aponte a c\u00e2mera do app PhotoHub no iPhone para este QR. Ele cont\u00e9m a chave de controle deste aparelho: n\u00e3o compartilhe print dele com ningu\u00e9m. Pareamentos anteriores param de funcionar.", 14.0f, false));
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Parear iPhone").setView((View)linearLayout).setNegativeButton((CharSequence)"Fechar", null).show();
        this.refreshAdminCard();
        this.statusView.setText((CharSequence)"QR de pareamento gerado. Escaneie com o PhotoHub no iPhone, na mesma rede Wi-Fi.");
    }

    private void confirmUnpair() {
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Desparear iPhone?").setMessage((CharSequence)"O iPhone pareado perde o controle deste aparelho na hora. Para controlar de novo, escaneie um QR novo. Links de convidado e fotos recebidas n\u00e3o s\u00e3o afetados.").setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Desparear", (dialogInterface, n) -> {
            AdminServer.unpair((Context)this);
            this.refreshAdminCard();
            this.statusView.setText((CharSequence)"iPhone despareado. O controle remoto est\u00e1 recusando tudo at\u00e9 um novo pareamento.");
        }).show();
    }

    private Bitmap qrBitmap(String string) {
        try {
            EnumMap<EncodeHintType, Object> enumMap = new EnumMap<EncodeHintType, Object>(EncodeHintType.class);
            enumMap.put(EncodeHintType.CHARACTER_SET, (Object)"UTF-8");
            enumMap.put(EncodeHintType.MARGIN, (Object)2);
            BitMatrix bitMatrix = new QRCodeWriter().encode(string, BarcodeFormat.QR_CODE, 720, 720, enumMap);
            Bitmap bitmap = Bitmap.createBitmap((int)720, (int)720, (Bitmap.Config)Bitmap.Config.ARGB_8888);
            for (int i = 0; i < 720; ++i) {
                for (int j = 0; j < 720; ++j) {
                    bitmap.setPixel(j, i, bitMatrix.get(j, i) ? -16777216 : -1);
                }
            }
            return bitmap;
        }
        catch (Exception exception) {
            return null;
        }
    }

    private void showQrCode(HubDb.Link link) {
        String string = this.linkUrl(link);
        Bitmap bitmap = this.qrBitmap(string);
        if (bitmap == null) {
            this.statusView.setText((CharSequence)"N\u00e3o consegui gerar o QR code deste link.");
            return;
        }
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(this.dp(20), this.dp(8), this.dp(20), this.dp(8));
        ImageView imageView = new ImageView((Context)this);
        imageView.setImageBitmap(bitmap);
        imageView.setAdjustViewBounds(true);
        linearLayout.addView((View)imageView);
        linearLayout.addView((View)this.text(link.title + " \u00b7 " + (String)(link.album.isEmpty() ? "sem \u00e1lbum (biblioteca)" : "\u00e1lbum: " + link.album) + "\nAponte a c\u00e2mera para enviar fotos.\n" + string, 14.0f, false));
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"QR code do link").setView((View)linearLayout).setNegativeButton((CharSequence)"Fechar", null).setNeutralButton((CharSequence)"Copiar link", (dialogInterface, n) -> {
            this.copyText(string);
            this.statusView.setText((CharSequence)("Link copiado:\n" + string));
        }).setPositiveButton((CharSequence)"Compartilhar", (dialogInterface, n) -> {
            Intent intent = new Intent("android.intent.action.SEND");
            intent.setType("text/plain");
            intent.putExtra("android.intent.extra.TEXT", "Envie suas fotos para \"" + link.title + "\": " + string);
            this.startActivity(Intent.createChooser((Intent)intent, (CharSequence)"Compartilhar link"));
        }).show();
    }

    private String formatBytes(long l) {
        if (l < 0L) {
            return "tamanho desconhecido";
        }
        if (l >= 0x40000000L) {
            return String.format(Locale.US, "%.2f GiB", (double)l / 1.073741824E9);
        }
        if (l >= 0x100000L) {
            return String.format(Locale.US, "%.2f MiB", (double)l / 1048576.0);
        }
        if (l >= 1024L) {
            return String.format(Locale.US, "%.1f KiB", (double)l / 1024.0);
        }
        return l + " B";
    }

    private String baseUrl() {
        String string = TunnelManager.publicUrl();
        if (!string.isEmpty()) {
            return string;
        }
        String string2 = this.localIp();
        return "http://" + (string2.isEmpty() ? "127.0.0.1" : string2) + ":" + PortalServer.port();
    }

    private String linkUrl(HubDb.Link link) {
        return this.baseUrl() + "/#" + link.id;
    }

    private String localIp() {
        return AdminServer.localIp();
    }

    private void copyText(String string) {
        ClipboardManager clipboardManager = (ClipboardManager)this.getSystemService("clipboard");
        clipboardManager.setPrimaryClip(ClipData.newPlainText((CharSequence)"PhotoHub", (CharSequence)string));
    }

    private void refreshPanel() {
        Object object;
        Object object2;
        Object object3;
        this.refreshAdminCard();
        if (this.serverStatusView == null) {
            return;
        }
        boolean bl = HubService.preferenceOn((Context)this);
        this.serverToggleButton.setText((CharSequence)(bl ? "Desligar servidor" : "Ligar servidor"));
        boolean bl2 = TunnelManager.isRunning() || TunnelManager.isStarting() || TunnelManager.isReconnecting();
        this.tunnelToggleButton.setText((CharSequence)(bl2 ? "Desligar t\u00fanel p\u00fablico" : "Ligar t\u00fanel p\u00fablico"));
        StringBuilder stringBuilder = new StringBuilder();
        if (PortalServer.isPortalRunning()) {
            stringBuilder.append("Servidor ligado \u00b7 portal em ").append(this.baseUrl());
            if (PortalServer.usingFallbackPort()) {
                stringBuilder.append("\n\u26a0\ufe0f Porta ").append(8787).append(" ocupada (Termux rodando?), usando ").append(PortalServer.port()).append(". Os links j\u00e1 saem com a porta certa.");
            }
        } else if (bl && HubService.isRunning() && !HubService.portalError().isEmpty()) {
            stringBuilder.append("\u26a0\ufe0f Servidor ligado, mas o portal N\u00c3O abriu:\n").append(HubService.portalError());
        } else if (bl) {
            stringBuilder.append("Servidor ligando\u2026");
        } else {
            stringBuilder.append("Servidor desligado.");
        }
        if (TunnelManager.isStarting()) {
            stringBuilder.append("\nT\u00fanel ligando\u2026 (").append(TunnelManager.startingSeconds()).append("s)");
            String string = TunnelManager.outputTail().trim();
            if (!string.isEmpty()) {
                if (string.length() > 600) {
                    string = string.substring(string.length() - 600);
                }
                stringBuilder.append("\n").append(string);
            }
        } else if (!TunnelManager.publicUrl().isEmpty()) {
            stringBuilder.append("\nT\u00fanel p\u00fablico: ").append(TunnelManager.publicUrl());
        }
        if (TunnelManager.isReconnecting()) {
            stringBuilder.append("\n\ud83d\udd04 T\u00fanel caiu; religando sozinho em ").append(TunnelManager.reconnectInSeconds()).append("s (tentativa ").append(TunnelManager.retryAttempt()).append(").");
        } else if (!TunnelManager.reconnectNote().isEmpty()) {
            stringBuilder.append("\n").append(TunnelManager.reconnectNote());
        }
        this.serverStatusView.setText((CharSequence)stringBuilder.toString());
        this.serverStatusView.setTextColor(PortalServer.isPortalRunning() ? ACCENT : TEXT);
        if (this.serverChip != null) {
            boolean bl3 = PortalServer.isPortalRunning();
            this.serverChip.setText((CharSequence)(bl3 ? "\u25cf Servidor ativo" : (bl ? "\u25cf Servidor ligando\u2026" : "Servidor desligado")));
            this.serverChip.setTextColor(bl3 ? ACCENT_DARK : MUTED);
            this.serverChip.setChipBackgroundColor(ColorStateList.valueOf((int)(bl3 ? ACCENT : CARD)));
        }
        if (this.tunnelLoading != null) {
            this.tunnelLoading.setVisibility(TunnelManager.isStarting() || TunnelManager.isReconnecting() ? 0 : 8);
        }
        this.styleButton(this.serverToggleButton);
        this.styleButton(this.tunnelToggleButton);
        this.refreshWarnings();
        new Thread(() -> {
            String string = HubEngine.get((Context)this).activeAccount();
            this.handler.post(() -> {
                this.accountView.setText((CharSequence)(string.isEmpty() ? "\u26a0\ufe0f Nenhuma conta Google conectada no standalone: toque em \"Entrar com Google (standalone)\" antes de receber fotos." : "Conta conectada: " + string));
                if (this.autoBackupStatusView != null) {
                    this.autoBackupStatusView.setText((CharSequence)AutoBackup.statusLine((Context)this));
                    boolean blAuto = AutoBackup.enabled((Context)this);
                    this.autoBackupScanButton.setEnabled(blAuto);
                    this.autoBackupOffButton.setEnabled(blAuto);
                }
                this.updateProfileViews(string);
                if (this.backupAccountView != null) {
                    this.backupAccountView.setText((CharSequence)(string.isEmpty() ? "\u26a0\ufe0f Sem conta conectada: entre primeiro em \"Entrar com Google (standalone)\" para usar o backup pr\u00f3prio." : "Conta do backup: " + string));
                }
            });
        }).start();
        if (this.linkMenuOpen) {
            return;
        }
        HubDb hubDb = HubDb.get((Context)this);
        this.linksLayout.removeAllViews();
        this.closedLinksLayout.removeAllViews();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);
        int n = 0;
        boolean bl4 = true;
        boolean bl5 = true;
        List<HubDb.Link> list = hubDb.listLinks();
        HubEngine.get((Context)this).ensureAlbumsForLinks(list);
        for (HubDb.Link object42 : list) {
            boolean linkedHashMap = object42.active == 1 && object42.expires > HubDb.now();
            long[] usage = hubDb.linkUsage(object42.id);
            long[] history = hubDb.linkHistory(object42.id);
            View itemView = this.linkItemView(object42, linkedHashMap, usage, history, simpleDateFormat);
            if (linkedHashMap) {
                if (!bl4) {
                    this.linksLayout.addView(this.linkSeparator());
                }
                bl4 = false;
                this.linksLayout.addView(itemView);
                continue;
            }
            ++n;
            if (!bl5) {
                this.closedLinksLayout.addView(this.linkSeparator());
            }
            bl5 = false;
            this.closedLinksLayout.addView(itemView);
        }
        if (this.linksLayout.getChildCount() == 0) {
            this.linksLayout.addView((View)this.text("Nenhum link ativo. Crie um acima.", 15.0f, false));
        }
        this.closedToggleButton.setText((CharSequence)("Links encerrados (" + n + ") " + (this.showClosedLinks ? "\u25b2" : "\u25bc")));
        this.closedLinksLayout.setVisibility(this.showClosedLinks ? 0 : 8);
        if (n == 0) {
            this.closedLinksLayout.addView((View)this.text("Nenhum link encerrado.", 15.0f, false));
        }
        this.jobsLayout.removeAllViews();
        Map<String, String> map = hubDb.deviceNicknames();
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        LinkedHashMap<String, String> linkedHashMap2 = new LinkedHashMap<String, String>();
        java.util.Iterator<HubDb.Job> jobIterator = hubDb.listJobs(50).iterator();
        while (jobIterator.hasNext()) {
            HubDb.Job jobItem = jobIterator.next();
            String deviceKey = jobItem.deviceId != null ? jobItem.deviceId : "desconhecido";
            if (!linkedHashMap.containsKey(deviceKey)) {
                linkedHashMap.put(deviceKey, new ArrayList());
                linkedHashMap2.put(deviceKey, jobItem.deviceName);
            }
            ((List)linkedHashMap.get(deviceKey)).add(jobItem);
        }
        java.util.Iterator<Map.Entry> entryIterator = linkedHashMap.entrySet().iterator();
        while (entryIterator.hasNext()) {
            Map.Entry entry = entryIterator.next();
            String deviceKey2 = (String)entry.getKey();
            String string = linkedHashMap2.get(deviceKey2);
            String string2 = map.get(deviceKey2);
            LinearLayout linearLayout = new LinearLayout((Context)this);
            linearLayout.setOrientation(0);
            linearLayout.setGravity(16);
            linearLayout.setPadding(0, this.dp(14), 0, this.dp(4));
            TextView textView = this.shapeBadge(MaterialShapes.COOKIE_7, SECONDARY_CONTAINER, string.isEmpty() ? "?" : string.substring(0, 1).toUpperCase(Locale.US), ON_SECONDARY_CONTAINER, 40);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(this.dp(40), this.dp(40));
            layoutParams.setMargins(0, 0, this.dp(10), 0);
            textView.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
            linearLayout.addView((View)textView);
            TextView textView2 = this.text((String)(string2 != null ? string2 + " \u00b7 " : "") + string + "  (" + ((List)entry.getValue()).size() + ")", 16.0f, true);
            textView2.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayout.addView((View)textView2);
            if (!"desconhecido".equals(deviceKey2)) {
                MaterialButton materialButton = new MaterialButton((Context)this);
                materialButton.setText((CharSequence)"Apelido");
                materialButton.setOnClickListener(arg_0 -> this.lambdaRefreshPanel40(string2, string, hubDb, deviceKey2, arg_0));
                linearLayout.addView((View)materialButton);
            }
            this.jobsLayout.addView((View)linearLayout);
            for (HubDb.Job job : (List<HubDb.Job>)entry.getValue()) {
                MaterialButton materialButton;
                int n2;
                HubDb.Link link = hubDb.getLink(job.link);
                String string3 = "limpo".equals(job.note) ? "" : job.note;
                int n3 = n2 = job.size > 0L ? (int)Math.min(100L, job.off * 100L / job.size) : 100;
                Object object4 = "recebendo".equals(job.state) ? n2 + "% recebido (" + this.formatBytes(job.off) + " de " + this.formatBytes(job.size) + ")" : ("fila".equals(job.state) ? "100% recebido \u00b7 na fila para o Google Fotos" : ("enviando".equals(job.state) ? "100% recebido \u00b7 salvando no Google Fotos\u2026" : ("confirmado".equals(job.state) ? "100% \u00b7 salvo no \u00e1lbum" : n2 + "% \u00b7 " + job.state)));
                LinearLayout linearLayout2 = new LinearLayout((Context)this);
                linearLayout2.setOrientation(1);
                linearLayout2.setPadding(this.dp(16), this.dp(12), this.dp(16), this.dp(12));
                linearLayout2.setBackground((Drawable)this.rounded("confirmado".equals(job.state) ? PRIMARY_CONTAINER : CARD2, 0, 24, 24, 24, 8));
                LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
                layoutParams2.setMargins(0, this.dp(5), 0, this.dp(5));
                linearLayout2.setLayoutParams((ViewGroup.LayoutParams)layoutParams2);
                linearLayout2.addView((View)this.text(job.name + "\n" + (String)(link != null ? link.title + " \u00b7 " : "") + this.formatBytes(job.size) + " \u00b7 " + job.state + " \u00b7 tentativas " + job.tries + (String)(string3.isEmpty() ? "" : " \u00b7 " + string3) + "\n" + (String)object4, 15.0f, false));
                LinearProgressIndicator linearProgressIndicator = new LinearProgressIndicator((Context)new ContextThemeWrapper((Context)this, 2131821908));
                linearProgressIndicator.setMax(100);
                if ("enviando".equals(job.state)) {
                    linearProgressIndicator.setIndeterminate(true);
                } else if ("recebendo".equals(job.state)) {
                    linearProgressIndicator.setProgress(n2);
                } else {
                    linearProgressIndicator.setProgress(100);
                }
                linearProgressIndicator.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, this.dp(10)));
                linearLayout2.addView((View)linearProgressIndicator);
                this.jobsLayout.addView((View)linearLayout2);
                if (!"revisar".equals(job.state) && !"falha".equals(job.state)) continue;
                LinearLayout linearLayout3 = new LinearLayout((Context)this);
                linearLayout3.setOrientation(0);
                if ("revisar".equals(job.state)) {
                    materialButton = new MaterialButton((Context)this);
                    materialButton.setText((CharSequence)"Confirmar backup");
                    materialButton.setOnClickListener(view -> {
                        ContentValues contentValues = new ContentValues();
                        contentValues.put("state", "confirmado");
                        contentValues.put("note", "");
                        hubDb.updateJob(job.id, contentValues);
                        HubEngine.get((Context)this).clean();
                        this.refreshPanel();
                    });
                    linearLayout3.addView((View)materialButton);
                }
                materialButton = new MaterialButton((Context)this);
                materialButton.setText((CharSequence)"Reenviar");
                materialButton.setOnClickListener(view -> {
                    ContentValues contentValues = new ContentValues();
                    contentValues.put("state", "fila");
                    contentValues.put("tries", Integer.valueOf(0));
                    contentValues.put("due", Integer.valueOf(0));
                    contentValues.put("note", "");
                    hubDb.updateJob(job.id, contentValues);
                    this.refreshPanel();
                });
                linearLayout3.addView((View)materialButton);
                linearLayout2.addView((View)linearLayout3);
            }
        }
        if (this.jobsLayout.getChildCount() == 0) {
            this.jobsLayout.addView((View)this.text("Nenhum recebimento ainda.", 15.0f, false));
        }
        this.applyTheme((View)this.linksLayout);
        this.applyTheme((View)this.closedLinksLayout);
        this.applyTheme((View)this.jobsLayout);
    }

    protected void onResume() {
        super.onResume();
        this.handler.removeCallbacks(this.panelRefresh);
        this.handler.post(this.panelRefresh);
        AutoBackup.scanSoon((Context)this);
    }

    protected void onPause() {
        this.handler.removeCallbacks(this.panelRefresh);
        super.onPause();
    }

    private void refreshWarnings() {
        if (this.warningView == null) {
            return;
        }
        if (TunnelManager.isRunning() || TunnelManager.isStarting()) {
            this.dismissedTunnelError = "";
        }
        StringBuilder stringBuilder = new StringBuilder();
        boolean bl = false;
        String string = TunnelManager.lastError();
        if (!(TunnelManager.isRunning() || TunnelManager.isStarting() || TunnelManager.isReconnecting() || string.isEmpty() || string.equals(this.dismissedTunnelError))) {
            bl = true;
            stringBuilder.append(TunnelManager.hasDropped() ? "\u26a0\ufe0f T\u00fanel p\u00fablico caiu\n" : "\u26a0\ufe0f T\u00fanel p\u00fablico com erro\n").append(string);
        }
        try {
            StatFs statFs = new StatFs(HubEngine.rootDir((Context)this).getAbsolutePath());
            long l = statFs.getAvailableBytes();
            long l2 = statFs.getTotalBytes();
            if (l2 > 0L && (l < 0x80000000L || l * 10L < l2)) {
                if (stringBuilder.length() > 0) {
                    stringBuilder.append("\n\n");
                }
                stringBuilder.append("\u26a0\ufe0f Espa\u00e7o livre baixo neste aparelho: restam ").append(this.formatBytes(l)).append(" de ").append(this.formatBytes(l2)).append(" (").append(String.format(Locale.US, "%.1f", (double)l * 100.0 / (double)l2)).append("% livre). Recebimentos e backup podem falhar; libere espa\u00e7o.");
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
        this.warningView.setText((CharSequence)stringBuilder.toString());
        this.warningView.setVisibility(stringBuilder.length() > 0 ? 0 : 8);
        this.warningDismissButton.setVisibility(bl ? 0 : 8);
    }

    private void buildBackupSection(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = this.card(linearLayout);
        linearLayout2.addView((View)this.display("Backup manual", 24.0f));
        linearLayout2.addView((View)this.text("Envia fotos e v\u00eddeos deste aparelho para a sua pr\u00f3pria conta Google Fotos, pelo gotohp embutido e sem servidor. Nada \u00e9 apagado do aparelho sem confirma\u00e7\u00e3o do Google Fotos e sem voc\u00ea confirmar a exclus\u00e3o no di\u00e1logo do sistema.", 15.0f, false));
        this.backupAccountView = this.text("", 15.0f, false);
        linearLayout2.addView((View)this.backupAccountView);
        this.backupAlbumField = this.fieldWithHelp(linearLayout2, "\u00c1lbum do backup (vazio = biblioteca)", "", false, "\u00c1lbum do backup", HELP_BACKUP_ALBUM);
        this.backupPickGalleryButton = new MaterialButton((Context)this);
        this.backupPickGalleryButton.setText((CharSequence)"Selecionar da galeria");
        this.backupPickGalleryButton.setOnClickListener(view -> this.pickBackup(true));
        linearLayout2.addView((View)this.backupPickGalleryButton);
        this.backupPickFilesButton = new MaterialButton((Context)this);
        this.backupPickFilesButton.setText((CharSequence)"Selecionar arquivos");
        this.backupPickFilesButton.setOnClickListener(view -> this.pickBackup(false));
        linearLayout2.addView((View)this.backupPickFilesButton);
        this.backupSummaryView = this.text("Nenhum arquivo selecionado.", 17.0f, true);
        linearLayout2.addView((View)this.backupSummaryView);
        this.backupTotalBar = new LinearProgressIndicator((Context)new ContextThemeWrapper((Context)this, 2131821908));
        this.backupTotalBar.setMax(100);
        this.backupTotalBar.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, this.dp(10)));
        linearLayout2.addView((View)this.backupTotalBar);
        this.backupListLayout = new LinearLayout((Context)this);
        this.backupListLayout.setOrientation(1);
        linearLayout2.addView((View)this.backupListLayout);
        this.backupStartButton = new MaterialButton((Context)this);
        this.backupStartButton.setText((CharSequence)"Iniciar backup");
        this.backupStartButton.setOnClickListener(view -> this.startBackup());
        linearLayout2.addView((View)this.backupStartButton);
        this.backupCancelButton = new MaterialButton((Context)this);
        this.backupCancelButton.setText((CharSequence)"Cancelar fila");
        this.backupCancelButton.setOnClickListener(view -> {
            this.backupCancelFlag.set(true);
            this.backupStatusView.setText((CharSequence)"Cancelando\u2026 o envio atual \u00e9 interrompido sem confirma\u00e7\u00e3o; nada ser\u00e1 marcado como salvo.");
            this.renderBackup();
        });
        linearLayout2.addView((View)this.backupCancelButton);
        this.backupRetryButton = new MaterialButton((Context)this);
        this.backupRetryButton.setText((CharSequence)"Tentar de novo os que falharam");
        this.backupRetryButton.setOnClickListener(view -> this.retryBackup());
        linearLayout2.addView((View)this.backupRetryButton);
        this.backupDeleteButton = new MaterialButton((Context)this);
        this.backupDeleteButton.setText((CharSequence)"Apagar do aparelho (s\u00f3 confirmados)");
        this.backupDeleteButton.setOnClickListener(view -> this.confirmDeleteBackup());
        linearLayout2.addView((View)this.backupDeleteButton);
        this.backupClearButton = new MaterialButton((Context)this);
        this.backupClearButton.setText((CharSequence)"Limpar sele\u00e7\u00e3o");
        this.backupClearButton.setOnClickListener(view -> this.confirmClearBackup());
        linearLayout2.addView((View)this.backupClearButton);
        this.backupStatusView = this.text("", 15.0f, false);
        linearLayout2.addView((View)this.backupStatusView);
        LinearLayout linearLayout3 = this.card(linearLayout, SECONDARY_CONTAINER, 36, 36, 36, 14);
        linearLayout3.setPadding(this.dp(22), this.dp(20), this.dp(22), this.dp(20));
        LinearLayout linearLayout4 = new LinearLayout((Context)this);
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        TextView textView = this.shapeBadge(MaterialShapes.COOKIE_9, SECONDARY, "\u2601", -1, 54);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(this.dp(54), this.dp(54));
        layoutParams.setMargins(0, 0, this.dp(12), 0);
        textView.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
        linearLayout4.addView((View)textView);
        linearLayout4.addView((View)this.display("Pasta vigiada", 26.0f));
        linearLayout3.addView((View)linearLayout4);
        linearLayout2 = linearLayout3;
        linearLayout2.addView((View)this.text("Escolha uma pasta deste aparelho (ex.: DCIM/Camera) e o PhotoHub sobe foto e v\u00eddeo novo sozinho, sem selecionar na m\u00e3o, para o \u00e1lbum acima (vazio = biblioteca). Varredura a cada 15 min com o servi\u00e7o ligado e ao abrir o app. O que j\u00e1 confirmou n\u00e3o sobe de novo e o original NUNCA \u00e9 apagado automaticamente.", 15.0f, false));
        this.autoBackupStatusView = this.text(AutoBackup.statusLine((Context)this), 15.0f, false);
        linearLayout2.addView((View)this.autoBackupStatusView);
        this.autoBackupPickButton = new MaterialButton((Context)this);
        this.autoBackupPickButton.setText((CharSequence)"Escolher pasta e ativar autom\u00e1tico");
        this.autoBackupPickButton.setOnClickListener(view -> this.pickAutoFolder());
        linearLayout2.addView((View)this.autoBackupPickButton);
        this.autoBackupScanButton = new MaterialButton((Context)this);
        this.autoBackupScanButton.setText((CharSequence)"Varrer pasta agora");
        this.autoBackupScanButton.setOnClickListener(view -> {
            AutoBackup.setAlbum((Context)this, this.backupAlbumField.getText().toString().trim());
            AutoBackup.scanSoon((Context)this);
            this.autoBackupStatusView.setText((CharSequence)"Varrendo a pasta vigiada\u2026 o status atualiza sozinho.");
        });
        linearLayout2.addView((View)this.autoBackupScanButton);
        this.autoBackupOffButton = new MaterialButton((Context)this);
        this.autoBackupOffButton.setText((CharSequence)"Desativar backup autom\u00e1tico");
        this.autoBackupOffButton.setOnClickListener(view -> {
            AutoBackup.setEnabled((Context)this, false, null, null, null);
            this.autoBackupStatusView.setText((CharSequence)AutoBackup.statusLine((Context)this));
            this.backupStatusView.setText((CharSequence)"Backup autom\u00e1tico desativado. O registro do que j\u00e1 confirmou foi mantido.");
        });
        linearLayout2.addView((View)this.autoBackupOffButton);
        boolean bl = AutoBackup.enabled((Context)this);
        this.autoBackupScanButton.setEnabled(bl);
        this.autoBackupOffButton.setEnabled(bl);
        this.renderBackup();
    }

    private void pickAutoFolder() {
        if (!this.requireEmbedded()) {
            return;
        }
        String string = this.backupAlbumField.getText().toString().trim();
        if (string.length() > 80 || string.equalsIgnoreCase("AUTO")) {
            this.backupStatusView.setText((CharSequence)"\u00c1lbum inv\u00e1lido: at\u00e9 80 caracteres e diferente de AUTO \u2014 ou deixe vazio.");
            return;
        }
        Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT_TREE");
        intent.addFlags(65);
        this.startActivityForResult(intent, 46);
    }

    private void handleAutoFolderPick(Intent intent) {
        String string;
        Uri uri = intent.getData();
        if (uri == null) {
            return;
        }
        try {
            this.getContentResolver().takePersistableUriPermission(uri, 1);
        }
        catch (SecurityException securityException) {
            this.backupStatusView.setText((CharSequence)"\u26a0\ufe0f O Android n\u00e3o concedeu acesso permanente a essa pasta; escolha de novo.");
            return;
        }
        String string2 = "pasta escolhida";
        try {
            string = DocumentsContract.getTreeDocumentId((Uri)uri);
            Uri uri2 = DocumentsContract.buildDocumentUriUsingTree((Uri)uri, (String)string);
            try (Cursor cursor = this.getContentResolver().query(uri2, new String[]{"_display_name"}, null, null, null);){
                if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) {
                    string2 = cursor.getString(0);
                }
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
        string = this.backupAlbumField.getText().toString().trim();
        AutoBackup.setEnabled((Context)this, true, uri, string2, string);
        if (!HubService.isRunning()) {
            HubService.start((Context)this);
        }
        AutoBackup.scanSoon((Context)this);
        this.autoBackupStatusView.setText((CharSequence)AutoBackup.statusLine((Context)this));
        this.autoBackupScanButton.setEnabled(true);
        this.autoBackupOffButton.setEnabled(true);
        this.backupStatusView.setText((CharSequence)("\u2705 Backup autom\u00e1tico ativado para a pasta " + string2 + ". A primeira varredura j\u00e1 come\u00e7ou; arquivos com menos de 1 minuto entram na pr\u00f3xima."));
    }

    private void pickBackup(boolean bl) {
        if (this.backupRunning) {
            return;
        }
        if (!this.requireEmbedded()) {
            return;
        }
        Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
        intent.addCategory("android.intent.category.OPENABLE");
        intent.setType("*/*");
        if (bl) {
            intent.putExtra("android.intent.extra.MIME_TYPES", new String[]{"image/*", "video/*"});
        }
        intent.putExtra("android.intent.extra.ALLOW_MULTIPLE", true);
        intent.addFlags(65);
        this.startActivityForResult(intent, bl ? 43 : 44);
    }

    private void handleBackupPick(Intent intent) {
        ArrayList<Uri> arrayList = new ArrayList<Uri>();
        if (intent.getClipData() != null) {
            for (int i = 0; i < intent.getClipData().getItemCount(); ++i) {
                Uri uri = intent.getClipData().getItemAt(i).getUri();
                if (uri == null) continue;
                arrayList.add(uri);
            }
        } else if (intent.getData() != null) {
            arrayList.add(intent.getData());
        }
        HashSet<String> hashSet = new HashSet<String>();
        for (BackupItem backupItem : this.backupItems) {
            hashSet.add(backupItem.uri.toString());
        }
        int n = 0;
        int n2 = 0;
        ArrayList<Object> arrayList2 = new ArrayList<Object>();
        for (Uri uri : arrayList) {
            if (!hashSet.add(uri.toString())) {
                ++n2;
                continue;
            }
            if ((intent.getFlags() & 1) != 0) {
                try {
                    this.getContentResolver().takePersistableUriPermission(uri, 1);
                }
                catch (SecurityException securityException) {
                    // empty catch block
                }
            }
            BackupItem backupItem = new BackupItem();
            backupItem.uri = uri;
            backupItem.name = "arquivo";
            try (Cursor cursor = this.getContentResolver().query(uri, new String[]{"_display_name", "_size"}, null, null, null);){
                if (cursor != null && cursor.moveToFirst()) {
                    int n3 = cursor.getColumnIndex("_display_name");
                    int n4 = cursor.getColumnIndex("_size");
                    if (n3 >= 0 && cursor.getString(n3) != null && !cursor.getString(n3).isEmpty()) {
                        backupItem.name = cursor.getString(n3);
                    }
                    if (n4 >= 0 && !cursor.isNull(n4)) {
                        backupItem.size = cursor.getLong(n4);
                    }
                }
            }
            catch (Exception exception) {
                // empty catch block
            }
            if (!PortalServer.isSupportedMedia(backupItem.name)) {
                arrayList2.add(backupItem.name);
                continue;
            }
            if (backupItem.size == 0L) {
                arrayList2.add(backupItem.name + " (vazio)");
                continue;
            }
            this.backupItems.add(backupItem);
            ++n;
        }
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append(n).append(n == 1 ? " arquivo adicionado \u00e0 fila de backup." : " arquivos adicionados \u00e0 fila de backup.");
        if (n2 > 0) {
            stringBuilder.append(" ").append(n2).append(" j\u00e1 estava(m) na sele\u00e7\u00e3o.");
        }
        if (!arrayList2.isEmpty()) {
            stringBuilder.append(" Formato n\u00e3o aceito (mesmas extens\u00f5es do portal): ");
            for (int i = 0; i < Math.min(arrayList2.size(), 5); ++i) {
                if (i > 0) {
                    stringBuilder.append(", ");
                }
                stringBuilder.append((String)arrayList2.get(i));
            }
            if (arrayList2.size() > 5) {
                stringBuilder.append(" e mais ").append(arrayList2.size() - 5);
            }
            stringBuilder.append(".");
        }
        this.backupStatusView.setText((CharSequence)stringBuilder.toString());
        this.renderBackup();
    }

    private String backupStateLabel(BackupItem backupItem) {
        switch (backupItem.state) {
            case "aguardando": {
                return "aguardando";
            }
            case "copiando": {
                return "copiando " + backupItem.percent * 2 + "%";
            }
            case "enviando": {
                return "enviando ao Google Fotos\u2026";
            }
            case "confirmado": {
                return "\u2705 confirmado no Google Fotos";
            }
            case "falha": {
                return "\u274c falha";
            }
            case "revisar": {
                return "\u26a0\ufe0f revisar (sem confirma\u00e7\u00e3o segura)";
            }
            case "cancelado": {
                return "cancelado";
            }
            case "apagado": {
                return "apagado do aparelho";
            }
        }
        return backupItem.state;
    }

    private void postRenderBackup() {
        this.handler.removeCallbacks(this.renderBackupRunnable);
        this.handler.postDelayed(this.renderBackupRunnable, 250L);
    }

    private void renderBackup() {
        if (this.backupListLayout == null) {
            return;
        }
        int n = 0;
        int n2 = 0;
        int n3 = 0;
        int n4 = 0;
        int n5 = 0;
        int n6 = 0;
        int n7 = 0;
        int n8 = 0;
        long l = 0L;
        for (BackupItem object : this.backupItems) {
            n8 += object.percent;
            switch (object.state) {
                case "confirmado": {
                    ++n;
                    ++n7;
                    if (object.size <= 0L) break;
                    l += object.size;
                    break;
                }
                case "falha": {
                    ++n2;
                    ++n7;
                    break;
                }
                case "revisar": {
                    ++n3;
                    ++n7;
                    break;
                }
                case "cancelado": {
                    ++n4;
                    ++n7;
                    break;
                }
                case "apagado": {
                    ++n6;
                    ++n7;
                    break;
                }
                case "aguardando": {
                    ++n5;
                    break;
                }
            }
        }
        int n9 = this.backupItems.size();
        this.backupSummaryView.setText((CharSequence)(n9 == 0 ? "Nenhum arquivo selecionado." : "Confirmados: " + n + " \u00b7 Falhas: " + n2 + " \u00b7 Revisar: " + n3 + " \u00b7 Cancelados: " + n4 + (String)(n6 > 0 ? " \u00b7 Apagados do aparelho: " + n6 : "") + " \u00b7 Total: " + n9 + "\n" + n7 + " de " + n9 + " conclu\u00eddos" + (String)(n > 0 ? " \u00b7 " + this.formatBytes(l) + " confirmados" : "")));
        this.backupTotalBar.setProgress(n9 == 0 ? 0 : n8 / n9);
        this.backupListLayout.removeAllViews();
        for (BackupItem backupItem : this.backupItems) {
            LinearLayout linearLayout = new LinearLayout((Context)this);
            linearLayout.setOrientation(1);
            linearLayout.setPadding(this.dp(16), this.dp(12), this.dp(16), this.dp(12));
            linearLayout.setBackground((Drawable)this.rounded("confirmado".equals(backupItem.state) ? PRIMARY_CONTAINER : CARD2, 0, 24, 24, 24, 8));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.setMargins(0, this.dp(5), 0, this.dp(5));
            linearLayout.setLayoutParams((ViewGroup.LayoutParams)layoutParams);
            linearLayout.addView((View)this.text(backupItem.name + "\n" + this.formatBytes(backupItem.size) + " \u00b7 " + this.backupStateLabel(backupItem) + (String)(backupItem.note.isEmpty() ? "" : " \u00b7 " + backupItem.note), 15.0f, false));
            LinearProgressIndicator linearProgressIndicator = new LinearProgressIndicator((Context)new ContextThemeWrapper((Context)this, 2131821908));
            linearProgressIndicator.setMax(100);
            if ("enviando".equals(backupItem.state)) {
                linearProgressIndicator.setIndeterminate(true);
            } else {
                linearProgressIndicator.setProgress(backupItem.percent);
            }
            linearProgressIndicator.setLayoutParams((ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, this.dp(10)));
            linearLayout.addView((View)linearProgressIndicator);
            this.backupListLayout.addView((View)linearLayout);
        }
        this.applyTheme((View)this.backupListLayout);
        this.backupPickGalleryButton.setEnabled(!this.backupRunning);
        this.backupPickFilesButton.setEnabled(!this.backupRunning);
        this.backupStartButton.setEnabled(!this.backupRunning && n5 > 0);
        this.backupCancelButton.setEnabled(this.backupRunning && !this.backupCancelFlag.get());
        this.backupRetryButton.setEnabled(!this.backupRunning && (n2 > 0 || n4 > 0));
        this.backupDeleteButton.setEnabled(!this.backupRunning && n > 0);
        this.backupClearButton.setEnabled(!this.backupRunning && n9 > 0);
    }

    private void startBackup() {
        if (this.backupRunning) {
            return;
        }
        if (!this.requireEmbedded()) {
            return;
        }
        String string = this.backupAlbumField.getText().toString().trim();
        if (string.length() > 80 || string.equalsIgnoreCase("AUTO")) {
            this.backupStatusView.setText((CharSequence)"\u00c1lbum inv\u00e1lido: at\u00e9 80 caracteres e diferente de AUTO \u2014 ou deixe vazio para a biblioteca.");
            return;
        }
        boolean bl = false;
        for (BackupItem backupItem : this.backupItems) {
            if (!"aguardando".equals(backupItem.state)) continue;
            bl = true;
        }
        if (!bl) {
            this.backupStatusView.setText((CharSequence)"Nada aguardando: selecione fotos ou v\u00eddeos, ou use \"Tentar de novo os que falharam\".");
            return;
        }
        this.backupRunning = true;
        this.backupCancelFlag.set(false);
        this.backupStatusView.setText((CharSequence)"Conferindo a conta standalone\u2026");
        this.renderBackup();
        new Thread(() -> {
            String string2 = HubEngine.get((Context)this).activeAccount();
            if (string2.isEmpty()) {
                this.backupRunning = false;
                this.handler.post(() -> {
                    this.backupStatusView.setText((CharSequence)"\u26a0\ufe0f Nenhuma conta Google conectada no standalone. Toque em \"Entrar com Google (standalone)\" primeiro e depois inicie o backup.");
                    this.renderBackup();
                });
                return;
            }
            this.handler.post(() -> this.backupStatusView.setText((CharSequence)("Conta: " + string2 + ". Backup em andamento \u2014 mantenha o app aberto.")));
            String string3 = this.runBackupQueue(string);
            this.backupRunning = false;
            this.handler.post(() -> {
                this.backupStatusView.setText((CharSequence)string3);
                this.renderBackup();
            });
        }, "photohub-backup").start();
    }

    private void retryBackup() {
        if (this.backupRunning) {
            return;
        }
        int n = 0;
        for (BackupItem backupItem : this.backupItems) {
            if (!"falha".equals(backupItem.state) && !"cancelado".equals(backupItem.state)) continue;
            backupItem.state = "aguardando";
            backupItem.note = "";
            backupItem.percent = 0;
            ++n;
        }
        if (n == 0) {
            this.backupStatusView.setText((CharSequence)"Nada para tentar de novo.");
            this.renderBackup();
            return;
        }
        this.backupStatusView.setText((CharSequence)(n + " item(ns) de volta \u00e0 fila, sem precisar selecionar de novo."));
        this.renderBackup();
        this.startBackup();
    }

    private void confirmClearBackup() {
        if (this.backupRunning || this.backupItems.isEmpty()) {
            return;
        }
        int n2 = 0;
        for (BackupItem backupItem : this.backupItems) {
            if (!"confirmado".equals(backupItem.state)) continue;
            ++n2;
        }
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Limpar sele\u00e7\u00e3o?").setMessage((CharSequence)("Remove a lista de backup e as c\u00f3pias tempor\u00e1rias locais. Os arquivos originais n\u00e3o s\u00e3o apagados do aparelho." + (String)(n2 > 0 ? "\n\n\u26a0\ufe0f H\u00e1 " + n2 + " confirmado(s) que ainda n\u00e3o foram apagados do aparelho; limpar perde o bot\u00e3o de apagar s\u00f3 esses." : ""))).setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Limpar", (dialogInterface, n) -> {
            for (BackupItem backupItem : this.backupItems) {
                if (backupItem.tempCopy == null) continue;
                backupItem.tempCopy.delete();
            }
            this.backupItems.clear();
            this.backupStatusView.setText((CharSequence)"Sele\u00e7\u00e3o de backup limpa.");
            this.renderBackup();
        }).show();
    }

    private List<List<BackupItem>> backupBatches(List<BackupItem> list) {
        ArrayList<List<BackupItem>> arrayList = new ArrayList<List<BackupItem>>();
        HashSet<BackupItem> hashSet = new HashSet<BackupItem>();
        ArrayList<BackupItem> arrayList2 = new ArrayList<BackupItem>();
        for (BackupItem backupItem : list) {
            if (hashSet.contains(backupItem)) continue;
            ArrayList<BackupItem> arrayList3 = new ArrayList<BackupItem>();
            if (HubEngine.pairable(backupItem.name)) {
                for (BackupItem backupItem2 : list) {
                    if (backupItem2 == backupItem || hashSet.contains(backupItem2) || !HubEngine.pairable(backupItem2.name) || !HubEngine.stemOf(backupItem2.name).equals(HubEngine.stemOf(backupItem.name))) continue;
                    arrayList3.add(backupItem2);
                }
                ArrayList<String> iterator = new ArrayList<String>();
                iterator.add(backupItem.name);
                for (BackupItem backupItem3 : arrayList3) {
                    iterator.add(backupItem3.name);
                }
                if (!HubEngine.hasLivePhotoPair(iterator)) {
                    arrayList3.clear();
                }
            }
            if (arrayList2.size() + 1 + arrayList3.size() > 20 && !arrayList2.isEmpty()) {
                arrayList.add(arrayList2);
                arrayList2 = new ArrayList();
            }
            arrayList2.add(backupItem);
            hashSet.add(backupItem);
            for (BackupItem backupItem4 : arrayList3) {
                if (arrayList2.size() >= 20) break;
                arrayList2.add(backupItem4);
                hashSet.add(backupItem4);
            }
            if (arrayList2.size() < 20) continue;
            arrayList.add(arrayList2);
            arrayList2 = new ArrayList();
        }
        if (!arrayList2.isEmpty()) {
            arrayList.add(arrayList2);
        }
        return arrayList;
    }

    /*
     * WARNING - void declaration
     */
    private String runBackupQueue(String string) {
        int var7_16 = 0;
        int var6_11 = 0;
        HubEngine hubEngine = HubEngine.get((Context)this);
        HubDb hubDb = HubDb.get((Context)this);
        ArrayList<BackupItem> arrayList = new ArrayList<BackupItem>();
        for (BackupItem iterator : this.backupItems) {
            if (!"aguardando".equals(iterator.state)) continue;
            arrayList.add(iterator);
        }
        File file = new File(this.getFilesDir(), "backup-proprio");
        if (!file.exists() && !file.mkdirs()) {
            return "\u274c N\u00e3o consegui criar a pasta privada do backup.";
        }
        for (List<BackupItem> list : this.backupBatches(arrayList)) {
            if (this.backupCancelFlag.get()) break;
            long l = 0L;
            for (BackupItem backupItem2 : list) {
                boolean bl = backupItem2.tempCopy != null && backupItem2.tempCopy.exists() && (backupItem2.size <= 0L || backupItem2.tempCopy.length() == backupItem2.size);
                if (bl || backupItem2.size <= 0L) continue;
                l += backupItem2.size;
            }
            try {
                long l2 = new StatFs(file.getAbsolutePath()).getAvailableBytes();
                if (l2 < l + 0x10000000L) {
                    return "\u274c Espa\u00e7o insuficiente para a c\u00f3pia tempor\u00e1ria do pr\u00f3ximo lote: restam " + this.formatBytes(l2) + " e o lote precisa de " + this.formatBytes(l) + " + margem. Libere espa\u00e7o e inicie de novo; nada foi apagado.";
                }
            }
            catch (Exception exception) {
                // empty catch block
            }
            boolean bl = false;
            for (BackupItem backupItem3 : list) {
                if (this.backupCancelFlag.get()) {
                    bl = true;
                    break;
                }
                if (this.copyBackupItem(backupItem3, file) || !"cancelado".equals(backupItem3.state)) continue;
                bl = true;
                break;
            }
            if (bl) break;
            ArrayList<BackupItem> arrayList2 = new ArrayList<BackupItem>();
            for (BackupItem backupItem4 : list) {
                if (backupItem4.tempCopy == null || !backupItem4.tempCopy.exists()) continue;
                arrayList2.add(backupItem4);
            }
            if (arrayList2.isEmpty()) continue;
            for (BackupItem backupItem5 : arrayList2) {
                backupItem5.state = "enviando";
                backupItem5.percent = 50;
                backupItem5.note = "";
            }
            this.handler.post(this::renderBackup);
            ArrayList arrayList3 = new ArrayList();
            ArrayList<String> arrayList4 = new ArrayList<String>();
            for (BackupItem backupItem6 : arrayList2) {
                arrayList3.add(backupItem6.tempCopy);
                arrayList4.add(backupItem6.tempCopy.getName());
            }
            boolean bl2 = HubEngine.hasLivePhotoPair(arrayList4);
            String albumKey = string.isEmpty() ? null : hubDb.albumKeyFor(string);
            HubEngine.UploadOutcome uploadOutcome = hubEngine.runUploadCancellable(arrayList3, (string.isEmpty() ? null : (albumKey != null ? albumKey : string)), bl2, this.backupCancelFlag);
            if (!(uploadOutcome.cancelled || string.isEmpty() || albumKey == null || !uploadOutcome.cliError && uploadOutcome.albumError.isEmpty())) {
                hubDb.deleteAlbumKey(string);
                uploadOutcome = hubEngine.runUploadCancellable(arrayList3, string, bl2, this.backupCancelFlag);
            }
            this.applyBackupOutcome(hubEngine, hubDb, string, arrayList2, uploadOutcome);
            this.handler.post(this::renderBackup);
            if (!uploadOutcome.cancelled) continue;
            break;
        }
        if (this.backupCancelFlag.get()) {
            for (BackupItem backupItem : arrayList) {
                if (!"aguardando".equals(backupItem.state) && !"copiando".equals(backupItem.state)) continue;
                backupItem.state = "cancelado";
                backupItem.note = "cancelado antes de enviar";
            }
        }
        boolean bl = false;
        boolean bl3 = false;
        int n = 0;
        int n2 = 0;
        for (BackupItem backupItem : this.backupItems) {
            int var13_45 = -1;
            String string2 = backupItem.state;
            int n3 = -1;
            switch (string2.hashCode()) {
                case 842406380: {
                    if (!string2.equals("confirmado")) break;
                    var13_45 = 0;
                    break;
                }
                case 97195978: {
                    if (!string2.equals("falha")) break;
                    var13_45 = 1;
                    break;
                }
                case 1099965950: {
                    if (!string2.equals("revisar")) break;
                    var13_45 = 2;
                    break;
                }
                case 476577778: {
                    if (!string2.equals("cancelado")) break;
                    var13_45 = 3;
                }
            }
            switch (var13_45) {
                case 0: {
                    ++var6_11;
                    break;
                }
                case 1: {
                    ++var7_16;
                    break;
                }
                case 2: {
                    ++n;
                    break;
                }
                case 3: {
                    ++n2;
                    break;
                }
            }
        }
        return (this.backupCancelFlag.get() ? "Fila cancelada. " : "Backup conclu\u00eddo. ") + "Confirmados: " + (int)var6_11 + " \u00b7 Falhas: " + (int)var7_16 + " \u00b7 Revisar: " + n + " \u00b7 Cancelados: " + n2 + " \u00b7 Total na sele\u00e7\u00e3o: " + this.backupItems.size() + "." + (var6_11 > 0 ? "\nUse \"Apagar do aparelho\" para remover s\u00f3 os confirmados, com o di\u00e1logo do sistema." : "") + (n > 0 ? "\n\u26a0\ufe0f Itens em \"revisar\" n\u00e3o t\u00eam confirma\u00e7\u00e3o segura: confira no Google Fotos antes de apagar qualquer coisa." : "");
    }

    /*
     * Enabled aggressive block sorting
     * Enabled unnecessary exception pruning
     * Enabled aggressive exception aggregation
     */
    private boolean copyBackupItem(BackupItem backupItem, File file) {
        if (backupItem.tempCopy != null && backupItem.tempCopy.exists() && (backupItem.size <= 0L || backupItem.tempCopy.length() == backupItem.size)) {
            backupItem.percent = 50;
            return true;
        }
        if (backupItem.tempCopy != null) {
            backupItem.tempCopy.delete();
            backupItem.tempCopy = null;
        }
        String string = HubEngine.safeName(backupItem.name);
        File file2 = new File(file, string);
        int n = 1;
        while (file2.exists()) {
            int n2 = string.lastIndexOf(46);
            file2 = new File(file, n2 > 0 ? string.substring(0, n2) + "-" + n + string.substring(n2) : string + "-" + ++n);
        }
        backupItem.state = "copiando";
        backupItem.percent = 0;
        backupItem.note = "";
        this.handler.post(this::renderBackup);
        long l = 0L;
        try (InputStream inputStream = this.getContentResolver().openInputStream(backupItem.uri);
             FileOutputStream fileOutputStream = new FileOutputStream(file2);){
            int n3;
            if (inputStream == null) {
                throw new Exception("sem acesso ao arquivo");
            }
            byte[] byArray = new byte[65536];
            while ((n3 = inputStream.read(byArray)) != -1) {
                if (this.backupCancelFlag.get()) {
                    fileOutputStream.close();
                    file2.delete();
                    backupItem.state = "cancelado";
                    backupItem.note = "cancelado durante a c\u00f3pia";
                    this.handler.post(this::renderBackup);
                    boolean bl = false;
                    return bl;
                }
                fileOutputStream.write(byArray, 0, n3);
                backupItem.percent = backupItem.size > 0L ? (int)Math.min(50L, (l += (long)n3) * 50L / backupItem.size) : 25;
                this.postRenderBackup();
            }
        }
        catch (Exception exception) {
            file2.delete();
            backupItem.state = "falha";
            backupItem.note = "n\u00e3o consegui ler o arquivo do aparelho (" + exception.getClass().getSimpleName() + "); tente de novo";
            this.handler.post(this::renderBackup);
            return false;
        }
        if (backupItem.size > 0L && l != backupItem.size) {
            file2.delete();
            backupItem.state = "falha";
            backupItem.note = "c\u00f3pia incompleta (" + this.formatBytes(l) + " de " + this.formatBytes(backupItem.size) + "); tente de novo";
            this.handler.post(this::renderBackup);
            return false;
        }
        if (backupItem.size <= 0L) {
            backupItem.size = l;
        }
        backupItem.tempCopy = file2;
        backupItem.percent = 50;
        return true;
    }

    private void applyBackupOutcome(HubEngine hubEngine, HubDb hubDb, String string, List<BackupItem> list, HubEngine.UploadOutcome uploadOutcome) {
        if (uploadOutcome.cancelled) {
            for (BackupItem backupItem : list) {
                backupItem.state = "cancelado";
                backupItem.note = "cancelado durante o envio, sem confirma\u00e7\u00e3o \u2014 confira no Google Fotos antes de apagar";
            }
            return;
        }
        if (uploadOutcome.summary == null) {
            for (BackupItem backupItem : list) {
                if (uploadOutcome.cliError) {
                    backupItem.state = "falha";
                    backupItem.note = uploadOutcome.exitCode == -1 ? "tempo esgotado no envio; tente de novo" : "o gotohp falhou (exit " + uploadOutcome.exitCode + "); confira a conex\u00e3o e tente de novo";
                    continue;
                }
                backupItem.state = "revisar";
                backupItem.note = "envio sem confirma\u00e7\u00e3o no retorno; confira no Google Fotos antes de apagar";
            }
            return;
        }
        if (!string.isEmpty() && uploadOutcome.albumError.isEmpty() && uploadOutcome.albumKey != null) {
            hubDb.saveAlbumKey(string, uploadOutcome.albumKey);
        }
        JSONArray jSONArray = uploadOutcome.summary.optJSONArray("results");
        for (BackupItem backupItem : list) {
            JSONObject jSONObject = hubEngine.resultFor(jSONArray, backupItem.tempCopy.getName());
            if (!uploadOutcome.albumError.isEmpty()) {
                backupItem.state = "revisar";
                backupItem.percent = 100;
                backupItem.note = "enviado, mas o \u00e1lbum falhou; confira no Google Fotos antes de apagar";
                if (jSONObject == null) continue;
                backupItem.mediaKey = jSONObject.optString("mediaKey", "");
                continue;
            }
            if (jSONObject != null && jSONObject.optBoolean("success", false) && !jSONObject.optString("mediaKey", "").isEmpty()) {
                backupItem.state = "confirmado";
                backupItem.percent = 100;
                backupItem.mediaKey = jSONObject.optString("mediaKey");
                backupItem.note = string.isEmpty() ? "salvo no Google Fotos" : "salvo no \u00e1lbum";
                backupItem.tempCopy.delete();
                backupItem.tempCopy = null;
                continue;
            }
            if (jSONObject != null && jSONObject.optBoolean("skipped", false) && "remote-duplicate".equals(jSONObject.optString("skipCode", ""))) {
                backupItem.state = "confirmado";
                backupItem.percent = 100;
                backupItem.mediaKey = jSONObject.optString("mediaKey", "");
                backupItem.note = "j\u00e1 estava no Google Fotos";
                backupItem.tempCopy.delete();
                backupItem.tempCopy = null;
                continue;
            }
            backupItem.state = "falha";
            Object object = jSONObject != null ? jSONObject.optString("error", "") : "";
            if (((String)(object = ((String)object).replaceAll("[\\u0000-\\u001f]", " ").trim())).length() > 160) {
                object = ((String)object).substring(0, 160) + "\u2026";
            }
            backupItem.note = "falha no envio" + (String)(((String)object).isEmpty() ? "; tente de novo" : ": " + (String)object);
        }
    }

    private void confirmDeleteBackup() {
        if (this.backupRunning) {
            return;
        }
        ArrayList<BackupItem> arrayList = new ArrayList<BackupItem>();
        long l = 0L;
        for (BackupItem backupItem : this.backupItems) {
            if (!"confirmado".equals(backupItem.state)) continue;
            arrayList.add(backupItem);
            if (backupItem.size <= 0L) continue;
            l += backupItem.size;
        }
        if (arrayList.isEmpty()) {
            this.backupStatusView.setText((CharSequence)"Nenhum item confirmado para apagar. S\u00f3 apago do aparelho o que o Google Fotos confirmou.");
            return;
        }
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Apagar do aparelho?").setMessage((CharSequence)(arrayList.size() + " arquivo(s) confirmado(s) no Google Fotos (" + this.formatBytes(l) + ") ser\u00e3o apagados deste aparelho. Itens com falha, em revis\u00e3o ou cancelados N\u00c3O s\u00e3o apagados.\n\n" + (Build.VERSION.SDK_INT >= 30 ? "O Android vai mostrar o di\u00e1logo oficial de exclus\u00e3o para voc\u00ea confirmar." : "Neste Android a exclus\u00e3o \u00e9 manual; vou mostrar a lista dos confirmados."))).setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Continuar", (dialogInterface, n) -> this.deleteConfirmedBackup(arrayList)).show();
    }

    private Uri mediaStoreUri(Uri uri) {
        try {
            String string;
            String[] stringArray;
            if ("com.android.providers.media.documents".equals(uri.getAuthority()) && (stringArray = (string = DocumentsContract.getDocumentId((Uri)uri)).split(":")).length == 2) {
                long l = Long.parseLong(stringArray[1]);
                if ("image".equals(stringArray[0])) {
                    return ContentUris.withAppendedId((Uri)MediaStore.Images.Media.EXTERNAL_CONTENT_URI, (long)l);
                }
                if ("video".equals(stringArray[0])) {
                    return ContentUris.withAppendedId((Uri)MediaStore.Video.Media.EXTERNAL_CONTENT_URI, (long)l);
                }
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
        return uri;
    }

    private void deleteConfirmedBackup(List<BackupItem> list) {
        if (Build.VERSION.SDK_INT < 30) {
            this.manualDeleteInstructions(list, "Este Android (antes do 11) n\u00e3o tem o di\u00e1logo oficial de exclus\u00e3o em lote.");
            return;
        }
        ArrayList<Uri> arrayList = new ArrayList<Uri>();
        for (BackupItem backupItem : list) {
            arrayList.add(this.mediaStoreUri(backupItem.uri));
        }
        try {
            PendingIntent pendingIntent = MediaStore.createDeleteRequest((ContentResolver)this.getContentResolver(), arrayList);
            this.pendingDeleteItems = list;
            this.startIntentSenderForResult(pendingIntent.getIntentSender(), 45, null, 0, 0, 0);
        }
        catch (Exception exception) {
            this.pendingDeleteItems = null;
            this.manualDeleteInstructions(list, "O sistema n\u00e3o aceitou excluir estes arquivos pelo di\u00e1logo oficial (" + exception.getClass().getSimpleName() + ").");
        }
    }

    private void manualDeleteInstructions(List<BackupItem> list, String string) {
        StringBuilder stringBuilder = new StringBuilder(string);
        stringBuilder.append("\n\nEstes ").append(list.size()).append(" arquivo(s) est\u00e3o confirmados no Google Fotos; apague-os manualmente na galeria ou no gerenciador de arquivos:\n");
        for (int i = 0; i < Math.min(list.size(), 15); ++i) {
            stringBuilder.append("\n\u2022 ").append(list.get((int)i).name);
        }
        if (list.size() > 15) {
            stringBuilder.append("\n\u2022 \u2026 e mais ").append(list.size() - 15);
        }
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Apagar manualmente").setMessage((CharSequence)stringBuilder.toString()).setPositiveButton((CharSequence)"Entendi", null).show();
        this.backupStatusView.setText((CharSequence)("Exclus\u00e3o manual: " + list.size() + " confirmado(s) aguardando voc\u00ea apagar na galeria. Nada foi apagado pelo app."));
    }

    private void handleDeleteResult(int n) {
        List<BackupItem> list = this.pendingDeleteItems;
        this.pendingDeleteItems = null;
        if (list == null) {
            return;
        }
        if (n == -1) {
            for (BackupItem backupItem : list) {
                if (!"confirmado".equals(backupItem.state)) continue;
                backupItem.state = "apagado";
                backupItem.note = "confirmado no Google Fotos e apagado do aparelho";
            }
            this.backupStatusView.setText((CharSequence)("\u2705 " + list.size() + " arquivo(s) confirmado(s) apagado(s) do aparelho pelo di\u00e1logo do sistema."));
        } else {
            this.backupStatusView.setText((CharSequence)"Exclus\u00e3o cancelada no di\u00e1logo do sistema; nada foi apagado do aparelho.");
        }
        this.renderBackup();
    }

    private void startFlow() {
        this.standaloneFlow = false;
        String string = this.passwordField.getText().toString();
        if (string.isEmpty()) {
            this.statusView.setText((CharSequence)"Digite a senha do painel do PhotoHub.");
            return;
        }
        this.loginButton.setEnabled(false);
        this.retryButton.setVisibility(8);
        this.copyButton.setVisibility(8);
        this.pendingToken = null;
        this.statusView.setText((CharSequence)"Conferindo o PhotoHub local\u2026");
        new Thread(() -> {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("password", (Object)string);
                JSONObject jSONObject2 = this.postJson("/login", jSONObject, null);
                this.sessionKey = jSONObject2.optString("key", "");
                if (this.sessionKey.isEmpty()) {
                    throw new Exception("sem sess\u00e3o");
                }
                this.handler.post(() -> {
                    this.passwordField.setText((CharSequence)"");
                    this.openGoogleLogin();
                });
            }
            catch (Exception exception) {
                this.handler.post(() -> {
                    this.passwordField.setText((CharSequence)"");
                    this.loginButton.setEnabled(true);
                    this.statusView.setText((CharSequence)"N\u00e3o consegui falar com o PhotoHub em 127.0.0.1:8788. Confira se ele est\u00e1 rodando no Termux (bash start.sh) e se a senha do painel est\u00e1 certa.");
                });
            }
        }).start();
    }

    private void openGoogleLogin() {
        this.setContentView((View)this.webLayout);
        this.capturing = true;
        this.captureDeadline = System.currentTimeMillis() + 900000L;
        CookieManager.getInstance().removeAllCookies(bl -> {
            this.webView.clearCache(true);
            this.webView.clearHistory();
            this.webView.loadUrl(EMBEDDED_SETUP_URL);
            this.handler.postDelayed(this.pollCookies, 1000L);
        });
    }

    private String readOauthToken() {
        String string = CookieManager.getInstance().getCookie(ACCOUNTS_ORIGIN);
        if (string == null) {
            return null;
        }
        for (String string2 : string.split(";")) {
            String string3 = string2.trim();
            if (!string3.startsWith("oauth_token=")) continue;
            return string3.substring("oauth_token=".length());
        }
        return null;
    }

    private void onTokenCaptured(String string) {
        this.stopCapture();
        this.pendingToken = string;
        if (this.standaloneFlow) {
            this.showHome("Login capturado. Entregando ao gotohp embutido\u2026");
            this.sendTokenStandalone(string);
        } else {
            this.showHome("Login capturado. Enviando para o PhotoHub local\u2026");
            this.sendToken(string);
        }
    }

    private void stopCapture() {
        this.capturing = false;
        this.handler.removeCallbacks(this.pollCookies);
        if (this.webView != null) {
            this.webView.stopLoading();
            this.webView.loadUrl("about:blank");
            this.webView.clearCache(true);
            this.webView.clearHistory();
            this.webView.clearFormData();
        }
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
    }

    private void sendToken(String string) {
        this.retryButton.setVisibility(8);
        this.copyButton.setVisibility(8);
        this.statusView.setText((CharSequence)"Enviando para o PhotoHub local\u2026");
        new Thread(() -> {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("token", (Object)string);
                JSONObject jSONObject2 = this.postJson("/google-login", jSONObject, this.sessionKey);
                String string2 = jSONObject2.optString("account", "");
                this.handler.post(() -> {
                    this.pendingToken = null;
                    this.showHome("Conta conectada" + (String)(string2.isEmpty() ? "" : ": " + string2) + ".\n\nAgora teste no Termux com uma foto descart\u00e1vel:\nbash cli.sh upload \"$HOME/.photohub/teste.jpg\" -t 1\nConfira a foto e a cota no Google Fotos antes de ligar o backup da fila.");
                });
            }
            catch (Exception exception) {
                this.handler.post(() -> {
                    this.retryButton.setVisibility(0);
                    this.copyButton.setVisibility(0);
                    this.showHome("O PhotoHub n\u00e3o aceitou o login agora. O token \u00e9 de uso \u00fanico e expira r\u00e1pido: tente enviar de novo j\u00e1, ou copie e cole no Termux com \"bash conta.sh\". Se expirar, entre de novo.");
                });
            }
        }).start();
    }

    private void copyToken() {
        if (this.pendingToken == null) {
            return;
        }
        ClipboardManager clipboardManager = (ClipboardManager)this.getSystemService("clipboard");
        ClipData clipData = ClipData.newPlainText((CharSequence)"oauth_token", (CharSequence)this.pendingToken);
        if (Build.VERSION.SDK_INT >= 33) {
            PersistableBundle persistableBundle = new PersistableBundle();
            persistableBundle.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clipData.getDescription().setExtras(persistableBundle);
        }
        clipboardManager.setPrimaryClip(clipData);
        this.statusView.setText((CharSequence)"Token copiado. Cole no Termux (bash conta.sh) e depois copie qualquer outra coisa para limpar a \u00e1rea de transfer\u00eancia.");
    }

    private void testEmbeddedGotohp() {
        File file = new File(this.getApplicationInfo().nativeLibraryDir, "libgotohp.so");
        if (!file.exists()) {
            this.statusView.setText((CharSequence)"Este APK n\u00e3o traz o gotohp embutido (libgotohp.so ausente). Compile com bash build-gotohp.sh antes do build-apk.sh.");
            return;
        }
        this.statusView.setText((CharSequence)"Executando o gotohp embutido\u2026");
        new Thread(() -> {
            StringBuilder stringBuilder = new StringBuilder();
            stringBuilder.append(this.runEmbedded(file, new String[]{"creds", "list"}));
            stringBuilder.append("\n");
            stringBuilder.append(this.runEmbedded(file, new String[]{"upload", "--help"}));
            String string = stringBuilder.length() > 3000 ? stringBuilder.substring(0, 3000) + "\n\u2026(truncado)" : stringBuilder.toString();
            this.handler.post(() -> this.statusView.setText((CharSequence)string));
        }).start();
    }

    private File embeddedBinary() {
        return new File(this.getApplicationInfo().nativeLibraryDir, "libgotohp.so");
    }

    private boolean requireEmbedded() {
        if (this.embeddedBinary().exists()) {
            return true;
        }
        this.statusView.setText((CharSequence)"Este APK n\u00e3o traz o gotohp embutido (libgotohp.so ausente). Compile com bash build-gotohp.sh antes do build-apk.sh.");
        return false;
    }

    private void setStandaloneEnabled(boolean bl) {
        if (this.standaloneLoginButton != null) {
            this.standaloneLoginButton.setEnabled(bl);
        }
        if (this.standaloneUploadButton != null) {
            this.standaloneUploadButton.setEnabled(bl);
        }
    }

    private void startStandaloneLogin() {
        if (!this.requireEmbedded()) {
            return;
        }
        this.standaloneFlow = true;
        this.retryButton.setVisibility(8);
        this.copyButton.setVisibility(8);
        this.pendingToken = null;
        this.openGoogleLogin();
    }

    private void sendTokenStandalone(String string) {
        this.retryButton.setVisibility(8);
        this.copyButton.setVisibility(8);
        this.setStandaloneEnabled(false);
        this.statusView.setText((CharSequence)"Conectando a conta no gotohp embutido\u2026");
        new Thread(() -> {
            EmbeddedResult embeddedResult = this.runEmbeddedResult(this.embeddedBinary(), new String[]{"creds", "add", "-"}, string + "\n", 120L);
            if (embeddedResult.exitCode == 0 && !embeddedResult.timedOut) {
                EmbeddedResult embeddedResult2 = this.runEmbeddedResult(this.embeddedBinary(), new String[]{"creds", "list"}, null, 60L);
                String string2 = this.parseActiveAccount(embeddedResult2.output);
                this.handler.post(() -> {
                    this.pendingToken = null;
                    this.setStandaloneEnabled(true);
                    this.showHome("Conta conectada no modo standalone" + (String)(string2.isEmpty() ? "" : ": " + string2) + ".\n\nAgora toque em \"Enviar foto de teste (standalone)\" e escolha uma foto descart\u00e1vel. Ela vai para o \u00e1lbum \"PhotoHub Standalone\" no Google Fotos.");
                });
            } else {
                String string3 = embeddedResult.output.replace(string, "[token]").trim();
                String string4 = string3.length() > 800 ? string3.substring(0, 800) + "\u2026" : string3;
                this.handler.post(() -> {
                    this.setStandaloneEnabled(true);
                    this.retryButton.setVisibility(0);
                    this.copyButton.setVisibility(0);
                    this.showHome("O gotohp embutido recusou o login" + (String)(embeddedResult.timedOut ? " (timeout)" : " (exit " + embeddedResult.exitCode + ")") + ". O token \u00e9 de uso \u00fanico e expira r\u00e1pido: tente enviar de novo j\u00e1, copie para colar no Termux com \"bash conta.sh\", ou entre de novo." + (String)(string4.isEmpty() ? "" : "\n\n" + string4));
                });
            }
        }).start();
    }

    private String parseActiveAccount(String string) {
        if (string == null) {
            return "";
        }
        for (String string2 : string.split("\n")) {
            String string3;
            String string4 = string2.trim();
            if (!string4.startsWith("*") || (string3 = string4.substring(1).trim()).isEmpty()) continue;
            return string3.split("\\s+")[0];
        }
        return "";
    }

    private void pickTestFile() {
        if (!this.requireEmbedded()) {
            return;
        }
        this.setStandaloneEnabled(false);
        this.statusView.setText((CharSequence)"Conferindo a conta standalone\u2026");
        new Thread(() -> {
            EmbeddedResult embeddedResult = this.runEmbeddedResult(this.embeddedBinary(), new String[]{"creds", "list"}, null, 60L);
            String string = this.parseActiveAccount(embeddedResult.output);
            this.handler.post(() -> {
                this.setStandaloneEnabled(true);
                if (string.isEmpty()) {
                    this.statusView.setText((CharSequence)"Nenhuma conta conectada no modo standalone. Toque em \"Entrar com Google (standalone)\" antes de enviar a foto de teste.");
                    return;
                }
                this.statusView.setText((CharSequence)("Conta standalone: " + string + ". Escolha a foto de teste."));
                Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
                intent.addCategory("android.intent.category.OPENABLE");
                intent.setType("*/*");
                intent.putExtra("android.intent.extra.MIME_TYPES", new String[]{"image/*", "video/*"});
                this.startActivityForResult(intent, 42);
            });
        }).start();
    }

    protected void onActivityResult(int n, int n2, Intent intent) {
        super.onActivityResult(n, n2, intent);
        if (n == 43 || n == 44) {
            if (n2 != -1 || intent == null) {
                this.backupStatusView.setText((CharSequence)"Sele\u00e7\u00e3o de backup cancelada.");
                return;
            }
            this.handleBackupPick(intent);
            return;
        }
        if (n == 46) {
            if (n2 != -1 || intent == null) {
                this.backupStatusView.setText((CharSequence)"Escolha da pasta cancelada.");
                return;
            }
            this.handleAutoFolderPick(intent);
            return;
        }
        if (n == 45) {
            this.handleDeleteResult(n2);
            return;
        }
        if (n != 42) {
            return;
        }
        if (n2 != -1 || intent == null || intent.getData() == null) {
            this.statusView.setText((CharSequence)"Envio de teste cancelado.");
            return;
        }
        this.uploadTestFile(intent.getData());
    }

    /*
     * Enabled aggressive block sorting
     * Enabled unnecessary exception pruning
     * Enabled aggressive exception aggregation
     */
    private String displayName(Uri uri) {
        try (Cursor cursor = this.getContentResolver().query(uri, new String[]{"_display_name"}, null, null, null);){
            if (cursor == null) return "teste.jpg";
            if (!cursor.moveToFirst()) return "teste.jpg";
            String string2 = cursor.getString(0);
            if (string2 == null) return "teste.jpg";
            if (string2.isEmpty()) return "teste.jpg";
            String string = string2;
            return string;
        }
        catch (Exception exception) {
            // empty catch block
        }
        return "teste.jpg";
    }

    private String sanitizeName(String string) {
        String string2 = string.replace('\\', '/');
        string2 = string2.substring(string2.lastIndexOf(47) + 1);
        string2 = string2.replaceAll("[^A-Za-z0-9._-]", "_");
        while (string2.startsWith(".")) {
            string2 = string2.substring(1);
        }
        if (string2.isEmpty()) {
            string2 = "teste.jpg";
        }
        if (string2.length() > 120) {
            string2 = string2.substring(string2.length() - 120);
        }
        return string2;
    }

    private void uploadTestFile(Uri uri) {
        this.setStandaloneEnabled(false);
        this.statusView.setText((CharSequence)"Copiando o arquivo escolhido\u2026");
        new Thread(() -> {
            File file = null;
            try {
                EmbeddedResult embeddedResult;
                String albumKey2;
                String string = this.sanitizeName(this.displayName(uri));
                File file2 = new File(this.getFilesDir(), "teste");
                if (!file2.exists() && !file2.mkdirs()) {
                    throw new Exception("sem pasta de teste");
                }
                file = new File(file2, string);
                try (InputStream object3 = this.getContentResolver().openInputStream(uri);){
                    FileOutputStream fileOutputStream = new FileOutputStream(file);
                    try {
                        int n;
                        if (object3 == null) {
                            throw new Exception("n\u00e3o consegui abrir o arquivo");
                        }
                        byte[] buffer = new byte[65536];
                        while ((n = object3.read(buffer)) != -1) {
                            fileOutputStream.write(buffer, 0, n);
                        }
                    }
                    finally {
                        fileOutputStream.close();
                    }
                }
                this.handler.post(() -> this.statusView.setText((CharSequence)("Enviando " + string + " pelo gotohp embutido\u2026 pode demorar conforme o tamanho e a rede.")));
                HubDb hubDb = HubDb.get((Context)this);
                albumKey2 = hubDb.albumKeyFor("PhotoHub Standalone");
                embeddedResult = this.runEmbeddedResult(this.embeddedBinary(), new String[]{"upload", file.getAbsolutePath(), "--threads", "4", "--no-tui", "--album", albumKey2 != null ? albumKey2 : "PhotoHub Standalone"}, null, 600L);
                String string2 = this.albumKeyFrom(embeddedResult);
                if (string2 != null) {
                    hubDb.saveAlbumKey("PhotoHub Standalone", string2);
                } else if (albumKey2 != null && this.albumFailed(embeddedResult)) {
                    hubDb.deleteAlbumKey("PhotoHub Standalone");
                    embeddedResult = this.runEmbeddedResult(this.embeddedBinary(), new String[]{"upload", file.getAbsolutePath(), "--threads", "4", "--no-tui", "--album", "PhotoHub Standalone"}, null, 600L);
                    string2 = this.albumKeyFrom(embeddedResult);
                    if (string2 != null) {
                        hubDb.saveAlbumKey("PhotoHub Standalone", string2);
                    }
                }
                String string3 = this.summarizeUpload(embeddedResult);
                boolean bl = string3.startsWith("\u2705");
                if (bl && file.exists()) {
                    file.delete();
                }
                this.handler.post(() -> {
                    this.setStandaloneEnabled(true);
                    this.statusView.setText((CharSequence)string3);
                });
            }
            catch (Exception exception) {
                this.handler.post(() -> {
                    this.setStandaloneEnabled(true);
                    this.statusView.setText((CharSequence)("Falha no envio de teste: " + exception.getClass().getSimpleName() + " " + String.valueOf(exception.getMessage())));
                });
            }
        }).start();
    }

    private JSONObject uploadJson(EmbeddedResult embeddedResult) {
        String string = embeddedResult.output == null ? "" : embeddedResult.output;
        int n = string.indexOf(123);
        int n2 = string.lastIndexOf(125);
        if (n < 0 || n2 <= n) {
            return null;
        }
        try {
            return new JSONObject(string.substring(n, n2 + 1));
        }
        catch (Exception exception) {
            return null;
        }
    }

    private String albumKeyFrom(EmbeddedResult embeddedResult) {
        JSONObject jSONObject = this.uploadJson(embeddedResult);
        JSONObject jSONObject2 = jSONObject != null ? jSONObject.optJSONObject("album") : null;
        JSONArray jSONArray = jSONObject2 != null ? jSONObject2.optJSONArray("albumKeys") : null;
        return jSONArray != null && jSONArray.length() > 0 ? jSONArray.optString(0, null) : null;
    }

    private boolean albumFailed(EmbeddedResult embeddedResult) {
        JSONObject jSONObject = this.uploadJson(embeddedResult);
        JSONObject jSONObject2 = jSONObject != null ? jSONObject.optJSONObject("album") : null;
        return embeddedResult.exitCode != 0 || jSONObject2 != null && !jSONObject2.optString("error", "").isEmpty();
    }

    private String summarizeUpload(EmbeddedResult embeddedResult) {
        Object object;
        String string = embeddedResult.output == null ? "" : embeddedResult.output;
        int n = string.indexOf(123);
        int n2 = string.lastIndexOf(125);
        if (n >= 0 && n2 > n) {
            try {
                JSONObject jSONObject = new JSONObject(string.substring(n, n2 + 1));
                JSONArray jSONArray = jSONObject.optJSONArray("results");
                JSONObject jSONObject2 = jSONArray != null && jSONArray.length() > 0 ? jSONArray.optJSONObject(0) : null;
                JSONObject jSONObject3 = jSONObject.optJSONObject("album");
                boolean bl = jSONObject2 != null && jSONObject2.optBoolean("success", false);
                boolean bl2 = jSONObject2 != null && jSONObject2.optBoolean("skipped", false);
                StringBuilder stringBuilder = new StringBuilder();
                if (bl || bl2) {
                    stringBuilder.append("\u2705 ").append(bl2 ? "A foto j\u00e1 estava no Google Fotos." : "Foto de teste enviada pelo modo standalone.");
                    String string2 = jSONObject2.optString("mediaKey", "");
                    if (!string2.isEmpty()) {
                        stringBuilder.append("\nmediaKey: ").append(string2);
                    }
                    if (jSONObject3 != null) {
                        String string3;
                        stringBuilder.append("\n\u00c1lbum: ").append(jSONObject3.optString("name", ""));
                        if (jSONObject3.has("itemsAdded")) {
                            stringBuilder.append(" (+").append(jSONObject3.optInt("itemsAdded")).append(")");
                        }
                        if (!(string3 = jSONObject3.optString("error", "")).isEmpty()) {
                            stringBuilder.append("\nErro no \u00e1lbum: ").append(string3);
                        }
                    }
                    stringBuilder.append("\nConfira no Google Fotos: qualidade original e \"n\u00e3o consome espa\u00e7o\". A c\u00f3pia local foi apagada.");
                } else {
                    stringBuilder.append("\u274c O upload de teste falhou (exit ").append(embeddedResult.exitCode).append(").");
                    if (jSONObject2 != null && !jSONObject2.optString("error", "").isEmpty()) {
                        stringBuilder.append("\n").append(jSONObject2.optString("error"));
                    }
                    stringBuilder.append("\nA c\u00f3pia local foi mantida em files/teste/.");
                }
                return stringBuilder.toString();
            }
            catch (Exception exception) {
                // empty catch block
            }
        }
        if (((String)(object = string.trim())).length() > 1500) {
            object = ((String)object).substring(0, 1500) + "\u2026";
        }
        return (String)(embeddedResult.timedOut ? "\u274c Timeout no upload de teste (10 min)." : "\u274c Upload de teste terminou com exit " + embeddedResult.exitCode + " sem JSON reconhec\u00edvel.") + (String)(((String)object).isEmpty() ? "" : "\n\n" + (String)object);
    }

    private String runEmbedded(File file, String[] stringArray) {
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("$ gotohp-cli");
        for (String string : stringArray) {
            stringBuilder.append(' ').append(string);
        }
        stringBuilder.append("\n");
        EmbeddedResult embeddedResult = this.runEmbeddedResult(file, stringArray, null, 30L);
        stringBuilder.append(embeddedResult.output);
        if (embeddedResult.timedOut) {
            stringBuilder.append("[timeout de 30s]\n");
        } else {
            stringBuilder.append("[exit ").append(embeddedResult.exitCode).append("]\n");
        }
        return stringBuilder.toString();
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private EmbeddedResult runEmbeddedResult(File file, String[] stringArray, String string, long l) {
        StringBuilder stringBuilder = new StringBuilder();
        try {
            ProcessBuilder processBuilder = new ProcessBuilder(MainActivity.prepend(file.getAbsolutePath(), stringArray));
            processBuilder.environment().put("HOME", this.getFilesDir().getAbsolutePath());
            processBuilder.environment().put("TMPDIR", this.getCacheDir().getAbsolutePath());
            processBuilder.redirectErrorStream(true);
            Process process = processBuilder.start();
            Thread thread = new Thread(() -> {
                try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));){
                    String line;
                    while ((line = bufferedReader.readLine()) != null) {
                        StringBuilder stringBuilder2 = stringBuilder;
                        synchronized (stringBuilder2) {
                            if (stringBuilder.length() < 65536) {
                                stringBuilder.append(line).append("\n");
                            }
                        }
                    }
                    return;
                }
                catch (Exception exception) {
                    // empty catch block
                }
            });
            thread.start();
            Thread thread2 = new Thread(() -> {
                try (OutputStream outputStream = process.getOutputStream();){
                    if (string != null) {
                        outputStream.write(string.getBytes(StandardCharsets.UTF_8));
                    }
                }
                catch (Exception exception) {
                    // empty catch block
                }
            });
            thread2.start();
            boolean bl = process.waitFor(l, TimeUnit.SECONDS);
            if (!bl) {
                process.destroyForcibly();
            }
            thread.join(2000L);
            thread2.join(2000L);
            StringBuilder stringBuilder2 = stringBuilder;
            synchronized (stringBuilder2) {
                return new EmbeddedResult(bl ? process.exitValue() : -1, !bl, stringBuilder.toString());
            }
        }
        catch (Exception exception) {
            return new EmbeddedResult(-1, false, "[erro: " + exception.getClass().getSimpleName() + " " + String.valueOf(exception.getMessage()) + "]\n");
        }
    }

    private static String[] prepend(String string, String[] stringArray) {
        String[] stringArray2 = new String[stringArray.length + 1];
        stringArray2[0] = string;
        System.arraycopy(stringArray, 0, stringArray2, 1, stringArray.length);
        return stringArray2;
    }

    private JSONObject postJson(String string, JSONObject jSONObject, String string2) throws Exception {
        HttpURLConnection httpURLConnection = (HttpURLConnection)new URL(PHOTOHUB_BASE + string).openConnection();
        httpURLConnection.setRequestMethod("POST");
        httpURLConnection.setConnectTimeout(5000);
        httpURLConnection.setReadTimeout(130000);
        httpURLConnection.setRequestProperty("Content-Type", "application/json");
        httpURLConnection.setRequestProperty("X-PH", "1");
        if (string2 != null) {
            httpURLConnection.setRequestProperty("Authorization", string2);
        }
        httpURLConnection.setDoOutput(true);
        try (OutputStream outputStream = httpURLConnection.getOutputStream();){
            outputStream.write(jSONObject.toString().getBytes(StandardCharsets.UTF_8));
        }
        int n = httpURLConnection.getResponseCode();
        InputStream inputStream = n >= 200 && n < 300 ? httpURLConnection.getInputStream() : httpURLConnection.getErrorStream();
        StringBuilder stringBuilder = new StringBuilder();
        if (inputStream != null) {
            try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));){
                String string3;
                while ((string3 = bufferedReader.readLine()) != null) {
                    stringBuilder.append(string3);
                }
            }
        }
        if (n < 200 || n >= 300) {
            throw new Exception("HTTP " + n + " " + String.valueOf(stringBuilder));
        }
        return new JSONObject(stringBuilder.toString());
    }

    public void onBackPressed() {
        if (this.capturing && this.webView != null && this.webView.canGoBack()) {
            this.webView.goBack();
            return;
        }
        if (this.capturing) {
            this.stopCapture();
            this.showHome("Login cancelado.");
            return;
        }
        super.onBackPressed();
    }

    protected void onDestroy() {
        this.handler.removeCallbacks(this.statusDismissRunnable);
        this.stopCapture();
        if (this.webView != null) {
            this.webView.destroy();
        }
        super.onDestroy();
    }

    private /* synthetic */ void lambdaRefreshPanel40(String string, String string2, HubDb hubDb, String string3, View view) {
        TextInputEditText textInputEditText = new TextInputEditText((Context)this);
        textInputEditText.setHint((CharSequence)"Ex.: Celular da m\u00e3e");
        textInputEditText.setText((CharSequence)(string != null ? string : ""));
        textInputEditText.setSingleLine(true);
        LinearLayout linearLayout = new LinearLayout((Context)this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(this.dp(20), this.dp(8), this.dp(20), this.dp(8));
        this.addFieldWithHelp(linearLayout, (EditText)textInputEditText, "Apelido do dispositivo", HELP_APELIDO);
        new MaterialAlertDialogBuilder((Context)this).setTitle((CharSequence)"Apelido do dispositivo").setMessage((CharSequence)("Nome fixo: " + string2 + "\nO apelido aparece ao lado dele.")).setView((View)linearLayout).setNegativeButton((CharSequence)"Cancelar", null).setPositiveButton((CharSequence)"Salvar", (arg_0, arg_1) -> this.lambdaRefreshPanel39((EditText)textInputEditText, hubDb, string3, arg_0, arg_1)).show();
    }

    private /* synthetic */ void lambdaRefreshPanel39(EditText editText, HubDb hubDb, String string, DialogInterface dialogInterface, int n) {
        String string2 = editText.getText().toString().trim();
        if (string2.length() > 60) {
            string2 = string2.substring(0, 60);
        }
        hubDb.setDeviceNickname(string, string2);
        this.refreshPanel();
    }

    private /* synthetic */ void lambdaShowPasteShareLink25(EditText editText, HubDb.Link link, DialogInterface dialogInterface, int n) {
        String string = editText.getText().toString();
        String string2 = AlbumEnsure.pasteShareUrlError(string);
        if (string2 != null) {
            this.statusView.setText((CharSequence)(string2 + "\n\nNada foi salvo."));
            return;
        }
        String string3 = string.trim();
        String string4 = HubDb.get((Context)this).updateShareUrl(link.id, string3);
        this.statusView.setText((CharSequence)(string4 != null ? "Link p\u00fablico do \u00e1lbum salvo. O bot\u00e3o \"Ver \u00e1lbum no Google Fotos\" j\u00e1 aparece no convite." + (String)(string4.isEmpty() ? "" : "\n\n" + string4) : "Esse link n\u00e3o existe mais; nada foi salvo."));
        this.refreshPanel();
    }

    private class MmBridge {
        private MmBridge() {
        }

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
            String string = Settings.Secure.getString((ContentResolver)MainActivity.this.getContentResolver(), (String)"android_id");
            return string == null ? "" : string;
        }

        @JavascriptInterface
        public int getBuildVersionSdk() {
            return Build.VERSION.SDK_INT;
        }

        @JavascriptInterface
        public void getDroidGuardResult(String string) {
            MainActivity.this.handler.post(() -> MainActivity.this.webView.evaluateJavascript("try{window.setDgResult('')}catch(e){}", null));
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
            return 0;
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
        public void setBackButtonEnabled(boolean bl) {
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
            MainActivity.this.handler.post(() -> {
                MainActivity.this.stopCapture();
                MainActivity.this.showHome("Login cancelado.");
            });
        }

        @JavascriptInterface
        public void startAfw() {
        }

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

    private static final class BackupItem {
        Uri uri;
        String name;
        long size = -1L;
        String state = "aguardando";
        String note = "";
        int percent;
        File tempCopy;
        String mediaKey = "";

        private BackupItem() {
        }
    }

    private static class EmbeddedResult {
        final int exitCode;
        final boolean timedOut;
        final String output;

        EmbeddedResult(int n, boolean bl, String string) {
            this.exitCode = n;
            this.timedOut = bl;
            this.output = string;
        }
    }
}
