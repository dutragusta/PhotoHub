package com.dutragusta.photohublogin;

/** Testes da lógica "encolhe ao rolar" da barra inferior (NavShrink). */
public final class NavShrinkTest {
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
        NavShrink nav = new NavShrink();
        check("começa expandida", !nav.isShrunk());
        check("topo mantém expandida", !nav.onScroll(0, 10));
        check("rolagem curta para baixo não encolhe", !nav.onScroll(100, 20));
        check("acúmulo abaixo do limiar não encolhe", !nav.onScroll(127, 27));
        check("acúmulo no limiar encolhe", nav.onScroll(128, 1));
        check("continua encolhida rolando para baixo", nav.onScroll(300, 50));
        check("tremida para cima não expande", nav.onScroll(290, -10));
        check("rolar para cima além do limiar expande", !nav.onScroll(270, -20));
        check("expandida perto do topo mesmo descendo", !nav.onScroll(10, 40));

        NavShrink nav2 = new NavShrink();
        check("descida longa de uma vez encolhe", nav2.onScroll(500, 200));
        check("voltar ao topo expande", !nav2.onScroll(0, -500));
        nav2.onScroll(500, 200);
        nav2.reset();
        check("reset expande", !nav2.isShrunk());
        check("após reset precisa acumular de novo", !nav2.onScroll(520, 20));

        NavShrink nav3 = new NavShrink();
        nav3.onScroll(200, 40);
        check("inverter direção zera o acúmulo de descida", !nav3.onScroll(190, -5));
        check("descida após inversão acumula do zero", !nav3.onScroll(230, 40));
        check("descida acumulada encolhe", nav3.onScroll(240, 10));

        // Título que encolhe (opção 9): fração contínua da posição.
        check("título cheio no topo", NavShrink.titleFraction(0, 300) == 0.0f);
        check("título cheio acima do topo", NavShrink.titleFraction(-50, 300) == 0.0f);
        check("título metade do caminho", NavShrink.titleFraction(150, 300) == 0.5f);
        check("título totalmente encolhido no fim do trecho", NavShrink.titleFraction(300, 300) == 1.0f);
        check("título satura além do trecho", NavShrink.titleFraction(900, 300) == 1.0f);
        check("trecho inválido não encolhe", NavShrink.titleFraction(100, 0) == 0.0f);
        check("escala cheia na fração 0", NavShrink.titleScale(0.0f) == 1.0f);
        check("escala mínima na fração 1", NavShrink.titleScale(1.0f) == NavShrink.TITLE_MIN_SCALE);
        check("escala satura fora do intervalo", NavShrink.titleScale(2.0f) == NavShrink.TITLE_MIN_SCALE);
        check("opacidade cheia na fração 0", NavShrink.titleAlpha(0.0f) == 1.0f);
        check("opacidade mínima na fração 1", NavShrink.titleAlpha(1.0f) == NavShrink.TITLE_MIN_ALPHA);

        System.out.println("NavShrink: " + passed + "/" + (passed + failed) + " testes passaram");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
