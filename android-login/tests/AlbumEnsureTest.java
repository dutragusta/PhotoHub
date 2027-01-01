package com.dutragusta.photohublogin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * Testes da criação antecipada do álbum (AlbumEnsure) em JVM comum:
 * estado (none/pending/error/unshared/ready), classificação de URL
 * (pública × privada /album/), validação do colar link,
 * parse do JSON do gotohp, erro curto, idempotência (key existente não
 * recria, chamadas simultâneas deduplicam), backoff após falha e
 * force na criação/edição. Rodar com tests/run-album-tests.sh.
 */
public final class AlbumEnsureTest {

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

    static final class FakeStore implements AlbumEnsure.Store {
        final Map<String, String> keys = new HashMap<>();
        final Map<String, String> errors = new HashMap<>();
        final Map<String, Long> attempts = new HashMap<>();

        public String keyFor(String album) {
            return keys.get(AlbumEnsure.norm(album));
        }

        public void saveKey(String album, String key) {
            keys.put(AlbumEnsure.norm(album), key);
            errors.put(AlbumEnsure.norm(album), "");
        }

        public String errorFor(String album) {
            return errors.getOrDefault(AlbumEnsure.norm(album), "");
        }

        public long lastAttemptFor(String album) {
            return attempts.getOrDefault(AlbumEnsure.norm(album), 0L);
        }

        public void recordAttempt(String album, String error, long at) {
            errors.put(AlbumEnsure.norm(album), error);
            attempts.put(AlbumEnsure.norm(album), at);
        }
    }

    public static void main(String[] args) {
        System.out.println("estado do álbum");
        check("sem álbum = none",
                "none".equals(AlbumEnsure.state("", false, false, "", true)));
        check("key + link público = ready",
                "ready".equals(AlbumEnsure.state("Maceió", true, false, "x", true)));
        check("key sem link público = unshared",
                "unshared".equals(AlbumEnsure.state("Maceió", true, false, "", false)));
        check("criando = pending",
                "pending".equals(AlbumEnsure.state("Maceió", false, true, "x", false)));
        check("link público sem key ainda é pending (álbum não criado)",
                "pending".equals(AlbumEnsure.state("Maceió", false, true, "", true)));
        check("falha registrada = error",
                "error".equals(AlbumEnsure.state("Maceió", false, false, "falhou", false)));
        check("sem key e sem tentativa = pending",
                "pending".equals(AlbumEnsure.state("Maceió", false, false, "", false)));

        System.out.println("classificação de URL do álbum");
        check("goo.gl é público",
                AlbumEnsure.isPublicShareUrl("https://photos.app.goo.gl/AbC123xYz"));
        check("/share com key é público",
                AlbumEnsure.isPublicShareUrl(
                        "https://photos.google.com/share/AF1QipX?key=abc123"));
        check("/u/0/share com key é público",
                AlbumEnsure.isPublicShareUrl(
                        "https://photos.google.com/u/0/share/AF1QipX?key=abc123"));
        check("/share sem key NÃO é público",
                !AlbumEnsure.isPublicShareUrl(
                        "https://photos.google.com/share/AF1QipX"));
        check("/share com key vazia NÃO é público",
                !AlbumEnsure.isPublicShareUrl(
                        "https://photos.google.com/share/AF1QipX?key="));
        check("/album é privado, nunca público",
                AlbumEnsure.isPrivateAlbumUrl(
                        "https://photos.google.com/album/AF1QipX")
                        && !AlbumEnsure.isPublicShareUrl(
                                "https://photos.google.com/album/AF1QipX"));
        check("/u/0/album é privado",
                AlbumEnsure.isPrivateAlbumUrl(
                        "https://photos.google.com/u/0/album/AF1QipX"));
        check("lixo não é público nem privado",
                !AlbumEnsure.isPublicShareUrl("não é url")
                        && !AlbumEnsure.isPrivateAlbumUrl("não é url")
                        && !AlbumEnsure.isPublicShareUrl("")
                        && !AlbumEnsure.isPublicShareUrl(null)
                        && !AlbumEnsure.isPublicShareUrl(
                                "http://photos.app.goo.gl/abc")
                        && !AlbumEnsure.isPublicShareUrl(
                                "https://example.com/share/AF1QipX?key=abc")
                        && !AlbumEnsure.isPublicShareUrl(
                                "https://photos.app.goo.gl/")
                        && !AlbumEnsure.isPublicShareUrl(
                                "https://photos.app.goo.gl/a/b"));

        System.out.println("albumShareUrl (convidado) e ownerUrl (dono)");
        check("link público manual vai para o convidado",
                "https://photos.app.goo.gl/abc".equals(AlbumEnsure.shareUrl(
                        "https://photos.app.goo.gl/abc",
                        "https://photos.google.com/album/AF1QipX")));
        check("URL privada automática NUNCA vai para o convidado",
                "".equals(AlbumEnsure.shareUrl("",
                        "https://photos.google.com/album/AF1QipX")));
        check("URL privada manual também não vai para o convidado",
                "".equals(AlbumEnsure.shareUrl(
                        "https://photos.google.com/album/AF1QipX",
                        "https://photos.google.com/album/AF1QipX")));
        check("sem nada = vazio",
                "".equals(AlbumEnsure.shareUrl("", "")));
        check("dono abre pela URL privada da key",
                "https://photos.google.com/album/AF1QipX".equals(
                        AlbumEnsure.ownerUrl("https://photos.app.goo.gl/abc",
                                "https://photos.google.com/album/AF1QipX")));
        check("dono sem key abre pela manual privada",
                "https://photos.google.com/album/AF1QipY".equals(
                        AlbumEnsure.ownerUrl(
                                "https://photos.google.com/album/AF1QipY", "")));
        check("ownerUrl de lixo = vazio",
                "".equals(AlbumEnsure.ownerUrl("https://example.com/x", "")));

        System.out.println("colar link de compartilhamento");
        check("link público colado é aceito",
                AlbumEnsure.pasteShareUrlError(
                        " https://photos.app.goo.gl/abc123 ") == null);
        check("/share?key= colado é aceito",
                AlbumEnsure.pasteShareUrlError(
                        "https://photos.google.com/share/AF1QipX?key=abc")
                        == null);
        check("/album/ colado é recusado com mensagem clara",
                AlbumEnsure.pasteShareUrlError(
                        "https://photos.google.com/album/AF1QipX") != null
                        && AlbumEnsure.pasteShareUrlError(
                                "https://photos.google.com/album/AF1QipX")
                                .contains("privado")
                        && AlbumEnsure.pasteShareUrlError(
                                "https://photos.google.com/album/AF1QipX")
                                .contains("photos.app.goo.gl"));
        check("lixo e vazio são recusados",
                AlbumEnsure.pasteShareUrlError("qualquer coisa") != null
                        && AlbumEnsure.pasteShareUrlError("") != null
                        && AlbumEnsure.pasteShareUrlError(null) != null);

        System.out.println("parse/erro do gotohp");
        check("JSON albumKey",
                "AF1QipAbC-123_x".equals(AlbumEnsure.parseAlbumKey(
                        "{\"albumKey\":\"AF1QipAbC-123_x\",\"album\":\"Maceió\"}")));
        check("sem key = null",
                AlbumEnsure.parseAlbumKey("Error: no account is selected") == null);
        check("erro sem conta é claro",
                AlbumEnsure.shortError("Error: creating album \"X\": no account is selected", 1, false)
                        .contains("nenhuma conta"));
        check("erro genérico não despeja saída crua",
                !AlbumEnsure.shortError("segredo-do-google", 3, false)
                        .contains("segredo"));
        check("HTTP 400 aparece sem o corpo da resposta",
                AlbumEnsure.shortError("Error: creating album \"Maceió\": "
                        + "request failed with status 400: corpo-secreto",
                        1, false).contains("HTTP 400")
                        && !AlbumEnsure.shortError("request failed with "
                                + "status 400: corpo-secreto", 1, false)
                                .contains("corpo-secreto"));
        check("HTTP 401 vira erro de autenticação",
                AlbumEnsure.shortError("request failed with status 401: x",
                        1, false).contains("autenticação"));
        check("HTTP 429 vira limite de chamadas",
                AlbumEnsure.shortError("request failed with status 429: x",
                        1, false).contains("429"));
        check("HTTP 503 vira erro de servidor",
                AlbumEnsure.shortError("request failed with status 503: x",
                        1, false).contains("servidor"));
        check("resposta sem key é classificada",
                AlbumEnsure.shortError("create album failed: no album "
                        + "media key returned", 1, false)
                        .contains("sem a chave"));
        check("falha de rede é classificada",
                AlbumEnsure.shortError("Post https://x: dial tcp: lookup "
                        + "photosdata-pa.googleapis.com: no such host",
                        1, false).contains("rede"));
        check("timeout diz quanto demorou",
                AlbumEnsure.shortError("", -1, true, 45)
                        .contains("timeout de 45s"));
        check("httpStatusOf ignora número fora de faixa",
                AlbumEnsure.httpStatusOf("status 999") == 0
                        && AlbumEnsure.httpStatusOf("sem status") == 0
                        && AlbumEnsure.httpStatusOf("HTTP 403") == 403);

        System.out.println("fallback da imagem inicial");
        check("recusa do álbum vazio cai para o fallback",
                AlbumEnsure.shouldFallbackToPlaceholder(
                        "request failed with status 400: x", false));
        check("timeout cai para o fallback",
                AlbumEnsure.shouldFallbackToPlaceholder("", true));
        check("gotohp sem o comando cai para o fallback",
                AlbumEnsure.shouldFallbackToPlaceholder(
                        "unknown command \"album\"", false));
        check("sem conta NÃO tenta fallback",
                !AlbumEnsure.shouldFallbackToPlaceholder(
                        "no account is selected", false));
        check("placeholder determinístico por álbum",
                AlbumEnsure.placeholderLines("maceió")
                        .equals(AlbumEnsure.placeholderLines("maceió"))
                        && !AlbumEnsure.placeholderLines("maceió")
                                .equals(AlbumEnsure.placeholderLines("natal"))
                        && AlbumEnsure.placeholderLines("maceió")
                                .contains("maceió"));
        check("placeholder com key válida = sucesso",
                AlbumEnsure.placeholderError(true, false, 0, false, 240,
                        "", "AF1QipNovoAlbum", true) == null);
        check("imagem confirmada sem key = erro claro",
                AlbumEnsure.placeholderError(true, false, 0, false, 240,
                        "request failed with status 400: corpo",
                        null, true).contains("não devolveu a chave")
                        && AlbumEnsure.placeholderError(true, false, 0,
                                false, 240,
                                "request failed with status 400: corpo",
                                null, true).contains("HTTP 400")
                        && !AlbumEnsure.placeholderError(true, false, 0,
                                false, 240,
                                "request failed with status 400: corpo",
                                null, true).contains("corpo"));
        check("erro de álbum sem confirmação não despeja corpo",
                !AlbumEnsure.placeholderError(true, false, 0, false, 240,
                        "status 500: corpo-secreto", null, false)
                        .contains("corpo-secreto"));
        check("sem summary vira erro com código",
                AlbumEnsure.placeholderError(false, true, 2, false, 240,
                        "", null, false).contains("código 2"));
        check("timeout do placeholder diz quanto demorou",
                AlbumEnsure.placeholderError(false, true, -1, true, 240,
                        "", null, false).contains("timeout de 240s"));
        check("erro combinado traz as duas causas",
                AlbumEnsure.combinedError("causa-vazio", "causa-imagem")
                        .contains("causa-vazio")
                        && AlbumEnsure.combinedError("causa-vazio",
                                "causa-imagem").contains("causa-imagem"));

        System.out.println("backoff");
        check("key existente nunca tenta",
                !AlbumEnsure.shouldAttempt(true, false, 0, 1000, true));
        check("em andamento nunca duplica",
                !AlbumEnsure.shouldAttempt(false, true, 0, 1000, true));
        check("listagem respeita backoff",
                !AlbumEnsure.shouldAttempt(false, false, 900, 1000, false));
        check("listagem tenta após backoff",
                AlbumEnsure.shouldAttempt(false, false, 800, 1000, false));
        check("force ignora backoff",
                AlbumEnsure.shouldAttempt(false, false, 999, 1000, true));

        System.out.println("coordenador");
        FakeStore store = new FakeStore();
        List<Runnable> queue = new ArrayList<>();
        Executor queueExecutor = queue::add;
        long[] clock = {1000};
        int[] runs = {0};
        AlbumEnsure.Coordinator coordinator = new AlbumEnsure.Coordinator(
                store, album -> {
                    runs[0]++;
                    return "AF1QipNovoAlbum";
                }, queueExecutor, () -> clock[0]);

        check("criação agenda e fica pending",
                coordinator.ensureAsync("Maceió", true)
                        && "pending".equals(coordinator.stateFor("maceió"))
                        && queue.size() == 1);
        check("segunda chamada simultânea deduplica",
                coordinator.ensureAsync(" maceió ", true) && queue.size() == 1);
        queue.remove(0).run();
        check("após criar fica unshared (key pronta, sem link público)",
                "unshared".equals(coordinator.stateFor("Maceió"))
                        && "AF1QipNovoAlbum".equals(store.keyFor("MACEIÓ"))
                        && runs[0] == 1
                        && "".equals(coordinator.errorFor("Maceió")));
        check("unshared não recria (idempotente)",
                !coordinator.ensureAsync("Maceió", true) && queue.isEmpty()
                        && "AF1QipNovoAlbum".equals(
                                coordinator.ensureSync("Maceió", true))
                        && runs[0] == 1);

        // Falha: erro registrado, listagem não martela, force tenta.
        AlbumEnsure.Coordinator failing = new AlbumEnsure.Coordinator(
                store, album -> {
                    runs[0]++;
                    throw new IllegalStateException("Nenhuma conta Google conectada no Moto.");
                }, queueExecutor, () -> clock[0]);
        check("falha vira error com mensagem",
                failing.ensureSync("Outro", true) == null
                        && "error".equals(failing.stateFor("Outro"))
                        && failing.errorFor("Outro").contains("Nenhuma conta"));
        int runsAfterFail = runs[0];
        check("listagem logo após falha não tenta (backoff)",
                !failing.ensureAsync("Outro", false) && queue.isEmpty()
                        && failing.ensureSync("Outro", false) == null
                        && runs[0] == runsAfterFail);
        clock[0] += AlbumEnsure.RETRY_BACKOFF_SECONDS;
        check("após o backoff a listagem tenta de novo",
                failing.ensureAsync("Outro", false) && queue.size() == 1);
        queue.remove(0).run();
        check("force ignora backoff",
                failing.ensureAsync("Outro", true) && queue.size() == 1);
        check("erro anterior visível durante o retry (bug do erro vazio)",
                "pending".equals(failing.stateFor("Outro"))
                        && failing.errorFor("Outro")
                                .contains("Nenhuma conta"));
        queue.remove(0).run();
        check("sem álbum não agenda",
                !failing.ensureAsync("", true)
                        && "none".equals(failing.stateFor("")));

        // Compartilhamento automático (album share).
        check("parseShareUrl extrai link público do JSON",
                "https://photos.app.goo.gl/AbC123".equals(
                        AlbumEnsure.parseShareUrl(
                                "{\"shareUrl\":\"https://photos.app.goo.gl/AbC123\"}")));
        check("parseShareUrl extrai /share com key",
                "https://photos.google.com/share/AF1QipX?key=abc".equals(
                        AlbumEnsure.parseShareUrl(
                                "{\"shareUrl\": \"https://photos.google.com/share/AF1QipX?key=abc\"}")));
        check("parseShareUrl recusa URL privada",
                AlbumEnsure.parseShareUrl(
                        "{\"shareUrl\":\"https://photos.google.com/album/AF1QipX\"}")
                        == null);
        check("parseShareUrl sem JSON = null",
                AlbumEnsure.parseShareUrl("erro qualquer") == null
                        && AlbumEnsure.parseShareUrl(null) == null);
        check("automático não verificado NÃO vai para o convidado",
                AlbumEnsure.effectiveShareUrl("",
                        "https://photos.app.goo.gl/AbC123", false)
                        .isEmpty());
        check("automático verificado vai para o convidado",
                "https://photos.app.goo.gl/AbC123".equals(
                        AlbumEnsure.effectiveShareUrl("",
                                "https://photos.app.goo.gl/AbC123", true)));
        check("manual público tem prioridade sobre automático",
                "https://photos.app.goo.gl/Manual".equals(
                        AlbumEnsure.effectiveShareUrl(
                                "https://photos.app.goo.gl/Manual",
                                "https://photos.app.goo.gl/Auto", true)));
        check("share sem key não tenta",
                !AlbumEnsure.shouldShareAttempt(false, false, false, 0, 1000, true));
        check("share já salvo não repete",
                !AlbumEnsure.shouldShareAttempt(true, true, false, 0, 1000, true));
        check("share em andamento não duplica",
                !AlbumEnsure.shouldShareAttempt(true, false, true, 0, 1000, true));
        check("share automático respeita backoff",
                !AlbumEnsure.shouldShareAttempt(true, false, false, 1000, 1100, false)
                        && AlbumEnsure.shouldShareAttempt(true, false, false,
                                1000, 1000 + AlbumEnsure.RETRY_BACKOFF_SECONDS, false));
        check("share force ignora backoff",
                AlbumEnsure.shouldShareAttempt(true, false, false, 1000, 1100, true));

        System.out.println(passed + "/" + (passed + failed) + " testes");
        if (failed > 0) System.exit(1);
    }
}
