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
 * quadrados, com a estatistica t da inclinacao. Criterio (i) do RM-07: {@code SATURATED} se inclinacao > 0 e
 * {@code t > tCritico} (o limiar vem da flag, sem padrao); {@code NOT_SATURATED} caso contrario; {@code NOT_MEASURED} se
 * a segunda metade tem menos de 5 amostras. {@code Theta = ConfRate} so se {@code SATURATED}, senao {@code -1}
 * (sentinela de nao medido, diferente de zero). O criterio de platao entre degraus (iii) e da escada, no script.
 */
public final class DemandRecorder extends AbstractLogger {
    private static final int MIN_SAMPLES = 5;

    private final DemandSource<?> source;
    private final Path file;
    private final String protocol;
    private final long seed;
    private final double t0;
    private final double tCritical;
    private final Set<Block<?>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<double[]> q = new ArrayList<>(); // {t, Q}, t >= t0
    private long nConf = 0;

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
        double t = scenario.getSimulator().getSimulationTime(); // mesma convencao do Tt do logger
        if (!seen.add(b) || t < t0) {
            return;
        }
        if (b instanceof BlockWithTx) {
            nConf += ((BlockWithTx) b).getTxs().size();
        }
        q.add(new double[] {t, source.pending()});
    }

    @Override
    public void logAfterEachEvent(Event event) {
    }

    /**
     * Criterio (i) do RM-07 sobre as amostras {@code {t, Q}}: regressao linear de Q na SEGUNDA METADE de [t0, t1]
     * ({@code t >= t0 + (t1-t0)/2}); {@code out} recebe {inclinacao, t}. {@code SATURATED} se inclinacao > 0 e t > tCritico;
     * {@code NOT_MEASURED} com menos de {@value #MIN_SAMPLES} amostras ou sem variacao de t; senao {@code NOT_SATURATED}.
     */
    static String classify(List<double[]> q, double t0, double t1, double tCritical, double[] out) {
        double mid = t0 + (t1 - t0) / 2.0;
        List<double[]> second = new ArrayList<>();
        for (double[] s : q) {
            if (s[0] >= mid) {
                second.add(s);
            }
        }
        if (second.size() < MIN_SAMPLES) {
            return "NOT_MEASURED";
        }
        int n = second.size();
        double mx = 0, my = 0;
        for (double[] s : second) {
            mx += s[0];
            my += s[1];
        }
        mx /= n;
        my /= n;
        double sxx = 0, sxy = 0;
        for (double[] s : second) {
            sxx += (s[0] - mx) * (s[0] - mx);
            sxy += (s[0] - mx) * (s[1] - my);
        }
        if (!(sxx > 0)) {
            return "NOT_MEASURED";
        }
        double slope = sxy / sxx;
        double sse = 0;
        for (double[] s : second) {
            double r = s[1] - (my + slope * (s[0] - mx));
            sse += r * r;
        }
        double se = Math.sqrt(sse / (n - 2) / sxx);
        double tStat = se > 0 ? slope / se : (slope > 0 ? Double.POSITIVE_INFINITY : 0.0);
        out[0] = slope;
        out[1] = tStat;
        return (slope > 0 && tStat > tCritical) ? "SATURATED" : "NOT_SATURATED";
    }

    @Override
    public void finalLog() {
        double t1 = scenario.getSimulator().getSimulationTime();
        double confRate = (t1 > t0) ? nConf / (t1 - t0) : -1.0;
        double[] st = new double[] {Double.NaN, Double.NaN};
        String status = classify(q, t0, t1, tCritical, st);
        double slope = st[0];
        double tStat = st[1];
        double theta = status.equals("SATURATED") ? confRate : -1.0;
        double qEnd = q.isEmpty() ? source.pending() : q.get(q.size() - 1)[1];
        String header = "Seed,Protocol,WindowStart_s,WindowEnd_s,Generated,Taken,NConf,ConfRate_tx_per_s,Q_end,"
                + "Q_slope_per_s,Q_slope_t,Theta_tx_per_s,ThetaStatus";
        String row = seed + "," + protocol + "," + t0 + "," + t1 + "," + source.getGenerated() + "," + source.getTaken()
                + "," + nConf + "," + confRate + "," + qEnd + "," + slope + "," + tStat + "," + theta + "," + status;
        try {
            Files.writeString(file, "# Schema: demanda-v1; ConfRate=NConf/(t1-t0) (tx distintas, 1a finalizacao em [t0,t1]); "
                    + "Q amostrada a cada 1a finalizacao; saturacao = criterio (i) do RM-07 (inclinacao de Q na 2a metade, "
                    + "t > " + tCritical + "); -1 = nao medido\n" + header + "\n" + row + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("nao gravou " + file, e);
        }
    }
}
