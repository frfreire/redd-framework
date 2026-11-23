package jabs.demand;

import jabs.consensus.config.HotStuffConsensusConfig;
import jabs.consensus.config.PBFTConsensusConfig;
import jabs.consensus.config.TendermintConsensusConfig;
import jabs.ledgerdata.Block;
import jabs.ledgerdata.BlockWithTx;
import jabs.ledgerdata.Tx;
import jabs.ledgerdata.pbft.PBFTTx;
import jabs.log.AbstractLogger;
import jabs.network.networks.tendermint.TendermintTestConfig;
import jabs.scenario.AbstractScenario;
import jabs.scenario.HotStuffLANScenario;
import jabs.scenario.PBFTLANScenario;
import jabs.scenario.TendermintLANScenario;
import jabs.simulator.Simulator;
import jabs.simulator.event.BlockFinalizationEvent;
import jabs.simulator.event.Event;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Gerador unico + fila (ADR-0013). Valores numericos sao FIXTURES de teste, nao de pesquisa. */
class DemandSourceTest {
    private static final int S_TX = 512; // fixture

    /** Roda o simulador de eventos puro ate {@code t}, sem rede: so a fonte de demanda. */
    private static List<Double> chegadas(DemandSource<PBFTTx> src, Simulator sim, double t) {
        List<Double> out = new ArrayList<>();
        long antes = 0;
        src.start();
        while (sim.isThereMoreEvents() && sim.peekEventTime() < t) {
            sim.executeNextEvent();
            if (src.getGenerated() != antes) {
                antes = src.getGenerated();
                out.add(sim.getSimulationTime());
            }
        }
        return out;
    }

    private static DemandSource<PBFTTx> poisson(Simulator sim, long seed, double rate) {
        return DemandSource.poisson(sim, x -> new PBFTTx(S_TX, 32), 100, seed, rate);
    }

    private static DemandSource<PBFTTx> mmpp(Simulator sim, long seed, double mean) {
        return DemandSource.mmpp2(sim, x -> new PBFTTx(S_TX, 32), 100, seed, mean, 0.5, 2.0, 20.0);
    }

    /** Indice de dispersao (variancia/media) das contagens por janela de {@code w} s. */
    private static double dispersao(List<Double> ts, double total, double w) {
        int k = (int) (total / w);
        double[] c = new double[k];
        for (double t : ts) {
            int i = (int) (t / w);
            if (i < k) {
                c[i]++;
            }
        }
        double m = 0, v = 0;
        for (double x : c) {
            m += x;
        }
        m /= k;
        for (double x : c) {
            v += (x - m) * (x - m);
        }
        return (v / (k - 1)) / m;
    }

    @Test
    void poissonTemATaxaEIndiceDeDispersaoPerto1() {
        List<Double> ts = chegadas(poisson(new Simulator(), 7, 20.0), simDe(), 0); // aquecimento do metodo
        Simulator sim = new Simulator();
        ts = chegadas(poisson(sim, 7, 20.0), sim, 2000.0);
        assertEquals(20.0 * 2000.0, ts.size(), 0.03 * 40000, "media = taxa * tempo (3%)");
        assertEquals(1.0, dispersao(ts, 2000.0, 5.0), 0.15, "Poisson: variancia ~ media");
    }

    private static Simulator simDe() {
        return new Simulator();
    }

    @Test
    void mmpp2TemAMesmaMediaEDispersaoMuitoMaior() {
        Simulator sim = new Simulator();
        List<Double> ts = chegadas(mmpp(sim, 11, 5.0), sim, 20000.0);
        // ~1000 rajadas: desvio padrao teorico da contagem ~3,2% da media; tolerancia ~3 sigma
        assertEquals(5.0 * 20000.0, ts.size(), 0.10 * 100000, "mesma media do Poisson (10% = 3 sigma)");
        assertTrue(dispersao(ts, 20000.0, 2.0) > 3.0, "MMPP-2 de rajada: dispersao >> 1 (Poisson ~ 1)");
    }

    @Test
    void deterministicoPorSementeEIndependenteDeOutrosFluxos() {
        Simulator a = new Simulator();
        Simulator b = new Simulator();
        Simulator c = new Simulator();
        List<Double> ta = chegadas(poisson(a, 5, 10.0), a, 50.0);
        List<Double> tb = chegadas(poisson(b, 5, 10.0), b, 50.0);
        List<Double> tc = chegadas(poisson(c, 6, 10.0), c, 50.0);
        assertEquals(ta, tb, "mesma semente, mesmas chegadas");
        assertNotEquals(ta, tc, "outra semente, outras chegadas");
    }

    @Test
    void filaEFifoRespeitaOMaximoEPodeFicarVazia() {
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> src = poisson(sim, 3, 50.0);
        assertTrue(src.take(10).isEmpty(), "fila vazia devolve conjunto vazio");
        chegadas(src, sim, 5.0);
        long g = src.getGenerated();
        assertTrue(g > 100);
        Set<PBFTTx> lote = src.take(100);
        assertEquals(100, lote.size());
        assertEquals(g - 100, src.pending());
        assertEquals(100, src.getTaken());
        // FIFO: o primeiro tirado tem submissao anterior ao do ultimo
        List<PBFTTx> l = new ArrayList<>(lote);
        double t0 = l.get(0).getArrivalTime();
        double t1 = l.get(99).getArrivalTime();
        assertTrue(t0 <= t1);
        assertThrows(IllegalStateException.class, src::start, "start duas vezes e erro");
    }

    @Test
    void validaParametros() {
        Simulator s = new Simulator();
        assertThrows(IllegalArgumentException.class, () -> DemandSource.poisson(s, x -> new PBFTTx(1, 32), 100, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> DemandSource.poisson(s, x -> new PBFTTx(1, 32), 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> DemandSource.mmpp2(s, x -> new PBFTTx(1, 32), 1, 1, 1, 1.0, 5, 100));
        assertThrows(IllegalArgumentException.class, () -> DemandSource.mmpp2(s, x -> new PBFTTx(1, 32), 1, 1, 1, 0.5, 100, 100));
    }

    // ------------------------------------------------------------------ flags

    @Test
    void flagsOpcionaisEmBlocoSemPadrao() {
        List<String> pbft = List.of("PBFT");
        assertNull(DemandFlags.parse(Map.of(), pbft), "nenhuma flag de demanda = sem demanda");
        Map<String, String> ok = Map.of("demand-regime", "poisson", "demand-rate-tps", "10", "demand-batch-max", "100",
                "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3");
        assertTrue(DemandFlags.parse(ok, pbft) != null);
        for (String falta : ok.keySet()) {
            if (falta.equals("demand-regime")) {
                continue;
            }
            java.util.Map<String, String> m = new java.util.HashMap<>(ok);
            m.remove(falta);
            assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(m, pbft), falta + " ausente");
        }
        java.util.Map<String, String> semRegime = new java.util.HashMap<>(ok);
        semRegime.remove("demand-regime");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(semRegime, pbft));
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(Map.of("demand-regime", "sazonal"), pbft));
        // protocolos sem suporte (S1b) falham alto
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(ok, List.of("PBFT", "POS")));
        // MMPP-2 exige os tres parametros; Poisson recusa os do MMPP-2
        java.util.Map<String, String> mm = new java.util.HashMap<>(ok);
        mm.put("demand-regime", "mmpp2");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(mm, pbft));
        mm.put("demand-mmpp-eta", "0.5");
        mm.put("demand-window-s", "5");
        mm.put("demand-period-s", "100");
        assertTrue(DemandFlags.parse(mm, pbft) != null);
        java.util.Map<String, String> po = new java.util.HashMap<>(ok);
        po.put("demand-window-s", "5");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(po, pbft));
        // HS/TM nao exigem tx-bytes (vem do config)
        java.util.Map<String, String> hs = new java.util.HashMap<>(ok);
        hs.remove("demand-tx-bytes");
        assertTrue(DemandFlags.parse(hs, List.of("HOTSTUFF", "TENDERMINT")) != null);
    }

    // ------------------------------------------------------------------ fim a fim nos tres protocolos

    /** Coleta, por bloco finalizado (1a vez), o tamanho, o numero de transacoes e a soma dos tamanhos delas. */
    private static final class Blocos extends AbstractLogger {
        final java.util.Set<Block> vistos = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        final List<int[]> linhas = new ArrayList<>(); // {size, nTx, somaTx}
        final List<Double> latencias = new ArrayList<>(); // finalizacao - chegada, por tx
        jabs.scenario.AbstractScenario sc;
        final List<Long> gasPorTx = new ArrayList<>();
        boolean todasComChegada = true;
        int geracoesAntigas = 0; // eventos do gerador antigo de tx (devem ser 0 com demanda)

        @Override public void initialLog() { }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void logBeforeEachEvent(Event e) {
            if (e instanceof jabs.simulator.event.TxGenerationProcessRandomNetworkNode) {
                geracoesAntigas++;
            }
            if (e instanceof BlockFinalizationEvent f && f.getBlock() instanceof BlockWithTx bw && vistos.add(f.getBlock())) {
                int soma = 0;
                Set<Tx> txs = bw.getTxs();
                for (Tx t : txs) {
                    soma += t.getSize();
                    latencias.add(sc.getSimulator().getSimulationTime() - t.getArrivalTime());
                    todasComChegada &= !Double.isNaN(t.getArrivalTime());
                    if (t instanceof jabs.ledgerdata.ethereum.EthereumTx) {
                        gasPorTx.add(((jabs.ledgerdata.ethereum.EthereumTx) t).getGas());
                    }
                }
                linhas.add(new int[] {f.getBlock().getSize(), txs.size(), soma});
            }
        }

        @Override public void logAfterEachEvent(Event e) { }

        @Override public void finalLog() { }
    }

    private static Blocos roda(AbstractScenario sc, String proto, DemandFlags d, int cfgTx, int cfgBatch) {
        Blocos b = new Blocos();
        b.sc = sc;
        sc.AddNewLogger(b);
        if (d != null) {
            d.attach(sc.getSimulator(), proto, 1L, cfgTx, cfgBatch);
        }
        try {
            sc.run();
        } catch (IOException ex) {
            throw new AssertionError(ex);
        }
        return b;
    }

    private static void confere(Blocos b, int sTx, int lMax, boolean haBlocoCheio) {
        assertTrue(b.linhas.size() >= 3, "finalizou blocos: " + b.linhas.size());
        boolean algumaTx = false;
        for (int[] l : b.linhas) {
            assertEquals(l[2], l[0], "tamanho do bloco = soma dos tamanhos das tx");
            assertEquals(l[1] * sTx, l[0], "tamanho = nTx * s_tx");
            assertTrue(l[1] <= lMax, "no maximo L tx por bloco: " + l[1]);
            algumaTx |= l[1] > 0;
        }
        assertTrue(algumaTx, "a demanda chegou aos blocos");
        if (haBlocoCheio) {
            assertTrue(b.linhas.stream().anyMatch(l -> l[1] == lMax), "sob carga alta o lote enche (L)");
        }
    }

    private static DemandFlags flags(String regime, double rate, int batch, int txBytes) {
        java.util.Map<String, String> m = new java.util.HashMap<>(Map.of("demand-regime", regime,
                "demand-rate-tps", String.valueOf(rate), "demand-batch-max", String.valueOf(batch),
                "demand-tx-bytes", String.valueOf(txBytes), "demand-t0", "5", "demand-sat-t", "3"));
        if (regime.equals("mmpp2")) {
            m.put("demand-mmpp-eta", "0.5");
            m.put("demand-window-s", "2");
            m.put("demand-period-s", "20");
        }
        return DemandFlags.parse(m, List.of("PBFT", "HOTSTUFF", "TENDERMINT"));
    }

    @Test
    void pbftBlocoEDimensionadoPelaFila() {
        for (String regime : new String[] {"poisson", "mmpp2"}) {
            PBFTLANScenario sc = new PBFTLANScenario("d-pbft", 1L, 4, 30.0);
            sc.setMaxFutureHorizon(1000L);
            sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
            sc.setPbftSignatureSizeBytes(64);
            sc.setPbftMessageOverheadBytes(10);
            confere(roda(sc, "PBFT", flags(regime, 400.0, 20, S_TX), 0, 0), S_TX, 20, true);
        }
    }

    @Test
    void hotstuffBlocoEDimensionadoPelaFila() {
        HotStuffConsensusConfig cfg = HotStuffConsensusConfig.builder()
                .leaderPolicy(HotStuffConsensusConfig.LeaderPolicy.STABLE)
                .signatureMode(HotStuffConsensusConfig.SignatureMode.INDIVIDUAL).messageOverheadBytes(10)
                .voterEncoding(HotStuffConsensusConfig.VoterEncoding.BITMAP).viewTimeoutSeconds(10.0)
                .maxFutureViewHorizon(1000L).batchSize(20).txSizeBytes(S_TX).individualSignatureSizeBytes(64)
                .aggregatedSignatureSizeBytes(96).aggregatedShareSizeBytes(96).build();
        HotStuffLANScenario sc = new HotStuffLANScenario("d-hs", 1L, 4, 30.0, cfg);
        confere(roda(sc, "HOTSTUFF", flags("poisson", 400.0, 20, S_TX), S_TX, 20), S_TX, 20, true);
    }

    @Test
    void tendermintBlocoEDimensionadoPelaFila() {
        TendermintConsensusConfig cfg = TendermintTestConfig.config(); // lote 20, tx 512
        TendermintLANScenario sc = new TendermintLANScenario("d-tm", 1L, 4, 30.0, cfg);
        confere(roda(sc, "TENDERMINT", flags("poisson", 400.0, 20, S_TX), cfg.getTxSizeBytes(), cfg.getBatchSize()),
                cfg.getTxSizeBytes(), cfg.getBatchSize(), true);
    }

    /** O Tt do logger e a finalizacao - CHEGADA (inclui a fila), medido a mao por um logger independente. */
    @Test
    void ttDoLoggerEFinalizacaoMenosChegada(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        PBFTLANScenario sc = new PBFTLANScenario("d-pbft-tt", 1L, 4, 30.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        sc.addMetricsLogger(tmp.resolve("m.csv").toString());
        Blocos b = roda(sc, "PBFT", flags("poisson", 40.0, 20, S_TX), 0, 0);
        double soma = 0;
        for (double l : b.latencias) {
            assertTrue(l > 0, "latencia positiva");
            soma += l;
        }
        assertTrue(b.latencias.size() > 50);
        assertEquals(b.latencias.size(), sc.getMetrics().getConfirmationLatencies().size(), "toda tx medida, sem estimativa");
        assertEquals(soma / b.latencias.size(), sc.getMetrics().getAverageTransactionConfirmationLatency(), 1e-9);
    }

    private static HotStuffConsensusConfig hsCfg() {
        return HotStuffConsensusConfig.builder()
                .leaderPolicy(HotStuffConsensusConfig.LeaderPolicy.STABLE)
                .signatureMode(HotStuffConsensusConfig.SignatureMode.INDIVIDUAL).messageOverheadBytes(10)
                .voterEncoding(HotStuffConsensusConfig.VoterEncoding.BITMAP).viewTimeoutSeconds(10.0)
                .maxFutureViewHorizon(1000L).batchSize(20).txSizeBytes(S_TX).individualSignatureSizeBytes(64)
                .aggregatedSignatureSizeBytes(96).aggregatedShareSizeBytes(96).build();
    }

    /** Taxa baixa em HotStuff e Tendermint: blocos parciais (um lote cheio nao seria a fila). */
    @Test
    void hotstuffETendermintComTaxaBaixaTemBlocosParciais() {
        Blocos hs = roda(new HotStuffLANScenario("d-hs-b", 1L, 4, 30.0, hsCfg()), "HOTSTUFF",
                flags("poisson", 2.0, 20, S_TX), S_TX, 20);
        assertTrue(hs.linhas.size() >= 3 && hs.linhas.stream().allMatch(l -> l[1] < 20 && l[1] * S_TX == l[0]), "HS parcial");
        TendermintConsensusConfig tc = TendermintTestConfig.config();
        Blocos tm = roda(new TendermintLANScenario("d-tm-b", 1L, 4, 30.0, tc), "TENDERMINT",
                flags("poisson", 2.0, 20, S_TX), tc.getTxSizeBytes(), tc.getBatchSize());
        assertTrue(tm.linhas.size() >= 3 && tm.linhas.stream().allMatch(l -> l[1] < 20 && l[1] * S_TX == l[0]), "TM parcial");
    }

    /** Bloco logado na entrega de PRE_PREPARE do bizantino. */
    private static final class PrePrepares extends AbstractLogger {
        final java.util.Map<Integer, List<jabs.ledgerdata.Block<?>>> porAltura = new java.util.TreeMap<>();

        @Override public void initialLog() { }

        @Override
        public void logBeforeEachEvent(Event e) {
            if (e instanceof jabs.simulator.event.PacketDeliveryEvent pd
                    && pd.packet.getFrom().getNodeID() <= 2 && pd.packet.getFrom().getNodeID() >= 1
                    && pd.packet.getMessage() instanceof jabs.network.message.VoteMessage vm
                    && vm.getVote() instanceof jabs.ledgerdata.pbft.PBFTBlockVote<?> bv
                    && bv.getVoteType() == jabs.ledgerdata.pbft.PBFTBlockVote.VoteType.PRE_PREPARE) {
                List<jabs.ledgerdata.Block<?>> l = porAltura.computeIfAbsent(bv.getBlock().getHeight(), k -> new ArrayList<>());
                if (l.stream().noneMatch(x -> x == bv.getBlock())) {
                    l.add(bv.getBlock());
                }
            }
        }

        @Override public void logAfterEachEvent(Event e) { }

        @Override public void finalLog() { }
    }

    /** Equivocacao com demanda: o bloco real leva as tx da fila; o conflitante tem o MESMO tamanho e NENHUMA tx (nao drena). */
    @Test
    void equivocacaoComDemandaNaoDrenaAFilaNoConflitante() throws Exception {
        jabs.config.ByzantineConfig cfg = new jabs.config.ByzantineConfig(7, Set.of(1, 2), "EQUIVOCATION", 1L);
        jabs.scenario.ArqReddVotingScenario s = new jabs.scenario.ArqReddVotingScenario("d-eq", 1L, 7, 30.0, cfg);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING);
        s.setPbftSignatureSizeBytes(64);
        s.setPbftMessageOverheadBytes(10);
        PrePrepares pp = new PrePrepares();
        s.AddNewLogger(pp);
        flags("poisson", 5000.0, 20, S_TX).attach(s.getSimulator(), "PBFT", 1L, 0, 0);
        s.run();
        int alturasComPar = 0;
        int comTx = 0;
        for (List<jabs.ledgerdata.Block<?>> l : pp.porAltura.values()) {
            if (l.size() != 2) {
                continue;
            }
            alturasComPar++;
            @SuppressWarnings({"rawtypes", "unchecked"})
            int n0 = ((BlockWithTx) l.get(0)).getTxs().size();
            @SuppressWarnings({"rawtypes", "unchecked"})
            int n1 = ((BlockWithTx) l.get(1)).getTxs().size();
            assertEquals(l.get(0).getSize(), l.get(1).getSize(), "mesmo tamanho");
            assertTrue(n0 == 0 || n1 == 0, "no maximo um dos dois leva tx: " + n0 + "/" + n1);
            comTx += (n0 > 0 || n1 > 0) ? 1 : 0;
        }
        assertTrue(alturasComPar >= 1 && comTx >= 1, "houve equivocacao observada com tx: " + alturasComPar + "/" + comTx);
    }

    // ------------------------------------------------------------------ Theta e fila (S2)

    private static java.util.Map<String, String> corrida(java.nio.file.Path dir, double rate, double tCrit) throws Exception {
        PBFTLANScenario sc = new PBFTLANScenario("d-theta", 1L, 4, 40.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        java.util.Map<String, String> m = new java.util.HashMap<>(Map.of("demand-regime", "poisson",
                "demand-rate-tps", String.valueOf(rate), "demand-batch-max", "20", "demand-tx-bytes", "512",
                "demand-t0", "10", "demand-sat-t", String.valueOf(tCrit)));
        DemandFlags.parse(m, List.of("PBFT")).attach(sc, "PBFT", 1L, 0, 0, dir.resolve("r.csv").toString());
        sc.run();
        List<String> l = Files.readAllLines(dir.resolve("r-demanda.csv"));
        String[] h = l.get(1).split(",");
        String[] v = l.get(2).split(",");
        java.util.Map<String, String> out = new java.util.HashMap<>();
        for (int i = 0; i < h.length; i++) {
            out.put(h[i], v[i]);
        }
        return out;
    }

    @Test
    void thetaSoSobSaturacao(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        java.util.Map<String, String> baixa = corrida(Files.createDirectories(tmp.resolve("a")), 5.0, 3.0);
        assertEquals("NOT_SATURATED", baixa.get("ThetaStatus"));
        assertEquals("-1.0", baixa.get("Theta_tx_per_s"), "nao saturada: Theta = -1 (nao medido), nunca o ConfRate");
        assertEquals(5.0, Double.parseDouble(baixa.get("ConfRate_tx_per_s")), 1.0, "ConfRate ~ lambda abaixo da capacidade");
        java.util.Map<String, String> alta = corrida(Files.createDirectories(tmp.resolve("b")), 3000.0, 3.0);
        java.util.Map<String, String> maisAlta = corrida(Files.createDirectories(tmp.resolve("c")), 6000.0, 3.0);
        assertEquals("SATURATED", alta.get("ThetaStatus"));
        assertEquals("SATURATED", maisAlta.get("ThetaStatus"));
        double th1 = Double.parseDouble(alta.get("Theta_tx_per_s"));
        double th2 = Double.parseDouble(maisAlta.get("Theta_tx_per_s"));
        assertTrue(th1 > 0 && th1 < 3000.0, "Theta abaixo da demanda: " + th1);
        assertEquals(th1, th2, 0.05 * th1, "duplicar lambda nao muda Theta (VT-08)");
        assertTrue(Double.parseDouble(alta.get("Q_slope_per_s")) > 0, "Q cresce");
        assertEquals(Double.parseDouble(alta.get("ConfRate_tx_per_s")), th1, 0.0);
        assertTrue(Long.parseLong(alta.get("NConf")) <= Long.parseLong(alta.get("Taken")), "confirmadas <= tiradas");
    }

    @Test
    void flagsDeThetaSaoObrigatorias() {
        java.util.Map<String, String> ok = new java.util.HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "10",
                "demand-batch-max", "100", "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3"));
        assertTrue(DemandFlags.parse(ok, List.of("PBFT")) != null);
        for (String f : new String[] {"demand-t0", "demand-sat-t"}) {
            java.util.Map<String, String> m = new java.util.HashMap<>(ok);
            m.remove(f);
            assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(m, List.of("PBFT")), f);
        }
        ok.put("demand-sat-t", "0");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(ok, List.of("PBFT")));
    }

    private static List<double[]> serie(double t0, double t1, int n, java.util.function.DoubleUnaryOperator f) {
        List<double[]> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double t = t0 + (t1 - t0) * i / (n - 1);
            l.add(new double[] {t, f.applyAsDouble(t)});
        }
        return l;
    }

    @Test
    void criterioDeSaturacaoSobDadosControlados() {
        double[] st = new double[2];
        java.util.Random r = new java.util.Random(1);
        // cresce com ruido: saturada, inclinacao ~ 2
        assertEquals("SATURATED", DemandRecorder.classify(serie(0, 100, 60, t -> 2 * t + r.nextGaussian()), 0, 100, 3.0, st));
        assertEquals(2.0, st[0], 0.1);
        // plana com ruido: nao saturada
        assertEquals("NOT_SATURATED", DemandRecorder.classify(serie(0, 100, 60, t -> 50 + r.nextGaussian()), 0, 100, 3.0, st));
        // decresce forte: |t| enorme mas inclinacao negativa -> nao saturada
        assertEquals("NOT_SATURATED", DemandRecorder.classify(serie(0, 100, 60, t -> 500 - 2 * t + r.nextGaussian()), 0, 100, 3.0, st));
        // so a PRIMEIRA metade cresce (transiente); a segunda e plana -> nao saturada
        assertEquals("NOT_SATURATED", DemandRecorder.classify(serie(0, 100, 60, t -> t < 50 ? 10 * t : 500 + r.nextGaussian()), 0, 100, 3.0, st));
        // limiar: a mesma serie e saturada com tCritico baixo e nao saturada com tCritico acima do t medido
        List<double[]> m = serie(0, 100, 60, t -> 0.05 * t + 3 * r.nextGaussian());
        DemandRecorder.classify(m, 0, 100, 3.0, st);
        double tm = st[1];
        assertTrue(tm > 0 && Double.isFinite(tm));
        assertEquals("SATURATED", DemandRecorder.classify(m, 0, 100, tm * 0.99, st));
        assertEquals("NOT_SATURATED", DemandRecorder.classify(m, 0, 100, tm * 1.01, st));
        // poucas amostras na segunda metade: nao medido (nunca um veredito)
        assertEquals("NOT_MEASURED", DemandRecorder.classify(serie(50, 100, 15, t -> 10 * t), 0, 100, 3.0, st));
        assertEquals("SATURATED", DemandRecorder.classify(serie(50, 100, 16, t -> 10 * t + r.nextGaussian()), 0, 100, 3.0, st));
        // t constante (sem variacao de tempo): nao medido
        assertEquals("NOT_MEASURED", DemandRecorder.classify(java.util.Collections.nCopies(10, new double[] {60, 5}), 0, 100, 3.0, st));
    }

    // ------------------------------------------------------------------ rodada 1 do critic

    /** Media do MMPP-2 = media do Poisson a ~1,5% (4 sementes x 200000 s) e dispersao igual a teoria fechada do MMPP-2. */
    @Test
    void mmpp2MediaEDispersaoConferemComATeoria() {
        double soma = 0;
        double idc2 = 0;
        double idc20 = 0;
        int seeds = 4;
        for (long s = 1; s <= seeds; s++) {
            Simulator sim = new Simulator();
            List<Double> ts = chegadas(mmpp(sim, 100 + s, 5.0), sim, 200000.0);
            soma += ts.size() / 200000.0;
            idc2 += dispersao(ts, 200000.0, 2.0);
            idc20 += dispersao(ts, 200000.0, 20.0);
        }
        assertEquals(5.0, soma / seeds, 5.0 * 0.015, "media = media do Poisson (1,5%)");
        assertEquals(13.68, idc2 / seeds, 13.68 * 0.08, "IDC(2 s) do MMPP-2 pela teoria fechada");
        assertEquals(30.12, idc20 / seeds, 30.12 * 0.08, "IDC(20 s) do MMPP-2 pela teoria fechada");
    }

    /** A chegada e o instante de GERACAO, medido por fora (a fabrica roda no instante da chegada). */
    @Test
    void chegadaEOInstanteDeGeracaoMedidoPorFora() {
        Simulator sim = new Simulator();
        java.util.Map<PBFTTx, Double> geracao = new java.util.IdentityHashMap<>();
        DemandSource<PBFTTx> src = DemandSource.poisson(sim, x -> {
            PBFTTx tx = new PBFTTx(S_TX, 32);
            geracao.put(tx, sim.getSimulationTime());
            return tx;
        }, 100, 9L, 30.0);
        chegadas(src, sim, 20.0);
        Set<PBFTTx> tirados = src.take(50);
        assertEquals(50, tirados.size());
        for (PBFTTx tx : tirados) {
            assertEquals(geracao.get(tx), tx.getArrivalTime(), 0.0, "chegada = instante de geracao, nao o do take");
            assertTrue(tx.getArrivalTime() < sim.getSimulationTime(), "tirada depois de chegar (espera na fila)");
        }
    }

    /** O fluxo da demanda usa semente ^ sal: a mesma semente SEM o sal da outra sequencia. */
    @Test
    void fluxoUsaSementeComSal() {
        Simulator a = new Simulator();
        java.util.Map<String, String> m = new java.util.HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "10",
                "demand-batch-max", "20", "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3"));
        DemandSource<?> viaFlags = DemandFlags.parse(m, List.of("PBFT")).attach(a, "PBFT", 7L, 0, 0);
        while (a.peekEventTime() < 30.0) {
            a.executeNextEvent();
        }
        Simulator b = new Simulator();
        DemandSource<PBFTTx> manual = DemandSource.poisson(b, x -> new PBFTTx(512, 32), 20, 7L ^ 0x44454D414E44L, 10.0);
        manual.start();
        while (b.peekEventTime() < 30.0) {
            b.executeNextEvent();
        }
        assertEquals(manual.getGenerated(), viaFlags.getGenerated(), "mesma sequencia com semente ^ sal");
        Simulator c = new Simulator();
        DemandSource<PBFTTx> semSal = DemandSource.poisson(c, x -> new PBFTTx(512, 32), 20, 7L, 10.0);
        semSal.start();
        while (c.peekEventTime() < 30.0) {
            c.executeNextEvent();
        }
        assertNotEquals(manual.getGenerated(), semSal.getGenerated(), "sem o sal a sequencia e outra");
    }

    /** Estado inicial do MMPP-2 sorteado da distribuicao estacionaria: P(rajada) = W/P = 0,1. */
    @Test
    void estadoInicialEEstacionario() {
        int rajada = 0;
        int n = 20000;
        for (long s = 0; s < n; s++) {
            if (DemandSource.mmpp2(new Simulator(), x -> new PBFTTx(1, 32), 1, s * 2654435761L + 12345L, 1.0, 0.5, 2.0, 20.0).inBurst()) {
                rajada++;
            }
        }
        assertEquals(0.10, rajada / (double) n, 0.01);
    }

    @Test
    void flagsDeHsETmCoincidemComOConfigECastNaoTrunca() {
        java.util.Map<String, String> m = new java.util.HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "10",
                "demand-batch-max", "10", "demand-t0", "5", "demand-sat-t", "3"));
        DemandFlags f = DemandFlags.parse(m, List.of("HOTSTUFF"));
        assertThrows(IllegalArgumentException.class, () -> f.attach(new Simulator(), "HOTSTUFF", 1L, 512, 20),
                "lote da flag diferente do config seria ignorado em silencio");
        java.util.Map<String, String> tx = new java.util.HashMap<>(m);
        tx.remove("demand-batch-max");
        tx.put("demand-tx-bytes", "256");
        DemandFlags ft = DemandFlags.parse(tx, List.of("TENDERMINT"));
        assertThrows(IllegalArgumentException.class, () -> ft.attach(new Simulator(), "TENDERMINT", 1L, 512, 20),
                "tx-bytes da flag diferente do config seria ignorado em silencio");
        m.put("demand-batch-max", "4294967297");
        assertThrows(ArithmeticException.class, () -> DemandFlags.parse(m, List.of("PBFT", "HOTSTUFF")));
        m.remove("demand-batch-max");
        assertTrue(DemandFlags.parse(m, List.of("HOTSTUFF")) != null, "sem PBFT o lote vem do config");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(m, List.of("PBFT")), "com PBFT e obrigatoria");
    }

    /** Equivocacao do Tendermint com demanda: o conflitante tem o MESMO tamanho e nenhuma tx (nao drena a fila). */
    @Test
    void equivocacaoDoTendermintComDemandaNaoDrenaAFilaNoConflitante() throws Exception {
        TendermintConsensusConfig cfg = TendermintTestConfig.config();
        jabs.config.ByzantineConfig byz = new jabs.config.ByzantineConfig(4, Set.of(1), "EQUIVOCATION", 1L);
        TendermintLANScenario sc = new TendermintLANScenario("d-tm-eq", 1L, 4, 20.0, cfg, byz);
        final java.util.Map<Integer, List<jabs.ledgerdata.Block<?>>> porAltura = new java.util.TreeMap<>();
        sc.AddNewLogger(new AbstractLogger() {
            @Override public void initialLog() { }

            @Override
            public void logBeforeEachEvent(Event e) {
                if (e instanceof jabs.simulator.event.PacketDeliveryEvent pd
                        && pd.packet.getFrom().getNodeID() == 1
                        && pd.packet.getMessage() instanceof jabs.network.message.TendermintProposalMessage pm) {
                    List<jabs.ledgerdata.Block<?>> l = porAltura.computeIfAbsent(pm.getBlock().getHeight(), k -> new ArrayList<>());
                    if (l.stream().noneMatch(x -> x == pm.getBlock())) {
                        l.add(pm.getBlock());
                    }
                }
            }

            @Override public void logAfterEachEvent(Event e) { }

            @Override public void finalLog() { }
        });
        flags("poisson", 5000.0, 20, S_TX).attach(sc.getSimulator(), "TENDERMINT", 1L, cfg.getTxSizeBytes(), cfg.getBatchSize());
        sc.run();
        // Cada bloco proposto pelo bizantino e REAL (tem tx: tamanho = nTx * s_tx) ou ALTERNATIVO (0 tx, tamanho do real).
        // Um alternativo que drenasse a fila teria nTx > 0 com tamanho != nTx * s_tx.
        int reais = 0;
        int alternativos = 0;
        for (List<jabs.ledgerdata.Block<?>> l : porAltura.values()) {
            for (jabs.ledgerdata.Block<?> blk : l) {
                @SuppressWarnings({"rawtypes", "unchecked"})
                int n = ((BlockWithTx) blk).getTxs().size();
                if (n > 0) {
                    assertEquals(n * S_TX, blk.getSize(), "bloco com tx: tamanho = nTx * s_tx");
                    reais++;
                } else if (blk.getSize() > 0) {
                    alternativos++;
                }
            }
        }
        assertTrue(reais >= 1 && alternativos >= 1, "real e alternativo observados: " + reais + "/" + alternativos
                + " alturas=" + porAltura.keySet());
    }

    /** Sob demanda o cabecalho do CSV do PBFT nao diz mais "Tt nao medido" e o Tt e medido (> 0). */
    @Test
    void pbftComDemandaTemTtMedidoNoCsv(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        jabs.example.MVPComparison.main(new String[] {"--protocols=PBFT", "--validators=4", "--trials=1", "--duration=30",
                "--seed=1", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=64",
                "--pbft-message-overhead=10", "--n-semantics=nodes", "--demand-regime=poisson", "--demand-rate-tps=50",
                "--demand-batch-max=20", "--demand-tx-bytes=512", "--demand-sat-t=3", "--demand-t0=5",
                "--output=" + tmp.resolve("o"), "--csv-out=" + tmp.resolve("o/r.csv")});
        String csv = Files.readString(tmp.resolve("o/r.csv"));
        assertTrue(csv.contains("Tt medido"), "cabecalho declara o Tt medido");
        assertTrue(!csv.contains("NAO MEDIDO: o PBFT puro nao tem gerador"), "nao afirma o contrario");
        String linha = csv.lines().filter(l -> l.startsWith("PBFT")).findFirst().orElseThrow();
        String[] c = linha.split(";");
        assertTrue(Double.parseDouble(c[c.length - 2].replace(',', '.')) > 0.0, "Tt_avg > 0: " + linha);
    }

    /** Oraculo do t calculado a mao: y = [1,2,2,4,3,5,6,6] em x = 1..8: inclinacao 0,75, SSE 2,25, t = 7,9373 (6 gl). */
    @Test
    void regressaoConfereComOCalculoAMao() {
        double[] x = {1, 2, 3, 4, 5, 6, 7, 8};
        double[] y = {1, 2, 2, 4, 3, 5, 6, 6};
        double[] out = new double[2];
        assertTrue(DemandRecorder.regress(x, y, out));
        assertEquals(0.75, out[0], 1e-12);
        assertEquals(7.9373, out[1], 1e-3);
        // serie perfeitamente linear: se = 0 -> t = +inf com inclinacao positiva, e 0 com inclinacao nula/negativa
        double[] lin = {2, 4, 6, 8, 10, 12, 14, 16};
        assertTrue(DemandRecorder.regress(x, lin, out));
        assertEquals(Double.POSITIVE_INFINITY, out[1]);
        double[] plana = {5, 5, 5, 5, 5, 5, 5, 5};
        assertTrue(DemandRecorder.regress(x, plana, out));
        assertEquals(0.0, out[1], 0.0);
        double[] desce = {16, 14, 12, 10, 8, 6, 4, 2};
        assertTrue(DemandRecorder.regress(x, desce, out));
        assertEquals(0.0, out[1], 0.0);
        assertTrue(!DemandRecorder.regress(new double[] {3, 3, 3}, new double[] {1, 2, 3}, out), "sem variacao de x");
    }

    /** t exatamente no limiar nao satura (estritamente maior): fila linear perfeita de t infinito satura com qualquer limiar. */
    @Test
    void filaLinearPerfeitaSaturaEFronteiraEEstrita() {
        double[] st = new double[2];
        List<double[]> linear = serie(0, 100, 64, t -> 3 * t);
        assertEquals("SATURATED", DemandRecorder.classify(linear, 0, 100, 1e9, st));
        assertTrue(st[1] > 1e9, "t enorme numa serie linear (se ~ 0)");
        List<double[]> m = serie(0, 100, 64, t -> 0.05 * t + 2 * new java.util.Random((long) (t * 1000)).nextGaussian());
        DemandRecorder.classify(m, 0, 100, 3.0, st);
        assertEquals("NOT_SATURATED", DemandRecorder.classify(m, 0, 100, st[1], st), "t == limiar nao satura");
    }

    /** Fila ESTAVEL autocorrelacionada (rho = 0,9): o criterio quase nunca declara saturada (era ~37% com OLS direto a t>3; o limiar t=6 e o que o piloto deve CALIBRAR contra a taxa de falso positivo de fila estavel). */
    @Test
    void filaEstavelAutocorrelacionadaNaoSatura() {
        java.util.Random r = new java.util.Random(42);
        int falsos = 0;
        int reps = 400;
        double[] st = new double[2];
        for (int k = 0; k < reps; k++) {
            List<double[]> q = new ArrayList<>();
            int fila = 0;
            for (int i = 0; i < 600; i++) {
                fila += (r.nextDouble() < 0.45 ? 1 : 0) - (r.nextDouble() < 0.5 ? 1 : 0);
                fila = Math.max(fila, 0);
                q.add(new double[] {i, fila});
            }
            if (DemandRecorder.classify(q, 0, 600, 6.0, st).equals("SATURATED")) {
                falsos++;
            }
        }
        assertTrue(falsos / (double) reps < 0.08, "falso SATURATED em fila estavel: " + falsos + "/" + reps);
        // e uma fila que de fato cresce (deriva +0,2/amostra) e detectada
        int verdadeiros = 0;
        for (int k = 0; k < 100; k++) {
            List<double[]> q = new ArrayList<>();
            double fila = 0;
            for (int i = 0; i < 600; i++) {
                fila += (r.nextDouble() < 0.7 ? 1 : 0) - (r.nextDouble() < 0.5 ? 1 : 0);
                q.add(new double[] {i, fila});
            }
            if (DemandRecorder.classify(q, 0, 600, 6.0, st).equals("SATURATED")) {
                verdadeiros++;
            }
        }
        assertTrue(verdadeiros >= 90, "fila crescente detectada: " + verdadeiros + "/100");
    }

    /** Bloco finalizado sem lista de tx: ConfRate, Theta e status ficam nao medidos (RM-09), nunca ConfRate = 0. */
    @Test
    void blocoSemListaDeTxDaConfRateNaoMedido(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        Simulator sim = new Simulator();
        DemandRecorder rec = new DemandRecorder(poisson(sim, 1, 1.0), tmp.resolve("x").toString(), "PBFT", 1L, 0.0, 3.0);
        rec.onFinalized(new jabs.ledgerdata.pbft.PBFTBlock(100, 1, 0.0, null, null), 5.0);
        rec.write(100.0);
        String[] h = Files.readAllLines(tmp.resolve("x-demanda.csv")).get(1).split(",");
        String[] v = Files.readAllLines(tmp.resolve("x-demanda.csv")).get(2).split(",");
        java.util.Map<String, String> m = new java.util.HashMap<>();
        for (int i = 0; i < h.length; i++) {
            m.put(h[i], v[i]);
        }
        assertEquals("-1.0", m.get("ConfRate_tx_per_s"));
        assertEquals("-1.0", m.get("Theta_tx_per_s"));
        assertEquals("NOT_MEASURED", m.get("ThetaStatus"));
    }

    /** 16 amostras em 2 instantes distintos nao bastam (daria t = +inf): nao medido. */
    @Test
    void amostrasEmPoucosInstantesNaoSaoMedidas() {
        List<double[]> q = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            q.add(new double[] {i < 8 ? 60.0 : 90.0, i < 8 ? 5.0 : 9.0});
        }
        assertEquals("NOT_MEASURED", DemandRecorder.classify(q, 0, 100, 3.0, new double[2]));
    }

    // ------------------------------------------------------------------ S1b: Casper (MCO2) e Parlia (AMBIFY)

    private static DemandFlags flagsEth(String proto, double rate, int batch, long gas) {
        java.util.Map<String, String> m = new java.util.HashMap<>(Map.of("demand-regime", "poisson",
                "demand-rate-tps", String.valueOf(rate), "demand-batch-max", String.valueOf(batch),
                "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3", "demand-tx-gas", String.valueOf(gas)));
        return DemandFlags.parse(m, List.of(proto));
    }

    @Test
    void flagsDeGasSoParaCasperEParlia() {
        java.util.Map<String, String> base = new java.util.HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "10",
                "demand-batch-max", "20", "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3"));
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(base, List.of("MCO2")), "gas obrigatorio sem padrao");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(base, List.of("AMBIFY")));
        java.util.Map<String, String> comGas = new java.util.HashMap<>(base);
        comGas.put("demand-tx-gas", "21000");
        assertTrue(DemandFlags.parse(comGas, List.of("MCO2")) != null);
        assertTrue(DemandFlags.parse(comGas, List.of("AMBIFY")) != null);
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(comGas, List.of("PBFT")), "gas so vale em MCO2/AMBIFY");
        comGas.put("demand-tx-gas", "0");
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(comGas, List.of("MCO2")));
        assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(base, List.of("TREE")), "TREE/outros nao suportados");
    }

    private static void confereEth(Blocos b, int lMax, long gas) {
        assertTrue(b.linhas.size() >= 2, "finalizou blocos: " + b.linhas.size());
        boolean algumaTx = false;
        for (int[] l : b.linhas) {
            assertTrue(l[1] <= lMax, "no maximo L tx por bloco: " + l[1]);
            assertTrue(l[2] == l[1] * S_TX, "soma dos tamanhos das tx = nTx * s_tx");
            algumaTx |= l[1] > 0;
        }
        assertTrue(algumaTx, "a demanda chegou aos blocos");
        assertTrue(b.todasComChegada, "toda tx de bloco veio da demanda (gerador antigo desligado)");
        assertEquals(0, b.geracoesAntigas, "o gerador antigo de tx nao roda com demanda");
        assertTrue(b.gasPorTx.stream().allMatch(g -> g == gas), "gas constante por tx");
    }

    @Test
    void casperBlocoVemDaFilaEOGeradorAntigoNaoRoda() {
        jabs.scenario.CasperEthereumNetworkScenario sc = new jabs.scenario.CasperEthereumNetworkScenario("d-casper", 3L, 800.0, 12.0, 4, 6, 20);
        Blocos b = roda(sc, "MCO2", flagsEth("MCO2", 3.0, 25, 21000L), 0, 0);
        confereEth(b, 25, 21000L);
    }

    @Test
    void parliaBlocoVemDaFilaEOGeradorAntigoNaoRoda() {
        jabs.scenario.ParliaBSCNetworkScenario sc = new jabs.scenario.ParliaBSCNetworkScenario("d-parlia", 1L, 90.0, 3.0, 3, 21, 4, 8);
        Blocos b = roda(sc, "AMBIFY", flagsEth("AMBIFY", 5.0, 25, 21000L), 0, 0);
        confereEth(b, 25, 21000L);
    }

    @Test
    void loteQueEstouraOGasDoBlocoFalhaAlto() {
        jabs.scenario.ParliaBSCNetworkScenario sc = new jabs.scenario.ParliaBSCNetworkScenario("d-parlia-gas", 1L, 90.0, 3.0, 3, 21, 4, 8);
        // L=1000 tx x 21000 gas = 21M > 12,5M do bloco; a taxa enche a fila e o lote nao cabe
        assertThrows(Exception.class, () -> roda(sc, "AMBIFY", flagsEth("AMBIFY", 2000.0, 1000, 21000L), 0, 0));
    }

    // ------------------------------------------------------------------ S1b, rodada 2

    private static java.util.Map<String, String> demandaCsv(java.nio.file.Path dir) throws Exception {
        java.nio.file.Path f;
        try (java.util.stream.Stream<java.nio.file.Path> s = Files.walk(dir)) {
            f = s.filter(p -> p.getFileName().toString().endsWith("-demanda.csv")).findFirst().orElseThrow();
        }
        List<String> l = Files.readAllLines(f).stream().filter(x -> !x.startsWith("#")).toList();
        String[] h = l.get(0).split(",");
        String[] v = l.get(1).split(",");
        java.util.Map<String, String> m = new java.util.HashMap<>();
        for (int i = 0; i < h.length; i++) {
            m.put(h[i], v[i]);
        }
        return m;
    }

    private static String[] cliEth(String proto, java.nio.file.Path tmp, String dur, String... extra) {
        List<String> a = new ArrayList<>(List.of("--protocols=" + proto, "--validators=10", "--trials=1", "--duration=" + dur,
                "--seed=1", "--n-semantics=nodes", "--demand-regime=poisson", "--demand-rate-tps=3", "--demand-batch-max=25",
                "--demand-tx-bytes=512", "--demand-sat-t=3", "--demand-t0=5", "--demand-tx-gas=21000",
                "--output=" + tmp.resolve("o"), "--csv-out=" + tmp.resolve("o/r.csv")));
        a.addAll(List.of(extra));
        return a.toArray(new String[0]);
    }

    /** Pela CLI, MCO2 e AMBIFY ligam a demanda (a ligacao do MVPComparison), gravam o -demanda.csv e a contabilidade fecha. */
    @Test
    void casperEParliaPelaCliGravamDemandaEConservam(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        for (String[] caso : new String[][] {{"MCO2", "800"}, {"AMBIFY", "90"}}) {
            java.nio.file.Path d = Files.createDirectories(tmp.resolve(caso[0]));
            jabs.example.MVPComparison.main(cliEth(caso[0], d, caso[1]));
            java.util.Map<String, String> m = demandaCsv(d);
            long gerado = Long.parseLong(m.get("Generated"));
            long tirado = Long.parseLong(m.get("Taken"));
            long fila = (long) Double.parseDouble(m.get("Q_end"));
            long confTotal = Long.parseLong(m.get("NConfTotal"));
            assertTrue(gerado > 0 && tirado > 0 && confTotal > 0, caso[0] + " com demanda: " + m);
            assertEquals(gerado, fila + tirado, caso[0] + ": gerado = fila final + tirado (conservacao)");
            assertEquals(tirado - confTotal, Long.parseLong(m.get("TakenNotConfirmed")), caso[0]);
            assertTrue(confTotal <= tirado, caso[0] + ": confirmadas <= tiradas");
        }
    }

    /** Lote x gas acima do limite do bloco falha ANTES de rodar, pela CLI (antes era engolido pelo catch do cenario). */
    @Test
    void loteQueEstouraOGasFalhaNaCliAntesDeRodar(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) {
        for (String proto : new String[] {"MCO2", "AMBIFY"}) {
            assertThrows(IllegalArgumentException.class, () -> jabs.example.MVPComparison.main(
                    cliEth(proto, tmp, "60", "--demand-batch-max=1000")), proto);
        }
        assertTrue(!Files.exists(tmp.resolve("o")), "nada gravado");
    }

    /** O limite no motor (defesa em profundidade): lote que o parse nao viu (fonte montada a mao) falha alto, sem engolir. */
    @Test
    void motorRecusaLoteQueEstouraOGas() {
        jabs.scenario.ParliaBSCNetworkScenario sc = new jabs.scenario.ParliaBSCNetworkScenario("d-parlia-motor", 1L, 90.0, 3.0, 3, 21, 4, 8);
        DemandSource<jabs.ledgerdata.ethereum.EthereumTx> src = DemandSource.poisson(sc.getSimulator(),
                x -> new jabs.ledgerdata.ethereum.EthereumTx(512, 1_000_000L), 20, 1L, 2000.0);
        src.start();
        assertThrows(IllegalStateException.class, sc::run);
    }

    /** Finalizacao ANTES de t0: entra em NConfTotal (conservacao desde o inicio) e nao em NConf (janela). */
    @Test
    void finalizacaoAntesDeT0SoEntraNoTotal(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> src = poisson(sim, 1, 50.0);
        chegadas(src, sim, 5.0);
        DemandRecorder rec = new DemandRecorder(src, tmp.resolve("x").toString(), "PBFT", 1L, 5.0, 3.0);
        Set<PBFTTx> txs = src.take(3); // Taken = 3
        assertEquals(3, txs.size());
        rec.onFinalized(new jabs.ledgerdata.pbft.PBFTBlockWithTx(1536, 1, 0.0, null, null, txs), 2.0); // antes de t0=5
        rec.write(100.0);
        List<String> l = Files.readAllLines(tmp.resolve("x-demanda.csv")).stream().filter(x -> !x.startsWith("#")).toList();
        String[] h = l.get(0).split(",");
        String[] v = l.get(1).split(",");
        java.util.Map<String, String> m = new java.util.HashMap<>();
        for (int i = 0; i < h.length; i++) {
            m.put(h[i], v[i]);
        }
        assertEquals("0", m.get("NConf"), "fora da janela");
        assertEquals("3", m.get("NConfTotal"), "dentro do total");
        assertEquals("0", m.get("TakenNotConfirmed"), "as 3 tiradas foram confirmadas (antes de t0): nada perdido");
    }

    /** Limite exato no MOTOR: lote cheio de exatamente o gas maximo do bloco roda (so um a mais falha). */
    @Test
    void motorAceitaLoteComExatamenteOGasMaximo() throws Exception {
        long maximo = jabs.network.node.nodes.ethereum.EthereumMinerNode.maximumBlockGas();
        long gas = 25000L;
        int lote = (int) (maximo / gas); // 500 x 25000 = limite exato
        jabs.scenario.ParliaBSCNetworkScenario sc = new jabs.scenario.ParliaBSCNetworkScenario("d-parlia-limite", 1L, 60.0, 3.0, 3, 21, 4, 8);
        DemandSource<jabs.ledgerdata.ethereum.EthereumTx> src = DemandSource.poisson(sc.getSimulator(),
                x -> new jabs.ledgerdata.ethereum.EthereumTx(512, gas), lote, 1L, 5000.0);
        src.start();
        assertDoesNotThrow(sc::run, "lote com o gas exatamente no limite nao pode falhar");
        assertTrue(src.getTaken() >= lote, "o lote cheio foi de fato tirado: " + src.getTaken());
    }

    /** Pela linha de comando: grava o -demanda.csv; t0 fora da corrida falha antes de rodar; demanda em POS falha alto. */
    @Test
    void mainGravaODemandaCsvEValidaAJanela(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        java.util.function.Function<String[], String[]> base = extra -> {
            List<String> a = new ArrayList<>(List.of("--validators=4", "--trials=1", "--duration=30", "--seed=1",
                    "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=64",
                    "--pbft-message-overhead=10", "--n-semantics=nodes", "--demand-regime=poisson", "--demand-rate-tps=50",
                    "--demand-batch-max=20", "--demand-tx-bytes=512", "--demand-sat-t=3", "--output=" + tmp.resolve("o"),
                    "--csv-out=" + tmp.resolve("o/r.csv")));
            a.addAll(List.of(extra));
            return a.toArray(new String[0]);
        };
        jabs.example.MVPComparison.main(base.apply(new String[] {"--protocols=PBFT", "--demand-t0=5"}));
        try (java.util.stream.Stream<java.nio.file.Path> s = Files.walk(tmp.resolve("o"))) {
            assertTrue(s.anyMatch(p -> p.getFileName().toString().endsWith("-demanda.csv")), "gravou o -demanda.csv");
        }
        assertThrows(IllegalArgumentException.class,
                () -> jabs.example.MVPComparison.main(base.apply(new String[] {"--protocols=PBFT", "--demand-t0=30"})));
        assertThrows(IllegalArgumentException.class,
                () -> jabs.example.MVPComparison.main(base.apply(new String[] {"--protocols=PBFT", "--demand-t0=-1"})));
        assertThrows(IllegalArgumentException.class,
                () -> jabs.example.MVPComparison.main(base.apply(new String[] {"--protocols=POS", "--demand-t0=5"})));
    }

    /** Taxa baixa: blocos parciais e ate vazios; o ritmo e o do protocolo (ha blocos mesmo sem tx). */
    @Test
    void taxaBaixaGeraBlocosParciaisEVazios() {
        PBFTLANScenario sc = new PBFTLANScenario("d-pbft-baixa", 1L, 4, 30.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        Blocos b = roda(sc, "PBFT", flags("poisson", 0.5, 20, S_TX), 0, 0);
        assertTrue(b.linhas.size() >= 3);
        assertTrue(b.linhas.stream().anyMatch(l -> l[1] == 0 && l[0] == 0), "ha bloco vazio (tamanho 0)");
        for (int[] l : b.linhas) {
            assertEquals(l[1] * S_TX, l[0]);
        }
    }

    /** Sem fonte de demanda o simulador nao tem fonte e a proposta e a de sempre (50 tx, tamanho sorteado). */
    @Test
    void semDemandaNadaMuda() {
        PBFTLANScenario sc = new PBFTLANScenario("d-pbft-sem", 1L, 4, 30.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        assertNull(sc.getSimulator().getDemandSource());
        Blocos b = roda(sc, "PBFT", null, 0, 0);
        assertTrue(b.linhas.stream().allMatch(l -> l[1] == 50), "caminho legado: 50 tx por bloco");
    }
}
