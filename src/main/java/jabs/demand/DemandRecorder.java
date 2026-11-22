package jabs.demand;

import jabs.ledgerdata.Block;
import jabs.ledgerdata.BlockWithTx;
import jabs.log.AbstractLogger;
import jabs.simulator.event.BlockFinalizationEvent;
import jabs.simulator.event.Event;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Registro de Theta e da fila (ADR-0012 RM-05/RM-07, sobre a fila do ADR-0013). Grava {@code <prefix>-demanda.csv}
 * (1 linha) ao fim da corrida: {@code ConfRate = N_conf / (t1 - t0)}, com {@code N_conf} = transacoes distintas cujo bloco
 * teve a primeira finalizacao em {@code [t0, t1]} (contador proprio, nao as listas de {@code SimulationMetrics}), e a
 * inclinacao de Q(t) (fila de pendentes, amostrada a cada primeira finalizacao) na SEGUNDA METADE da janela, por minimos
 * quadrados sobre medias de lotes (batch means), com a estatistica t da inclinacao. Criterio (i) do RM-07: {@code SATURATED} se inclinacao > 0 e
 * {@code t > tCritico} (o limiar vem da flag, sem padrao); {@code NOT_SATURATED} caso contrario; {@code NOT_MEASURED} se
 * a segunda metade tem menos de 5 amostras. {@code Theta = ConfRate} so se {@code SATURATED}, senao {@code -1}
 * (sentinela de nao medido, diferente de zero). Premissas declaradas: cada tx entra em UM bloco (a fila a retira), entao N_conf
 * por primeira finalizacao de bloco = tx distintas; Q so e amostrada nas finalizacoes (sem finalizacao nao ha amostra: fila
 * saturada e parada da NOT_MEASURED, nunca SATURATED); t1 = instante do ultimo evento executado (pode passar da duracao);
 * bloco finalizado sem lista de tx => ConfRate = -1 (RM-09). O criterio de platao entre degraus (iii) e da escada, no script.
 */
public final class DemandRecorder extends AbstractLogger {
    private static final int BATCHES = 8;
    private static final int MIN_SAMPLES = 2 * BATCHES;
    private static final int MIN_DISTINCT_TIMES = BATCHES;

    private final DemandSource<?> source;
    private final Path file;
    private final String protocol;
    private final long seed;
    private final double t0;
    private final double tCritical;
    private final Set<Block<?>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<double[]> q = new ArrayList<>(); // {t, Q}, t >= t0
    private long nConf = 0;
    private long nConfTotal = 0;
    private boolean extractionFailed = false; // bloco finalizado sem lista de tx: ConfRate nao medido (RM-09)

    public DemandRecorder(DemandSource<?> source, String prefix, String protocol, long seed, double t0, double tCritical) {
        if (!(t0 >= 0.0) || !(tCritical > 0.0)) {
            throw new IllegalArgumentException("t0 >= 0 e tCritico > 0 obrigatorios");
        }
        this.source = source;
        this.file = Path.of(prefix + "-demanda.csv");
        this.protocol = protocol;
        this.seed = seed;
        this.t0 = t0;
        this.tCritical = tCritical;
    }

    @Override
    public void initialLog() {
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void logBeforeEachEvent(Event event) {
        if (!(event instanceof BlockFinalizationEvent)) {
            return;
        }
        Block<?> b = ((BlockFinalizationEvent) event).getBlock();
        // tempo do simulador no hook; para BlockFinalizationEvent (agendado com atraso 0) e o instante do evento, o mesmo que o
        // Tt do logger usa em logAfterEachEvent
        onFinalized(b, scenario.getSimulator().getSimulationTime());
    }

    /** Primeira finalizacao de {@code b} no instante {@code t} (separado do hook para teste). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    void onFinalized(Block<?> b, double t) {
        if (!seen.add(b)) {
            return;
        }
        if (b instanceof BlockWithTx) {
            nConfTotal += ((BlockWithTx) b).getTxs().size(); // desde o inicio, inclusive antes de t0 (conservacao)
        }
        if (t < t0) {
            return;
        }
        if (b instanceof BlockWithTx) {
            nConf += ((BlockWithTx) b).getTxs().size();
        } else {
            extractionFailed = true;
        }
        q.add(new double[] {t, source.pending()});
    }

    @Override
    public void logAfterEachEvent(Event event) {
    }

    private static int distinctTimes(List<double[]> s) {
        int d = 0;
        double last = Double.NaN;
        for (double[] x : s) { // amostras em ordem de tempo
            if (x[0] != last) {
                d++;
                last = x[0];
            }
        }
        return d;
    }

    /**
     * Regressao linear simples de y em x (n >= 3): {@code out = {inclinacao, t}}, com {@code t = inclinacao / se} e
     * {@code se = sqrt(SSE / (n-2) / Sxx)}. {@code se = 0}: t = +inf se a inclinacao > 0, senao 0. {@code false} se Sxx = 0.
     */
    static boolean regress(double[] x, double[] y, double[] out) {
        int n = x.length;
        double mx = 0, my = 0;
        for (int i = 0; i < n; i++) {
            mx += x[i];
            my += y[i];
        }
        mx /= n;
        my /= n;
        double sxx = 0, sxy = 0;
        for (int i = 0; i < n; i++) {
            sxx += (x[i] - mx) * (x[i] - mx);
            sxy += (x[i] - mx) * (y[i] - my);
        }
        if (!(sxx > 0)) {
            return false;
        }
        double slope = sxy / sxx;
        double sse = 0;
        for (int i = 0; i < n; i++) {
            double r = y[i] - (my + slope * (x[i] - mx));
            sse += r * r;
        }
        double se = Math.sqrt(sse / (n - 2) / sxx);
        out[0] = slope;
        out[1] = se > 0 ? slope / se : (slope > 0 ? Double.POSITIVE_INFINITY : 0.0);
        return true;
    }

    /**
     * Criterio (i) do RM-07 sobre as amostras {@code {t, Q}}. Q e fortemente autocorrelacionada, entao um OLS direto
     * subestima o erro-padrao (falso SATURATED de ~37% numa fila estavel com rho=0,9). Por isso as amostras da SEGUNDA METADE
     * de [t0, t1] ({@code t >= t0 + (t1-t0)/2}) sao agrupadas em {@value #BATCHES} lotes consecutivos de igual contagem
     * (batch means) e a regressao e feita sobre (tempo medio, Q media) dos lotes, com {@value #BATCHES}-2 graus de liberdade.
     * {@code out} recebe {inclinacao em Q/s, t}. {@code SATURATED} se inclinacao > 0 e t > tCritico; {@code NOT_MEASURED} com
     * menos de {@value #MIN_SAMPLES} amostras (por exemplo, fila parada sem finalizacao) ou sem variacao de tempo; senao
     * {@code NOT_SATURATED}. O t e um indicador HEURISTICO, nao um nivel de significancia: o falso SATURATED numa fila estavel varia com a
     * autocorrelacao e o tamanho da amostra (medido: ~0,1% a 8% a t>6 conforme rho 0,5 a 0,97), logo o limiar vale so para o
     * (protocolo, carga, duracao) em que foi calibrado; nao e portavel.
     */
    static String classify(List<double[]> q, double t0, double t1, double tCritical, double[] out) {
        double mid = t0 + (t1 - t0) / 2.0;
        List<double[]> second = new ArrayList<>();
        for (double[] s : q) {
            if (s[0] >= mid) {
                second.add(s);
            }
        }
        int n = second.size();
        if (n < MIN_SAMPLES || distinctTimes(second) < MIN_DISTINCT_TIMES) { // 16 amostras em 2 instantes dariam t = +inf
            return "NOT_MEASURED";
        }
        double[] bx = new double[BATCHES];
        double[] by = new double[BATCHES];
        int[] cnt = new int[BATCHES];
        for (int i = 0; i < n; i++) {
            int k = (int) ((long) i * BATCHES / n);
            bx[k] += second.get(i)[0];
            by[k] += second.get(i)[1];
            cnt[k]++;
        }
        for (int k = 0; k < BATCHES; k++) {
            bx[k] /= cnt[k];
            by[k] /= cnt[k];
        }
        double[] r = new double[2];
        if (!regress(bx, by, r)) {
            return "NOT_MEASURED";
        }
        out[0] = r[0];
        out[1] = r[1];
        return (r[0] > 0 && r[1] > tCritical) ? "SATURATED" : "NOT_SATURATED";
    }

    @Override
    public void finalLog() {
        write(scenario.getSimulator().getSimulationTime());
    }

    /** Grava o -demanda.csv com t1 dado (separado do hook para teste). */
    void write(double t1) {
        double confRate = (t1 > t0) ? nConf / (t1 - t0) : -1.0;
        double[] st = new double[] {Double.NaN, Double.NaN};
        String status = extractionFailed ? "NOT_MEASURED" : classify(q, t0, t1, tCritical, st);
        if (extractionFailed) {
            confRate = -1.0;
        }
        double slope = Double.isNaN(st[0]) ? -1.0 : st[0]; // -1 = nao medido (RM-09), nunca NaN
        double tStat = Double.isNaN(st[1]) ? -1.0 : st[1];
        double theta = status.equals("SATURATED") ? confRate : -1.0;
        double qEnd = source.pending(); // fila FINAL (nao a amostra da ultima finalizacao): Generated = Q_end + Taken
        String header = "Seed,Protocol,WindowStart_s,WindowEnd_s,Generated,Taken,NConf,ConfRate_tx_per_s,Q_end,"
                + "Q_slope_per_s,Q_slope_t,Theta_tx_per_s,ThetaStatus,NConfTotal,TakenNotConfirmed";
        String row = seed + "," + protocol + "," + t0 + "," + t1 + "," + source.getGenerated() + "," + source.getTaken()
                + "," + nConf + "," + confRate + "," + qEnd + "," + slope + "," + tStat + "," + theta + "," + status
                + "," + nConfTotal + "," + (source.getTaken() - nConfTotal);
        try {
            Files.writeString(file, "# Schema: demanda-v2; Generated = Q_end(final) + Taken; TakenNotConfirmed = Taken - NConfTotal = tx tiradas para bloco que NAO finalizou ate o fim (fork perdido, equivocacao ou cauda ainda nao finalizada) - NAO voltam a fila (ADR-0013, declarado); mistura fork perdido, equivocacao e cauda ainda nao finalizada; medido pelo critic em Casper: de 3% a ~10% do Taken conforme intervalo de bloco, taxa e duracao (Parlia 0%); Casper finaliza em rajadas por checkpoint: Theta exige duracao longa; ConfRate=NConf/(t1-t0) (tx distintas, 1a finalizacao em [t0,t1]); "
                    + "Q amostrada a cada 1a finalizacao; saturacao = criterio (i) do RM-07 (inclinacao de Q na 2a metade, "
                    + "t > " + tCritical + "); -1 = nao medido\n" + header + "\n" + row + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("nao gravou " + file, e);
        }
    }
}
