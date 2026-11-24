package jabs.demand;

import jabs.config.ByzantineConfig;
import jabs.consensus.config.PBFTConsensusConfig;
import jabs.log.AbstractLogger;
import jabs.scenario.PBFTLANScenario;
import jabs.simulator.event.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Defeito achado no E2: o COMMIT equivocado do PBFT criava blocos fabricados pelo mesmo caminho da proposta real e, com demanda, cada
 * no bizantino DRENAVA a fila a cada altura (blocos que nunca finalizam). O lider honesto passava a propor blocos vazios: com 97% dos
 * blocos finalizados, so ~1/3 das tx eram confirmadas. Os blocos fabricados do COMMIT nao podem retirar tx da fila.
 */
class PbftEquivocacaoNaoDrenaFilaTest {
    private static Map<String, String> rodar(Path dir, Set<Integer> bizantinos) throws Exception {
        PBFTLANScenario sc = new PBFTLANScenario("pbft-fila", 1L, 7, 40.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        if (!bizantinos.isEmpty()) {
            sc.setByzantineConfig(new ByzantineConfig(7, bizantinos, "EQUIVOCATION", 1L));
        }
        Map<String, String> m = new HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "40", "demand-batch-max", "100",
                "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "10"));
        DemandFlags.parse(m, List.of("PBFT")).attach(sc, "PBFT", 1L, 0, 0, dir.resolve("r.csv").toString());
        sc.run();
        List<String> l = Files.readAllLines(dir.resolve("r-demanda.csv")).stream().filter(x -> !x.startsWith("#")).toList();
        String[] h = l.get(0).split(",");
        String[] v = l.get(1).split(",");
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < h.length; i++) {
            out.put(h[i], v[i]);
        }
        return out;
    }

    @Test
    void commitEquivocadoDeNoBizantinoNaoDrenaAFila(@TempDir Path tmp) throws Exception {
        Map<String, String> base = rodar(Files.createDirectories(tmp.resolve("base")), Set.of());
        Map<String, String> ataque = rodar(Files.createDirectories(tmp.resolve("ataque")), Set.of(1, 2)); // lider (no 0) honesto
        double geradoB = Double.parseDouble(base.get("Generated"));
        double geradoA = Double.parseDouble(ataque.get("Generated"));
        double confB = Double.parseDouble(base.get("NConfTotal")) / geradoB;
        double confA = Double.parseDouble(ataque.get("NConfTotal")) / geradoA;
        double perdidasA = Double.parseDouble(ataque.get("TakenNotConfirmed")) / Double.parseDouble(ataque.get("Taken"));
        assertTrue(confB > 0.9, "baseline confirma a quase totalidade: " + confB);
        assertTrue(confA > 0.9 * confB, "sob ataque com lider honesto a fracao confirmada fica perto do baseline: " + confA + " vs " + confB);
        assertTrue(perdidasA < 0.05, "tx tiradas e nao confirmadas < 5%: " + perdidasA);
        assertEquals(geradoB, geradoA, 0.05 * geradoB, "a demanda gerada e a mesma (fluxo proprio)");
    }

    /** Os COMMITs equivocados saem de blocos DISTINTOS (um por metade), sem transacoes e com o mesmo tamanho um do outro. */
    @Test
    void commitsEquivocadosSaoDoisBlocosFabricadosVaziosEDistintos(@TempDir Path tmp) throws Exception {
        PBFTLANScenario sc = new PBFTLANScenario("pbft-fab", 1L, 7, 20.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        sc.setByzantineConfig(new ByzantineConfig(7, Set.of(1, 2), "EQUIVOCATION", 1L));
        final Map<String, List<jabs.ledgerdata.pbft.PBFTBlockWithTx>> porVotanteEAltura = new java.util.TreeMap<>();
        sc.AddNewLogger(new AbstractLogger() {
            @Override public void initialLog() { }

            @Override
            public void logBeforeEachEvent(Event e) {
                if (e instanceof jabs.simulator.event.PacketDeliveryEvent pd
                        && (pd.packet.getFrom().getNodeID() == 1 || pd.packet.getFrom().getNodeID() == 2)
                        && pd.packet.getMessage() instanceof jabs.network.message.VoteMessage vm
                        && vm.getVote() instanceof jabs.ledgerdata.pbft.PBFTBlockVote<?> bv
                        && bv.getVoteType() == jabs.ledgerdata.pbft.PBFTBlockVote.VoteType.COMMIT
                        && bv.getBlock() instanceof jabs.ledgerdata.pbft.PBFTBlockWithTx bwt) {
                    List<jabs.ledgerdata.pbft.PBFTBlockWithTx> l = porVotanteEAltura.computeIfAbsent(
                            pd.packet.getFrom().getNodeID() + "@" + bwt.getHeight(), k -> new java.util.ArrayList<>());
                    if (l.stream().noneMatch(x -> x == bwt)) {
                        l.add(bwt);
                    }
                }
            }

            @Override public void logAfterEachEvent(Event e) { }

            @Override public void finalLog() { }
        });
        Map<String, String> m = new HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "40", "demand-batch-max", "100",
                "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "10"));
        DemandFlags.parse(m, List.of("PBFT")).attach(sc, "PBFT", 1L, 0, 0, tmp.resolve("r.csv").toString());
        sc.run();
        int pares = 0;
        boolean algumMaiorQueZero = false;
        for (List<jabs.ledgerdata.pbft.PBFTBlockWithTx> l : porVotanteEAltura.values()) {
            if (l.size() != 2) {
                continue;
            }
            pares++;
            assertTrue(l.get(0).getTxs().isEmpty() && l.get(1).getTxs().isEmpty(), "blocos fabricados nao levam tx");
            assertEquals(l.get(0).getSize(), l.get(1).getSize(), "mesmo tamanho");
            algumMaiorQueZero |= l.get(0).getSize() > 0;
        }
        assertTrue(pares >= 5, "o COMMIT equivocado foi observado em varias alturas: " + pares);
        assertTrue(algumMaiorQueZero, "o tamanho do fabricado acompanha o do bloco de referencia (nao e 0)");
    }
}
