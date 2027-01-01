package com.dutragusta.photohublogin;

import android.content.Context;
import android.os.StatFs;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;

/**
 * Portal de convidados em Java puro (ServerSocket), replicando a API do
 * server.mjs: GET /,/app.js,/style.css (assets) e POST /info,/start,/part,
 * /status,/cancel com X-PH/X-Link/X-Id/X-Offset. Escuta em 0.0.0.0:8787 (rede local
 * e túnel). Não há porta administrativa: o painel é a UI nativa do app.
 */
final class PortalServer {

    static final int PORT = 8787;
    /** Última porta tentada no fallback (8787..8797). */
    static final int PORT_MAX = 8797;

    // Estado real do socket, lido pela UI e pelo túnel. Nunca inferir
    // "ligado" da preferência: se o bind falhar (ex.: Termux ocupando a
    // 8787), activePort fica 0 e bindError guarda o motivo.
    private static volatile int activePort = 0;
    private static volatile String bindError = "";

    static boolean isPortalRunning() {
        return activePort > 0;
    }

    /** Porta real do portal; antes de abrir, a preferida (8787). */
    static int port() {
        int p = activePort;
        return p > 0 ? p : PORT;
    }

    static boolean usingFallbackPort() {
        int p = activePort;
        return p > 0 && p != PORT;
    }

    static String bindError() {
        return bindError;
    }

    private static final Set<String> MEDIA = new HashSet<>(Arrays.asList(
            ("avif bmp gif heic heif ico jpg jpeg png tif tiff webp dng cr2 cr3 nef arw "
                    + "orf raf rw2 pef sr2 3gp 3g2 asf avi divx m2t m2ts m4v mkv mmv mod "
                    + "mov mp4 mpg mpeg mts tod wmv ts webm").split(" ")));

    /** Extensões aceitas no portal (mesma lista do server.mjs). */
    static boolean isSupportedMedia(String name) {
        return MEDIA.contains(HubEngine.extOf(name == null ? "" : name));
    }

    private final Context context;
    private final HubEngine engine;
    private final HubDb db;
    private final Semaphore slots = new Semaphore(16);
    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    PortalServer(Context context) {
        this.context = context.getApplicationContext();
        this.engine = HubEngine.get(context);
        this.db = HubDb.get(context);
    }

    synchronized void start() throws Exception {
        if (running) return;
        Exception last = null;
        for (int p = PORT; p <= PORT_MAX; p++) {
            try {
                serverSocket = new ServerSocket(p);
                activePort = p;
                bindError = "";
                running = true;
                acceptThread = new Thread(this::acceptLoop, "photohub-portal");
                acceptThread.setDaemon(true);
                acceptThread.start();
                return;
            } catch (Exception e) {
                // Porta ocupada (ex.: servidor do Termux na 8787): tenta a
                // próxima. Qualquer outro erro também tenta, e o último
                // fica registrado para a UI mostrar.
                last = e;
                serverSocket = null;
            }
        }
        activePort = 0;
        bindError = "Não consegui abrir o portal nas portas " + PORT + "–"
                + PORT_MAX + (last != null
                        ? ": " + last.getClass().getSimpleName() + " "
                                + last.getMessage()
                        : "")
                + ". Feche o que estiver usando essas portas (ex.: servidor "
                + "do Termux) e ligue de novo.";
        throw last != null ? last : new IllegalStateException(bindError);
    }

    synchronized void stop() {
        running = false;
        activePort = 0;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {
        }
        serverSocket = null;
    }

    boolean isRunning() {
        return running;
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
                }, "photohub-conexao");
                thread.setDaemon(true);
                thread.start();
            } catch (Exception e) {
                if (!running) return;
            }
        }
    }

    private static final class ApiError extends Exception {
        final int status;

        ApiError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private static void check(boolean ok, int status, String message) throws ApiError {
        if (!ok) throw new ApiError(status, message);
    }

    private void handle(Socket socket) throws Exception {
        socket.setSoTimeout(90000);
        InputStream in = new BufferedInputStream(socket.getInputStream());
        OutputStream out = socket.getOutputStream();
        try {
            String requestLine = readLine(in);
            if (requestLine == null) return;
            String[] parts = requestLine.split(" ");
            check(parts.length >= 2, 400, "Dados inválidos");
            String method = parts[0];
            String path = parts[1];
            Map<String, String> headers = new HashMap<>();
            String line;
            int headerBytes = 0;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                headerBytes += line.length();
                check(headerBytes <= 16384, 413, "Dados inválidos");
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.put(line.substring(0, colon).trim().toLowerCase(Locale.US),
                            line.substring(colon + 1).trim());
                }
            }
            if ("GET".equals(method)) {
                serveAsset(path, out);
                return;
            }
            check("POST".equals(method) && "1".equals(headers.get("x-ph")), 403,
                    "Dados inválidos");
            long len;
            try {
                len = Long.parseLong(headers.getOrDefault("content-length", "-1"));
            } catch (NumberFormatException e) {
                len = -1;
            }
            check(len >= 0 && len <= ("/part".equals(path) ? HubEngine.CHUNK : 8192),
                    413, "Dados inválidos");
            HubDb.Link link = db.validLink(headers.get("x-link"));
            check(link != null, 403, "Link inválido, expirado ou revogado");
            byte[] raw = readExact(in, (int) len);
            check(raw.length == len, 400, "Dados inválidos");

            if ("/info".equals(path)) {
                JSONObject body = parseJson(raw);
                JSONObject response = new JSONObject();
                response.put("title", link.title);
                response.put("album", link.album);
                // Link antigo com álbum sem key: abrir o convite também
                // dispara a criação (com backoff, sem bloquear a página).
                engine.ensureAlbumAsync(link.album, false);
                // Só link PÚBLICO vai para o convidado: a URL privada
                // /album/<key> dá 404 sem login e nunca sai daqui.
                // Sem link público, "" e a página mostra texto
                // discreto (estado unshared), sem botão quebrado.
                response.put("shareUrl", engine.albumShareUrl(link));
                response.put("albumShareUrl", engine.albumShareUrl(link));
                response.put("albumState", engine.albumState(link));
                response.put("chunk", HubEngine.CHUNK);
                sendJson(out, 200, response);
                return;
            }
            if ("/check".equals(path)) {
                // Duplicada detectada na hora: hash antes dos bytes. Só
                // marca salva com prova real anterior (confirmado com
                // mediakey ou remote-duplicate); sem prova, fluxo normal.
                JSONObject body = parseJson(raw);
                String name = body.optString("name", null);
                long size = body.optLong("size", -1);
                String hash = body.optString("hash", "");
                String ext = HubEngine.extOf(name == null ? "" : name);
                check(name != null && name.length() <= 240
                                && MEDIA.contains(ext) && size >= 12
                                && size <= 4 * HubEngine.GIB
                                && hash.matches("[0-9a-f]{64}"),
                        400, "Formato ou tamanho inválido");
                HubDb.Job proof = db.proofJob(hash, size);
                JSONObject response = new JSONObject();
                if (proof == null) {
                    response.put("duplicate", false);
                } else {
                    String deviceId = body.optString("deviceId", "");
                    if (!deviceId.matches("[A-Za-z0-9_-]{8,80}")) {
                        deviceId = null;
                    }
                    String deviceName = deviceId == null
                            ? "Dispositivo desconhecido"
                            : body.optString("deviceName", "")
                                    .replaceAll("[\\u0000-\\u001f]", " ")
                                    .trim();
                    if (deviceName.isEmpty()) {
                        deviceName = "Dispositivo desconhecido";
                    }
                    if (deviceName.length() > 80) {
                        deviceName = deviceName.substring(0, 80);
                    }
                    if (deviceId != null) db.upsertDevice(deviceId, deviceName);
                    String id = db.token() + "." + ext;
                    db.insertDuplicateJob(id, link.id, name, size, proof.id,
                            deviceId, deviceName);
                    response.put("duplicate", true);
                    response.put("id", id);
                    response.put("state", "duplicado");
                    response.put("album", link.album);
                    response.put("shareUrl", engine.albumShareUrl(link));
                    response.put("albumShareUrl", engine.albumShareUrl(link));
                    response.put("albumState", engine.albumState(link));
                }
                sendJson(out, 200, response);
                return;
            }
            if ("/start".equals(path)) {
                JSONObject body = parseJson(raw);
                String name = body.optString("name", null);
                long size = body.optLong("size", -1);
                String ext = HubEngine.extOf(name == null ? "" : name);
                check(name != null && name.length() <= 240 && MEDIA.contains(ext)
                                && size >= 12 && size <= 4 * HubEngine.GIB,
                        400, "Formato ou tamanho inválido");
                long[] usage = db.linkUsage(link.id);
                long free = new StatFs(engine.root().getAbsolutePath()).getAvailableBytes();
                check(usage[0] < 3000 && usage[1] + size <= link.cap
                                && free - db.reservedBytes() - size > 512L * 1024 * 1024,
                        507, "Limite do convite ou espaço insuficiente");
                String deviceId = body.optString("deviceId", "");
                if (!deviceId.matches("[A-Za-z0-9_-]{8,80}")) deviceId = null;
                String deviceName = deviceId == null ? "Dispositivo desconhecido"
                        : body.optString("deviceName", "")
                                .replaceAll("[\\u0000-\\u001f]", " ").trim();
                if (deviceName.isEmpty()) deviceName = "Dispositivo desconhecido";
                if (deviceName.length() > 80) deviceName = deviceName.substring(0, 80);
                if (deviceId != null) db.upsertDevice(deviceId, deviceName);
                String id = db.token() + "." + ext;
                db.insertJob(id, link.id, name, size, deviceId, deviceName);
                HubNotifier.uploadStarted(context, link.id, link.title,
                        deviceName);
                JSONObject response = new JSONObject();
                response.put("id", id);
                response.put("off", 0);
                sendJson(out, 200, response);
                return;
            }
            check("/part".equals(path) || "/status".equals(path)
                    || "/cancel".equals(path), 404, "Dados inválidos");
            HubDb.Job job = db.getJob(headers.get("x-id"));
            check(job != null && job.link.equals(link.id), 404, "Envio inexistente");
            if ("/cancel".equals(path)) {
                parseJson(raw);
                String result = engine.cancelJob(job.id);
                check(!"conflito".equals(result), 409,
                        "Não dá mais para cancelar: o arquivo já está sendo "
                                + "salvo no Google Fotos.");
                JSONObject response = new JSONObject();
                response.put("cancelled", true);
                response.put("state", "cancelado");
                sendJson(out, 200, response);
                return;
            }
            if ("/part".equals(path)) {
                // Reserva o job durante a escrita: a limpeza do painel nunca
                // apaga arquivo de chunk sendo gravado.
                check(engine.tryClaim(job.id), 409, "Parte fora de ordem");
                String claimedId = job.id;
                try {
                job = db.getJob(claimedId);
                check(job != null && job.link.equals(link.id), 404, "Envio inexistente");
                long offset;
                try {
                    offset = Long.parseLong(headers.getOrDefault("x-offset", "-1"));
                } catch (NumberFormatException e) {
                    offset = -1;
                }
                HubDb.Link freshLink = db.getLink(link.id);
                check(freshLink != null && freshLink.active == 1
                        && freshLink.expires > HubDb.now(), 403,
                        "Link inválido, expirado ou revogado");
                check("recebendo".equals(job.state)
                                && offset == job.off
                                && len == Math.min(HubEngine.CHUNK, job.size - job.off)
                                && len > 0,
                        409, "Parte fora de ordem");
                if (job.off == 0 && !validMagic(raw, HubEngine.extOf(job.id))) {
                    android.content.ContentValues values =
                            new android.content.ContentValues();
                    values.put("state", "expirado");
                    db.updateJob(job.id, values);
                    throw new ApiError(415, "Conteúdo incompatível com a extensão");
                }
                File local = engine.file(job.id);
                try (RandomAccessFile file = new RandomAccessFile(local, "rw")) {
                    check(file.length() >= job.off, 409, "Parte fora de ordem");
                    file.setLength(job.off);
                    file.seek(job.off);
                    file.write(raw);
                    file.getFD().sync();
                }
                android.content.ContentValues values = new android.content.ContentValues();
                values.put("off", job.off + len);
                values.put("updated", HubDb.now());
                db.updateJob(job.id, values);
                } finally {
                    engine.release(claimedId);
                }
            } else {
                parseJson(raw);
            }
            HubDb.Job fresh = db.getJob(job.id);
            if (fresh != null && fresh.off == fresh.size
                    && "recebendo".equals(fresh.state)) {
                engine.finish(fresh.id);
            }
            HubDb.Job current = db.getJob(job.id);
            JSONObject response = new JSONObject();
            response.put("off", current.off);
            response.put("size", current.size);
            response.put("expired", "expirado".equals(current.state));
            response.put("state", current.state);
            response.put("name", current.name);
            response.put("note", current.note);
            response.put("album", link.album);
            // Dinâmico: assim que o dono cola o link público, o
            // portal mostra o botão sem recarregar. URL privada
            // nunca é exposta ao convidado.
            HubDb.Link freshLink2 = db.getLink(link.id);
            HubDb.Link shareLink = freshLink2 != null ? freshLink2 : link;
            response.put("shareUrl", engine.albumShareUrl(shareLink));
            response.put("albumShareUrl", engine.albumShareUrl(shareLink));
            response.put("albumState", engine.albumState(shareLink));
            sendJson(out, 200, response);
        } catch (ApiError e) {
            JSONObject response = new JSONObject();
            response.put("error", e.getMessage());
            sendJson(out, e.status, response);
        } catch (Exception e) {
            try {
                JSONObject response = new JSONObject();
                response.put("error", "Falha ao processar solicitação");
                sendJson(out, 500, response);
            } catch (Exception ignored) {
            }
        }
    }

    private JSONObject parseJson(byte[] raw) throws ApiError {
        if (raw.length == 0) return new JSONObject();
        try {
            return new JSONObject(new String(raw, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new ApiError(400, "Dados inválidos");
        }
    }

    private void serveAsset(String path, OutputStream out) throws Exception {
        String asset;
        String type;
        if ("/".equals(path)) {
            asset = "portal/index.html";
            type = "text/html";
        } else if ("/app.js".equals(path)) {
            asset = "portal/app.js";
            type = "text/javascript";
        } else if ("/style.css".equals(path)) {
            asset = "portal/style.css";
            type = "text/css";
        } else {
            throw new ApiError(404, "Dados inválidos");
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = context.getAssets().open(asset)) {
            byte[] chunk = new byte[8192];
            int read;
            while ((read = in.read(chunk)) != -1) buffer.write(chunk, 0, read);
        }
        send(out, 200, type, buffer.toByteArray());
    }

    private void sendJson(OutputStream out, int status, JSONObject body) throws Exception {
        send(out, status, "application/json",
                body.toString().getBytes(StandardCharsets.UTF_8));
    }

    private void send(OutputStream out, int status, String type, byte[] body)
            throws Exception {
        String reason = status == 200 ? "OK" : status == 400 ? "Bad Request"
                : status == 403 ? "Forbidden" : status == 404 ? "Not Found"
                : status == 409 ? "Conflict" : status == 413 ? "Payload Too Large"
                : status == 415 ? "Unsupported Media Type"
                : status == 507 ? "Insufficient Storage" : "Error";
        String headers = "HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: " + type + "; charset=utf-8\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Referrer-Policy: no-referrer\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "Content-Security-Policy: default-src 'self'; img-src 'self' data: blob:; media-src 'self' blob:; object-src 'none'; "
                + "frame-ancestors 'none'; base-uri 'none'; form-action 'self'\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(body);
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
            if (buffer.size() > 8192) throw new ApiError(413, "Dados inválidos");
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
        return offset == len ? raw : Arrays.copyOf(raw, offset);
    }

    // Validação por magic bytes, espelho do valid() do server.mjs.
    static boolean validMagic(byte[] buf, String ext) {
        String hex = hex(buf, Math.min(buf.length, 16));
        boolean ftyp = ascii(buf, 4, 8).equals("ftyp");
        boolean tiff = hex.startsWith("49492a00") || hex.startsWith("4d4d002a")
                || hex.startsWith("49495500") || hex.startsWith("4d4d0055");
        switch (ext) {
            case "jpg":
            case "jpeg":
                return hex.startsWith("ffd8ff");
            case "png":
                return hex.startsWith("89504e470d0a1a0a");
            case "gif": {
                String head = ascii(buf, 0, 6);
                return head.equals("GIF87a") || head.equals("GIF89a");
            }
            case "webp":
                return ascii(buf, 0, 4).equals("RIFF") && ascii(buf, 8, 12).equals("WEBP");
            case "bmp":
                return ascii(buf, 0, 2).equals("BM");
            case "ico":
                return hex.startsWith("00000100");
            case "tif":
            case "tiff":
            case "dng":
            case "cr2":
            case "nef":
            case "arw":
            case "orf":
            case "rw2":
            case "pef":
            case "sr2":
                return tiff;
            case "raf":
                return ascii(buf, 0, 8).equals("FUJIFILM");
            case "cr3":
                return ftyp && ascii(buf, 8, 11).equals("crx");
            case "avif": {
                String brand = ascii(buf, 8, 12);
                return ftyp && (brand.equals("avif") || brand.equals("avis"));
            }
            case "heic":
            case "heif":
            case "mp4":
            case "mov":
            case "m4v":
            case "3gp":
            case "3g2":
                return ftyp;
            case "mkv":
            case "webm":
                return hex.startsWith("1a45dfa3");
            case "avi":
                return ascii(buf, 0, 4).equals("RIFF") && ascii(buf, 8, 12).equals("AVI ");
            case "divx":
                return ascii(buf, 0, 4).equals("RIFF");
            case "mpg":
            case "mpeg":
            case "mod":
                return hex.startsWith("000001ba") || hex.startsWith("000001b3");
            case "wmv":
            case "asf":
                return hex.startsWith("3026b2758e66cf11a6d900aa0062ce6c");
            case "ts":
            case "mts":
            case "m2t":
            case "m2ts":
            case "tod":
                return buf.length > 0 && buf[0] == 0x47
                        && (buf.length < 189 || buf[188] == 0x47 || buf[192] == 0x47);
            default:
                return !(ascii(buf, 0, 2).equals("MZ") || hex.startsWith("7f454c46")
                        || ascii(buf, 0, 2).equals("#!") || ascii(buf, 0, 5).equals("<?php")
                        || ascii(buf, 0, 1).equals("<"));
        }
    }

    private static String ascii(byte[] buf, int from, int to) {
        if (buf.length < to) return "";
        return new String(buf, from, to - from, StandardCharsets.US_ASCII);
    }

    private static String hex(byte[] buf, int length) {
        StringBuilder out = new StringBuilder(length * 2);
        for (int i = 0; i < length; i++) out.append(String.format("%02x", buf[i]));
        return out.toString();
    }
}
