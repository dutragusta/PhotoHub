package com.dutragusta.photohublogin;

import java.util.List;

/**
 * Testes do parsing da saída do cloudflared (TunnelLog) em JVM comum.
 * Rodar com tests/run-tunnel-tests.sh. Sai com código != 0 se falhar.
 */
public final class TunnelLogTest {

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

    public static void main(String[] args) {
        // Linhas reais do cloudflared (quick tunnel).
        String urlLine = "2026-12-30T17:30:00Z INF |  "
                + "https://isp-controls-minority-election.trycloudflare.com"
                + "                                         |";
        check("URL extraída da caixa do quick tunnel",
                "https://isp-controls-minority-election.trycloudflare.com"
                        .equals(TunnelLog.urlInLine(urlLine)));
        check("linha sem URL retorna null",
                TunnelLog.urlInLine("INF Starting tunnel tunnelID=abc")
                        == null);
        check("null retorna null", TunnelLog.urlInLine(null) == null);

        String registered = "2026-12-30T17:30:05Z INF Registered tunnel "
                + "connection connIndex=0 connection=abc event=0 "
                + "ip=198.41.192.7 location=gru01 protocol=quic";
        check("linha de conexão registrada reconhecida",
                TunnelLog.isRegisteredLine(registered));
        check("URL sozinha NÃO é conexão registrada",
                !TunnelLog.isRegisteredLine(urlLine));
        check("erro de conexão não é registro",
                !TunnelLog.isRegisteredLine(
                        "ERR Failed to dial a quic connection"));
        check("null não é registro", !TunnelLog.isRegisteredLine(null));

        List<String> normal = TunnelLog.command("/bin/cf", 8787, false);
        check("comando padrão já usa --protocol http2 (QUIC quebra sob VPN)",
                normal.equals(List.of("/bin/cf", "tunnel", "--no-autoupdate",
                        "--protocol", "http2",
                        "--url", "http://127.0.0.1:8787")));
        List<String> http2 = TunnelLog.command("/bin/cf", 8787, true);
        check("retry usa --protocol http2",
                http2.equals(List.of("/bin/cf", "tunnel", "--no-autoupdate",
                        "--protocol", "http2",
                        "--url", "http://127.0.0.1:8787")));

        System.out.println(passed + " passaram, " + failed + " falharam");
        if (failed > 0) System.exit(1);
    }
}
