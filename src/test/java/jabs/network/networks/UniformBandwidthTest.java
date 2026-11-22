package jabs.network.networks;

import jabs.consensus.config.ConsensusAlgorithmConfig;
import jabs.consensus.config.PBFTConsensusConfig;
import jabs.network.node.nodes.Node;
import jabs.network.stats.NetworkStats;
import jabs.network.stats.sixglobalregions.SixRegions;
import jabs.network.stats.sixglobalregions.ethereum.EthereumProofOfWorkGlobalNetworkStats6Regions;
import jabs.scenario.CasperEthereumNetworkScenario;
import jabs.scenario.PBFTLANScenario;
import jabs.simulator.Simulator;
import jabs.simulator.randengine.RandomnessEngine;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Banda por no uniforme (ADR-0015 Q17-A, ADR-0012 item 7). Os valores de banda aqui sao FIXTURES de teste, nao de pesquisa.
 */
class UniformBandwidthTest {

    private enum Pos { A }

    /** Estatistica falsa: conta as chamadas e devolve valores distintos por chamada (como uma distribuicao regional). */
    private static final class Contador implements NetworkStats<Pos> {
        int downs;
        int ups;
        @Override public double getLatency(Pos a, Pos b) { return 0.01; }
        @Override public long sampleDownloadBandwidth(Pos p) { return 1000L + (downs++); }
        @Override public long sampleUploadBandwidth(Pos p) { return 5000L + (ups++); }
    }

    private static final class RedeFalsa extends Network<Node, Pos> {
        RedeFalsa(NetworkStats<Pos> stats) { super(new RandomnessEngine(1L), stats); }
        @Override public void populateNetwork(Simulator s, ConsensusAlgorithmConfig c) { }
        @Override public void populateNetwork(Simulator s, int n, ConsensusAlgorithmConfig c) { }
        @Override public void addNode(Node node) { }
    }

    @Test
    void semBandaUniformeDevolveAAmostrada() {
        Contador c = new Contador();
        RedeFalsa r = new RedeFalsa(c);
        assertNull(r.getUniformBandwidthBps());
        assertEquals(1000L, r.sampleDownloadBandwidth(Pos.A));
        assertEquals(5000L, r.sampleUploadBandwidth(Pos.A));
        assertEquals(1001L, r.sampleDownloadBandwidth(Pos.A));
    }

    @Test
    void comBandaUniformeSubidaEDescidaSaoIguaisEAAmostragemContinuaSendoChamada() {
        Contador c = new Contador();
        RedeFalsa r = new RedeFalsa(c);
        r.setUniformBandwidthBps(7_000_000L);
        for (int i = 0; i < 5; i++) {
            assertEquals(7_000_000L, r.sampleDownloadBandwidth(Pos.A));
            assertEquals(7_000_000L, r.sampleUploadBandwidth(Pos.A));
        }
        // o valor original e descartado, mas a amostragem roda (preserva o fluxo aleatorio da rede)
        assertEquals(5, c.downs);
        assertEquals(5, c.ups);
        // voltar a null restaura a banda original
        r.setUniformBandwidthBps(null);
        assertEquals(1005L, r.sampleDownloadBandwidth(Pos.A));
        assertEquals(5005L, r.sampleUploadBandwidth(Pos.A));
    }

    @Test
    void bandaNaoPositivaFalhaAlto() {
        RedeFalsa r = new RedeFalsa(new Contador());
        assertThrows(IllegalArgumentException.class, () -> r.setUniformBandwidthBps(0L));
        assertThrows(IllegalArgumentException.class, () -> r.setUniformBandwidthBps(-5L));
        PBFTLANScenario s = new PBFTLANScenario("x", 1L, 4, 1.0);
        assertThrows(IllegalArgumentException.class, () -> s.setUniformBandwidthBps(0L));
    }

    /** Estatistica regional REAL: sem a banda uniforme ha mais de um valor; com ela, so o valor escrito, e o fluxo aleatorio nao muda. */
    @Test
    void estatisticaRegionalReal_umValorSoComUniforme_eFluxoAleatorioIgual() {
        RandomnessEngine reA = new RandomnessEngine(42L);
        RandomnessEngine reB = new RandomnessEngine(42L);
        EthereumProofOfWorkGlobalNetworkStats6Regions sa = new EthereumProofOfWorkGlobalNetworkStats6Regions(reA);
        EthereumProofOfWorkGlobalNetworkStats6Regions sb = new EthereumProofOfWorkGlobalNetworkStats6Regions(reB);
        Network<Node, SixRegions> semUniforme = new Network<Node, SixRegions>(reA, sa) {
            @Override public void populateNetwork(Simulator s, ConsensusAlgorithmConfig c) { }
            @Override public void populateNetwork(Simulator s, int n, ConsensusAlgorithmConfig c) { }
            @Override public void addNode(Node node) { }
        };
        Network<Node, SixRegions> comUniforme = new Network<Node, SixRegions>(reB, sb) {
            @Override public void populateNetwork(Simulator s, ConsensusAlgorithmConfig c) { }
            @Override public void populateNetwork(Simulator s, int n, ConsensusAlgorithmConfig c) { }
            @Override public void addNode(Node node) { }
        };
        comUniforme.setUniformBandwidthBps(3_000_000L);
        Set<Long> distintos = new HashSet<>();
        for (int i = 0; i < 60; i++) {
            SixRegions reg = SixRegions.sixRegionsValues[i % 6];
            distintos.add(semUniforme.sampleUploadBandwidth(reg));
            assertEquals(3_000_000L, comUniforme.sampleUploadBandwidth(reg));
            assertEquals(3_000_000L, comUniforme.sampleDownloadBandwidth(reg));
            semUniforme.sampleDownloadBandwidth(reg);
        }
        assertTrue(distintos.size() > 1, "a distribuicao regional deve dar valores diferentes: " + distintos);
        // mesma semente, mesmas chamadas: o proximo sorteio de cada motor e IGUAL (a uniforme nao consumiu nem poupou aleatoriedade)
        assertEquals(reA.sampleInt(1_000_000), reB.sampleInt(1_000_000));
    }

    // ---------- fim a fim: nos de verdade ----------

    @Test
    void pbftTodosOsNosRecebemABandaUniforme() throws IOException {
        for (Long bps : new Long[] {null, 7_000_000L}) {
            PBFTLANScenario s = new PBFTLANScenario("bw", 1L, 4, 2.0);
            s.setMaxFutureHorizon(1000L); // FIXTURE de teste
            s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
            s.setUniformBandwidthBps(bps);
            s.run();
            long esperado = bps != null ? bps : 100_000_000L; // LAN100M quando nao ha banda uniforme
            assertFalse(s.getNetwork().getAllNodes().isEmpty(), "o cenario precisa ter nos (senao o teste e vacuo)");
            for (Object o : s.getNetwork().getAllNodes()) {
                Node n = (Node) o;
                assertEquals(esperado, n.getNodeNetworkInterface().uploadBandwidth);
                assertEquals(esperado, n.getNodeNetworkInterface().downloadBandwidth);
            }
        }
    }

    @Test
    void casperComDistribuicaoRegional_todosOsNosRecebemABandaUniforme() throws IOException {
        Set<Long> semUniforme = new HashSet<>();
        for (Long bps : new Long[] {null, 5_000_000L}) {
            // 5 s de simulacao, intervalo medio 15 s, espaco de checkpoint 4, 6 mineradores, 20 stakeholders (FIXTURE de teste)
            CasperEthereumNetworkScenario s = new CasperEthereumNetworkScenario("bw", 3L, 5.0, 15.0, 4, 6, 20);
            s.setUniformBandwidthBps(bps);
            s.run();
            assertFalse(s.getNetwork().getAllNodes().isEmpty(), "o cenario precisa ter nos (senao o teste e vacuo)");
            for (Object o : s.getNetwork().getAllNodes()) {
                long up = ((Node) o).getNodeNetworkInterface().uploadBandwidth;
                if (bps == null) {
                    semUniforme.add(up);
                } else {
                    assertEquals(bps, up);
                    assertEquals(bps, ((Node) o).getNodeNetworkInterface().downloadBandwidth);
                }
            }
        }
        assertTrue(semUniforme.size() > 1, "sem a flag a banda regional varia: " + semUniforme);
    }
}
