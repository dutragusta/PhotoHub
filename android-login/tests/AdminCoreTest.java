package com.dutragusta.photohublogin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Testes do núcleo da API admin (AdminCore + AdminJson) em JVM comum,
 * sem Android: auth, CRUD de links, status, dispositivos, servidor/
 * túnel, rate limit e isolamento (rota de convidado não existe aqui).
 * Rodar com tests/run-admin-tests.sh. Sai com código != 0 se falhar.
 */
public final class AdminCoreTest {

    private static int passed;
    private static int failed;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok - " + name);
        } else {
            failed++;
            System.out.println("  FALHOU - " + name);
        }
    }

    /** Backend falso em memória, espelhando o contrato do AdminServer. */
    static final class FakeBackend implements AdminCore.Backend {
        String token = AdminCore.newToken();
        final Map<String, Map<String, Object>> links = new LinkedHashMap<>();
        final Map<String, String> devices = new LinkedHashMap<>();
        final List<String> audits = new ArrayList<>();
        boolean serverOn;
        boolean tunnelOn;
        Long tunnelRestart;
        private int seq;

        public String currentToken() {
            return token;
        }

        public Map<String, Object> status() {
            return AdminJson.obj(
                    "serverOn", serverOn,
                    "tunnelOn", tunnelOn,
                    "publicUrl", tunnelOn ? "https://x.trycloudflare.com" : "",
                    "account", "teste@example.com",
                    "queue", AdminJson.obj("confirmado", 3L));
        }

        public List<Object> listLinks() {
            return new ArrayList<>(links.values());
        }

        public Map<String, Object> createLink(Map<String, Object> body)
                throws AdminCore.AdminError {
            String title = AdminJson.str(body, "title");
            String album = AdminJson.str(body, "album");
            if (album != null && album.equalsIgnoreCase("AUTO")) {
                throw new AdminCore.AdminError(400, "álbum AUTO inválido");
            }
            String id = "link" + (++seq);
            String albumName = album == null ? "" : album;
            Map<String, Object> link = AdminJson.obj(
                    "id", id,
                    "title", title == null ? "Envio de fotos" : title,
                    "album", albumName,
                    // Contrato do álbum: shareUrl público só; URL
                    // privada do dono separada; unshared sem público.
                    "albumShareUrl", AlbumEnsure.shareUrl("", ""),
                    "albumOwnerUrl", "",
                    "albumState", AlbumEnsure.state(albumName, false,
                            !albumName.isEmpty(), "", false),
                    "albumError", "",
                    "active", true,
                    "url", "http://192.168.0.10:8787/#" + id);
            links.put(id, link);
            return AdminJson.obj("link", link);
        }

        public Map<String, Object> patchLink(String id,
                                             Map<String, Object> body) {
            Map<String, Object> link = links.get(id);
            if (link == null) return null;
            Boolean active = AdminJson.bool(body, "active");
            if (active != null) link.put("active", active);
            String title = AdminJson.str(body, "title");
            if (title != null) link.put("title", title);
            // Fluxo "Colar link de compartilhamento" (PATCH shareUrl):
            // público vira ready; privado nunca vira albumShareUrl.
            String shareUrl = AdminJson.str(body, "shareUrl");
            if (shareUrl != null) {
                link.put("shareUrl", shareUrl);
                link.put("albumShareUrl",
                        AlbumEnsure.shareUrl(shareUrl, ""));
                link.put("albumState",
                        AlbumEnsure.isPublicShareUrl(shareUrl)
                                ? "ready" : "unshared");
            }
            return AdminJson.obj("link", link);
        }

        public boolean deleteLink(String id) {
            return links.remove(id) != null;
        }

        public List<Object> listJobs(int limit) {
            List<Object> jobs = new ArrayList<>();
            jobs.add(AdminJson.obj("id", "job1", "name", "foto.jpg",
                    "state", "confirmado", "deviceName", "iPhone · Safari"));
            return jobs;
        }

        public List<Object> listDevices() {
            List<Object> list = new ArrayList<>();
            for (Map.Entry<String, String> e : devices.entrySet()) {
                list.add(AdminJson.obj("id", e.getKey(),
                        "name", "iPhone · Safari", "nickname", e.getValue()));
            }
            return list;
        }

        public boolean patchDevice(String id, Map<String, Object> body)
                throws AdminCore.AdminError {
            if (!devices.containsKey(id)) return false;
            String nickname = AdminJson.str(body, "nickname");
            if (nickname == null) {
                throw new AdminCore.AdminError(400, "nickname obrigatório");
            }
            devices.put(id, nickname);
            return true;
        }

        public Map<String, Object> setServer(boolean on) {
            serverOn = on;
            if (!on) tunnelOn = false;
            return status();
        }

        public Map<String, Object> setTunnel(boolean on, Long restart) {
            tunnelOn = on;
            tunnelRestart = restart;
            if (on) serverOn = true;
            return status();
        }

        public void audit(String action, String ip, String result) {
            audits.add(action + " " + ip + " " + result);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    public static void main(String[] args) {
        FakeBackend backend = new FakeBackend();
        backend.devices.put("dev1", "");
        long[] now = {1_000_000L};
        AdminCore core = new AdminCore(backend, () -> now[0]);
        String auth = "Bearer " + backend.token;
        String ip = "192.168.0.20";

        System.out.println("auth");
        check("sem token = 401",
                core.handle("GET", "/admin/v1/status", null, "", ip).status == 401);
        check("token errado = 401",
                core.handle("GET", "/admin/v1/status",
                        "Bearer " + AdminCore.newToken(), "", ip).status == 401);
        check("token de convidado (hex curto) = 401",
                core.handle("GET", "/admin/v1/status",
                        "Bearer abc123", "", ip).status == 401);
        check("sem prefixo Bearer = 401",
                core.handle("GET", "/admin/v1/status",
                        backend.token, "", ip).status == 401);
        check("token certo = 200",
                core.handle("GET", "/admin/v1/status", auth, "", ip).status == 200);
        check("token tem 256 bits em hex",
                backend.token.matches("[0-9a-f]{64}"));
        String unpaired = backend.token;
        backend.token = "";
        check("não pareado: ninguém autentica",
                core.handle("GET", "/admin/v1/status",
                        "Bearer " + unpaired, "", ip).status == 401);
        backend.token = AdminCore.newToken();
        auth = "Bearer " + backend.token;
        check("token antigo invalidado após regenerar",
                core.handle("GET", "/admin/v1/status",
                        "Bearer " + unpaired, "", ip).status == 401);

        System.out.println("status e isolamento");
        AdminCore.Response status =
                core.handle("GET", "/admin/v1/status", auth, "", ip);
        check("status traz conta e fila",
                "teste@example.com".equals(status.body.get("account"))
                        && status.body.get("queue") instanceof Map);
        check("rota do portal não existe no admin",
                core.handle("POST", "/info", auth, "{}", ip).status == 404);
        check("rota desconhecida = 404",
                core.handle("GET", "/admin/v1/xyz", auth, "", ip).status == 404);
        check("método errado = 405",
                core.handle("DELETE", "/admin/v1/status", auth, "", ip).status == 405);
        check("JSON inválido = 400",
                core.handle("POST", "/admin/v1/links", auth, "{oops", ip).status == 400);

        System.out.println("links CRUD");
        AdminCore.Response created = core.handle("POST", "/admin/v1/links",
                auth, "{\"title\":\"Viagem\",\"album\":\"Maceió\",\"days\":7,\"gb\":5}", ip);
        check("criar = 201", created.status == 201);
        Map<String, Object> link = map(created.body.get("link"));
        String id = (String) link.get("id");
        check("criado com URL de convite",
                String.valueOf(link.get("url")).contains("/#" + id));
        check("contrato do álbum: pending + campos presentes",
                "pending".equals(link.get("albumState"))
                        && "".equals(link.get("albumShareUrl"))
                        && "".equals(link.get("albumOwnerUrl"))
                        && "".equals(link.get("albumError")));
        check("PATCH shareUrl privado não vira link do convidado",
                "unshared".equals(map(core.handle("PATCH",
                        "/admin/v1/links/" + id, auth,
                        "{\"shareUrl\":\"https://photos.google.com/album/AF1QipX\"}",
                        ip).body.get("link")).get("albumState")));
        Map<String, Object> pasted = map(core.handle("PATCH",
                "/admin/v1/links/" + id, auth,
                "{\"shareUrl\":\"https://photos.app.goo.gl/abc123\"}",
                ip).body.get("link"));
        check("PATCH shareUrl público vira ready",
                "ready".equals(pasted.get("albumState"))
                        && "https://photos.app.goo.gl/abc123"
                                .equals(pasted.get("albumShareUrl")));
        check("álbum AUTO recusado",
                core.handle("POST", "/admin/v1/links", auth,
                        "{\"album\":\"AUTO\"}", ip).status == 400);
        AdminCore.Response listed =
                core.handle("GET", "/admin/v1/links", auth, "", ip);
        check("listar traz o link",
                ((List<?>) listed.body.get("links")).size() == 1);
        AdminCore.Response patched = core.handle("PATCH",
                "/admin/v1/links/" + id, auth, "{\"active\":false}", ip);
        check("encerrar via PATCH",
                patched.status == 200
                        && Boolean.FALSE.equals(
                                map(patched.body.get("link")).get("active")));
        check("reativar via PATCH",
                Boolean.TRUE.equals(map(core.handle("PATCH",
                        "/admin/v1/links/" + id, auth,
                        "{\"active\":true}", ip).body.get("link")).get("active")));
        check("PATCH inexistente = 404",
                core.handle("PATCH", "/admin/v1/links/nada", auth,
                        "{}", ip).status == 404);
        check("DELETE = 200",
                core.handle("DELETE", "/admin/v1/links/" + id, auth, "", ip)
                        .status == 200);
        check("DELETE de novo = 404",
                core.handle("DELETE", "/admin/v1/links/" + id, auth, "", ip)
                        .status == 404);

        System.out.println("jobs e dispositivos");
        check("jobs lista recebidos",
                ((List<?>) core.handle("GET", "/admin/v1/jobs", auth, "", ip)
                        .body.get("jobs")).size() == 1);
        check("apelido via PATCH",
                core.handle("PATCH", "/admin/v1/devices/dev1", auth,
                        "{\"nickname\":\"iPhone do Gu\"}", ip).status == 200
                        && "iPhone do Gu".equals(backend.devices.get("dev1")));
        check("dispositivo inexistente = 404",
                core.handle("PATCH", "/admin/v1/devices/nada", auth,
                        "{\"nickname\":\"x\"}", ip).status == 404);

        System.out.println("servidor e túnel");
        check("server on",
                Boolean.TRUE.equals(core.handle("POST", "/admin/v1/server",
                        auth, "{\"on\":true}", ip).body.get("serverOn")));
        check("tunnel on",
                Boolean.TRUE.equals(core.handle("POST", "/admin/v1/tunnel",
                        auth, "{\"on\":true}", ip).body.get("tunnelOn")));
        AdminCore.Response tunnelOff = core.handle("POST", "/admin/v1/tunnel",
                auth, "{\"on\":false,\"restartAfterMinutes\":30}", ip);
        check("tunnel off com religamento agendado",
                tunnelOff.status == 200 && !backend.tunnelOn
                        && Long.valueOf(30).equals(backend.tunnelRestart));
        check("restartAfterMinutes inválido = 400",
                core.handle("POST", "/admin/v1/tunnel", auth,
                        "{\"on\":false,\"restartAfterMinutes\":0}", ip).status == 400);
        check("server sem campo on = 400",
                core.handle("POST", "/admin/v1/server", auth, "{}", ip).status == 400);
        check("desligar servidor derruba túnel, admin segue respondendo",
                core.handle("POST", "/admin/v1/server", auth,
                        "{\"on\":false}", ip).status == 200
                        && core.handle("GET", "/admin/v1/status", auth, "", ip)
                                .status == 200);

        System.out.println("auditoria");
        check("mutações auditadas sem token",
                backend.audits.stream().anyMatch(a -> a.startsWith("links.create"))
                        && backend.audits.stream()
                                .noneMatch(a -> a.contains(backend.token)));

        System.out.println("rate limit");
        String attacker = "192.168.0.99";
        int lastStatus = 0;
        for (int i = 0; i < AdminCore.MAX_AUTH_FAILURES_PER_MINUTE + 2; i++) {
            lastStatus = core.handle("GET", "/admin/v1/status",
                    "Bearer errado" + i, "", attacker).status;
        }
        check("força bruta vira 429", lastStatus == 429);
        check("IP legítimo não é afetado",
                core.handle("GET", "/admin/v1/status", auth, "", ip).status == 200);
        now[0] += 61000;
        check("janela vira e libera",
                core.handle("GET", "/admin/v1/status",
                        "Bearer errado", "", attacker).status == 401);

        System.out.println("json");
        try {
            Object parsed = AdminJson.parse(
                    "{\"a\":[1,2.5,true,null,\"x\\n\\u00e7\"],\"b\":{}}");
            String roundTrip = AdminJson.stringify(parsed);
            check("round-trip JSON",
                    AdminJson.stringify(AdminJson.parse(roundTrip))
                            .equals(roundTrip));
        } catch (Exception e) {
            check("round-trip JSON (" + e.getMessage() + ")", false);
        }

        check("IP local prefere Wi-Fi ao 100.x do Tailscale",
                "192.168.101.13".equals(AdminCore.pickLocalIp(
                        java.util.List.of("100.101.102.103",
                                "192.168.101.13"))));
        check("IP local sem Wi-Fi cai para o que houver",
                "100.101.102.103".equals(AdminCore.pickLocalIp(
                        java.util.List.of("100.101.102.103"))));
        check("IP local vazio sem candidatos",
                AdminCore.pickLocalIp(java.util.List.of()).isEmpty());

        System.out.println(passed + " passaram, " + failed + " falharam");
        if (failed > 0) System.exit(1);
    }
}
