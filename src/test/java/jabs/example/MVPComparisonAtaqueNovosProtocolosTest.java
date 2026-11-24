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
            // Parlia (n=10) tem 3 validadores: f=2 esta alem da faixa BFT do universo, so com o modo explicito e rotulado
            MVPComparison.main(proto.equals("AMBIFY")
                    ? args(com, proto, "--attack=EQUIVOCATION", "--byzantine-count=2", "--allow-beyond-bft-threshold=true")
                    : args(com, proto, "--attack=EQUIVOCATION", "--byzantine-count=2"));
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

    /**
     * E2 (decisao do humano): PBFT sem troca de visao trava com o primario bizantino; 0 blocos e RESULTADO, nao aborto. Semente
     * 6000000, n=16, f=2: o trial 8 sorteia o no 0 (primario STABLE) bizantino. O processo termina (rc 0), o -deadlock.csv declara
     * 1 de 9 travado e a linha de resultado usa so os 8 medidos.
     */
    @Test
    void pbftComPrimarioBizantinoTravaEIstoEResultado(@TempDir Path tmp) throws Exception {
        MVPComparison.main(new String[] {"--protocols=PBFT", "--validators=16", "--trials=9", "--duration=20", "--seed=6000000",
                "--n-semantics=nodes", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=64",
                "--pbft-message-overhead=10", "--attack=EQUIVOCATION", "--byzantine-count=2", "--output=" + tmp.resolve("o"),
                "--csv-out=" + tmp.resolve("o/r.csv")});
        List<String> dl = Files.readAllLines(tmp.resolve("o/r-deadlock.csv"));
        assertEquals("Protocol;n;trials;trialsDeadlock;trialsMedidos", dl.get(0));
        assertEquals("PBFT;16;9;1;8", dl.get(1));
        assertEquals(2, dl.size(), "cabecalho + 1 linha");
        // o trial que travou e MARCADO (os arquivos por corrida dele tem aspecto de normal): so o trial 8
        try (java.util.stream.Stream<Path> s = Files.walk(tmp.resolve("o"))) {
            List<String> flags = s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith("-travado.flag")).sorted().toList();
            assertEquals(List.of("pbft-16v-t8-travado.flag"), flags);
        }
        // repetir no MESMO diretorio nao duplica o -deadlock.csv (truncado a cada execucao)
        MVPComparison.main(new String[] {"--protocols=PBFT", "--validators=16", "--trials=9", "--duration=20", "--seed=6000000",
                "--n-semantics=nodes", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=64",
                "--pbft-message-overhead=10", "--attack=EQUIVOCATION", "--byzantine-count=2", "--output=" + tmp.resolve("o"),
                "--csv-out=" + tmp.resolve("o/r.csv")});
        assertEquals(dl, Files.readAllLines(tmp.resolve("o/r-deadlock.csv")), "idempotente");
        String linha = linhaDeDados(tmp.resolve("o/r.csv"), "PBFT");
        assertTrue(!linha.contains(";0.000000;0.000000;0.000000"), "medido com os 8 trials nao travados: " + linha);
        // sem ataque nunca ha arquivo de deadlock
        MVPComparison.main(new String[] {"--protocols=PBFT", "--validators=16", "--trials=1", "--duration=20", "--seed=6000000",
                "--n-semantics=nodes", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=64",
                "--pbft-message-overhead=10", "--output=" + tmp.resolve("s"), "--csv-out=" + tmp.resolve("s/r.csv")});
        assertTrue(Files.notExists(tmp.resolve("s/r-deadlock.csv")));
    }

    /** Todos os trials travados: Tb, Cb e Tt saem -1 (nao medido), nunca 0. */
    @Test
    void todosTravadosSaemMenosUmNuncaZero(@TempDir Path tmp) throws Exception {
        // n=4, f=1 com ROTATING: o primario da altura 1 e o no 0; seed escolhida varrendo ate o no 0 cair no conjunto nos 3 trials
        // (a contagem e verificada no proprio resultado: se algum trial medir, o teste falha de forma explicita)
        for (long semente = 1; semente < 400; semente++) {
            Path out = tmp.resolve("s" + semente);
            MVPComparison.main(new String[] {"--protocols=PBFT", "--validators=4", "--trials=1", "--duration=15", "--seed=" + semente,
                    "--n-semantics=nodes", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=64",
                    "--pbft-message-overhead=10", "--attack=EQUIVOCATION", "--byzantine-count=1", "--output=" + out,
                    "--csv-out=" + out.resolve("r.csv")});
            if (Files.readAllLines(out.resolve("r-deadlock.csv")).get(1).equals("PBFT;4;1;1;0")) {
                assertTrue(linhaDeDados(out.resolve("r.csv"), "PBFT").equals("PBFT;4;1;-1.000000;-1.000000;-1.000000;-1.000000;-1.000000;-1.000000"),
                        linhaDeDados(out.resolve("r.csv"), "PBFT"));
                return;
            }
        }
        throw new AssertionError("nenhuma semente travou o trial unico (n=4, f=1)");
    }

    /** Universo do sorteio tambem no modo legacy (n pedido nao e o numero de nos): 0,3n mineradores e 0,7n stakeholders, truncados. */
    @Test
    void universoDoSorteioNoModoLegacy() {
        assertEquals(4, MVPComparison.universoDoSorteio(List.of("AMBIFY"), 16, false));   // (int)(16*0,3) mineradores
        assertEquals(15, MVPComparison.universoDoSorteio(List.of("MCO2"), 16, false));    // 4 + 11 nos (nao 16)
        assertEquals(16, MVPComparison.universoDoSorteio(List.of("PBFT", "HOTSTUFF"), 16, false));
        assertEquals(16, MVPComparison.universoDoSorteio(List.of("MCO2"), 16, true));
    }

    /** phi sobre os validadores do protocolo: o universo do Parlia (mineradores) limita a contagem e a faixa BFT. */
    @Test
    void contagemEFaixaBftValemSobreOUniversoDoProtocolo() {
        // n=16 nodes: Parlia tem 5 mineradores (limite BFT 1); Casper e PBFT usam n=16 (limite 5)
        java.util.Map<String, String> nodes = java.util.Map.of("n-semantics", "nodes", "byzantine-count", "2");
        assertEquals(16, MVPComparison.universoDoSorteio(List.of("PBFT", "MCO2"), 16, true));
        assertEquals(5, MVPComparison.universoDoSorteio(List.of("AMBIFY"), 16, true));
        assertEquals(5, MVPComparison.universoDoSorteio(List.of("PBFT", "AMBIFY"), 16, true));
        assertEquals(2, MVPComparison.resolveByzantineCount(List.of("PBFT"), ByzantineConfig.AttackType.EQUIVOCATION, nodes, List.of(16)));
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.resolveByzantineCount(List.of("AMBIFY"),
                ByzantineConfig.AttackType.EQUIVOCATION, nodes, List.of(16)), "f=2 de 5 validadores esta fora da faixa BFT do universo");
        // com o modo explicito e rotulado passa
        java.util.Map<String, String> beyond = java.util.Map.of("n-semantics", "nodes", "byzantine-count", "2", "allow-beyond-bft-threshold", "true");
        assertEquals(2, MVPComparison.resolveByzantineCount(List.of("AMBIFY"), ByzantineConfig.AttackType.EQUIVOCATION, beyond, List.of(16)));
        // contagem maior que o universo nunca passa
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.resolveByzantineCount(List.of("AMBIFY"),
                ByzantineConfig.AttackType.EQUIVOCATION, java.util.Map.of("n-semantics", "nodes", "byzantine-count", "6",
                        "allow-beyond-bft-threshold", "true"), List.of(16)));
    }

    private static void limpaGancho() {
        MVPComparison.aoRodarCenarioParaTeste = null;
    }

    /**
     * O conjunto bizantino que Casper e Parlia recebem e EXATAMENTE o do gerador unico (ByzantineSweep.configFor) para a semente do
     * trial (seed + n*1000 + trial), com a contagem f pedida e dentro do universo (Casper: todos os nos; Parlia: mineradores).
     */
    @Test
    void casperEParliaRecebemOConjuntoDoGeradorUnico(@TempDir Path tmp) throws Exception {
        final java.util.Map<String, ByzantineConfig> vistas = new java.util.HashMap<>();
        MVPComparison.aoRodarCenarioParaTeste = (p, sc) -> vistas.put(p, sc instanceof jabs.scenario.CasperEthereumNetworkScenario c
                ? c.getByzantineConfig() : ((jabs.scenario.ParliaBSCNetworkScenario) sc).getByzantineConfig());
        try {
            MVPComparison.main(args(tmp.resolve("c"), "MCO2", "--attack=EQUIVOCATION", "--byzantine-count=3"));
            MVPComparison.main(args(tmp.resolve("p"), "AMBIFY", "--attack=EQUIVOCATION", "--byzantine-count=2",
                    "--allow-beyond-bft-threshold=true", "--validators=16")); // 5 mineradores: 10 conjuntos possiveis de f=2
        } finally {
            limpaGancho();
        }
        long semente = 1L + 10 * 1000L; // --seed=1, n=10, trial 0
        long sementeParlia = 1L + 16 * 1000L; // n=16
        int[] sizing = MVPComparison.mvpSizing(true, 10);
        int[] sizing16 = MVPComparison.mvpSizing(true, 16);
        ByzantineConfig casper = vistas.get("MCO2");
        assertEquals(3, casper.getByzantineCount());
        assertEquals(ByzantineSweep.configFor("POS", 10, 3, semente, ByzantineConfig.AttackType.EQUIVOCATION, sizing)
                .getByzantineValidatorIds(), casper.getByzantineValidatorIds());
        ByzantineConfig parlia = vistas.get("AMBIFY");
        assertEquals(2, parlia.getByzantineCount());
        assertEquals(ByzantineSweep.configFor("POSA", 16, 2, sementeParlia, ByzantineConfig.AttackType.EQUIVOCATION, sizing16)
                .getByzantineValidatorIds(), parlia.getByzantineValidatorIds());
        assertTrue(parlia.getByzantineValidatorIds().stream().allMatch(id -> id < sizing16[0]), "Parlia: so mineradores");
    }

    /** Sob ataque (sem demanda) uma falha de execucao de MCO2/AMBIFY nao vira linha de zeros. */
    @Test
    void falhaDeExecucaoSobAtaqueNaoViraLinhaDeZeros(@TempDir Path tmp) {
        MVPComparison.aoRodarCenarioParaTeste = (p, sc) -> {
            throw new IllegalStateException("INJETADA " + p);
        };
        try {
            assertThrows(RuntimeException.class, () -> MVPComparison.main(args(tmp.resolve("c"), "MCO2", "--attack=EQUIVOCATION",
                    "--byzantine-count=1")));
            assertThrows(RuntimeException.class, () -> MVPComparison.main(args(tmp.resolve("p"), "AMBIFY", "--attack=EQUIVOCATION",
                    "--byzantine-count=1", "--allow-beyond-bft-threshold=true")));
        } finally {
            limpaGancho();
        }
    }

    @Test
    void pbftConfigComTotalErradoFalhaAlto() {
        PBFTLANScenario sc = new PBFTLANScenario("pbft-ataque", 1L, 7, 20.0);
        assertThrows(IllegalArgumentException.class, () -> sc.setByzantineConfig(new ByzantineConfig(5, Set.of(0), "EQUIVOCATION", 1L)));
        sc.setByzantineConfig(new ByzantineConfig(7, Set.of(0, 3), "EQUIVOCATION", 1L));
        assertEquals(2, sc.getMetrics().getByzantineValidators(), "a contagem bizantina entra nas metricas");
        assertThrows(IllegalArgumentException.class, () -> sc.setByzantineConfig(null));
        assertEquals(0, 0);
    }

    /**
     * Emenda 3 do pre-registro: HotStuff com lider STABLE e lider bizantino equivocador trava (0 blocos); como no PBFT isso e
     * RESULTADO (deadlock declarado), nao aborto. Semente 6000000, n=16, f=2: o trial 8 trava (o mesmo do E2 real, seed 6016008).
     */
    @Test
    void hotStuffComLiderBizantinoTravaEIstoEResultado(@TempDir Path tmp) throws Exception {
        MVPComparison.main(new String[] {"--protocols=HOTSTUFF", "--validators=16", "--trials=9", "--duration=20", "--seed=6000000",
                "--n-semantics=nodes", "--hs-view-timeout=0.3279", "--hs-max-future-view-horizon=1000", "--hs-batch-size=100",
                "--hs-tx-size=512", "--hs-individual-signature-size=64", "--hs-aggregated-signature-size=96",
                "--hs-aggregated-share-size=96", "--hs-message-overhead=10", "--hs-signature-mode=INDIVIDUAL",
                "--hs-leader-policy=STABLE", "--hs-voter-encoding=BITMAP", "--attack=EQUIVOCATION", "--byzantine-count=2",
                "--output=" + tmp.resolve("o"), "--csv-out=" + tmp.resolve("o/r.csv")});
        List<String> dl = Files.readAllLines(tmp.resolve("o/r-deadlock.csv"));
        assertEquals("Protocol;n;trials;trialsDeadlock;trialsMedidos", dl.get(0));
        assertEquals("HOTSTUFF;16;9;1;8", dl.get(1));
        try (java.util.stream.Stream<Path> s = Files.walk(tmp.resolve("o"))) {
            List<String> flags = s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith("-travado.flag")).sorted().toList();
            assertEquals(List.of("hotstuff-16v-t8-travado.flag"), flags);
        }
        // fora do deadlock, o 0 blocos sem ataque continua a falhar alto
        assertTrue(MVPComparison.deadlockEhResultado("hotstuff") && MVPComparison.deadlockEhResultado(" PBFT ")
                && !MVPComparison.deadlockEhResultado("TENDERMINT"));
    }
}
