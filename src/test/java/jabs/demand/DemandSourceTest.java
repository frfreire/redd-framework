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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
                "demand-tx-bytes", "512");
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

        @Override public void initialLog() { }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void logBeforeEachEvent(Event e) {
            if (e instanceof BlockFinalizationEvent f && f.getBlock() instanceof BlockWithTx bw && vistos.add(f.getBlock())) {
                int soma = 0;
                Set<Tx> txs = bw.getTxs();
                for (Tx t : txs) {
                    soma += t.getSize();
                    latencias.add(sc.getSimulator().getSimulationTime() - t.getArrivalTime());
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
                "demand-tx-bytes", String.valueOf(txBytes)));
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
        confere(roda(sc, "HOTSTUFF", flags("poisson", 400.0, 999, 999), S_TX, 20), S_TX, 20, true);
    }

    @Test
    void tendermintBlocoEDimensionadoPelaFila() {
        TendermintConsensusConfig cfg = TendermintTestConfig.config(); // lote 20, tx 512
        TendermintLANScenario sc = new TendermintLANScenario("d-tm", 1L, 4, 30.0, cfg);
        confere(roda(sc, "TENDERMINT", flags("poisson", 400.0, 999, 999), cfg.getTxSizeBytes(), cfg.getBatchSize()),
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
                flags("poisson", 2.0, 999, 999), S_TX, 20);
        assertTrue(hs.linhas.size() >= 3 && hs.linhas.stream().allMatch(l -> l[1] < 20 && l[1] * S_TX == l[0]), "HS parcial");
        TendermintConsensusConfig tc = TendermintTestConfig.config();
        Blocos tm = roda(new TendermintLANScenario("d-tm-b", 1L, 4, 30.0, tc), "TENDERMINT",
                flags("poisson", 2.0, 999, 999), tc.getTxSizeBytes(), tc.getBatchSize());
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
