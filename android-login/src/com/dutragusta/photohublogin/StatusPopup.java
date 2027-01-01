package com.dutragusta.photohublogin;

import java.util.Locale;

/**
 * Decide como a mensagem de status aparece no pop-up flutuante acima da
 * cápsula da nav bar (pedido do Gustavo em 01/01/2027: a faixa acima da
 * barra vira pop-up dentro do app, estilo Snackbar do Material 3).
 *
 * Lógica pura, sem Android, testável em JVM comum. A MainActivity cuida da
 * fila e da animação; aqui só ficam as regras de apresentação:
 *
 * - Mensagem comum: some sozinha após alguns segundos, com tempo
 *   proporcional ao tamanho do texto (dá para ler sem pressa).
 * - Erro importante / mensagem que exige ação: fica visível até a pessoa
 *   dispensar tocando no pop-up (ou no ×), nunca some sozinha.
 */
final class StatusPopup {
    /** Duração mínima de uma mensagem comum (ms). */
    static final long MIN_MS = 4000L;
    /** Duração máxima de uma mensagem comum (ms). */
    static final long MAX_MS = 10000L;
    /** Base da duração antes de somar o tempo de leitura (ms). */
    static final long BASE_MS = 3000L;
    /** Tempo de leitura por caractere (ms). */
    static final long PER_CHAR_MS = 32L;
    /** Retorno de durationMs para mensagem que não some sozinha. */
    static final long INDEFINITE = 0L;

    /**
     * Sinais de erro importante ou de mensagem que pede ação da pessoa.
     * Comparados em minúsculas, sem depender de acento no início da frase.
     */
    private static final String[] IMPORTANT_MARKERS = new String[]{
        "\u26a0",              // ⚠️ aviso
        "inv\u00e1lid",        // inválido/inválida
        "n\u00e3o consegui",   // não consegui...
        "precisam ser",        // dias e GiB precisam ser números
        "confira o link",      // validação do formulário de link
        "nada foi alterado",   // edição recusada
        "tempo esgotado",
        "n\u00e3o existe mais",
        "n\u00e3o est\u00e1 numa rede",
        "falha na cria\u00e7\u00e3o",
        "ainda n\u00e3o foi criado",
    };

    /** true se a mensagem deve ficar até ser dispensada manualmente. */
    static boolean isImportant(String message) {
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        for (String marker : IMPORTANT_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Quanto tempo a mensagem fica na tela (ms), ou INDEFINITE (0) se ela
     * só sai quando a pessoa dispensar.
     */
    static long durationMs(String message) {
        if (message == null || message.trim().isEmpty()) {
            return INDEFINITE;
        }
        if (isImportant(message)) {
            return INDEFINITE;
        }
        long ms = BASE_MS + (long) message.length() * PER_CHAR_MS;
        if (ms < MIN_MS) {
            return MIN_MS;
        }
        return Math.min(ms, MAX_MS);
    }
}
