package com.dutragusta.photohublogin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Núcleo da API de administração (Fase 1 do PhotoHub iOS): roteamento,
 * autenticação por token, rate limit e validação — Java puro, sem
 * Android, para compilar e testar em JVM comum. Quem fala com o mundo
 * real (HubDb, HubEngine, TunnelManager, HubService) é o Backend,
 * implementado no AdminServer.
 *
 * Protocolo: /admin/v1/... com header "Authorization: Bearer <token>".
 * Token de 256 bits em hex (64 chars), gerado no pareamento. Toda rota
 * exige o token; sem token ou com token errado = 401 sempre, sem
 * detalhe. O link de convidado (portal) não tem nenhuma relação com
 * esta API.
 */
final class AdminCore {

    static final String BASE = "/admin/v1";

    // Rate limit por IP (janela fixa de 1 minuto):
    // - requisições no geral: 240/min (o app iOS consulta status em
    //   polling; 4/s é folga de sobra);
    // - falhas de autenticação: 10/min, depois disso 429 até a janela
    //   virar — força bruta no token fica inviável.
    static final int MAX_REQUESTS_PER_MINUTE = 240;
    static final int MAX_AUTH_FAILURES_PER_MINUTE = 10;
    private static final long WINDOW_MS = 60000L;

    /** Relógio injetável para teste. */
    interface Clock {
        long nowMs();
    }

    /**
     * Ponte para o app real. Métodos devolvem estruturas JSON-prontas
     * (Map/List/String/Number/Boolean/null, ver AdminJson). Erros de
     * validação de domínio viram AdminError com status HTTP.
     */
    interface Backend {
        /** Token atual de pareamento, ou null/"" se não pareado. */
        String currentToken();

        Map<String, Object> status() throws AdminError;

        List<Object> listLinks() throws AdminError;

        Map<String, Object> createLink(Map<String, Object> body)
                throws AdminError;

        /** patch parcial; null = link inexistente. */
        Map<String, Object> patchLink(String id, Map<String, Object> body)
                throws AdminError;

        /** false = link inexistente. */
        boolean deleteLink(String id) throws AdminError;

        List<Object> listJobs(int limit) throws AdminError;

        List<Object> listDevices() throws AdminError;

        /** false = dispositivo inexistente. */
        boolean patchDevice(String id, Map<String, Object> body)
                throws AdminError;

        Map<String, Object> setServer(boolean on) throws AdminError;

        /** restartAfterMinutes null = sem religamento automático. */
        Map<String, Object> setTunnel(boolean on, Long restartAfterMinutes)
                throws AdminError;

        /** Auditoria local: nunca recebe o token. */
        void audit(String action, String ip, String result);
    }

    static final class AdminError extends Exception {
        final int status;

        AdminError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    static final class Response {
        final int status;
        final Map<String, Object> body;

        Response(int status, Map<String, Object> body) {
            this.status = status;
            this.body = body;
        }
    }

    private final Backend backend;
    private final Clock clock;
    private final Map<String, Window> windows = new HashMap<>();

    private static final class Window {
        long startMs;
        int requests;
        int authFailures;
    }

    AdminCore(Backend backend) {
        this(backend, System::currentTimeMillis);
    }

    AdminCore(Backend backend, Clock clock) {
        this.backend = backend;
        this.clock = clock;
    }

    /** Token novo de pareamento: 256 bits aleatórios em hex minúsculo. */
    static String newToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        StringBuilder hex = new StringBuilder(64);
        for (byte b : bytes) hex.append(String.format("%02x", b));
        return hex.toString();
    }

    /**
     * Comparação em tempo constante (MessageDigest.isEqual não sai no
     * primeiro byte diferente). Token esperado vazio = não pareado:
     * ninguém autentica.
     */
    static boolean tokenMatches(String expected, String provided) {
        if (expected == null || expected.isEmpty() || provided == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Escolhe o IPv4 da rede local entre os das interfaces: prefere
     * faixa privada clássica (192.168/10/172.16-31) e evita
     * 100.64.0.0/10 (CGNAT — é o endereço do Tailscale, que fica
     * ligado no Moto e pode vir primeiro na enumeração; convite e
     * QR de pareamento com esse IP não abrem no Wi-Fi de casa).
     */
    static String pickLocalIp(List<String> candidates) {
        String best = "";
        int bestScore = -1;
        for (String ip : candidates) {
            if (ip == null || ip.isEmpty()) continue;
            int[] o = octets(ip);
            if (o == null) continue;
            int score;
            if (o[0] == 192 && o[1] == 168) score = 3;
            else if (o[0] == 10
                    || (o[0] == 172 && o[1] >= 16 && o[1] <= 31)) score = 2;
            else if (o[0] == 100 && o[1] >= 64 && o[1] <= 127) score = 0;
            else score = 1;
            if (score > bestScore) {
                bestScore = score;
                best = ip;
            }
        }
        return best;
    }

    private static int[] octets(String ip) {
        String[] parts = ip.split("\\.");
        if (parts.length != 4) return null;
        int[] out = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                out[i] = Integer.parseInt(parts[i]);
                if (out[i] < 0 || out[i] > 255) return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    /** Extrai o token do header Authorization: Bearer <token>. */
    static String bearerToken(String authorizationHeader) {
        if (authorizationHeader == null) return null;
        String value = authorizationHeader.trim();
        if (value.length() > 7
                && value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = value.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    private synchronized Window window(String ip) {
        long now = clock.nowMs();
        Window window = windows.get(ip);
        if (window == null || now - window.startMs >= WINDOW_MS) {
            window = new Window();
            window.startMs = now;
            windows.put(ip, window);
            // Limpeza oportunista para o mapa não crescer sem limite.
            if (windows.size() > 1024) {
                windows.entrySet().removeIf(
                        e -> now - e.getValue().startMs >= WINDOW_MS);
            }
        }
        return window;
    }

    /**
     * Ponto de entrada único. method/path já normalizados pelo servidor
     * (path sem query string); body é o corpo cru (pode ser "").
     */
    Response handle(String method, String path, String authorization,
                    String body, String ip) {
        String safeIp = ip == null ? "?" : ip;
        Window window = window(safeIp);
        synchronized (window) {
            window.requests++;
            if (window.requests > MAX_REQUESTS_PER_MINUTE) {
                return error(429, "Muitas requisições. Tente de novo em instantes.");
            }
        }
        if (!tokenMatches(backend.currentToken(), bearerToken(authorization))) {
            synchronized (window) {
                window.authFailures++;
                if (window.authFailures > MAX_AUTH_FAILURES_PER_MINUTE) {
                    backend.audit("auth", safeIp, "rate-limit");
                    return error(429,
                            "Muitas tentativas. Tente de novo em instantes.");
                }
            }
            backend.audit("auth", safeIp, "recusado");
            return error(401, "Não autorizado");
        }
        try {
            return route(method, path, body, safeIp);
        } catch (AdminError e) {
            return error(e.status, e.getMessage());
        } catch (Exception e) {
            // Sem vazar detalhe interno para a rede.
            return error(500, "Falha ao processar solicitação");
        }
    }

    private Response route(String method, String path, String body, String ip)
            throws AdminError {
        if (path == null || !path.startsWith(BASE)) {
            throw new AdminError(404, "Não encontrado");
        }
        String rest = path.substring(BASE.length());
        String[] parts = rest.split("/");
        // parts[0] é "" (rest começa com /) ou rest == "".
        List<String> seg = new ArrayList<>();
        for (String part : parts) {
            if (!part.isEmpty()) seg.add(urlDecode(part));
        }
        if (seg.size() == 1) {
            switch (seg.get(0)) {
                case "status":
                    requireMethod(method, "GET");
                    return ok(backend.status());
                case "links":
                    if ("GET".equals(method)) {
                        return ok(AdminJson.obj("links", backend.listLinks()));
                    }
                    if ("POST".equals(method)) {
                        Map<String, Object> created =
                                backend.createLink(parseBody(body));
                        backend.audit("links.create", ip, "ok");
                        return new Response(201, created);
                    }
                    throw methodNotAllowed();
                case "jobs":
                    requireMethod(method, "GET");
                    return ok(AdminJson.obj("jobs", backend.listJobs(200)));
                case "devices":
                    requireMethod(method, "GET");
                    return ok(AdminJson.obj("devices", backend.listDevices()));
                case "server": {
                    requireMethod(method, "POST");
                    Boolean on = AdminJson.bool(parseBody(body), "on");
                    if (on == null) {
                        throw new AdminError(400, "Campo 'on' (boolean) é obrigatório");
                    }
                    Map<String, Object> result = backend.setServer(on);
                    backend.audit("server." + (on ? "on" : "off"), ip, "ok");
                    return ok(result);
                }
                case "tunnel": {
                    requireMethod(method, "POST");
                    Map<String, Object> parsed = parseBody(body);
                    Boolean on = AdminJson.bool(parsed, "on");
                    if (on == null) {
                        throw new AdminError(400, "Campo 'on' (boolean) é obrigatório");
                    }
                    Long restart = AdminJson.num(parsed, "restartAfterMinutes");
                    if (restart != null && (restart < 1 || restart > 1440)) {
                        throw new AdminError(400,
                                "restartAfterMinutes precisa ser 1–1440");
                    }
                    Map<String, Object> result =
                            backend.setTunnel(on, on ? null : restart);
                    backend.audit("tunnel." + (on ? "on" : "off"), ip, "ok");
                    return ok(result);
                }
                default:
                    throw new AdminError(404, "Não encontrado");
            }
        }
        if (seg.size() == 2 && "links".equals(seg.get(0))) {
            String id = seg.get(1);
            if ("PATCH".equals(method)) {
                Map<String, Object> updated =
                        backend.patchLink(id, parseBody(body));
                if (updated == null) {
                    throw new AdminError(404, "Link inexistente");
                }
                backend.audit("links.patch", ip, "ok");
                return ok(updated);
            }
            if ("DELETE".equals(method)) {
                if (!backend.deleteLink(id)) {
                    throw new AdminError(404, "Link inexistente");
                }
                backend.audit("links.delete", ip, "ok");
                return ok(AdminJson.obj("deleted", true));
            }
            throw methodNotAllowed();
        }
        if (seg.size() == 2 && "devices".equals(seg.get(0))) {
            requireMethod(method, "PATCH");
            if (!backend.patchDevice(seg.get(1), parseBody(body))) {
                throw new AdminError(404, "Dispositivo inexistente");
            }
            backend.audit("devices.patch", ip, "ok");
            return ok(AdminJson.obj("updated", true));
        }
        throw new AdminError(404, "Não encontrado");
    }

    private Map<String, Object> parseBody(String body) throws AdminError {
        try {
            return AdminJson.parseObject(body);
        } catch (AdminJson.JsonException e) {
            throw new AdminError(400, "JSON inválido");
        }
    }

    private static void requireMethod(String method, String expected)
            throws AdminError {
        if (!expected.equals(method)) throw methodNotAllowed();
    }

    private static AdminError methodNotAllowed() {
        return new AdminError(405, "Método não permitido");
    }

    private static Response ok(Map<String, Object> body) {
        return new Response(200, body);
    }

    private static Response error(int status, String message) {
        return new Response(status, AdminJson.obj("error", message));
    }

    /** Decodifica %XX em segmento de path (ids são hex, mas por segurança). */
    static String urlDecode(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '%' && i + 2 < value.length()) {
                try {
                    out.append((char) Integer.parseInt(
                            value.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException ignored) {
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
