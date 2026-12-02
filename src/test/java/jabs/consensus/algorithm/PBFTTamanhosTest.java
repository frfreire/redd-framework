package jabs.consensus.algorithm;

import jabs.consensus.config.PBFTConsensusConfig;
import jabs.example.ByzantineSweep;
import jabs.example.MVPComparison;
import jabs.ledgerdata.pbft.PBFTBlock;
import jabs.metrics.NetworkHeightLedger;
import jabs.network.node.nodes.Node;
import jabs.network.node.nodes.PeerBlockchainNode;
import jabs.scenario.PBFTLANScenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADR-0015 Q2-C e Q3-A (tarefa PBFT-assinatura-overhead-stx): assinatura e overhead de mensagem do PBFT sao obrigatorios e sem
 * padrao, e entram no tamanho de cada voto. Valores de tamanho aqui sao FIXTURES de teste, nao de pesquisa.
 */
class PBFTTamanhosTest {
    @TempDir
    Path tmp;

    private static final int N = 4;

    private static PBFTLANScenario cenario(int assinatura, int overhead) {
        PBFTLANScenario s = new PBFTLANScenario("tamanhos-" + assinatura + "-" + overhead, 1L, N, 20.0);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        s.setPbftSignatureSizeBytes(assinatura);
        s.setPbftMessageOverheadBytes(overhead);
        return s;
    }

    /** Soma, sobre os nos, do C_B_consenso recebido por altura (livro do PBFT: so pacotes que atravessaram a rede). */
    private static Map<Long, Long> consensoPorAltura(PBFTLANScenario s) {
        TreeMap<Long, Long> soma = new TreeMap<>();
        for (Object o : s.getNetwork().getAllNodes()) {
            Object consenso = ((PeerBlockchainNode<?, ?>) (Node) o).getConsensusAlgorithm();
            NetworkHeightLedger ledger = ((PBFT<?, ?>) consenso).getHeightLedger();
            for (Map.Entry<Long, NetworkHeightLedger.Cell> e : ledger.heights().entrySet()) {
                soma.merge(e.getKey(), e.getValue().getConsensusBytes(), Long::sum);
            }
        }
        return soma;
    }

    /**
     * ORACULO fechado: por altura, a rede recebe (n-1) PRE_PREPARE de overhead+assinatura (sem a carga do bloco) e 2n(n-1) votos
     * PREPARE/COMMIT de hash+overhead+assinatura. Vale para qualquer par (assinatura, overhead): pega voto que ignora um dos dois,
     * e a parte so-consenso do PRE_PREPARE calculada errada no gancho de recepcao.
     */
    @Test
    void consensoPorAlturaSegueAFormulaParaVariosTamanhos() throws Exception {
        int hash = PBFTBlock.PBFT_BLOCK_HASH_SIZE;
        for (int[] so : new int[][] {{0, 10}, {64, 10}, {64, 0}, {0, 0}, {96, 25}}) {
            int assinatura = so[0];
            int overhead = so[1];
            PBFTLANScenario s = cenario(assinatura, overhead);
            s.run();
            Map<Long, Long> porAltura = consensoPorAltura(s);
            assertTrue(porAltura.size() > 3, "ha alturas");
            long ultima = ((TreeMap<Long, Long>) porAltura).lastKey();
            long esperado = (long) (N - 1) * (overhead + assinatura)
                    + 2L * N * (N - 1) * (hash + overhead + assinatura);
            for (Map.Entry<Long, Long> e : porAltura.entrySet()) {
                if (e.getKey() != ultima) {
                    assertEquals(esperado, e.getValue(), "altura " + e.getKey() + " com assinatura=" + assinatura + ", overhead=" + overhead);
                }
            }
        }
    }

    /**
     * Mesma formula exata para outros n, inclusive n = 3f+2 e 3f+3 (5, 8, 9, 14), onde o quorum corrigido difere de 2f+1: o numero de votos
     * ENVIADOS por altura nao depende do quorum (todos os nos difundem prepare e commit), entao a contabilidade de rede e a mesma;
     * o que o quorum muda e QUANDO o no finaliza (verificado em verificar_contabilidade.py com o limite inferior 2(q-1) votos).
     */
    @Test
    void consensoPorAlturaSegueAFormulaEmVariosN() throws Exception {
        int hash = PBFTBlock.PBFT_BLOCK_HASH_SIZE;
        for (int n : new int[] {5, 8, 9, 14}) {
            PBFTLANScenario s = new PBFTLANScenario("formula-n" + n, 1L, n, 12.0);
            s.setMaxFutureHorizon(1000L);
            s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
            s.setPbftSignatureSizeBytes(64);
            s.setPbftMessageOverheadBytes(10);
            s.run();
            Map<Long, Long> porAltura = consensoPorAltura(s);
            assertTrue(porAltura.size() > 3, "ha alturas, n=" + n);
            long ultima = ((TreeMap<Long, Long>) porAltura).lastKey();
            long esperado = (long) (n - 1) * (10 + 64) + 2L * n * (n - 1) * (hash + 10 + 64);
            for (Map.Entry<Long, Long> e : porAltura.entrySet()) {
                if (e.getKey() < ultima - 1) { // as duas ultimas alturas podem estar em voo no fim da simulacao
                    assertEquals(esperado, e.getValue(), "n=" + n + " altura " + e.getKey());
                }
            }
        }
    }

    @Test
    void cenarioSemOsTamanhosFalhaAlto() {
        PBFTLANScenario s = new PBFTLANScenario("sem-tamanhos", 1L, N, 5.0);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        IllegalStateException e = assertThrows(IllegalStateException.class, s::run);
        assertTrue(e.getMessage().contains("pbftSignatureSizeBytes") && e.getMessage().contains("pbftMessageOverheadBytes"), e.getMessage());
        s.setPbftSignatureSizeBytes(0); // so um dos dois: continua falhando
        assertThrows(IllegalStateException.class, s::run);
        assertThrows(IllegalArgumentException.class, () -> s.setPbftSignatureSizeBytes(-1));
        assertThrows(IllegalArgumentException.class, () -> s.setPbftMessageOverheadBytes(-1));
    }

    @Test
    void configEVotosRecusamTamanhoNegativo() {
        assertThrows(IllegalArgumentException.class, () -> new PBFTConsensusConfig(1000L, PBFTConsensusConfig.LeaderPolicy.STABLE, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> new PBFTConsensusConfig(1000L, PBFTConsensusConfig.LeaderPolicy.STABLE, 0, -1));
        PBFTConsensusConfig c = new PBFTConsensusConfig(1000L, PBFTConsensusConfig.LeaderPolicy.ROTATING, 64, 7);
        assertEquals(64, c.getSignatureSizeBytes());
        assertEquals(7, c.getMessageOverheadBytes());
    }

    // ------------------------------------------------------------------ flags de linha de comando

    private String[] mvp(String... extra) {
        java.util.List<String> a = new java.util.ArrayList<>(java.util.List.of("--protocols=PBFT", "--validators=4", "--trials=0", "--seed=1",
                "--duration=5", "--n-semantics=legacy", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE",
                "--output=" + tmp.resolve("o")));
        a.addAll(java.util.List.of(extra));
        return a.toArray(new String[0]);
    }

    @Test
    void mvpComparisonExigeAsDuasFlagsSemPadraoEFalhaAntesDeGravar() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.main(mvp("--pbft-message-overhead=10")));
        assertTrue(e.getMessage().contains("--pbft-signature-size"), e.getMessage());
        e = assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(mvp("--pbft-signature-size=0")));
        assertTrue(e.getMessage().contains("--pbft-message-overhead"), e.getMessage());
        for (String ruim : new String[] {"--pbft-signature-size=", "--pbft-signature-size=-1", "--pbft-signature-size=abc"}) {
            assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(mvp(ruim, "--pbft-message-overhead=10")), ruim);
        }
        assertFalse(Files.exists(tmp.resolve("o")), "nada gravado sem as flags");
    }

    @Test
    void byzantineSweepVotingExigeAsDuasFlags() {
        String[] base = {"--type=VOTING", "--validators=4", "--max-byz=0", "--trials=1", "--seed=1", "--max-pdv-pct=0.5", "--duration=5",
                "--attack=EQUIVOCATION", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE"};
        for (String falta : new String[] {"--pbft-signature-size", "--pbft-message-overhead"}) {
            String outra = falta.equals("--pbft-signature-size") ? "--pbft-message-overhead=10" : "--pbft-signature-size=0";
            String[] args = java.util.Arrays.copyOf(base, base.length + 2);
            args[base.length] = outra;
            args[base.length + 1] = "--out=" + tmp.resolve("s.csv");
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.main(args), falta);
            assertTrue(e.getMessage().contains(falta), e.getMessage());
        }
        assertFalse(Files.exists(tmp.resolve("s.csv")));
    }

    // ------------------------------------------------------------------ os valores chegam ao cenario pelos dois mains

    private String csvMvp(String proto, String n, String nome, int assinatura, int overhead) throws Exception {
        Path out = tmp.resolve(nome);
        MVPComparison.main(new String[] {"--protocols=" + proto, "--validators=" + n, "--trials=1", "--seed=1", "--duration=30",
                "--n-semantics=legacy", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE",
                "--pbft-signature-size=" + assinatura, "--pbft-message-overhead=" + overhead,
                "--output=" + out, "--csv-out=" + out.resolve("mvp-results.csv")});
        return String.join(System.lineSeparator(), Files.readAllLines(out.resolve("mvp-results.csv")).stream().filter(l -> !l.startsWith("#")).toList());
    }

    private String csvSweep(String nome, int assinatura, int overhead) throws Exception {
        Path out = tmp.resolve(nome).resolve("s.csv");
        ByzantineSweep.main(new String[] {"--type=VOTING", "--validators=7", "--max-byz=0", "--trials=1", "--seed=1", "--max-pdv-pct=0.5",
                "--duration=30", "--attack=EQUIVOCATION", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE",
                "--pbft-signature-size=" + assinatura, "--pbft-message-overhead=" + overhead, "--out=" + out});
        return String.join(System.lineSeparator(), Files.readAllLines(out).stream().filter(l -> !l.startsWith("#")).toList());
    }

    /**
     * Fim a fim pelos mains: assinatura muda o resultado; so a SOMA assinatura + overhead importa (64+10 == 0+74); os dois
     * caminhos de cenario (PBFT puro e ARQ/Hybrid) e o ByzantineSweep VOTING repassam os valores.
     */
    @Test
    void osValoresChegamAoCenarioPeloMvpComparisonEPeloSweep() throws Exception {
        String[] protos = {"PBFT:4", "ARQ:7"};
        for (String po : protos) {
            String proto = po.split(":")[0];
            String n = po.split(":")[1];
            String legado = csvMvp(proto, n, proto + "-a", 0, 10);
            String comAssinatura = csvMvp(proto, n, proto + "-b", 64, 10);
            String mesmaSoma = csvMvp(proto, n, proto + "-c", 0, 74);
            assertTrue(!legado.equals(comAssinatura), proto + ": assinatura de 64 B tem de mudar o resultado");
            assertEquals(comAssinatura, mesmaSoma, proto + ": so a soma assinatura + overhead entra no tamanho");
        }
        String a = csvSweep("sa", 0, 10);
        String b = csvSweep("sb", 64, 10);
        String c = csvSweep("sc", 0, 74);
        assertTrue(!a.equals(b), "sweep VOTING: assinatura tem de mudar o resultado");
        assertEquals(b, c, "sweep VOTING: so a soma importa");
        assertTrue(!a.equals(csvSweep("sd", 0, 11)), "sweep VOTING: o overhead tambem chega (1 B a mais muda o resultado)");
    }

    // ------------------------------------------------------------------ tamanho de voto sob ataque (os 8 sites de criacao)

    /** Confere o TAMANHO de todo pacote de voto PBFT em transito contra hash-ou-bloco + overhead + assinatura. */
    private static final class TamanhoDeVotos extends jabs.log.AbstractLogger {
        final int overhead;
        final int assinatura;
        final java.util.Set<Integer> bizantinos;
        final int[] total = new int[3];
        final int[] doBizantino = new int[3];
        final java.util.List<String> erros = new java.util.ArrayList<>();

        TamanhoDeVotos(int overhead, int assinatura, java.util.Set<Integer> bizantinos) {
            this.overhead = overhead;
            this.assinatura = assinatura;
            this.bizantinos = bizantinos;
        }

        @Override public void initialLog() { }

        @Override
        public void logBeforeEachEvent(jabs.simulator.event.Event event) {
            if (event instanceof jabs.simulator.event.PacketDeliveryEvent pd
                    && pd.packet.getMessage() instanceof jabs.network.message.VoteMessage vm
                    && vm.getVote() instanceof jabs.ledgerdata.pbft.PBFTBlockVote<?> bv) {
                int tipo = bv.getVoteType().ordinal();
                int base = bv.getVoteType() == jabs.ledgerdata.pbft.PBFTBlockVote.VoteType.PRE_PREPARE
                        ? bv.getBlock().getSize() : PBFTBlock.PBFT_BLOCK_HASH_SIZE;
                total[tipo]++;
                if (bizantinos.contains(pd.packet.getFrom().getNodeID())) {
                    doBizantino[tipo]++;
                }
                if (pd.packet.getSize() != base + overhead + assinatura) {
                    erros.add(bv.getVoteType() + " de " + pd.packet.getFrom().getNodeID() + ": tamanho " + pd.packet.getSize()
                            + " != " + (base + overhead + assinatura));
                }
            }
        }

        @Override public void logAfterEachEvent(jabs.simulator.event.Event event) { }

        @Override public void finalLog() { }
    }

    /**
     * Sob ataque o PBFT cria votos em sites proprios (PRE_PREPARE, PREPARE e COMMIT equivocados; dois COMMIT do DOUBLE_SIGN).
     * Todo pacote de voto, inclusive os do bizantino, tem de ter hash-ou-bloco + overhead + assinatura com assinatura > 0: um site
     * que esqueca a assinatura aparece como tamanho errado. Cada caminho precisa ter SIDO exercido (contagem do bizantino).
     */
    @Test
    void votosSobAtaqueTemOTamanhoCertoEmTodosOsSites() {
        Object[][] casos = {
                {"EQUIVOCATION", java.util.Set.of(1, 2), new int[] {1, 2}},       // PREPARE e COMMIT equivocados
                {"EQUIVOCATION", java.util.Set.of(0, 1), new int[] {0}},          // lider estavel (no 0) equivoca o PRE_PREPARE
                {"DOUBLE_SIGN", java.util.Set.of(1, 2), new int[] {2}},           // dois COMMIT conflitantes
        };
        for (Object[] caso : casos) {
            String ataque = (String) caso[0];
            @SuppressWarnings("unchecked")
            java.util.Set<Integer> byz = (java.util.Set<Integer>) caso[1];
            jabs.config.ByzantineConfig cfg = new jabs.config.ByzantineConfig(7, byz, ataque, 1L);
            jabs.scenario.ArqReddVotingScenario s = new jabs.scenario.ArqReddVotingScenario("ataque-" + ataque, 1L, 7, 30.0, cfg);
            s.setMaxFutureHorizon(1000L);
            s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
            s.setPbftSignatureSizeBytes(64);
            s.setPbftMessageOverheadBytes(10);
            TamanhoDeVotos v = new TamanhoDeVotos(10, 64, byz);
            s.AddNewLogger(v);
            try {
                s.run();
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            assertTrue(v.erros.isEmpty(), ataque + " " + byz + ": votos com tamanho errado: " + v.erros.subList(0, Math.min(5, v.erros.size())));
            for (int tipo : (int[]) caso[2]) {
                assertTrue(v.doBizantino[tipo] > 0, ataque + " " + byz + ": o bizantino nao enviou voto do tipo " + tipo + " (caminho nao exercido)");
            }
        }
    }

    // ------------------------------------------------------------------ nenhum caminho de producao usa o legado

    private static int fechaParenteses(String s, int abre) {
        int d = 0;
        for (int i = abre; i < s.length(); i++) {
            if (s.charAt(i) == '(') {
                d++;
            } else if (s.charAt(i) == ')' && --d == 0) {
                return i;
            }
        }
        throw new AssertionError("parentese sem par");
    }

    /**
     * Os construtores LEGADOS (assinatura 0 e overhead 10, {@code @Deprecated}) existem so para testes. Todo uso em
     * {@code src/main} de voto, {@code PBFT}, {@code PBFTNode} e {@code PBFTConsensusConfig} tem de passar os tamanhos.
     */
    @Test
    void producaoNaoUsaOsConstrutoresLegados() throws IOException {
        Pattern p = Pattern.compile("new (PBFTPrePrepareVote|PBFTPrepareVote|PBFTCommitVote|PBFTConsensusConfig|PBFTNode|PBFT)(<[^(]*>)?\\(");
        int usos = 0;
        try (java.util.stream.Stream<Path> arquivos = Files.walk(Path.of("src/main/java"))) {
            for (Path f : (Iterable<Path>) arquivos.filter(x -> x.toString().endsWith(".java"))::iterator) {
                String fonte = Files.readString(f);
                Matcher m = p.matcher(fonte);
                while (m.find()) {
                    int abre = m.end() - 1;
                    String args = fonte.substring(abre, fechaParenteses(fonte, abre));
                    usos++;
                    String a = args.replaceAll("\\s+", " ").toLowerCase();
                    assertTrue(a.contains("signature") && a.contains("overhead"),
                            f + ": " + m.group(0) + " sem a assinatura E o overhead pelo nome: " + a);
                }
            }
        }
        assertTrue(usos >= 10, "a varredura achou os usos de producao: " + usos);
    }
}
