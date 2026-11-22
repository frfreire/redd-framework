package jabs.log;

/**
 * U_bloco (ADR-0012 RM-04): utilizacao da fila de envio por INTERVALO DE BLOCO, so aritmetica (sem simulador, sem hash, sem
 * aleatoriedade). {@code I_b} e o intervalo entre duas PRIMEIRAS finalizacoes consecutivas dentro da janela; a primeira parte
 * de {@code t0}. Para cada no, {@code U_i(I_b) = (busy_i(fim) - busy_i(inicio)) / |I_b|}; o resumo registrado e o MAXIMO sobre
 * os blocos do maximo sobre os nos (o pico, nao a media).
 *
 * <p>Intervalo de comprimento zero (duas primeiras finalizacoes no mesmo instante) nao e medido: o inicio nao avanca e o tempo
 * acumula no intervalo seguinte. Fora de [0,1] (alem da tolerancia) e erro de instrumentacao e FALHA ALTO.
 */
final class BlockUtilization {
    private static final double TOLERANCE = 1e-9;

    private final double[] busyPrev;
    private double prevTime;
    private double max = -1.0;

    /**
     * @param busyAtT0 tempo ocupado acumulado de cada no em {@code t0} (indexado por NodeID)
     * @param t0       inicio da janela (inicio do primeiro intervalo)
     */
    BlockUtilization(double[] busyAtT0, double t0) {
        this.busyPrev = busyAtT0.clone();
        this.prevTime = t0;
    }

    /**
     * Fecha o intervalo que termina na primeira finalizacao de uma altura.
     *
     * @param now     instante da finalizacao
     * @param busyNow tempo ocupado acumulado de cada no em {@code now}
     * @return {@code true} se o intervalo foi medido; {@code false} se tinha comprimento zero (nao medido)
     */
    boolean onFirstFinalization(double now, double[] busyNow) {
        if (busyNow.length != busyPrev.length) {
            throw new IllegalArgumentException("numero de nos mudou: " + busyNow.length + " != " + busyPrev.length);
        }
        if (now < prevTime) {
            throw new IllegalArgumentException("o tempo andou para tras: " + now + " < " + prevTime);
        }
        if (now == prevTime) {
            return false;
        }
        double length = now - prevTime;
        for (int i = 0; i < busyPrev.length; i++) {
            double ui = (busyNow[i] - busyPrev[i]) / length;
            if (ui < -TOLERANCE || ui > 1.0 + TOLERANCE) {
                throw new IllegalStateException("U_bloco do no " + i + " = " + ui + " fora de [0,1] no intervalo ["
                        + prevTime + ", " + now + "]: integracao do tempo ocupado inconsistente");
            }
            double clamped = Math.min(Math.max(ui, 0.0), 1.0);
            if (clamped > max) {
                max = clamped;
            }
            busyPrev[i] = busyNow[i];
        }
        prevTime = now;
        return true;
    }

    /** Maximo sobre os blocos medidos do maximo sobre os nos; {@code -1.0} se nenhum intervalo foi medido (nao medido, nunca 0). */
    double max() {
        return max;
    }
}
