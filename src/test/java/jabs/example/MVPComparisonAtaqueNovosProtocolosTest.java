package jabs.example;

import jabs.config.ByzantineConfig;
import jabs.consensus.config.PBFTConsensusConfig;
import jabs.log.AbstractLogger;
import jabs.scenario.PBFTLANScenario;
import jabs.simulator.event.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** E2: PBFT puro, Casper FFG (MCO2) e Parlia (AMBIFY) leem --attack=EQUIVOCATION --byzantine-count=f no MVPComparison. */
class MVPComparisonAtaqueNovosProtocolosTest {
    private static String[] args(Path out, String proto, String... extra) {
        List<String> a = new ArrayList<>(List.of("--protocols=" + proto, "--validators=" + (proto.equals("PBFT") ? "7" : "10"),
                "--trials=1", "--duration=" + (proto.equals("PBFT") ? "30" : proto.equals("MCO2") ? "1600" : "300"), "--seed=1", "--n-semantics=nodes",
                "--output=" + out, "--csv-out=" + out.resolve("r.csv")));
        if (proto.equals("PBFT")) {
            a.addAll(List.of("--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=64",
                    "--pbft-message-overhead=10"));
        }
        a.addAll(List.of(extra));
        return a.toArray(new String[0]);
    }

    private static String linhaDeDados(Path csv, String proto) throws Exception {
        return Files.readAllLines(csv).stream().filter(l -> l.startsWith(proto)).findFirst().orElseThrow();
    }

    /** O ataque chega ao protocolo: o resultado muda e o cabecalho declara ataque e contagem. */
    @Test
    void ataqueMudaOResultadoDosTresProtocolos(@TempDir Path tmp) throws Exception {
        for (String proto : new String[] {"PBFT", "MCO2", "AMBIFY"}) {
            Path sem = tmp.resolve(proto + "-sem");
            Path com = tmp.resolve(proto + "-com");
            MVPComparison.main(args(sem, proto));
            assertTrue(!linhaDeDados(sem.resolve("r.csv"), proto).contains(";0.000000;0.000000;0.000000"), proto + ": a corrida sem ataque finalizou blocos (senao o teste e vazio)");
            MVPComparison.main(args(com, proto, "--attack=EQUIVOCATION", "--byzantine-count=2"));
            String csv = Files.readString(com.resolve("r.csv"));
            assertTrue(csv.contains("# attack=EQUIVOCATION byzantine_count=2"), proto + ": cabecalho declara o ataque\n" + csv);
            assertNotEquals(linhaDeDados(sem.resolve("r.csv"), proto), linhaDeDados(com.resolve("r.csv"), proto),
                    proto + ": o ataque tem de mudar o resultado");
        }
    }

    @Test
    void contagemForaDaFaixaBftFalhaAltoAntesDeCriarSaida(@TempDir Path tmp) {
        for (String proto : new String[] {"PBFT", "MCO2", "AMBIFY"}) {
            Path out = tmp.resolve(proto);
            assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(args(out, proto, "--attack=EQUIVOCATION",
                    "--byzantine-count=" + (proto.equals("PBFT") ? "3" : "4"))), proto);
            assertTrue(Files.notExists(out), proto + ": falha antes de criar saida");
        }
    }

    @Test
    void atacarJuntoDeProtocoloIncapazFalhaAlto(@TempDir Path tmp) {
        Path out = tmp.resolve("misto");
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(args(out, "MCO2,EARTH", "--attack=EQUIVOCATION",
                "--byzantine-count=1")));
        assertTrue(Files.notExists(out));
    }

    /** No PBFT puro o lider bizantino EQUIVOCA de fato: dois PRE_PREPARE distintos na mesma altura saem do no 0. */
    @Test
    void pbftPuroLiderBizantinoEquivoca() throws Exception {
        PBFTLANScenario sc = new PBFTLANScenario("pbft-ataque", 1L, 7, 20.0);
        sc.setMaxFutureHorizon(1000L);
        sc.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        sc.setPbftSignatureSizeBytes(64);
        sc.setPbftMessageOverheadBytes(10);
        sc.setByzantineConfig(new ByzantineConfig(7, Set.of(0, 1), "EQUIVOCATION", 1L)); // no 0 = lider estavel
        final java.util.Map<Integer, List<Object>> porAltura = new java.util.TreeMap<>();
        sc.AddNewLogger(new AbstractLogger() {
            @Override public void initialLog() { }

            @Override
            public void logBeforeEachEvent(Event e) {
                if (e instanceof jabs.simulator.event.PacketDeliveryEvent pd && pd.packet.getFrom().getNodeID() == 0
                        && pd.packet.getMessage() instanceof jabs.network.message.VoteMessage vm
                        && vm.getVote() instanceof jabs.ledgerdata.pbft.PBFTBlockVote<?> bv
                        && bv.getVoteType() == jabs.ledgerdata.pbft.PBFTBlockVote.VoteType.PRE_PREPARE) {
                    List<Object> l = porAltura.computeIfAbsent(bv.getBlock().getHeight(), k -> new ArrayList<>());
                    if (l.stream().noneMatch(x -> x == bv.getBlock())) {
                        l.add(bv.getBlock());
                    }
                }
            }

            @Override public void logAfterEachEvent(Event e) { }

            @Override public void finalLog() { }
        });
        sc.run();
        assertTrue(porAltura.values().stream().anyMatch(l -> l.size() == 2), "dois blocos distintos na mesma altura: " + porAltura.keySet());
    }

    /**
     * Universo do sorteio: Casper = todos os nos (10); Parlia = so os mineradores (3 com n=10). Com --allow-beyond-bft-threshold e
     * f=4: o Casper aceita; o Parlia nao tem 4 validadores para sortear e falha alto (nunca roda com menos bizantinos).
     */
    @Test
    void universoDoSorteioCasperTodosOsNosParliaSoMineradores(@TempDir Path tmp) throws Exception {
        MVPComparison.main(args(tmp.resolve("casper"), "MCO2", "--attack=EQUIVOCATION", "--byzantine-count=4",
                "--allow-beyond-bft-threshold=true"));
        assertTrue(Files.exists(tmp.resolve("casper/r.csv")));
        assertThrows(RuntimeException.class, () -> MVPComparison.main(args(tmp.resolve("parlia"), "AMBIFY", "--attack=EQUIVOCATION",
                "--byzantine-count=4", "--allow-beyond-bft-threshold=true")));
    }

    @Test
    void pbftConfigComTotalErradoFalhaAlto() {
        PBFTLANScenario sc = new PBFTLANScenario("pbft-ataque", 1L, 7, 20.0);
        assertThrows(IllegalArgumentException.class, () -> sc.setByzantineConfig(new ByzantineConfig(5, Set.of(0), "EQUIVOCATION", 1L)));
        assertThrows(IllegalArgumentException.class, () -> sc.setByzantineConfig(null));
        assertEquals(0, 0);
    }
}
