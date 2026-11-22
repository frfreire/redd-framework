package jabs.example;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Flag {@code --node-bandwidth-mbps} (ADR-0015 Q17-A): opcional, positiva, valida antes de gravar. Valores sao FIXTURES. */
class NodeBandwidthFlagTest {

    @Test
    void parseDaFlag() {
        assertNull(MVPComparison.parseNodeBandwidthBps(Map.of()));
        assertEquals(100_000_000L, MVPComparison.parseNodeBandwidthBps(Map.of("node-bandwidth-mbps", "100")));
        assertEquals(500_000L, MVPComparison.parseNodeBandwidthBps(Map.of("node-bandwidth-mbps", "0.5")));
        assertEquals(25_000_000L, MVPComparison.parseNodeBandwidthBps(Map.of("node-bandwidth-mbps", " 25 ")));
        for (String ruim : new String[] {"", "   ", "abc", "0", "-1", "NaN", "Infinity", "-Infinity", "1e-9"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> MVPComparison.parseNodeBandwidthBps(Map.of("node-bandwidth-mbps", ruim)), "[" + ruim + "]");
        }
    }

    @Test
    void flagInvalidaFalhaAntesDeGravarNosDoisMains(@TempDir Path tmp) {
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(new String[] {"--protocols=MCO2", "--validators=16",
                "--trials=0", "--seed=1", "--n-semantics=legacy", "--node-bandwidth-mbps=abc", "--output=" + tmp.resolve("m")}));
        assertFalse(Files.exists(tmp.resolve("m")), "nada gravado com a flag invalida");
        assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.run(new String[] {"--type=VOTING", "--validators=10",
                "--max-byz=0", "--trials=0", "--seed=1", "--max-pdv-pct=0.5", "--node-bandwidth-mbps=0", "--out=" + tmp.resolve("s.csv")}));
        assertFalse(Files.exists(tmp.resolve("s.csv")), "nada gravado com a flag invalida");
    }

    /** Roda PBFT (LAN, 4 validadores) e devolve o CSV de resultados, com ou sem a flag. */
    private static String rodaPbft(Path out, String... extra) throws Exception {
        java.util.List<String> a = new java.util.ArrayList<>(java.util.List.of("--protocols=PBFT", "--validators=4", "--trials=1",
                "--duration=20", "--seed=1", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE", "--pbft-signature-size=0", "--pbft-message-overhead=10",
                "--n-semantics=nodes", "--output=" + out, "--csv-out=" + out.resolve("mvp-results.csv")));
        a.addAll(java.util.List.of(extra));
        MVPComparison.main(a.toArray(new String[0]));
        return Files.readString(out.resolve("mvp-results.csv"));
    }

    /** Fim a fim: a flag chega ao cenario do PBFT (uma banda 100x menor muda o resultado) e ausente = resultado de sempre. */
    @Test
    void flagChegaAoCenarioDoPbftEAusenteNaoMuda(@TempDir Path tmp) throws Exception {
        String sem1 = rodaPbft(tmp.resolve("a"));
        String sem2 = rodaPbft(tmp.resolve("b"));
        String cem = rodaPbft(tmp.resolve("c"), "--node-bandwidth-mbps=100"); // 100 Mbps = a banda da LAN: igual a ausente
        String lenta = rodaPbft(tmp.resolve("d"), "--node-bandwidth-mbps=10");
        org.junit.jupiter.api.Assertions.assertEquals(sem1, sem2, "determinismo");
        org.junit.jupiter.api.Assertions.assertEquals(sem1, cem, "100 Mbps explicito == banda da LAN");
        org.junit.jupiter.api.Assertions.assertNotEquals(sem1, lenta, "10 Mbps (10x menor) tem de mudar o resultado");
        // a flag nao fica grudada na JVM: uma execucao SEM a flag depois de uma COM a flag volta ao resultado de sempre
        org.junit.jupiter.api.Assertions.assertEquals(sem1, rodaPbft(tmp.resolve("e")), "estado estatico reatribuido a cada main");
    }

    // ---------- fiacao: nenhum ponto pode esquecer a banda uniforme ----------

    private static java.util.List<String> linhas(String arquivo) throws java.io.IOException {
        return Files.readAllLines(Path.of(arquivo));
    }

    /** Em MVPComparison e ByzantineSweep, TODO scenario.run() e precedido, na linha anterior, de setUniformBandwidthBps. */
    @Test
    void todoRunDeCenarioRecebeABandaUniformeAntes() throws java.io.IOException {
        int total = 0;
        for (String arq : new String[] {"src/main/java/jabs/example/MVPComparison.java", "src/main/java/jabs/example/ByzantineSweep.java"}) {
            java.util.List<String> l = linhas(arq);
            for (int i = 0; i < l.size(); i++) {
                if (l.get(i).trim().equals("scenario.run();")) {
                    total++;
                    org.junit.jupiter.api.Assertions.assertTrue(i > 0 && l.get(i - 1).trim().equals("scenario.setUniformBandwidthBps(uniformBandwidthBps);"),
                            arq + ":" + (i + 1) + " scenario.run() sem setUniformBandwidthBps antes");
                }
            }
        }
        assertEquals(15, total, "10 pontos em MVPComparison + 5 em ByzantineSweep; mudou? atualize este teste conscientemente");
    }

    /** Em todo cenario, TODO populateNetwork(...) e precedido de applyUniformBandwidth(rede) (senao a banda nao chega aos nos). */
    @Test
    void todoPopulateNetworkDeCenarioRecebeABandaUniformeAntes() throws java.io.IOException {
        int total = 0;
        try (java.util.stream.Stream<Path> s = Files.list(Path.of("src/main/java/jabs/scenario"))) {
            for (Path f : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".java"))::iterator) {
                java.util.List<String> l = Files.readAllLines(f);
                for (int i = 0; i < l.size(); i++) {
                    if (l.get(i).contains(".populateNetwork(")) {
                        total++;
                        org.junit.jupiter.api.Assertions.assertTrue(i > 0 && l.get(i - 1).trim().startsWith("applyUniformBandwidth("),
                                f + ":" + (i + 1) + " populateNetwork sem applyUniformBandwidth antes");
                    }
                }
            }
        }
        assertEquals(11, total, "pontos de populateNetwork nos cenarios; mudou? atualize este teste conscientemente");
    }

    /** Roda o ByzantineSweep (VOTING, n=10, f=0, 1 trial) e devolve o CSV sem as linhas '#'. */
    private static String rodaSweep(Path out, String... extra) throws Exception {
        java.util.List<String> a = new java.util.ArrayList<>(java.util.List.of("--type=VOTING", "--pbft-max-future-horizon=1000",
                "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=10", "--max-byz=0", "--trials=1", "--duration=40",
                "--attack=EQUIVOCATION", "--seed=1", "--max-pdv-pct=0.5", "--out=" + out));
        a.addAll(java.util.List.of(extra));
        ByzantineSweep.run(a.toArray(new String[0]));
        return String.join(System.lineSeparator(), Files.readAllLines(out).stream().filter(l -> !l.startsWith("#")).toList());
    }

    /** Fim a fim no ByzantineSweep: o valor valido da flag CHEGA ao cenario (mata "o sweep ignora a flag"). */
    @Test
    void flagChegaAoCenarioDoByzantineSweep(@TempDir Path tmp) throws Exception {
        String sem = rodaSweep(tmp.resolve("a").resolve("s.csv"));
        String cem = rodaSweep(tmp.resolve("b").resolve("s.csv"), "--node-bandwidth-mbps=100");
        String lenta = rodaSweep(tmp.resolve("c").resolve("s.csv"), "--node-bandwidth-mbps=10");
        org.junit.jupiter.api.Assertions.assertEquals(sem, cem, "100 Mbps explicito == banda da LAN");
        org.junit.jupiter.api.Assertions.assertNotEquals(sem, lenta, "10 Mbps tem de mudar o resultado do sweep");
    }

    /** A flag e conhecida nos dois mains: nenhum aviso de 'flag desconhecida' no stderr. */
    @Test
    void flagEConhecidaNosDoisMains() {
        java.io.PrintStream err = System.err;
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        System.setErr(new java.io.PrintStream(buf, true, java.nio.charset.StandardCharsets.UTF_8));
        try {
            MVPComparison.parseArgs(new String[] {"--node-bandwidth-mbps=5"});
            ByzantineSweep.parseArgs(new String[] {"--node-bandwidth-mbps=5"});
            MVPComparison.parseArgs(new String[] {"--flag-que-nao-existe=5"}); // controle: o aviso existe de fato
        } finally {
            System.setErr(err);
        }
        String saida = buf.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(saida.contains("flag desconhecida '--node-bandwidth-mbps'"), saida);
        org.junit.jupiter.api.Assertions.assertTrue(saida.contains("flag-que-nao-existe"), "controle: " + saida);
    }

    /** Fim a fim no ByzantineSweep com DAGSPER (rede regional): a flag chega ao cenario (ausente != 100 Mbps, pois a banda e regional). */
    @Test
    void flagChegaAoCenarioDoDagsperNoSweep(@TempDir Path tmp) throws Exception {
        String[] csv = new String[2];
        String[][] extras = {{}, {"--node-bandwidth-mbps=100"}};
        for (int i = 0; i < 2; i++) {
            Path out = tmp.resolve("d" + i).resolve("s.csv");
            java.util.List<String> a = new java.util.ArrayList<>(java.util.List.of("--type=DAGSPER", "--validators=10", "--max-byz=0",
                    "--trials=1", "--duration=600", "--attack=WITHHOLD", "--seed=1", "--max-pdv-pct=0.5", "--out=" + out));
            a.addAll(java.util.List.of(extras[i]));
            ByzantineSweep.run(a.toArray(new String[0]));
            csv[i] = String.join(System.lineSeparator(), Files.readAllLines(out).stream().filter(l -> !l.startsWith("#")).toList());
        }
        org.junit.jupiter.api.Assertions.assertNotEquals(csv[0], csv[1],
                "a banda regional do DAGsper difere de 100 Mbps uniformes: a flag tem de chegar ao cenario");
    }
}
