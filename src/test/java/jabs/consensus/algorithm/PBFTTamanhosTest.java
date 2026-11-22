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
                    String linhaAntes = fonte.substring(Math.max(0, m.start() - 160), m.start());
                    if (linhaAntes.contains("@Deprecated") || fonte.substring(Math.max(0, m.start() - 12), m.start()).contains("this(")) {
                        continue;
                    }
                    usos++;
                    assertTrue(args.contains("Bytes"), f + ": " + m.group(0) + " sem os tamanhos explicitos: " + args.replaceAll("\\s+", " "));
                }
            }
        }
        assertTrue(usos >= 10, "a varredura achou os usos de producao: " + usos);
    }
}
