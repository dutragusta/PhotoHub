package com.dutragusta.photohublogin;

/**
 * Decide quando a barra de menu inferior encolhe ao rolar (opção 1 do reel
 * "10 barras de menu que não parecem feitas por IA": "Encolhe ao rolar").
 *
 * Lógica pura, sem Android, para ser testável em JVM comum. A MainActivity
 * alimenta cada evento de rolagem das abas e anima a barra conforme o
 * estado retornado.
 *
 * Regras:
 * - Perto do topo a barra fica sempre expandida.
 * - Rolar para baixo de forma acumulada encolhe (só ícones, barra mais baixa).
 * - Rolar para cima de forma acumulada expande de volta.
 * - Tremidas pequenas não alternam o estado (histerese por acúmulo).
 */
final class NavShrink {
    /** Abaixo desta posição de rolagem (px) a barra fica expandida. */
    static final int TOP_PX = 24;
    /** Rolagem acumulada para baixo (px) que encolhe a barra. */
    static final int SHRINK_AFTER_PX = 48;
    /** Rolagem acumulada para cima (px) que expande a barra. */
    static final int EXPAND_AFTER_PX = 24;

    // Título que encolhe (opção 9 do mesmo reel): o título grande da aba
    // encolhe de forma contínua conforme a rolagem sai do topo e volta ao
    // tamanho cheio ao retornar — mesma fonte de rolagem da barra, sem
    // histerese porque a fração é função direta da posição (suave nos dois
    // sentidos, sem salto).
    /** Escala final do título totalmente encolhido. */
    static final float TITLE_MIN_SCALE = 0.72f;
    /** Opacidade final do título totalmente encolhido. */
    static final float TITLE_MIN_ALPHA = 0.55f;

    /**
     * Fração de encolhimento do título: 0 no topo, 1 após rolar
     * {@code rangePx}. Fora do intervalo, satura.
     */
    static float titleFraction(int scrollY, int rangePx) {
        if (rangePx <= 0 || scrollY <= 0) {
            return 0.0f;
        }
        if (scrollY >= rangePx) {
            return 1.0f;
        }
        return (float) scrollY / (float) rangePx;
    }

    /** Escala do título para uma fração de encolhimento (0..1). */
    static float titleScale(float fraction) {
        float f = Math.max(0.0f, Math.min(1.0f, fraction));
        return 1.0f - (1.0f - TITLE_MIN_SCALE) * f;
    }

    /** Opacidade do título para uma fração de encolhimento (0..1). */
    static float titleAlpha(float fraction) {
        float f = Math.max(0.0f, Math.min(1.0f, fraction));
        return 1.0f - (1.0f - TITLE_MIN_ALPHA) * f;
    }

    private boolean shrunk;
    private int accumulated;

    boolean isShrunk() {
        return shrunk;
    }

    /** Volta ao estado expandido (troca de aba, por exemplo). */
    void reset() {
        shrunk = false;
        accumulated = 0;
    }

    /**
     * Registra um evento de rolagem.
     *
     * @param scrollY posição atual da rolagem (px, 0 = topo)
     * @param dy      variação desde o evento anterior (px, positivo = rolou
     *                para baixo, revelando conteúdo abaixo)
     * @return true se a barra deve estar encolhida após este evento
     */
    boolean onScroll(int scrollY, int dy) {
        if (scrollY <= TOP_PX) {
            shrunk = false;
            accumulated = 0;
            return shrunk;
        }
        if (dy > 0) {
            accumulated = Math.max(0, accumulated) + dy;
            if (accumulated >= SHRINK_AFTER_PX) {
                shrunk = true;
                accumulated = 0;
            }
        } else if (dy < 0) {
            accumulated = Math.min(0, accumulated) + dy;
            if (accumulated <= -EXPAND_AFTER_PX) {
                shrunk = false;
                accumulated = 0;
            }
        }
        return shrunk;
    }
}
