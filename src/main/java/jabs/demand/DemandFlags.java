package jabs.demand;

import jabs.ledgerdata.TransactionFactory;
import jabs.ledgerdata.pbft.PBFTTx;
import jabs.simulator.Simulator;

import java.util.List;
import java.util.Map;

/**
 * Flags da demanda (ADR-0013), todas opcionais em bloco: nenhuma {@code --demand-*} = sem demanda (saida de sempre).
 * Com {@code --demand-regime} (poisson|mmpp2) sao obrigatorias, sem padrao: {@code --demand-rate-tps} (taxa media, tx/s),
 * {@code --demand-batch-max} (L) e {@code --demand-tx-bytes} (s_tx): obrigatorias com PBFT; em HotStuff/Tendermint
 * o lote e o s_tx vem do config ({@code --hs-*}/{@code --tm-*}) e a flag, se dada, tem de COINCIDIR (senao falha alto). MMPP-2 exige tambem {@code --demand-mmpp-eta},
 * {@code --demand-window-s} e {@code --demand-period-s}. Suporta PBFT, HOTSTUFF e TENDERMINT (Casper e Parlia: S1b).
 */
public final class DemandFlags {
    public static final String[] FLAGS = {"demand-regime", "demand-rate-tps", "demand-batch-max", "demand-tx-bytes",
            "demand-mmpp-eta", "demand-window-s", "demand-period-s", "demand-t0", "demand-sat-t", "demand-tx-gas", "demand-close-time-s"};

    private final boolean mmpp;
    private final double rate;
    private final int batchMax;
    private final int txBytes;
    private final double eta;
    private final double windowS;
    private final double periodS;
    private final double t0;
    private final double satT;
    private final long txGas;
    private final double closeTime; // 0 = sem fechamento por tempo

    private DemandFlags(boolean mmpp, double rate, int batchMax, int txBytes, double eta, double windowS, double periodS,
                        double t0, double satT, long txGas, double closeTime) {
        this.txGas = txGas;
        this.closeTime = closeTime;
        this.t0 = t0;
        this.satT = satT;
        this.mmpp = mmpp;
        this.rate = rate;
        this.batchMax = batchMax;
        this.txBytes = txBytes;
        this.eta = eta;
        this.windowS = windowS;
        this.periodS = periodS;
    }

    /** @return {@code null} se nenhuma flag de demanda foi dada. */
    public static DemandFlags parse(Map<String, String> cli, List<String> protocols) {
        boolean any = false;
        for (String f : FLAGS) {
            any |= cli.containsKey(f);
        }
        if (!any) {
            return null;
        }
        String regime = need(cli, "demand-regime");
        if (!regime.equals("poisson") && !regime.equals("mmpp2")) {
            throw new IllegalArgumentException("--demand-regime deve ser poisson ou mmpp2: '" + regime + "'");
        }
        for (String p : protocols) {
            if (!p.equals("PBFT") && !p.equals("HOTSTUFF") && !p.equals("TENDERMINT") && !p.equals("MCO2")
                    && !p.equals("AMBIFY")) {
                throw new IllegalArgumentException("--demand-regime nao suporta o protocolo " + p
                        + " (so PBFT, HOTSTUFF, TENDERMINT, MCO2 = Casper FFG e AMBIFY = Parlia)");
            }
        }
        boolean mmpp = regime.equals("mmpp2");
        double rate = dbl(cli, "demand-rate-tps");
        boolean eth = protocols.contains("MCO2") || protocols.contains("AMBIFY");
        boolean pbft = protocols.contains("PBFT") || eth; // lote e s_tx vem das flags (nao ha config proprio)
        long gas = eth ? lng(cli, "demand-tx-gas") : -1; // gas constante por tx (Q35), sem padrao
        if (!eth && cli.containsKey("demand-tx-gas")) {
            throw new IllegalArgumentException("--demand-tx-gas so vale com MCO2 ou AMBIFY");
        }
        if (eth && gas < 1) {
            throw new IllegalArgumentException("--demand-tx-gas deve ser >= 1: " + gas);
        }
        // HS/TM usam o lote e o tx-size do proprio config: a flag so e obrigatoria com PBFT e, se dada, tem de coincidir
        int batch = (pbft || cli.containsKey("demand-batch-max")) ? Math.toIntExact(lng(cli, "demand-batch-max")) : -1;
        int txBytes = (pbft || cli.containsKey("demand-tx-bytes")) ? Math.toIntExact(lng(cli, "demand-tx-bytes")) : -1;
        if (!mmpp) {
            for (String f : new String[] {"demand-mmpp-eta", "demand-window-s", "demand-period-s"}) {
                if (cli.containsKey(f)) {
                    throw new IllegalArgumentException("--" + f + " so vale com --demand-regime=mmpp2");
                }
            }
        }
        double eta = mmpp ? dbl(cli, "demand-mmpp-eta") : 0;
        double w = mmpp ? dbl(cli, "demand-window-s") : 0;
        double per = mmpp ? dbl(cli, "demand-period-s") : 0;
        if (mmpp && (!(eta > 0 && eta < 1) || !(w > 0) || !(per > w))) {
            throw new IllegalArgumentException("mmpp2 exige 0<eta<1 e 0<window-s<period-s");
        }
        if (!(rate > 0) || Double.isInfinite(rate) || (batch != -1 && batch < 1) || (txBytes != -1 && txBytes < 1)) {
            throw new IllegalArgumentException("--demand-rate-tps > 0, --demand-batch-max >= 1 e --demand-tx-bytes >= 1");
        }
        if (eth && (double) batch * gas > jabs.network.node.nodes.ethereum.EthereumMinerNode.maximumBlockGas()) {
            throw new IllegalArgumentException("--demand-batch-max=" + batch + " x --demand-tx-gas=" + gas + " = "
                    + ((double) batch * gas) + " excede o limite de gas do bloco ("
                    + jabs.network.node.nodes.ethereum.EthereumMinerNode.maximumBlockGas() + ")");
        }
        double t0 = dbl(cli, "demand-t0");
        double satT = dbl(cli, "demand-sat-t");
        if (!(t0 >= 0) || Double.isInfinite(t0) || !(satT > 0) || Double.isInfinite(satT)) {
            throw new IllegalArgumentException("--demand-t0 >= 0 e --demand-sat-t > 0 (finitos)");
        }
        double close = 0.0;
        if (cli.containsKey("demand-close-time-s")) {
            close = dbl(cli, "demand-close-time-s");
            if (!(close > 0) || Double.isInfinite(close)) {
                throw new IllegalArgumentException("--demand-close-time-s deve ser finito e > 0: " + cli.get("demand-close-time-s"));
            }
        }
        return new DemandFlags(mmpp, rate, batch, txBytes, eta, w, per, t0, satT, gas, close);
    }

    /**
     * Liga a fonte de demanda ao simulador do cenario, ANTES do run. {@code seed} e a semente do trial; o fluxo da
     * demanda usa {@code seed ^ SALT} (proprio).
     *
     * @param protocol    PBFT, HOTSTUFF ou TENDERMINT
     * @param cfgTxBytes  tx-size do config (HS/TM); ignorado no PBFT (usa --demand-tx-bytes)
     * @param cfgBatchMax lote do config (HS/TM); ignorado no PBFT (usa --demand-batch-max)
     */
    public double getT0() {
        return t0;
    }

    /** Liga a fonte E o registro de Theta/fila ({@code <prefix>-demanda.csv}) ao cenario. {@code outputPath}: o csv do protocolo. */
    public void attach(jabs.scenario.AbstractScenario sc, String protocol, long seed, int cfgTxBytes, int cfgBatchMax,
                       String outputPath) {
        DemandSource<?> src = attach(sc.getSimulator(), protocol, seed, cfgTxBytes, cfgBatchMax);
        String prefix = outputPath.endsWith(".csv") ? outputPath.substring(0, outputPath.length() - 4) : outputPath;
        sc.AddNewLogger(new DemandRecorder(src, prefix, protocol, seed, t0, satT));
    }

    public DemandSource<?> attach(Simulator sim, String protocol, long seed, int cfgTxBytes, int cfgBatchMax) {
        long s = seed ^ 0x44454D414E44L;
        DemandSource<?> src;
        switch (protocol) {
            case "PBFT":
                src = build(sim, x -> new PBFTTx(txBytes, 32), batchMax, s);
                break;
            case "MCO2":
            case "AMBIFY":
                src = build(sim, x -> new jabs.ledgerdata.ethereum.EthereumTx(txBytes, txGas), batchMax, s);
                break;
            case "HOTSTUFF":
                coincide(protocol, cfgTxBytes, cfgBatchMax);
                src = build(sim, x -> TransactionFactory.sampleHotStuffTransaction(cfgTxBytes), cfgBatchMax, s);
                break;
            case "TENDERMINT":
                coincide(protocol, cfgTxBytes, cfgBatchMax);
                src = build(sim, x -> TransactionFactory.sampleTendermintTransaction(cfgTxBytes), cfgBatchMax, s);
                break;
            default:
                throw new IllegalArgumentException("demanda nao suporta " + protocol);
        }
        if (closeTime > 0) {
            src.setCloseTime(closeTime);
        }
        src.start();
        return src;
    }

    /** HS/TM usam o lote e o s_tx do config; flag de demanda dada e diferente seria ignorada em silencio: falha alto. */
    private void coincide(String protocol, int cfgTxBytes, int cfgBatchMax) {
        if (batchMax != -1 && batchMax != cfgBatchMax) {
            throw new IllegalArgumentException("--demand-batch-max=" + batchMax + " difere do lote do config de " + protocol
                    + " (" + cfgBatchMax + "): em " + protocol + " o lote vem de --hs-batch-size/--tm-batch-size");
        }
        if (txBytes != -1 && txBytes != cfgTxBytes) {
            throw new IllegalArgumentException("--demand-tx-bytes=" + txBytes + " difere do tx-size do config de " + protocol
                    + " (" + cfgTxBytes + ")");
        }
    }

    private <T extends jabs.ledgerdata.Tx<T>> DemandSource<T> build(Simulator sim, java.util.function.IntFunction<T> f,
                                                                    int l, long seed) {
        return mmpp ? DemandSource.mmpp2(sim, f, l, seed, rate, eta, windowS, periodS)
                : DemandSource.poisson(sim, f, l, seed, rate);
    }

    private static String need(Map<String, String> cli, String f) {
        String v = cli.get(f);
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("demanda exige --" + f + "=valor (sem padrao)");
        }
        return v.trim();
    }

    private static double dbl(Map<String, String> cli, String f) {
        try {
            return Double.parseDouble(need(cli, f));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + f + " invalido: " + cli.get(f), e);
        }
    }

    private static long lng(Map<String, String> cli, String f) {
        try {
            return Long.parseLong(need(cli, f));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + f + " invalido: " + cli.get(f), e);
        }
    }
}
