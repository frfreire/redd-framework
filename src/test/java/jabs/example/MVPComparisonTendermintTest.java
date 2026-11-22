package jabs.example;

import jabs.consensus.config.TendermintConsensusConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Integracao do Tendermint ao harness MVP: config explicita por flags e execucao no CSV. */
class MVPComparisonTendermintTest {
    private static final String[] TM_FLAGS = {
            "--tm-propose-timeout=1.0", "--tm-propose-delta=0.5",
            "--tm-prevote-timeout=1.0", "--tm-prevote-delta=0.5",
            "--tm-precommit-timeout=1.0", "--tm-precommit-delta=0.5",
            "--tm-batch-size=20", "--tm-tx-size=512",
            // FIXTURE somente de teste, nao e valor de pesquisa (ADR-0010 PI-16: a definir com o humano)
            "--tm-signature-size=64",
            // FIXTURE somente de teste, nao e valor de pesquisa (ADR-0010 PI-16: a definir com o humano)
            "--tm-proposer-signature-size=80",
            // FIXTURE somente de teste, nao e valor de pesquisa (ADR-0010 PI-08: a definir com o humano)
            "--tm-message-overhead=10", "--tm-max-future-horizon=1000"
    };

    /** Mapa mutavel a partir de pares chave, valor (Map.of so aceita ate 10 pares). */
    private static Map<String, String> mapa(String... pares) {
        Map<String, String> m = new java.util.HashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put(pares[i], pares[i + 1]);
        }
        return m;
    }

    @Test
    void configSoEExigidaQuandoTendermintEstaNaLista() {
        assertNull(MVPComparison.parseTendermintConfigIfRequested(List.of("ARQ"), Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), Map.of()));
    }

    @Test
    void flagsPreenchemAConfiguracao() {
        Map<String, String> cli = mapa(
                "tm-propose-timeout", "1.0", "tm-propose-delta", "0.5",
                "tm-prevote-timeout", "2.0", "tm-prevote-delta", "0.25",
                "tm-precommit-timeout", "3.0", "tm-precommit-delta", "0.1",
                "tm-batch-size", "40", "tm-tx-size", "256", "tm-message-overhead", "12", "tm-max-future-horizon", "1000",
                // FIXTURE somente de teste, nao e valor de pesquisa
                "tm-signature-size", "48", "tm-proposer-signature-size", "52");
        TendermintConsensusConfig config =
                MVPComparison.parseTendermintConfigIfRequested(List.of("tendermint"), cli);
        assertEquals(40, config.getBatchSize());
        assertEquals(256, config.getTxSizeBytes());
        assertEquals(12, config.getMessageOverheadBytes());
        assertEquals(48, config.getSignatureSizeBytes());
        assertEquals(52, config.getProposerSignatureSizeBytes());
        assertEquals(2.25, config.getTimeouts().durationSeconds(
                jabs.consensus.algorithm.tendermint.TimeoutKind.PREVOTE, 1));
    }

    @Test
    void semSignatureSizeFalhaAltoAntesDeQualquerSimulacao(@TempDir Path tmp) {
        Map<String, String> cli = mapa(
                "tm-propose-timeout", "1.0", "tm-propose-delta", "0.5",
                "tm-prevote-timeout", "1.0", "tm-prevote-delta", "0.5",
                "tm-precommit-timeout", "1.0", "tm-precommit-delta", "0.5",
                "tm-batch-size", "20", "tm-tx-size", "512", "tm-message-overhead", "10", "tm-max-future-horizon", "1000",
                "tm-proposer-signature-size", "80");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), cli));
        assertTrue(e.getMessage().contains("tm-signature-size"), e.getMessage());

        Path out = tmp.resolve("sem-assinatura");
        String[] args = {"--protocols=TENDERMINT", "--validators=4", "--trials=1", "--output=" + out,
                "--tm-propose-timeout=1.0", "--tm-propose-delta=0.5",
                "--tm-prevote-timeout=1.0", "--tm-prevote-delta=0.5",
                "--tm-precommit-timeout=1.0", "--tm-precommit-delta=0.5",
                "--tm-batch-size=20", "--tm-tx-size=512", "--tm-message-overhead=10", "--tm-max-future-horizon=1000",
                "--tm-proposer-signature-size=80"};
        IllegalArgumentException main = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.main(args));
        assertTrue(main.getMessage().contains("tm-signature-size"), main.getMessage());
        assertTrue(Files.notExists(out), "falha deve ocorrer antes de criar saida");
    }

    @Test
    void semMessageOverheadFalhaAltoAntesDeQualquerSimulacao(@TempDir Path tmp) {
        Map<String, String> cli = mapa(
                "tm-propose-timeout", "1.0", "tm-propose-delta", "0.5",
                "tm-prevote-timeout", "1.0", "tm-prevote-delta", "0.5",
                "tm-precommit-timeout", "1.0", "tm-precommit-delta", "0.5",
                "tm-batch-size", "20", "tm-tx-size", "512", "tm-signature-size", "64",
                "tm-proposer-signature-size", "80");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), cli));
        assertTrue(e.getMessage().contains("tm-message-overhead"), e.getMessage());

        Path out = tmp.resolve("sem-overhead");
        String[] args = {"--protocols=TENDERMINT", "--validators=4", "--trials=1", "--output=" + out,
                "--tm-propose-timeout=1.0", "--tm-propose-delta=0.5",
                "--tm-prevote-timeout=1.0", "--tm-prevote-delta=0.5",
                "--tm-precommit-timeout=1.0", "--tm-precommit-delta=0.5",
                "--tm-batch-size=20", "--tm-tx-size=512", "--tm-signature-size=64",
                "--tm-proposer-signature-size=80"};
        IllegalArgumentException main = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.main(args));
        assertTrue(main.getMessage().contains("tm-message-overhead"), main.getMessage());
        assertTrue(Files.notExists(out), "falha deve ocorrer antes de criar saida");
    }

    @Test
    void messageOverheadNegativoOuInvalidoNoCliFalhaAlto() {
        Map<String, String> base = mapa(
                "tm-propose-timeout", "1.0", "tm-propose-delta", "0.5",
                "tm-prevote-timeout", "1.0", "tm-prevote-delta", "0.5",
                "tm-precommit-timeout", "1.0", "tm-precommit-delta", "0.5",
                "tm-batch-size", "20", "tm-tx-size", "512", "tm-signature-size", "64",
                "tm-proposer-signature-size", "80");
        for (String ruim : new String[] {"-1", "abc"}) {
            Map<String, String> cli = new java.util.HashMap<>(base);
            cli.put("tm-message-overhead", ruim);
            assertThrows(IllegalArgumentException.class,
                    () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), cli));
        }
    }

    @Test
    void deltaZeroOuNegativoNoCliFalhaAltoAntesDeQualquerSimulacao(@TempDir Path tmp) {
        for (String flag : new String[] {"tm-propose-delta", "tm-prevote-delta", "tm-precommit-delta"}) {
            for (String ruim : new String[] {"0", "-0.5"}) {
                Map<String, String> cli = mapa(
                        "tm-propose-timeout", "1.0", "tm-propose-delta", "0.5",
                        "tm-prevote-timeout", "1.0", "tm-prevote-delta", "0.5",
                        "tm-precommit-timeout", "1.0", "tm-precommit-delta", "0.5",
                        "tm-batch-size", "20", "tm-tx-size", "512", "tm-message-overhead", "10", "tm-max-future-horizon", "1000");
                cli.put("tm-signature-size", "64");
                cli.put("tm-proposer-signature-size", "80");
                cli.put(flag, ruim);
                assertThrows(IllegalArgumentException.class,
                        () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), cli),
                        flag + "=" + ruim);
            }
        }

        Path out = tmp.resolve("delta-zero");
        String[] args = {"--protocols=TENDERMINT", "--validators=4", "--trials=1", "--output=" + out,
                "--tm-propose-timeout=1.0", "--tm-propose-delta=0",
                "--tm-prevote-timeout=1.0", "--tm-prevote-delta=0.5",
                "--tm-precommit-timeout=1.0", "--tm-precommit-delta=0.5",
                "--tm-batch-size=20", "--tm-tx-size=512", "--tm-signature-size=64", "--tm-message-overhead=10", "--tm-max-future-horizon=1000",
                "--tm-proposer-signature-size=80"};
        IllegalArgumentException main = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.main(args));
        assertTrue(main.getMessage().contains("proposeDeltaS"), main.getMessage());
        assertTrue(Files.notExists(out), "falha deve ocorrer antes de criar saida");
    }

    @Test
    void signatureSizeConhecidaPeloCli() {
        assertTrue(MVPComparison.knownFlags().contains("tm-signature-size"));
        assertTrue(MVPComparison.knownFlags().contains("tm-proposer-signature-size"));
    }

    @Test
    void semProposerSignatureSizeFalhaAltoAntesDeQualquerSimulacao(@TempDir Path tmp) {
        Map<String, String> cli = mapa(
                "tm-propose-timeout", "1.0", "tm-propose-delta", "0.5",
                "tm-prevote-timeout", "1.0", "tm-prevote-delta", "0.5",
                "tm-precommit-timeout", "1.0", "tm-precommit-delta", "0.5",
                "tm-batch-size", "20", "tm-tx-size", "512", "tm-message-overhead", "10", "tm-max-future-horizon", "1000",
                "tm-signature-size", "64");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), cli));
        assertTrue(e.getMessage().contains("tm-proposer-signature-size"), e.getMessage());
        for (String ruim : new String[] {"0", "-1", "abc"}) {
            cli.put("tm-proposer-signature-size", ruim);
            assertThrows(IllegalArgumentException.class,
                    () -> MVPComparison.parseTendermintConfigIfRequested(List.of("TENDERMINT"), cli), ruim);
        }

        Path out = tmp.resolve("sem-assinatura-proponente");
        String[] args = {"--protocols=TENDERMINT", "--validators=4", "--trials=1", "--output=" + out,
                "--tm-propose-timeout=1.0", "--tm-propose-delta=0.5",
                "--tm-prevote-timeout=1.0", "--tm-prevote-delta=0.5",
                "--tm-precommit-timeout=1.0", "--tm-precommit-delta=0.5",
                "--tm-batch-size=20", "--tm-tx-size=512", "--tm-message-overhead=10", "--tm-max-future-horizon=1000",
                "--tm-signature-size=64"};
        IllegalArgumentException main = assertThrows(IllegalArgumentException.class,
                () -> MVPComparison.main(args));
        assertTrue(main.getMessage().contains("tm-proposer-signature-size"), main.getMessage());
        assertTrue(Files.notExists(out), "falha deve ocorrer antes de criar saida");
    }

    @Test
    void nMenorQue4FalhaAntesDeCriarSaida(@TempDir Path tmp) {
        Path out = tmp.resolve("n3");
        String[] args = new String[TM_FLAGS.length + 5];
        args[0] = "--protocols=TENDERMINT";
        args[1] = "--validators=3";
        args[2] = "--trials=1";
        args[3] = "--seed=1"; // sem padrao (ADR-0015 Q26-A): a falha testada e a de n < 4, nao a de seed ausente
        args[4] = "--output=" + out;
        System.arraycopy(TM_FLAGS, 0, args, 5, TM_FLAGS.length);

        assertThrows(IllegalArgumentException.class, () -> MVPComparison.main(args));
        assertTrue(Files.notExists(out), "n invalido nao deve criar diretorio de saida");
    }

    /** ADR-0015 Q17-A: a flag chega ao cenario do Tendermint (ausente == 100 Mbps da LAN; 5 Mbps muda o resultado). */
    @Test
    void flagDeBandaUniformeChegaAoCenarioDoTendermint(@TempDir Path tmp) throws Exception {
        String[][] extras = {{}, {"--node-bandwidth-mbps=100"}, {"--node-bandwidth-mbps=5"}};
        String[] csv = new String[3];
        for (int i = 0; i < 3; i++) {
            Path out = tmp.resolve("r" + i);
            List<String> a = new java.util.ArrayList<>(List.of("--protocols=TENDERMINT", "--validators=4", "--trials=1",
                    "--duration=20.0", "--seed=3", "--output=" + out, "--csv-out=" + out.resolve("mvp-results.csv")));
            a.addAll(List.of(extras[i]));
            a.addAll(List.of(TM_FLAGS));
            MVPComparison.main(a.toArray(new String[0]));
            csv[i] = String.join(System.lineSeparator(),
                    Files.readAllLines(out.resolve("mvp-results.csv")).stream().filter(l -> !l.startsWith("#")).toList());
        }
        assertEquals(csv[0], csv[1], "100 Mbps explicito == banda da LAN");
        org.junit.jupiter.api.Assertions.assertNotEquals(csv[0], csv[2], "5 Mbps tem de mudar o resultado do Tendermint");
    }

    @Test
    void executaTendermintEEscreveMetricasNoCsv(@TempDir Path tmp) throws Exception {
        Path out = tmp.resolve("mvp");
        Path csv = out.resolve("mvp-results.csv");
        String[] args = new String[TM_FLAGS.length + 7];
        args[0] = "--protocols=TENDERMINT";
        args[1] = "--validators=4";
        args[2] = "--trials=1";
        args[3] = "--duration=5.0";
        args[4] = "--seed=7";
        args[5] = "--output=" + out;
        args[6] = "--csv-out=" + csv;
        System.arraycopy(TM_FLAGS, 0, args, 7, TM_FLAGS.length);

        MVPComparison.main(args);

        List<String> lines = Files.readAllLines(csv);
        String row = lines.stream().filter(l -> l.startsWith("TENDERMINT;")).findFirst()
                .orElseThrow(() -> new AssertionError("linha TENDERMINT ausente no CSV: " + lines));
        String[] cols = row.split(";");
        assertEquals("4", cols[1]);
        assertEquals("1", cols[2]);
        assertTrue(Double.parseDouble(cols[3]) > 0, "Tb_avg deve ser medido: " + row);
        assertTrue(Double.parseDouble(cols[5]) > 0, "Cb_avg deve ser medido: " + row);
    }
}
