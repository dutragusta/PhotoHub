package com.dutragusta.photohublogin;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Criação antecipada do álbum no Google Fotos (Java puro, testável em
 * JVM): ao criar/editar um link com álbum — ou ao listar links antigos
 * com álbum ainda sem key — o álbum é criado na hora, em vez de só
 * nascer no primeiro upload. Assim a página do convite já mostra o
 * botão do álbum antes de qualquer envio.
 *
 * Primeira tentativa: `gotohp album create <nome>` (patch local do
 * gotohp), que cria o álbum VAZIO. No aparelho (2.10.3, link
 * "maceió") isso falhou repetidamente — estado "criando…" por ~1–2 min
 * e volta para erro: ou o endpoint CreateAlbum recusa mediaKeys vazio,
 * ou a chamada pendura até o timeout do app (o gotohp não põe timeout
 * no cliente HTTP). Sem a conta do dono não dá para reproduzir a
 * recusa aqui, então os dois suspeitos são tratados: timeout curto na
 * criação vazia e, se ela falhar, FALLBACK pelo caminho de upload que
 * já funciona — sobe uma imagem inicial mínima e determinística
 * (placeholder) com `--album <nome>`, o que cria o álbum com 1 item e
 * devolve a album key no summary. A imagem inicial pode ser apagada
 * manualmente no Google Fotos depois; apagar a imagem não apaga o
 * álbum. Como o conteúdo do placeholder é determinístico por álbum
 * (sem data/hora no desenho), um retry após falha reaproveita a mesma
 * mídia pelo hash check do gotohp em vez de duplicar a imagem.
 *
 * Compartilhamento automático (31/12/2026): `gotohp album share
 * <albumKey>` (patch local, operação ShareAlbum da API mobile)
 * gera o link público sem passo manual. Interruptores conferidos
 * no aparelho em 31/12/2026: Colaborações, comentários/reações e
 * localização nascem LIGADOS; Gustavo aceitou Colaborações ligado,
 * então a ShareURL automática vai para o convidado. O fluxo
 * manual de colar o link continua como fallback permanente.
 * A URL gerada
 * (photos.google.com/album/<key>) é PRIVADA: só abre para o dono
 * logado e dá 404 para o convidado sem login (bug de 31/12/2026).
 * Ela nunca vai para a página do convite. O botão "Ver álbum" do
 * convidado só aparece com um link PÚBLICO de compartilhamento
 * (photos.app.goo.gl/... ou photos.google.com/share/...?key=...)
 * automático do ShareAlbum ou colado pelo dono no fallback
 * manual. O envio recomendado é pela página do PhotoHub, sem
 * consumir a cota do convidado.
 *
 * Idempotência e anti-martelada: uma tentativa por álbum por vez
 * (trava por nome normalizado + conjunto em andamento), key existente
 * nunca recria, e falha recente bloqueia nova tentativa automática por
 * {@link #RETRY_BACKOFF_SECONDS} (o iOS lista links a cada ~5 s).
 * Criação/edição explícita do link força a tentativa (force=true),
 * mas nunca em paralelo com outra do mesmo álbum.
 */
final class AlbumEnsure {

    /** Espera mínima entre tentativas automáticas após uma falha. */
    static final long RETRY_BACKOFF_SECONDS = 180;

    /** Persistência (HubDb em produção, fake nos testes). */
    interface Store {
        /** Album key conhecida ou null. */
        String keyFor(String album);

        /** Guarda a key (e limpa o erro registrado). */
        void saveKey(String album, String key);

        /** Última mensagem de erro curta, "" se nenhuma. */
        String errorFor(String album);

        /** Epoch (s) da última tentativa, 0 se nunca tentou. */
        long lastAttemptFor(String album);

        /** Registra tentativa (sucesso limpa via saveKey; falha guarda erro). */
        void recordAttempt(String album, String error, long atSeconds);
    }

    /** Executa a criação de verdade; retorna a album key. */
    interface Runner {
        String createAlbum(String album) throws Exception;
    }

    interface Clock {
        long nowSeconds();
    }

    static String norm(String name) {
        return (name == null ? "" : name).trim().replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Estado do álbum para a API admin/UI:
     * none (sem álbum), pending (criando ou aguardando tentativa),
     * error (última tentativa falhou), unshared (álbum criado, key
     * pronta, mas ainda sem link público — o convidado NÃO vê botão
     * de álbum) e ready (álbum criado E link público disponível).
     * Link público colado antes de a key existir não vira ready:
     * o botão do convidado já funciona, mas o álbum de destino dos
     * envios ainda está pending/error.
     */
    static String state(String album, boolean hasKey, boolean inFlight,
                        String lastError, boolean hasPublicShareUrl) {
        if (album == null || album.trim().isEmpty()) return "none";
        if (hasKey) return hasPublicShareUrl ? "ready" : "unshared";
        if (inFlight) return "pending";
        if (lastError != null && !lastError.isEmpty()) return "error";
        return "pending";
    }

    // ---------- classificação de URL do álbum ----------

    /**
     * Link PÚBLICO de compartilhamento, o único que pode ir para o
     * convidado: photos.app.goo.gl/<algo> ou
     * photos.google.com/share/<algo> com parâmetro key= não vazio
     * (prefixo /u/<n> aceito). Qualquer outra coisa — inclusive a
     * URL privada /album/AF1Qip... — não é pública.
     */
    static boolean isPublicShareUrl(String url) {
        String[] parts = parseHttps(url);
        if (parts == null) return false;
        String host = parts[0], path = parts[1], query = parts[2];
        if ("photos.app.goo.gl".equals(host)) {
            return path.length() > 1 && !path.substring(1).contains("/");
        }
        if ("photos.google.com".equals(host)) {
            String rest = stripUserPrefix(path);
            if (!rest.startsWith("/share/") || rest.length() <= 7
                    || rest.substring(7).contains("/")) {
                return false;
            }
            return queryParam(query, "key") != null
                    && !queryParam(query, "key").isEmpty();
        }
        return false;
    }

    /**
     * URL PRIVADA da página do álbum (photos.google.com/album/...):
     * identifica o álbum e só abre para o dono logado; para o
     * convidado sem login dá 404. Serve para o dono abrir e
     * compartilhar, e para apontar um álbum existente — nunca como
     * link do convidado.
     */
    static boolean isPrivateAlbumUrl(String url) {
        String[] parts = parseHttps(url);
        if (parts == null || !"photos.google.com".equals(parts[0])) {
            return false;
        }
        String rest = stripUserPrefix(parts[1]);
        return rest.startsWith("/album/") && rest.length() > 7
                && !rest.substring(7).contains("/");
    }

    /** {host minúsculo, path, query} de uma URL https, ou null. */
    private static String[] parseHttps(String url) {
        if (url == null) return null;
        String value = url.trim();
        if (value.isEmpty() || value.length() > 500) return null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c <= ' ' || c == 0x7f) return null;
        }
        try {
            java.net.URI uri = new java.net.URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null || uri.getUserInfo() != null) {
                return null;
            }
            return new String[]{uri.getHost().toLowerCase(Locale.ROOT),
                    uri.getPath() == null ? "" : uri.getPath(),
                    uri.getRawQuery() == null ? "" : uri.getRawQuery()};
        } catch (Exception e) {
            return null;
        }
    }

    private static String stripUserPrefix(String path) {
        return path.replaceFirst("^/u/\\d+(?=/|$)", "");
    }

    private static String queryParam(String query, String name) {
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && name.equals(pair.substring(0, eq))) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }

    /**
     * Link do álbum para o CONVIDADO (portal e "copiar link do
     * álbum" nos apps): somente o link público colado manualmente.
     * A URL automática /album/<key> é privada e nunca entra aqui —
     * sem link público, "" (o portal mostra texto discreto, sem
     * botão que dá 404). O segundo parâmetro fica só para deixar
     * explícito no chamador qual URL está sendo barrada.
     */
    static String shareUrl(String manualShareUrl, String privateAlbumUrl) {
        String manual = manualShareUrl == null ? "" : manualShareUrl.trim();
        return isPublicShareUrl(manual) ? manual : "";
    }

    /**
     * Link do álbum para o CONVIDADO considerando o automático:
     * manual público tem prioridade; senão o automático, somente se
     * público E verificado (interruptores conferidos no aparelho:
     * Colaborações ligado aceito pelo Gustavo, comentários/localização ligados).
     * Automático não verificado nunca é exposto.
     */
    static String effectiveShareUrl(String manualShareUrl,
                                    String autoShareUrl,
                                    boolean autoVerified) {
        String manual = manualShareUrl == null ? "" : manualShareUrl.trim();
        if (isPublicShareUrl(manual)) return manual;
        String auto = autoShareUrl == null ? "" : autoShareUrl.trim();
        return autoVerified && isPublicShareUrl(auto) ? auto : "";
    }

    private static final Pattern SHARE_URL_JSON = Pattern.compile(
            "\"shareUrl\"\\s*:\\s*\"(https://[^\"]+)\"");

    /** Extrai a ShareURL do JSON do `gotohp album share`, ou null. */
    static String parseShareUrl(String output) {
        if (output == null) return null;
        Matcher json = SHARE_URL_JSON.matcher(output);
        if (json.find()) {
            String url = json.group(1).trim();
            return isPublicShareUrl(url) ? url : null;
        }
        return null;
    }

    /**
     * Pode tentar compartilhar agora? Sem key ou já com ShareURL
     * automática salva, nunca; em andamento, nunca; force ignora o
     * backoff; automática respeita o backoff após tentativa recente.
     */
    static boolean shouldShareAttempt(boolean hasKey, boolean hasAutoShareUrl,
                                      boolean inFlight,
                                      long lastAttemptSeconds,
                                      long nowSeconds, boolean force) {
        if (!hasKey || hasAutoShareUrl || inFlight) return false;
        if (force) return true;
        return lastAttemptSeconds <= 0
                || nowSeconds - lastAttemptSeconds >= RETRY_BACKOFF_SECONDS;
    }

    /**
     * URL para o DONO abrir o álbum no Google Fotos (para
     * compartilhar e ajustar Colaborações): a privada derivada da
     * key; sem key, a manual se for privada ou pública; senão "".
     */
    static String ownerUrl(String manualShareUrl, String privateAlbumUrl) {
        if (privateAlbumUrl != null && !privateAlbumUrl.isEmpty()) {
            return privateAlbumUrl;
        }
        String manual = manualShareUrl == null ? "" : manualShareUrl.trim();
        return isPrivateAlbumUrl(manual) || isPublicShareUrl(manual)
                ? manual : "";
    }

    /**
     * Validação do fluxo "Colar link de compartilhamento": null =
     * aceito (link público); senão, mensagem clara do porquê não.
     * URL /album/ é recusada aqui de propósito — ela é privada e
     * daria 404 para o convidado (para apontar um álbum existente
     * ela continua aceita no campo do formulário de editar).
     */
    static String pasteShareUrlError(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return "Cole o link de compartilhamento do álbum "
                    + "(photos.app.goo.gl/…).";
        }
        if (isPublicShareUrl(value)) return null;
        if (isPrivateAlbumUrl(value)) {
            return "Esse é o endereço privado do álbum "
                    + "(photos.google.com/album/…): ele só abre para "
                    + "você logado e dá erro para o convidado. No "
                    + "Google Fotos, abra o álbum → Compartilhar → "
                    + "criar link, copie o link photos.app.goo.gl e "
                    + "cole aqui.";
        }
        return "Esse link não parece um link público de "
                + "compartilhamento do Google Fotos. Copie o link "
                + "photos.app.goo.gl gerado em Compartilhar no álbum "
                + "e cole aqui.";
    }

    /**
     * Pode tentar agora? Key existente ou tentativa em andamento nunca;
     * force (criação/edição do link) ignora o backoff; tentativa
     * automática (listagem) respeita o backoff após falha/tentativa
     * recente.
     */
    static boolean shouldAttempt(boolean hasKey, boolean inFlight,
                                 long lastAttemptSeconds, long nowSeconds,
                                 boolean force) {
        if (hasKey || inFlight) return false;
        if (force) return true;
        return lastAttemptSeconds <= 0
                || nowSeconds - lastAttemptSeconds >= RETRY_BACKOFF_SECONDS;
    }

    private static final Pattern ALBUM_KEY_JSON = Pattern.compile(
            "\"albumKey\"\\s*:\\s*\"(AF1Qip[A-Za-z0-9_-]+)\"");
    private static final Pattern ALBUM_KEY_BARE =
            Pattern.compile("(AF1Qip[A-Za-z0-9_-]{10,})");

    /** Extrai a album key do JSON do `gotohp album create`, ou null. */
    static String parseAlbumKey(String output) {
        if (output == null) return null;
        Matcher json = ALBUM_KEY_JSON.matcher(output);
        if (json.find()) return json.group(1);
        Matcher bare = ALBUM_KEY_BARE.matcher(output);
        return bare.find() ? bare.group(1) : null;
    }

    private static final Pattern HTTP_STATUS = Pattern.compile(
            "(?i)(?:status(?: code)?|http)\\s*[:=]?\\s*(\\d{3})\\b");

    /**
     * Código HTTP citado na saída do gotohp ("request failed with
     * status 400: <corpo>"), ou 0. Só o número é extraído: o corpo da
     * resposta do Google nunca vai para a UI/API/log.
     */
    static int httpStatusOf(String output) {
        if (output == null) return 0;
        Matcher matcher = HTTP_STATUS.matcher(output);
        while (matcher.find()) {
            int status = Integer.parseInt(matcher.group(1));
            if (status >= 100 && status <= 599) return status;
        }
        return 0;
    }

    static String shortError(String output, int exitCode, boolean timedOut) {
        return shortError(output, exitCode, timedOut, 0);
    }

    /**
     * Mensagem curta e segura para albumError/UI/log, sem despejar a
     * saída crua do gotohp (pode trazer corpo de resposta do Google ou
     * credencial): só classificações conhecidas e o código HTTP.
     */
    static String shortError(String output, int exitCode, boolean timedOut,
                             long timeoutSeconds) {
        if (timedOut) {
            return "a criação do álbum vazio demorou demais"
                    + (timeoutSeconds > 0
                            ? " (timeout de " + timeoutSeconds + "s)" : "")
                    + " e foi interrompida";
        }
        String out = output == null ? "" : output.toLowerCase(Locale.ROOT);
        if (out.contains("no account is selected")
                || out.contains("no credentials")) {
            return "nenhuma conta Google conectada no Moto";
        }
        if (out.contains("unknown command") || out.contains("unknown flag")) {
            return "o gotohp deste aparelho não tem o comando de criar "
                    + "álbum vazio";
        }
        if (out.contains("photohp-exec-failed")) {
            return "não consegui executar o gotohp neste aparelho";
        }
        int status = httpStatusOf(output);
        if (status == 401 || status == 403
                || out.contains("failed to get auth token")
                || out.contains("auth request failed")
                || out.contains("auth response")) {
            return "o Google recusou a autenticação da conta"
                    + (status > 0 ? " (HTTP " + status + ")" : "")
                    + "; reconecte a conta no app";
        }
        if (status == 429) {
            return "o Google limitou as chamadas agora (HTTP 429); "
                    + "tente de novo em alguns minutos";
        }
        if (status >= 500) {
            return "o Google respondeu com erro de servidor (HTTP "
                    + status + ")";
        }
        if (status > 0) {
            return "o Google recusou a criação do álbum vazio (HTTP "
                    + status + ")";
        }
        if (out.contains("invalid response structure")
                || out.contains("no album media key")
                || out.contains("no album key returned")) {
            return "o Google respondeu sem a chave do álbum "
                    + "(resposta inesperada)";
        }
        if (out.contains("dial tcp") || out.contains("no such host")
                || out.contains("connection refused")
                || out.contains("connection reset")
                || out.contains("i/o timeout")
                || out.contains("context deadline")
                || out.contains("tls handshake")
                || out.contains("network is unreachable")) {
            return "falha de rede ao falar com o Google Fotos";
        }
        return "não foi possível criar o álbum vazio no Google Fotos"
                + (exitCode > 0 ? " (gotohp saiu com código " + exitCode + ")"
                        : "");
    }

    /**
     * Vale tentar o fallback da imagem inicial após a criação vazia
     * falhar? Sem conta conectada, não: o upload falharia igual e o
     * erro já é claro. Nos demais casos (recusa do endpoint, timeout,
     * gotohp sem o comando, rede) o caminho de upload é o que já
     * funciona no aparelho.
     */
    static boolean shouldFallbackToPlaceholder(String output,
                                               boolean timedOut) {
        if (timedOut) return true;
        String out = output == null ? "" : output.toLowerCase(Locale.ROOT);
        return !out.contains("no account is selected")
                && !out.contains("no credentials")
                && !out.contains("album name must not be empty");
    }

    /** Nome do arquivo da imagem inicial no Google Fotos. */
    static final String PLACEHOLDER_FILE_NAME =
            "photohub-album-inicial.png";

    /**
     * Linhas desenhadas na imagem inicial. Determinísticas por álbum
     * (sem data/hora): retry com o mesmo conteúdo cai no hash check do
     * gotohp e reaproveita a mídia já enviada, sem duplicar a imagem;
     * álbuns diferentes têm conteúdo (e hash) diferentes.
     */
    static List<String> placeholderLines(String album) {
        String name = album == null ? "" : album.trim();
        if (name.length() > 48) name = name.substring(0, 47) + "…";
        return Arrays.asList(
                "Álbum criado pelo PhotoHub",
                name,
                "As fotos enviadas aparecem aqui.",
                "Pode apagar esta imagem inicial.");
    }

    /**
     * Avalia o summary do upload da imagem inicial: null = álbum
     * criado e key válida; senão, mensagem curta e segura do que
     * falhou (sem despejar o erro cru do álbum, que pode trazer corpo
     * de resposta — só o código HTTP é extraído).
     */
    static String placeholderError(boolean summaryPresent, boolean cliError,
                                   int exitCode, boolean timedOut,
                                   long timeoutSeconds, String albumError,
                                   String albumKey, boolean mediaConfirmed) {
        boolean hasKey = albumKey != null && albumKey.startsWith("AF1Qip");
        boolean hasAlbumError = albumError != null && !albumError.isEmpty();
        if (hasKey && !hasAlbumError) return null;
        if (timedOut) {
            return "a imagem inicial demorou demais"
                    + (timeoutSeconds > 0
                            ? " (timeout de " + timeoutSeconds + "s)" : "")
                    + " e foi interrompida";
        }
        if (mediaConfirmed && !hasKey) {
            int status = httpStatusOf(albumError);
            return "a imagem inicial foi enviada, mas o Google não "
                    + "devolveu a chave do álbum"
                    + (status > 0 ? " (HTTP " + status + ")" : "")
                    + "; confira o álbum no Google Fotos";
        }
        if (hasAlbumError) {
            int status = httpStatusOf(albumError);
            return "o Google recusou o álbum da imagem inicial"
                    + (status > 0 ? " (HTTP " + status + ")" : "");
        }
        if (!summaryPresent) {
            return "o upload da imagem inicial não confirmou nada"
                    + (cliError && exitCode > 0
                            ? " (gotohp saiu com código " + exitCode + ")"
                            : "");
        }
        return "a imagem inicial não foi confirmada pelo Google Fotos"
                + (exitCode > 0 ? " (gotohp saiu com código " + exitCode + ")"
                        : "");
    }

    /** Erro final quando a criação vazia E o fallback falham. */
    static String combinedError(String createError, String placeholderError) {
        return "Criação do álbum vazio falhou: " + createError
                + ". Imagem inicial também falhou: " + placeholderError
                + ". O link continua válido para enviar fotos.";
    }

    /**
     * Coordenador: serializa tentativas por álbum (trava por nome
     * normalizado), deduplica chamadas simultâneas e aplica o backoff.
     * O executor de produção é de uma thread só: criações de álbuns
     * diferentes também não rodam em paralelo no gotohp.
     */
    static final class Coordinator {
        private final Store store;
        private final Runner runner;
        private final Executor executor;
        private final Clock clock;
        private final Set<String> inFlight = new HashSet<>();
        private final Map<String, Object> locks = new ConcurrentHashMap<>();

        Coordinator(Store store, Runner runner, Executor executor,
                    Clock clock) {
            this.store = store;
            this.runner = runner;
            this.executor = executor;
            this.clock = clock;
        }

        boolean inFlight(String album) {
            synchronized (inFlight) {
                return inFlight.contains(norm(album));
            }
        }

        String stateFor(String album) {
            boolean hasKey = album != null && !album.trim().isEmpty()
                    && store.keyFor(album) != null;
            // Sem a informação do link público (quem sabe é o link,
            // não o álbum): key pronta lê "unshared" aqui e o
            // HubEngine refina para "ready" se houver link público.
            return state(album, hasKey, inFlight(album),
                    album == null ? "" : store.errorFor(album), false);
        }

        /**
         * Último erro registrado, mesmo com um retry em andamento:
         * quem dispara a nova tentativa e lê o erro em seguida (UI,
         * API admin ao listar) precisa ver por que a anterior falhou.
         * Antes, inFlight escondia o erro e a UI mostrava "não foi
         * criado: " vazio. Só some quando a key existe
         * (unshared/ready).
         */
        String errorFor(String album) {
            if (album == null || album.trim().isEmpty()
                    || store.keyFor(album) != null) {
                return "";
            }
            String error = store.errorFor(album);
            return error == null ? "" : error;
        }

        /**
         * Agenda a criação em segundo plano se fizer sentido agora.
         * Retorna true se agendou (ou já estava em andamento).
         */
        boolean ensureAsync(String album, boolean force) {
            if (album == null || album.trim().isEmpty()) return false;
            String name = album.trim();
            synchronized (inFlight) {
                if (inFlight.contains(norm(name))) return true;
                if (!shouldAttempt(store.keyFor(name) != null, false,
                        store.lastAttemptFor(name), clock.nowSeconds(),
                        force)) {
                    return false;
                }
                inFlight.add(norm(name));
            }
            executor.execute(() -> {
                try {
                    ensureSync(name, force);
                } finally {
                    synchronized (inFlight) {
                        inFlight.remove(norm(name));
                    }
                }
            });
            return true;
        }

        /**
         * Criação síncrona (usada pelo worker de upload antes de subir:
         * espera uma criação em andamento do mesmo álbum em vez de
         * criar um segundo álbum pelo nome). Retorna a key ou null.
         * Nunca lança: falha vira erro registrado e o upload segue pelo
         * caminho antigo (--album <nome> cria com as mídias).
         */
        String ensureSync(String album, boolean force) {
            if (album == null || album.trim().isEmpty()) return null;
            String name = album.trim();
            Object lock = locks.computeIfAbsent(norm(name), k -> new Object());
            synchronized (lock) {
                String existing = store.keyFor(name);
                if (existing != null) return existing;
                // Quem chamou via ensureAsync já se marcou em andamento;
                // aqui o backoff só barra tentativa automática nova.
                boolean selfInFlight = inFlight(name);
                if (!shouldAttempt(false, false,
                        store.lastAttemptFor(name), clock.nowSeconds(),
                        force || selfInFlight)) {
                    return null;
                }
                long at = clock.nowSeconds();
                try {
                    String key = runner.createAlbum(name);
                    if (key == null || !key.startsWith("AF1Qip")) {
                        throw new IllegalStateException("sem album key");
                    }
                    store.saveKey(name, key);
                    store.recordAttempt(name, "", at);
                    return key;
                } catch (Exception e) {
                    String message = e.getMessage();
                    store.recordAttempt(name,
                            message == null || message.isEmpty()
                                    ? "Não foi possível criar o álbum no "
                                            + "Google Fotos."
                                    : message,
                            at);
                    return null;
                }
            }
        }
    }
}
