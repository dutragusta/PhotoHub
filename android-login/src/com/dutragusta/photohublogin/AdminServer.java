package com.dutragusta.photohublogin;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.StatFs;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Listener de administração (Fase 1 do PhotoHub iOS): porta própria
 * (8798, fallback até 8808 — acima da faixa do portal 8787–8797),
 * separado do portal de convidados. Quem roteia/autentica é o
 * AdminCore (Java puro, testável); aqui ficam socket, token de
 * pareamento, auditoria e a ponte para HubDb/HubEngine/TunnelManager/
 * HubService.
 *
 * Token: 256 bits em hex, guardado cifrado com chave do Android
 * KeyStore (AES-GCM) em SharedPreferences privadas. Sem token gerado
 * (nunca pareou ou despareou), toda chamada recebe 401.
 *
 * Transporte é HTTP na rede local: o token viaja em claro no Wi-Fi de
 * casa. É o mesmo nível de exposição do portal local; pareamento por
 * QR + token forte + rate limit são a proteção desta fase. HTTPS com
 * certificado próprio fica como melhoria futura registrada.
 */
final class AdminServer {

    static final int PORT = 8798;
    static final int PORT_MAX = 8808;

    private static final String PREFS = "photohub_admin";
    private static final String PREF_TOKEN_ENC = "token_enc";
    private static final String KEY_ALIAS = "photohub_admin_token";
    private static final int MAX_BODY = 16384;

    private static volatile int activePort = 0;
    private static volatile String bindError = "";
    private static AdminServer instance;

    private final Context context;
    private final HubDb db;
    private final HubEngine engine;
    private final AdminCore core;
    private final Semaphore slots = new Semaphore(8);
    private volatile boolean running;
    private ServerSocket serverSocket;

    // Conta Google em cache: activeAccount() executa o gotohp e pode
    // demorar; status não pode travar esperando processo.
    private volatile String cachedAccount = "";
    private volatile long cachedAccountAtMs = 0;
    private volatile boolean accountRefreshing;

    // Religamento automático do túnel (POST tunnel off + minutos).
    private Thread tunnelRestartThread;
    private volatile long tunnelRestartAtMs = 0;

    private AdminServer(Context context) {
        this.context = context.getApplicationContext();
        this.db = HubDb.get(context);
        this.engine = HubEngine.get(context);
        this.core = new AdminCore(new BackendImpl());
    }

    // ---------- ciclo de vida ----------

    static synchronized void ensureStarted(Context context) {
        if (instance == null) instance = new AdminServer(context);
        instance.start();
    }

    static synchronized void stop() {
        if (instance != null) instance.stopInternal();
    }

    static boolean isRunning() {
        return activePort > 0;
    }

    /** Porta real do admin; antes de abrir, a preferida (8798). */
    static int port() {
        int p = activePort;
        return p > 0 ? p : PORT;
    }

    static String bindError() {
        return bindError;
    }

    private synchronized void start() {
        if (running) return;
        Exception last = null;
        for (int p = PORT; p <= PORT_MAX; p++) {
            try {
                serverSocket = new ServerSocket(p);
                activePort = p;
                bindError = "";
                running = true;
                Thread accept = new Thread(this::acceptLoop, "photohub-admin");
                accept.setDaemon(true);
                accept.start();
                return;
            } catch (Exception e) {
                last = e;
                serverSocket = null;
            }
        }
        activePort = 0;
        bindError = "Não consegui abrir o controle pelo iPhone nas portas "
                + PORT + "–" + PORT_MAX
                + (last != null ? ": " + last.getMessage() : "") + ".";
    }

    private synchronized void stopInternal() {
        running = false;
        activePort = 0;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {
        }
        serverSocket = null;
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                if (!slots.tryAcquire()) {
                    socket.close();
                    continue;
                }
                Thread thread = new Thread(() -> {
                    try {
                        handle(socket);
                    } catch (Exception ignored) {
                    } finally {
                        slots.release();
                        try {
                            socket.close();
                        } catch (Exception ignored) {
                        }
                    }
                }, "photohub-admin-conexao");
                thread.setDaemon(true);
                thread.start();
            } catch (Exception e) {
                if (!running) return;
            }
        }
    }

    private void handle(Socket socket) throws Exception {
        socket.setSoTimeout(30000);
        String ip = socket.getInetAddress() == null
                ? "?" : socket.getInetAddress().getHostAddress();
        InputStream in = new BufferedInputStream(socket.getInputStream());
        OutputStream out = socket.getOutputStream();
        String requestLine = readLine(in);
        if (requestLine == null) return;
        String[] parts = requestLine.split(" ");
        if (parts.length < 2) {
            send(out, 400, AdminJson.obj("error", "Dados inválidos"));
            return;
        }
        String method = parts[0];
        String path = parts[1];
        int query = path.indexOf('?');
        if (query >= 0) path = path.substring(0, query);
        String authorization = null;
        long contentLength = 0;
        int headerBytes = 0;
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            headerBytes += line.length();
            if (headerBytes > 16384) {
                send(out, 413, AdminJson.obj("error", "Dados inválidos"));
                return;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) continue;
            String name = line.substring(0, colon).trim().toLowerCase(Locale.US);
            String value = line.substring(colon + 1).trim();
            if ("authorization".equals(name)) authorization = value;
            if ("content-length".equals(name)) {
                try {
                    contentLength = Long.parseLong(value);
                } catch (NumberFormatException ignored) {
                    contentLength = -1;
                }
            }
        }
        if (contentLength < 0 || contentLength > MAX_BODY) {
            send(out, 413, AdminJson.obj("error", "Dados inválidos"));
            return;
        }
        byte[] raw = readExact(in, (int) contentLength);
        String body = new String(raw, StandardCharsets.UTF_8);
        AdminCore.Response response =
                core.handle(method, path, authorization, body, ip);
        send(out, response.status, response.body);
    }

    private void send(OutputStream out, int status,
                      Map<String, Object> body) throws Exception {
        byte[] bytes = AdminJson.stringify(body)
                .getBytes(StandardCharsets.UTF_8);
        String reason = status == 200 ? "OK" : status == 201 ? "Created"
                : status == 400 ? "Bad Request"
                : status == 401 ? "Unauthorized"
                : status == 404 ? "Not Found"
                : status == 405 ? "Method Not Allowed"
                : status == 413 ? "Payload Too Large"
                : status == 429 ? "Too Many Requests" : "Error";
        String headers = "HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(bytes);
        out.flush();
    }

    private String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        boolean any = false;
        while ((b = in.read()) != -1) {
            any = true;
            if (b == '\n') break;
            if (b != '\r') buffer.write(b);
            if (buffer.size() > 8192) return "";
        }
        if (!any && buffer.size() == 0) return null;
        return buffer.toString(StandardCharsets.UTF_8.name());
    }

    private byte[] readExact(InputStream in, int len) throws Exception {
        byte[] raw = new byte[len];
        int offset = 0;
        while (offset < len) {
            int read = in.read(raw, offset, len - offset);
            if (read == -1) break;
            offset += read;
        }
        return offset == len ? raw : java.util.Arrays.copyOf(raw, offset);
    }

    // ---------- token de pareamento ----------

    private SharedPreferences prefs() {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Token atual decifrado, ou "" se nunca pareou/despareou. */
    String currentToken() {
        String stored = prefs().getString(PREF_TOKEN_ENC, "");
        if (stored == null || stored.isEmpty()) return "";
        try {
            return decrypt(stored);
        } catch (Exception e) {
            return "";
        }
    }

    static boolean isPaired(Context context) {
        String stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(PREF_TOKEN_ENC, "");
        return stored != null && !stored.isEmpty();
    }

    /**
     * Gera (ou regenera) o token de pareamento e devolve o payload do
     * QR. Regenerar invalida o token anterior na hora — é o "desparear"
     * do iPhone antigo até ele escanear o QR novo.
     */
    static String rotateTokenAndPairingPayload(Context context)
            throws Exception {
        ensureStarted(context);
        String token = AdminCore.newToken();
        SharedPreferences.Editor editor = context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        editor.putString(PREF_TOKEN_ENC, encrypt(token));
        editor.apply();
        return pairingPayload(context, token);
    }

    /** Payload JSON versionado do QR de pareamento (ver ADMIN-API.md). */
    static String pairingPayload(Context context, String token) {
        return AdminJson.stringify(AdminJson.obj(
                "v", 1L,
                "type", "photohub-admin",
                "name", Build.MODEL == null ? "PhotoHub" : Build.MODEL,
                "host", localIp(),
                "port", (long) port(),
                "token", token));
    }

    /** Despareia de verdade: sem token, toda chamada admin recebe 401. */
    static void unpair(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(PREF_TOKEN_ENC).apply();
    }

    private static SecretKey keyStoreKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null))
                    .getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }

    /** Formato guardado: base64(iv):base64(cifrado). */
    private static String encrypt(String plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, keyStoreKey());
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(
                plain.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    private static String decrypt(String stored) throws Exception {
        String[] parts = stored.split(":", 2);
        if (parts.length != 2) throw new IllegalStateException("formato");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, keyStoreKey(),
                new GCMParameterSpec(128,
                        Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(
                Base64.decode(parts[1], Base64.NO_WRAP)),
                StandardCharsets.UTF_8);
    }

    // ---------- utilidades compartilhadas com a UI ----------

    /** IPv4 da rede local (Wi-Fi), ou "" se não houver. */
    static String localIp() {
        java.util.List<String> candidates = new java.util.ArrayList<>();
        try {
            for (NetworkInterface iface :
                    Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!iface.isUp() || iface.isLoopback()) continue;
                for (java.net.InetAddress address :
                        Collections.list(iface.getInetAddresses())) {
                    if (address instanceof Inet4Address
                            && !address.isLoopbackAddress()) {
                        candidates.add(address.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        // Sem isto, o 100.x do Tailscale pode vir primeiro e o
        // convite/QR sai com IP que não abre no Wi-Fi de casa.
        return AdminCore.pickLocalIp(candidates);
    }

    /** Base dos links de convite: túnel público ou rede local. */
    String inviteBaseUrl() {
        String tunnel = TunnelManager.publicUrl();
        if (!tunnel.isEmpty()) return tunnel;
        String ip = localIp();
        return "http://" + (ip.isEmpty() ? "127.0.0.1" : ip) + ":"
                + PortalServer.port();
    }

    // ---------- auditoria ----------

    /**
     * Log local simples em photohub/admin-audit.log: quando, ação, IP,
     * resultado. Nunca o token. Rotaciona ao passar de ~256 KiB
     * (guarda um .old).
     */
    synchronized void audit(String action, String ip, String result) {
        try {
            File file = new File(HubEngine.rootDir(context),
                    "admin-audit.log");
            if (file.exists() && file.length() > 256 * 1024) {
                File old = new File(file.getParentFile(), "admin-audit.log.old");
                if (old.exists()) old.delete();
                file.renameTo(old);
            }
            String stamp = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",
                    Locale.US).format(new Date());
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write(stamp + " " + action + " ip=" + ip
                        + " " + result + "\n");
            }
        } catch (Exception ignored) {
            // Auditoria nunca pode derrubar a API.
        }
    }

    // ---------- backend (ponte para o app real) ----------

    private String accountCached() {
        long age = System.currentTimeMillis() - cachedAccountAtMs;
        if (age > 5 * 60 * 1000 && !accountRefreshing) {
            accountRefreshing = true;
            Thread thread = new Thread(() -> {
                try {
                    cachedAccount = engine.activeAccount();
                    cachedAccountAtMs = System.currentTimeMillis();
                } catch (Exception ignored) {
                } finally {
                    accountRefreshing = false;
                }
            }, "photohub-admin-conta");
            thread.setDaemon(true);
            thread.start();
        }
        return cachedAccount;
    }

    private Map<String, Object> statusMap() {
        Map<String, Object> queue = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : db.jobCountsByState().entrySet()) {
            queue.put(entry.getKey(), entry.getValue());
        }
        long free = -1;
        try {
            free = new StatFs(engine.root().getAbsolutePath())
                    .getAvailableBytes();
        } catch (Exception ignored) {
        }
        String account = accountCached();
        return AdminJson.obj(
                "serverOn", PortalServer.isPortalRunning(),
                "serverPreferenceOn", HubService.preferenceOn(context),
                "portalPort", (long) PortalServer.port(),
                "portalError", HubService.portalError(),
                "adminPort", (long) port(),
                "tunnelOn", TunnelManager.isRunning(),
                "tunnelReady", TunnelManager.isReady(),
                "tunnelStarting", TunnelManager.isStarting(),
                "tunnelReconnecting", TunnelManager.isReconnecting(),
                "publicUrl", TunnelManager.publicUrl(),
                "tunnelError", TunnelManager.lastError(),
                "tunnelRestartAt", tunnelRestartAtMs == 0
                        ? null : tunnelRestartAtMs / 1000,
                "account", account,
                "accountConnected", !account.isEmpty(),
                "freeBytes", free,
                "queue", queue,
                "inviteBaseUrl", inviteBaseUrl());
    }

    private Map<String, Object> linkMap(HubDb.Link link) {
        long[] usage = db.linkUsage(link.id);
        long[] history = db.linkHistory(link.id);
        boolean expired = link.expires <= HubDb.now();
        return AdminJson.obj(
                "id", link.id,
                "title", link.title,
                "album", link.album,
                "shareUrl", link.shareUrl,
                // effectiveShareUrl/albumShareUrl: somente link
                // PÚBLICO (convidado/copiar). albumOwnerUrl: URL
                // privada p/ o dono abrir e compartilhar — nunca
                // mandar ao convidado (404 sem login).
                "effectiveShareUrl", engine.albumShareUrl(link),
                "albumShareUrl", engine.albumShareUrl(link),
                "albumOwnerUrl", engine.ownerAlbumUrl(link),
                "albumState", engine.albumState(link),
                "albumError", engine.albumError(link),
                "expires", link.expires,
                "capBytes", link.cap,
                "active", link.active == 1,
                "expired", expired,
                "url", inviteBaseUrl() + "/#" + link.id,
                "notice", link.notice == null ? "" : link.notice,
                "usedFiles", usage[0],
                "usedBytes", usage[1],
                "confirmedFiles", history[0],
                "devices", history[1],
                "savedBytes", history[2],
                "lastUploadAt", history[3] == 0 ? null : history[3],
                "pendingFiles", db.pendingCount(link.id));
    }

    /**
     * Validações idênticas às da UI de criação/edição de link
     * (MainActivity.createLink): título/álbum até 80, álbum != AUTO,
     * 1–365 dias, 1–100 GiB, shareUrl https válida ou vazia.
     * Defaults da UI: título "Envio de fotos", 7 dias, 5 GiB.
     */
    private static final class LinkInput {
        String title;
        String album;
        Integer days;
        int gb;
        String shareUrl;
    }

    private LinkInput parseLinkInput(Map<String, Object> body,
                                     HubDb.Link existing)
            throws AdminCore.AdminError {
        LinkInput input = new LinkInput();
        String title = AdminJson.str(body, "title");
        input.title = title != null ? title.trim()
                : existing != null ? existing.title : "Envio de fotos";
        if (input.title.isEmpty()) input.title = "Envio de fotos";
        String album = AdminJson.str(body, "album");
        input.album = album != null ? album.trim()
                : existing != null ? existing.album : "";
        String shareRaw = AdminJson.str(body, "shareUrl");
        input.shareUrl = HubDb.normalizeShareUrl(shareRaw != null ? shareRaw
                : existing != null ? existing.shareUrl : "");
        if (input.shareUrl == null) {
            throw new AdminCore.AdminError(400,
                    "shareUrl precisa ser um endereço https válido, sem "
                            + "espaços e com até 500 caracteres — ou vazio");
        }
        Long days = AdminJson.num(body, "days");
        input.days = days != null ? days.intValue()
                : existing != null ? null : 7;
        Long gb = AdminJson.num(body, "gb");
        input.gb = gb != null ? gb.intValue()
                : existing != null
                        ? (int) Math.max(1, existing.cap / HubEngine.GIB) : 5;
        if (input.title.length() > 80 || input.album.length() > 80
                || input.album.equalsIgnoreCase("AUTO")
                || (input.days != null
                        && (input.days < 1 || input.days > 365))
                || input.gb < 1 || input.gb > 100) {
            throw new AdminCore.AdminError(400,
                    "Confira o link: nome até 80 caracteres, álbum "
                            + "diferente de AUTO, 1–365 dias e 1–100 GiB");
        }
        return input;
    }

    private final class BackendImpl implements AdminCore.Backend {

        @Override
        public String currentToken() {
            return AdminServer.this.currentToken();
        }

        @Override
        public Map<String, Object> status() {
            return statusMap();
        }

        @Override
        public List<Object> listLinks() {
            List<HubDb.Link> all = db.listLinks();
            // Links antigos com álbum sem key ganham o álbum ao listar
            // (uma vez, com backoff — polling do iOS não martela).
            engine.ensureAlbumsForLinks(all);
            List<Object> links = new ArrayList<>();
            for (HubDb.Link link : all) links.add(linkMap(link));
            return links;
        }

        @Override
        public Map<String, Object> createLink(Map<String, Object> body)
                throws AdminCore.AdminError {
            LinkInput input = parseLinkInput(body, null);
            HubDb.Link link = db.createLink(input.title, input.album,
                    input.days, input.gb, input.shareUrl);
            // Cria o álbum já (assíncrono), sem esperar o primeiro
            // upload. O botão do convidado só nasce com o link
            // público colado (estado unshared até lá).
            engine.ensureAlbumAsync(link.album, true);
            return AdminJson.obj("link", linkMap(link));
        }

        @Override
        public Map<String, Object> patchLink(String id,
                                             Map<String, Object> body)
                throws AdminCore.AdminError {
            HubDb.Link existing = db.getLink(id);
            if (existing == null) return null;
            Boolean active = AdminJson.bool(body, "active");
            boolean hasFields = body.containsKey("title")
                    || body.containsKey("album")
                    || body.containsKey("shareUrl")
                    || body.containsKey("days")
                    || body.containsKey("gb");
            String notice = "";
            if (hasFields) {
                LinkInput input = parseLinkInput(body, existing);
                notice = db.updateLink(id, input.title, input.album,
                        input.days, input.gb, input.shareUrl);
                if (notice == null) return null;
            }
            if (active != null) {
                if (active) db.reactivateLink(id);
                else db.revokeLink(id);
            }
            HubDb.Link updated = db.getLink(id);
            if (updated == null) return null;
            // Edição que adiciona/troca o álbum também cria já.
            if (hasFields) engine.ensureAlbumAsync(updated.album, true);
            updated.notice = notice;
            return AdminJson.obj("link", linkMap(updated));
        }

        @Override
        public boolean deleteLink(String id) {
            if (db.getLink(id) == null) return false;
            db.deleteLink(id);
            return true;
        }

        @Override
        public List<Object> listJobs(int limit) {
            Map<String, String> nicknames = db.deviceNicknames();
            List<Object> jobs = new ArrayList<>();
            for (HubDb.Job job : db.listJobs(limit)) {
                String nickname = job.deviceId == null
                        ? "" : nicknames.getOrDefault(job.deviceId, "");
                jobs.add(AdminJson.obj(
                        "id", job.id,
                        "linkId", job.link,
                        "name", job.name,
                        "size", job.size,
                        "receivedBytes", job.off,
                        "state", job.state,
                        "note", job.note,
                        "tries", (long) job.tries,
                        "updated", job.updated,
                        "deviceId", job.deviceId,
                        "deviceName", job.deviceName,
                        "deviceNickname", nickname));
            }
            return jobs;
        }

        @Override
        public List<Object> listDevices() {
            List<Object> devices = new ArrayList<>();
            for (HubDb.Device device : db.listDevices()) {
                devices.add(AdminJson.obj(
                        "id", device.id,
                        "name", device.name,
                        "nickname", device.nickname,
                        "updated", device.updated));
            }
            return devices;
        }

        @Override
        public boolean patchDevice(String id, Map<String, Object> body)
                throws AdminCore.AdminError {
            if (!db.deviceExists(id)) return false;
            String nickname = AdminJson.str(body, "nickname");
            if (nickname == null) {
                throw new AdminCore.AdminError(400,
                        "Campo 'nickname' é obrigatório");
            }
            nickname = nickname.trim();
            if (nickname.length() > 80) {
                throw new AdminCore.AdminError(400,
                        "Apelido até 80 caracteres");
            }
            db.setDeviceNickname(id, nickname);
            return true;
        }

        @Override
        public Map<String, Object> setServer(boolean on) {
            HubService.setPortal(context, on);
            // O bind do portal é assíncrono (intent para o serviço);
            // devolve o estado desejado + status atual, o iPhone
            // confirma no próximo GET status.
            Map<String, Object> result = statusMap();
            result.put("serverPreferenceOn", on);
            return result;
        }

        @Override
        public Map<String, Object> setTunnel(boolean on,
                                             Long restartAfterMinutes)
                throws AdminCore.AdminError {
            cancelTunnelRestart();
            if (on) {
                if (!PortalServer.isPortalRunning()) {
                    HubService.setPortal(context, true);
                    // Espera curta o portal abrir para o túnel pegar a
                    // porta real (mesma lógica da UI, que espera 2s).
                    scheduleTunnelStart(2000);
                } else {
                    String error = TunnelManager.start(context);
                    if (error != null) {
                        throw new AdminCore.AdminError(409, error);
                    }
                }
            } else {
                TunnelManager.stop();
                if (restartAfterMinutes != null) {
                    scheduleTunnelRestart(restartAfterMinutes);
                }
            }
            return statusMap();
        }

        @Override
        public void audit(String action, String ip, String result) {
            AdminServer.this.audit(action, ip, result);
        }
    }

    private synchronized void cancelTunnelRestart() {
        tunnelRestartAtMs = 0;
        if (tunnelRestartThread != null) tunnelRestartThread.interrupt();
        tunnelRestartThread = null;
    }

    private synchronized void scheduleTunnelStart(long delayMs) {
        tunnelRestartAtMs = System.currentTimeMillis() + delayMs;
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                return;
            }
            synchronized (AdminServer.this) {
                tunnelRestartAtMs = 0;
                if (PortalServer.isPortalRunning()
                        && !TunnelManager.isRunning()
                        && !TunnelManager.isStarting()) {
                    TunnelManager.start(context);
                }
            }
        }, "photohub-admin-tunel");
        thread.setDaemon(true);
        tunnelRestartThread = thread;
        thread.start();
    }

    private synchronized void scheduleTunnelRestart(long minutes) {
        long delayMs = minutes * 60000L;
        tunnelRestartAtMs = System.currentTimeMillis() + delayMs;
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                return;
            }
            synchronized (AdminServer.this) {
                tunnelRestartAtMs = 0;
                if (!PortalServer.isPortalRunning()) {
                    HubService.setPortal(context, true);
                    scheduleTunnelStart(2000);
                } else if (!TunnelManager.isRunning()
                        && !TunnelManager.isStarting()) {
                    TunnelManager.start(context);
                }
            }
        }, "photohub-admin-tunel-religar");
        thread.setDaemon(true);
        tunnelRestartThread = thread;
        thread.start();
    }
}
