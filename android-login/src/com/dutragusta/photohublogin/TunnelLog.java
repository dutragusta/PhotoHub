package com.dutragusta.photohublogin;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsing puro (sem Android, testável em JVM) da saída do cloudflared
 * e montagem do comando do quick tunnel.
 *
 * A URL https://*.trycloudflare.com é impressa ANTES de a conexão com
 * a borda da Cloudflare ser registrada — e pode nunca resolver no DNS
 * se o registro falhar (foi o sintoma de 30/12/2026: URL exibida no
 * app, Safari com "servidor não pode ser encontrado"). Túnel pronto
 * de verdade é só depois da linha "Registered tunnel connection".
 */
final class TunnelLog {

    private static final Pattern URL_PATTERN =
            Pattern.compile("https://[a-z0-9-]+\\.trycloudflare\\.com");

    private TunnelLog() {
    }

    /** URL do quick tunnel na linha, ou null. */
    static String urlInLine(String line) {
        if (line == null) return null;
        Matcher matcher = URL_PATTERN.matcher(line);
        return matcher.find() ? matcher.group() : null;
    }

    /** Linha que confirma conexão registrada com a borda. */
    static boolean isRegisteredLine(String line) {
        return line != null && line.contains("Registered tunnel connection");
    }

    /**
     * Comando do quick tunnel, sempre --protocol http2 (TCP/TLS):
     * o Moto roda com a VPN do Tailscale ligada e o QUIC (UDP 7844)
     * é o caminho que falha em registrar — URL impressa que nunca
     * resolve, túnel trocando de host a cada retry (30/12/2026).
     * http2 direto evita o ciclo falha-60s-retry e o host instável.
     * O parâmetro useHttp2 ficou só por compatibilidade de chamada.
     */
    static List<String> command(String binary, int portalPort,
                                boolean useHttp2) {
        List<String> command = new ArrayList<>();
        command.add(binary);
        command.add("tunnel");
        command.add("--no-autoupdate");
        command.add("--protocol");
        command.add("http2");
        command.add("--url");
        command.add("http://127.0.0.1:" + portalPort);
        return command;
    }
}
