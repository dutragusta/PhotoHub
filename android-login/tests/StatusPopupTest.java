package com.dutragusta.photohublogin;

/** Testes das regras do pop-up de status acima da cápsula (StatusPopup). */
public final class StatusPopupTest {
    private static int passed;
    private static int failed;

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FALHOU: " + name);
        }
    }

    public static void main(String[] args) {
        // Mensagens comuns somem sozinhas, com tempo de leitura.
        check("mensagem curta tem duração mínima",
            StatusPopup.durationMs("Link copiado.") == StatusPopup.MIN_MS);
        check("mensagem comum não é importante",
            !StatusPopup.isImportant("Servidor ligando\u2026 o status acima mostra a porta real."));
        long media = StatusPopup.durationMs(
            "T\u00fanel p\u00fablico desligado. Links s\u00f3 funcionam na rede local.");
        check("mensagem média dura mais que a mínima",
            media > StatusPopup.MIN_MS && media < StatusPopup.MAX_MS);
        StringBuilder longa = new StringBuilder("Link criado e copiado:\nhttps://exemplo/");
        for (int i = 0; i < 600; i++) {
            longa.append('a');
        }
        check("mensagem longa satura no máximo",
            StatusPopup.durationMs(longa.toString()) == StatusPopup.MAX_MS);

        // Erros importantes ficam até dispensar.
        check("aviso com \u26a0\ufe0f é importante",
            StatusPopup.isImportant("\u26a0\ufe0f O portal n\u00e3o est\u00e1 aberto agora."));
        check("link inválido é importante",
            StatusPopup.isImportant("Link do \u00e1lbum compartilhado inv\u00e1lido: precisa ser https."));
        check("nada foi alterado é importante",
            StatusPopup.isImportant("Confira o link: nome at\u00e9 80 caracteres. Nada foi alterado."));
        check("não consegui é importante",
            StatusPopup.isImportant("N\u00e3o consegui gerar o QR code deste link."));
        check("importante não some sozinha",
            StatusPopup.durationMs("N\u00e3o consegui gerar o QR code deste link.")
                == StatusPopup.INDEFINITE);
        check("maiúsculas não escondem importância",
            StatusPopup.isImportant("LINK INV\u00c1LIDO"));

        // Bordas.
        check("null não é importante", !StatusPopup.isImportant(null));
        check("vazia não agenda sumiço", StatusPopup.durationMs("  ") == StatusPopup.INDEFINITE);
        check("null não agenda sumiço", StatusPopup.durationMs(null) == StatusPopup.INDEFINITE);

        System.out.println("StatusPopup: " + passed + "/" + (passed + failed) + " testes passaram");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
