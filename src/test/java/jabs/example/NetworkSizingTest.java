package jabs.example;

import jabs.config.NetworkSizing;
import jabs.network.networks.GlobalProofOfWorkNetwork;
import jabs.network.node.nodes.Node;
import jabs.scenario.AbstractScenario;
import jabs.scenario.CasperEthereumNetworkScenario;
import jabs.scenario.ParliaBSCNetworkScenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * N1-conversao-n-mvpcomparison: o {@code n} da linha de comando (ADR-0011, auditoria L10).
 * Os testes CONSTROEM a rede (createNetwork, sem simular) e contam {@code getAllNodes()}.
 */
class NetworkSizingTest {
    private static final int[] N_ESTUDO = {4, 16, 64, 128};

    @TempDir
    Path tmp;

    private static AbstractScenario construir(String proto, NetworkSizing.Decomposition d, long seed) {
        if (proto.equals("AMBIFY")) {
            ParliaBSCNetworkScenario s = new ParliaBSCNetworkScenario("t", seed, 60.0, 3.0, 3, 21, d.miners(),
                    d.stakeholders());
            s.createNetwork();
            return s;
        }
        CasperEthereumNetworkScenario s = new CasperEthereumNetworkScenario("t", seed, 60.0, 15.0, 14, d.miners(),
                d.stakeholders());
        s.createNetwork();
        return s;
    }

    private static int nos(AbstractScenario s) {
        return s.getNetwork().getAllNodes().size();
    }

    @Test
    void legacyContinuaConstruindo3_15_63_127() {
        int[] esperado = {3, 15, 63, 127};
        for (String proto : new String[]{"MCO2", "AMBIFY"}) {
            for (int i = 0; i < N_ESTUDO.length; i++) {
                NetworkSizing.Decomposition d = NetworkSizing.forMvp(NetworkSizing.Semantics.LEGACY, N_ESTUDO[i]);
                assertEquals(esperado[i], d.totalNodes(), "formula " + proto + " n=" + N_ESTUDO[i]);
                assertEquals(esperado[i], nos(construir(proto, d, 1L)), "construido " + proto + " n=" + N_ESTUDO[i]);
            }
        }
    }

    @Test
    void legacyReproduzAsExpressoesOriginais() {
        for (int n = 1; n <= 900; n++) {
            NetworkSizing.Decomposition d = NetworkSizing.mvpLegacy(n);
            assertEquals((int) (n * 0.3), d.miners(), "n=" + n);
            assertEquals((int) (n * 0.7), d.stakeholders(), "n=" + n);
            NetworkSizing.Decomposition w = NetworkSizing.sweepLegacy(n);
            assertEquals((int) Math.max(1, Math.round(n * 0.3)), w.miners(), "sweep n=" + n);
            assertEquals(Math.max(1, n), w.stakeholders(), "sweep n=" + n);
        }
    }

    @Test
    void modoNodesConstroiExatamenteN() {
        for (String proto : new String[]{"MCO2", "AMBIFY"}) {
            for (int n : N_ESTUDO) {
                NetworkSizing.Decomposition d = NetworkSizing.forMvp(NetworkSizing.Semantics.NODES, n);
                AbstractScenario s = construir(proto, d, 1L);
                assertEquals(n, nos(s), proto + " n=" + n);
                assertEquals(d.miners(), ((GlobalProofOfWorkNetwork<?, ?, ?, ?>) s.getNetwork()).getAllMiners().size());
            }
        }
    }

    @Test
    void decomposicaoSomaNEMineradoresMinimo1() {
        for (int n = 2; n <= 1000; n++) {
            NetworkSizing.Decomposition d = NetworkSizing.nodes(n);
            assertEquals(n, d.miners() + d.stakeholders(), "n=" + n);
            assertEquals(n, d.totalNodes());
            assertTrue(d.miners() >= 1 && d.stakeholders() >= 1, "n=" + n);
            assertEquals(Math.max(1L, Math.round(n * 0.3 + 1e-9)), d.miners(), "round-half-up n=" + n);
        }
        // valores do estudo e de validacao (fixados aqui para o README)
        assertEquals(1, NetworkSizing.nodes(4).miners());
        assertEquals(3, NetworkSizing.nodes(4).stakeholders());
        assertEquals(5, NetworkSizing.nodes(16).miners());
        assertEquals(19, NetworkSizing.nodes(64).miners());
        assertEquals(38, NetworkSizing.nodes(128).miners());
        assertEquals(77, NetworkSizing.nodes(256).miners());
        assertEquals(120, NetworkSizing.nodes(400).miners());
        assertEquals(240, NetworkSizing.nodes(800).miners());
    }

    @Test
    void nodesComNMenorQue2FalhaAlto() {
        assertThrows(IllegalArgumentException.class, () -> NetworkSizing.nodes(1));
        assertThrows(IllegalArgumentException.class, () -> NetworkSizing.nodes(0));
        assertThrows(IllegalArgumentException.class, () -> NetworkSizing.nodes(-5));
    }

    @Test
    void deterministicoPorSemente() {
        for (String proto : new String[]{"MCO2", "AMBIFY"}) {
            NetworkSizing.Decomposition d = NetworkSizing.nodes(16);
            assertEquals(vizinhanca(construir(proto, d, 7L)), vizinhanca(construir(proto, d, 7L)),
                    proto + ": mesma semente, mesma topologia");
            assertFalse(vizinhanca(construir(proto, d, 7L)).equals(vizinhanca(construir(proto, d, 8L))),
                    proto + ": sementes diferentes, topologias diferentes");
        }
    }

    private static List<List<Integer>> vizinhanca(AbstractScenario s) {
        List<List<Integer>> r = new ArrayList<>();
        for (Object o : s.getNetwork().getAllNodes()) {
            List<Integer> ids = new ArrayList<>();
            for (Node v : ((Node) o).getP2pConnections().getNeighbors()) {
                ids.add(v.nodeID);
            }
            r.add(ids);
        }
        return r;
    }

    @Test
    void flagValoresInvalidosFalhamAlto() {
        assertEquals(NetworkSizing.Semantics.LEGACY, NetworkSizing.Semantics.fromFlag(null));
        assertEquals(NetworkSizing.Semantics.LEGACY, NetworkSizing.Semantics.fromFlag("legacy"));
        assertEquals(NetworkSizing.Semantics.NODES, NetworkSizing.Semantics.fromFlag("nodes"));
        for (String ruim : new String[]{"", " ", "NODES", "Nodes", "node", "nodes ", "validators", "true"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> NetworkSizing.Semantics.fromFlag(ruim), "'" + ruim + "'");
            assertTrue(e.getMessage().contains("legacy") && e.getMessage().contains("nodes"), e.getMessage());
        }
    }

    /** Roda {@code r} capturando o stderr (restaura sempre). */
    private static String capturarStderr(Runnable r) {
        java.io.PrintStream original = System.err;
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        System.setErr(new java.io.PrintStream(buf, true, java.nio.charset.StandardCharsets.UTF_8));
        try {
            r.run();
        } finally {
            System.setErr(original);
        }
        return buf.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * Rodada 3: flag desconhecida, argumento sem '=' e flag repetida voltam a ser tratados EXATAMENTE como na
     * baseline 325f4e3 (ignorados / ultima vence), com AVISO so no stderr. A unica validacao nova e a de
     * --n-semantics (e a de n em nodes).
     */
    @Test
    void flagDesconhecidaOuMalFormadaTemOComportamentoDaBaselineNosDoisCaminhos() {
        Set<String> conhecidas = MVPComparison.knownFlags();
        assertTrue(conhecidas.contains(NetworkSizing.FLAG));
        assertTrue(ByzantineSweep.knownFlags().contains(NetworkSizing.FLAG));
        // o que a baseline fazia: so "--x=y" entra no mapa; o resto e ignorado; a ultima ocorrencia vence
        Map<String, Map<String, String>> esperado = new LinkedHashMap<>();
        esperado.put("--n-semantic=nodes", Map.of("n-semantic", "nodes"));      // desconhecida: entra, nunca e lida
        esperado.put("--n-semantics", Map.of());                                   // sem '=': ignorada
        esperado.put("--n-semantics nodes", Map.of());
        esperado.put("n-semantics=nodes", Map.of());                               // sem '--': ignorada
        esperado.put("--=x", Map.of("", "x"));                                     // como na baseline
        esperado.put("--validatorz=4", Map.of("validatorz", "4"));
        esperado.put("--byzantine=0,33", Map.of("byzantine", "0,33"));           // validate-metrics.sh/.ps1
        esperado.put("--validators=", Map.of("validators", ""));
        for (Map.Entry<String, Map<String, String>> e : esperado.entrySet()) {
            String[] args = {e.getKey()};
            assertEquals(e.getValue(), MVPComparison.parseArgs(args), "MVP " + e.getKey());
            assertEquals(e.getValue(), ByzantineSweep.parseArgs(args), "Sweep " + e.getKey());
        }
        String[] repetida = {"--n-semantics=nodes", "--n-semantics=legacy", "--seed=1", "--seed=2"};
        assertEquals(Map.of("n-semantics", "legacy", "seed", "2"), MVPComparison.parseArgs(repetida));
        assertEquals(Map.of("n-semantics", "legacy", "seed", "2"), ByzantineSweep.parseArgs(repetida));
        // AVISO so no stderr, so para o que a baseline ignorava; nada para flags conhecidas
        String[] limpos = {"--protocols=ARQ", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=7", "--n-semantics=legacy"};
        assertEquals("", capturarStderr(() -> MVPComparison.parseArgs(limpos)));
        assertEquals("", capturarStderr(() -> ByzantineSweep.parseArgs(new String[]{"--type=POS", "--validators=10"})));
        String aviso = capturarStderr(() -> MVPComparison.parseArgs(new String[]{"--byzantine=0,33"}));
        assertTrue(aviso.startsWith("AVISO: flag desconhecida '--byzantine'") && aviso.contains("--n-semantics"), aviso);
        String semIgual = capturarStderr(() -> ByzantineSweep.parseArgs(new String[]{"--n-semantics", "nodes"}));
        assertTrue(semIgual.contains("argumento '--n-semantics' ignorado"), semIgual);
        // --n-semantics com valor invalido continua falhando alto, antes de qualquer simulacao ou arquivo
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(new String[]{
                "--protocols=AMBIFY", "--validators=4", "--trials=1", "--seed=1" /* FIXTURE: sem padrao (ADR-0015 Q26-A); a falha testada e outra */, "--n-semantics=NODES", "--output=" + tmp.resolve("a")}));
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(new String[]{
                "--protocols=AMBIFY", "--validators=4", "--trials=1", "--seed=1", "--n-semantics=", "--output=" + tmp.resolve("a2")}));
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(new String[]{
                "--protocols=AMBIFY", "--validators=4", "--trials=1", "--seed=1", "--n-semantics=nodes ", "--output=" + tmp.resolve("a3")}));
        // n invalido em nodes continua falhando alto
        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(new String[]{
                "--protocols=AMBIFY", "--validators=1", "--trials=1", "--seed=1", "--n-semantics=nodes", "--output=" + tmp.resolve("c")}));
        assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.run(new String[]{
                "--type=POS", "--validators=10", "--max-byz=0", "--trials=1", "--seed=1", "--max-pdv-pct=0.5", "--n-semantics=x", "--out=" + tmp.resolve("d.csv")}));
        assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.run(new String[]{
                "--type=POSA", "--validators=1", "--trials=1", "--seed=1", "--max-pdv-pct=0.5", "--n-semantics=nodes", "--out=" + tmp.resolve("e.csv")}));
        assertFalse(Files.exists(tmp.resolve("a")) || Files.exists(tmp.resolve("a2")) || Files.exists(tmp.resolve("a3"))
                || Files.exists(tmp.resolve("b")) || Files.exists(tmp.resolve("c"))
                || Files.exists(tmp.resolve("d.csv")) || Files.exists(tmp.resolve("e.csv")),
                "nada deve ser gravado quando a configuracao e invalida");
    }

    /** ADR-0015 Q26-A: o MVPComparison tambem exige --trials e --seed, sem padrao. */
    @Test
    void mvpComparisonExigeTrialsESeedSemPadrao() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(
                new String[] {"--protocols=MCO2", "--validators=16", "--seed=1", "--n-semantics=legacy", "--output=" + tmp.resolve("t1")}));
        assertTrue(e.getMessage().contains("--trials"), e.getMessage());
        e = assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(
                new String[] {"--protocols=MCO2", "--validators=16", "--trials=0", "--n-semantics=legacy", "--output=" + tmp.resolve("t2")}));
        assertTrue(e.getMessage().contains("--seed"), e.getMessage());
        // valor em branco equivale a ausente (nos dois); nao numerico segue erro de parse, nunca padrao
        for (String ruim : new String[] {"--seed=", "--seed=   "}) {
            e = assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(
                    new String[] {"--protocols=MCO2", "--validators=16", "--trials=0", ruim, "--n-semantics=legacy", "--output=" + tmp.resolve("t3")}),
                    ruim);
            assertTrue(e.getMessage().contains("obrigatorio"), ruim + ": " + e.getMessage());
        }
        e = assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(
                new String[] {"--protocols=MCO2", "--validators=16", "--trials=   ", "--seed=1", "--n-semantics=legacy", "--output=" + tmp.resolve("t4")}));
        assertTrue(e.getMessage().contains("--trials") && e.getMessage().contains("obrigatorio"), e.getMessage());
        assertThrows(NumberFormatException.class, () -> MVPComparison.main(
                new String[] {"--protocols=MCO2", "--validators=16", "--trials=0", "--seed=abc", "--n-semantics=legacy", "--output=" + tmp.resolve("t5")}));
        // falha antes de gravar qualquer coisa
        assertFalse(Files.exists(tmp.resolve("t1")) || Files.exists(tmp.resolve("t2")) || Files.exists(tmp.resolve("t3"))
                || Files.exists(tmp.resolve("t4")) || Files.exists(tmp.resolve("t5")), "nada deve ser gravado sem trials/seed validos");
    }

    /**
     * Rodada 3: o erro de digitacao '--n-semantic=nodes' deixa de abortar (a baseline o ignorava) e roda no modo
     * legacy, com o aviso so no stderr; o stdout e o CSV nao mencionam a flag desconhecida.
     */
    @Test
    void flagDesconhecidaNaoAbortaMasAvisaSoNoStderr() throws IOException {
        Path out = tmp.resolve("typo");
        String[] args = {"--protocols=MCO2", "--validators=16", "--trials=0", "--seed=12345" /* FIXTURE: sem padrao (ADR-0015 Q26-A) */, "--n-semantic=nodes", "--n-semantics=legacy", "--output=" + out};
        java.io.PrintStream so = System.out;
        java.io.ByteArrayOutputStream bufOut = new java.io.ByteArrayOutputStream();
        String err;
        System.setOut(new java.io.PrintStream(bufOut, true, java.nio.charset.StandardCharsets.UTF_8));
        try {
            err = capturarStderr(() -> {
                try {
                    MVPComparison.main(args);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
        } finally {
            System.setOut(so);
        }
        String saida = bufOut.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(err.contains("AVISO: flag desconhecida '--n-semantic'"), err);
        assertFalse(saida.contains("AVISO") || saida.contains("n-semantic="), "aviso fora do stdout");
        assertTrue(saida.contains("n-semantics=legacy"), "modo legacy");
        String csv = Files.readString(out.resolve("mvp-results.csv"));
        // legacy: CSV byte a byte como o da baseline 325f4e3 (sem linhas '#'); o dimensionamento sai no stdout
        assertFalse(csv.contains("#"), "legacy nao escreve comentarios no CSV: " + csv);
        assertTrue(saida.contains("Network sizing: protocol=MCO2 n_semantics=legacy")
                && saida.contains("nodes=15 miners=4 stakeholders=11"), saida);
        assertFalse(csv.contains("AVISO"), "aviso fora do CSV");
    }

    /** Sem linhas '#' e sem colunas cujo cabecalho contem "hash" (hash de identidade do bloco: como nao_regressao.py). */
    private static List<String> semColunasHash(List<String> linhas) {
        List<String> dados = linhas.stream().filter(l -> !l.startsWith("#")).toList();
        String[] cab = dados.get(0).split(",", -1);
        List<String> r = new ArrayList<>();
        for (String l : dados) {
            String[] c = l.split(",", -1);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < c.length; i++) {
                if (i < cab.length && cab[i].toLowerCase(java.util.Locale.ROOT).contains("hash")) {
                    continue;
                }
                sb.append(c[i]).append(';');
            }
            r.add(sb.toString());
        }
        return r;
    }

    /**
     * Rodada 3: {@code validate-metrics.sh/.ps1} passam {@code --byzantine=0,33}, flag que a baseline nunca leu e
     * ignorava. A invocacao tem de TERMINAR e dar o mesmo resultado que sem a flag (ARQ n=7, 5 s, semente 1).
     * A igualdade com a baseline real (325f4e3) e conferida fora do teste (README da N1, rodada 3).
     */
    @Test
    void invocacaoDoValidateMetricsComByzantineTerminaComoSemAFlag() throws IOException {
        Path com = tmp.resolve("com");
        Path sem = tmp.resolve("sem");
        String err = capturarStderr(() -> {
            try {
                MVPComparison.main(new String[]{"--protocols=ARQ", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=7", "--trials=1", "--duration=5",
                        "--seed=1", "--byzantine=0,33", "--output=" + com});
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        MVPComparison.main(new String[]{"--protocols=ARQ", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=7", "--trials=1", "--duration=5",
                "--seed=1", "--output=" + sem});
        assertTrue(err.startsWith("AVISO: flag desconhecida '--byzantine'"), err);
        assertEquals(1, err.lines().filter(l -> l.startsWith("AVISO")).count(), "um unico aviso: " + err);
        for (String nome : new String[]{"mvp-results.csv", "arq-7v-t0.csv"}) {
            List<String> a = semColunasHash(Files.readAllLines(com.resolve(nome)));
            List<String> b = semColunasHash(Files.readAllLines(sem.resolve(nome)));
            assertTrue(a.size() >= 2, nome + " com dados: " + a);
            assertEquals(b, a, nome + ": --byzantine nao muda o resultado (a baseline o ignorava)");
        }
    }

    /**
     * Rodada 4: o modo legacy NAO escreve linhas '#' no mvp-results.csv (byte a byte como a baseline 325f4e3: o CSV
     * comeca no cabecalho de colunas). So o modo nodes escreve a decomposicao em linhas '#'.
     */
    /** Q32 A: todo protocolo com decomposicao divergente exige a flag (inclusive TREE e variantes de caixa/espaco). */
    @Test
    void semanticaDeNObrigatoriaParaTodosOsProtocolosComDecomposicao() {
        for (String p : new String[]{"MCO2", "TREE", "AMBIFY", "tree", " Ambify "}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> MVPComparison.exigirSemanticaDeN(null, List.of("ARQ", p)), p);
            assertTrue(e.getMessage().contains("--n-semantics e obrigatoria"), e.getMessage());
            MVPComparison.exigirSemanticaDeN("nodes", List.of("ARQ", p));
        }
        for (String tipo : new String[]{"POS", "POSA"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.run(
                    new String[]{"--type=" + tipo.toLowerCase(), "--validators=10", "--max-byz=0", "--max-pdv-pct=0.5", "--trials=0",
                            "--duration=10", "--seed=1", "--attack=SILENT", "--out=" + tmp.resolve(tipo).resolve("s.csv")}), tipo);
            assertTrue(e.getMessage().contains("--n-semantics e obrigatoria"), e.getMessage());
        }
    }

    @Test
    void legacyNaoEscreveComentariosNoCsvEnodesEscreve() throws IOException {
        final String cabecalho = "project;n;trials;Tb_avg;Tb_std;Cb_avg;Cb_std;Tt_avg;Tt_std";
        Path outL = tmp.resolve("mvp-legacy");
        MVPComparison.main(new String[]{"--protocols=ARQ,MCO2,AMBIFY", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=10", "--trials=0",
                "--duration=10", "--seed=1", "--n-semantics=legacy", "--output=" + outL});
        String bruto = Files.readString(outL.resolve("mvp-results.csv"));
        assertTrue(bruto.startsWith(cabecalho + "\n"), "legacy: o arquivo comeca no cabecalho de colunas: " + bruto);
        assertFalse(bruto.contains("#"), "legacy: nenhuma linha '#': " + bruto);
        // Q32 A: sem a flag, com MCO2/AMBIFY, falha alto (nao ha padrao silencioso); sem protocolo afetado segue opcional
        Path outP = tmp.resolve("mvp-padrao");
        IllegalArgumentException semFlag = assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(
                new String[]{"--protocols=ARQ,MCO2,AMBIFY", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=10", "--trials=0",
                        "--duration=10", "--seed=1", "--output=" + outP}));
        assertTrue(semFlag.getMessage().contains("--n-semantics e obrigatoria"), semFlag.getMessage());
        MVPComparison.exigirSemanticaDeN(null, List.of("ARQ", "EARTH"));

        Path outN = tmp.resolve("mvp-nodes");
        MVPComparison.main(new String[]{"--protocols=ARQ,MCO2,AMBIFY", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=ROTATING", "--pbft-signature-size=0", "--pbft-message-overhead=10", "--validators=10", "--trials=0",
                "--duration=10", "--seed=1", "--n-semantics=nodes", "--output=" + outN});
        List<String> linhas = Files.readAllLines(outN.resolve("mvp-results.csv"));
        List<String> comentarios = linhas.stream().filter(l -> l.startsWith("#")).toList();
        List<String> dados = linhas.stream().filter(l -> !l.startsWith("#")).toList();
        assertEquals(cabecalho, dados.get(0), "cabecalho de colunas inalterado, so precedido por '#'");
        assertTrue(comentarios.get(0).contains("n_semantics=nodes"), comentarios.toString());
        assertTrue(comentarios.stream().anyMatch(l -> l.contains("protocol=MCO2") && l.contains("nodes=")
                && l.contains("miners=") && l.contains("stakeholders=") && l.contains("casper_S=")), comentarios.toString());
        assertTrue(comentarios.stream().anyMatch(l -> l.contains("protocol=AMBIFY")
                && l.contains("parlia_validators=")), comentarios.toString());
    }

    /** Roda o sweep com 0 trials (sem simular): grava o cabecalho e falha alto em NAO_MEDIDO; devolve o CSV bruto. */
    private String sweepSoCabecalho(String nome, String... extra) throws IOException {
        Path csv = tmp.resolve(nome).resolve("sweep.csv");
        List<String> args = new ArrayList<>(List.of("--type=POS", "--validators=10", "--max-byz=0", "--max-pdv-pct=0.5", "--trials=0",
                "--duration=10", "--seed=1", "--attack=SILENT", "--out=" + csv));
        args.addAll(List.of(extra));
        assertThrows(IllegalStateException.class, () -> ByzantineSweep.run(args.toArray(new String[0])));
        return Files.readString(csv);
    }

    /**
     * N1b: o modo legacy do ByzantineSweep NAO escreve linhas '#' no sweep.csv (byte a byte como a baseline 325f4e3:
     * o arquivo comeca no cabecalho de colunas). So o modo nodes escreve a decomposicao em linhas '#'.
     */
    @Test
    void sweepLegacyNaoEscreveComentariosNoCsvEnodesEscreve() throws IOException {
        final String cabecalho = "protocol,n,f,trials,avgPdv,stdPdv,avgFinalizationTime,stdFinalizationTime,"
                + "avgConfirmationLatency,stdConfirmationLatency,avgBlockCount,stdBlockCount,avgTraffic,stdTraffic,"
                + "avgEmpiricalBFT_pct,stdEmpiricalBFT_pct,trialsPdvAcimaDoLimiar\n";
        // D2: POS separa a autoentrega: sem linha '#' de DIMENSIONAMENTO no legacy; so as 2 linhas '#' de D2 (semantica,
        // semente/versao/granularidade) e as 2 colunas aditivas NO FIM do cabecalho (as 17 de antes intactas)
        final String colunasD2 = ",avgSelfDelivery_MB,stdSelfDelivery_MB";
        String legacy = sweepSoCabecalho("legacy", "--n-semantics=legacy");
        List<String> legLinhas = legacy.lines().toList();
        assertEquals(3, legLinhas.size(), legLinhas.toString());
        assertTrue(legLinhas.get(0).startsWith("# D2 ") && legLinhas.get(1).startsWith("# Seed=1 "), legLinhas.toString());
        assertFalse(legacy.contains("n_semantics"), "legacy: nenhuma linha '#' de dimensionamento");
        assertEquals(cabecalho.trim() + colunasD2, legLinhas.get(2));
        IllegalArgumentException semFlag = assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.run(
                new String[]{"--type=POS", "--validators=10", "--max-byz=0", "--max-pdv-pct=0.5", "--trials=0", "--duration=10", "--seed=1",
                        "--attack=SILENT", "--out=" + tmp.resolve("padrao").resolve("sweep.csv")}));
        assertTrue(semFlag.getMessage().contains("--n-semantics e obrigatoria"), semFlag.getMessage());

        String nodes = sweepSoCabecalho("nodes", "--n-semantics=nodes");
        List<String> linhas = nodes.lines().toList();
        List<String> comentarios = linhas.stream().filter(l -> l.startsWith("#")).toList();
        assertEquals(4, comentarios.size(), comentarios.toString()); // 2 de dimensionamento + 2 de D2
        assertTrue(comentarios.get(0).contains("n_semantics=nodes"), comentarios.toString());
        assertTrue(comentarios.get(1).contains("type=POS") && comentarios.get(1).contains("nodes=10")
                && comentarios.get(1).contains("miners=") && comentarios.get(1).contains("stakeholders="),
                comentarios.toString());
        assertTrue(comentarios.get(2).startsWith("# D2 ") && comentarios.get(3).startsWith("# Seed=1 "), comentarios.toString());
        assertEquals(cabecalho.trim() + colunasD2 + "\n", nodes.substring(nodes.indexOf("protocol,")),
                "cabecalho de colunas: as 17 de antes intactas, so as 2 de D2 no fim, so precedido por '#'");
    }
}
