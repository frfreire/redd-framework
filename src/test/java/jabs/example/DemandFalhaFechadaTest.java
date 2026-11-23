package jabs.example;

import jabs.demand.DemandFlags;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Com demanda NENHUM trial falho vira linha de zeros (ADR-0013: falha alto), inclusive Casper e Parlia (critic S1b, B1). */
class DemandFalhaFechadaTest {
    @AfterEach
    void limpa() {
        MVPComparison.setDemandParaTeste(null);
        MVPComparison.aoRodarCenarioParaTeste = null;
    }

    private static DemandFlags demanda() {
        return DemandFlags.parse(Map.of("demand-regime", "poisson", "demand-rate-tps", "3", "demand-batch-max", "25",
                "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3", "demand-tx-gas", "21000"), List.of("MCO2"));
    }

    @Test
    void comDemandaTodoProtocoloRelancaAFalhaDoTrial() {
        MVPComparison.setDemandParaTeste(demanda());
        for (String p : new String[] {"MCO2", "AMBIFY", "PBFT", "HOTSTUFF", "TENDERMINT"}) {
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> MVPComparison.tratarFalhaDeTrial(p, 10, 1L, new RuntimeException("boom"), null), p);
            assertTrue(e.getMessage().contains("boom") || e.getCause().getMessage().contains("boom"), p);
        }
    }

    @Test
    void semDemandaCasperEParliaSeguemComoAntes() {
        MVPComparison.setDemandParaTeste(null);
        assertDoesNotThrow(() -> MVPComparison.tratarFalhaDeTrial("MCO2", 10, 1L, new RuntimeException("boom"),
                jabs.config.ByzantineConfig.AttackType.NONE));
        assertDoesNotThrow(() -> MVPComparison.tratarFalhaDeTrial("AMBIFY", 10, 1L, new RuntimeException("boom"),
                jabs.config.ByzantineConfig.AttackType.NONE));
        assertThrows(IllegalStateException.class, () -> MVPComparison.tratarFalhaDeTrial("PBFT", 10, 1L,
                new RuntimeException("boom"), jabs.config.ByzantineConfig.AttackType.NONE), "PBFT sempre relanca");
    }

    private static String[] cli(String proto, java.nio.file.Path tmp, boolean comDemanda) {
        List<String> a = new java.util.ArrayList<>(List.of("--protocols=" + proto, "--validators=10", "--trials=1",
                "--duration=60", "--seed=1", "--n-semantics=nodes", "--output=" + tmp.resolve("o"),
                "--csv-out=" + tmp.resolve("o/r.csv")));
        if (comDemanda) {
            a.addAll(List.of("--demand-regime=poisson", "--demand-rate-tps=3", "--demand-batch-max=25", "--demand-tx-bytes=512",
                    "--demand-sat-t=3", "--demand-t0=5", "--demand-tx-gas=21000"));
        }
        return a.toArray(new String[0]);
    }

    /**
     * Pela CLI, uma falha em tempo de execucao (injetada logo antes de scenario.run()) com demanda em MCO2 e AMBIFY: o
     * main lanca (rc != 0) e nenhum CSV de resultado com linha de aparencia valida e gravado; sem demanda o comportamento
     * legado continua (a falha vira aviso e a linha sai, como antes). Mata a remocao do relancamento interno dos dois cenarios.
     */
    @Test
    void falhaEmTempoDeExecucaoComDemandaLancaNaCli(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        for (String proto : new String[] {"MCO2", "AMBIFY"}) {
            MVPComparison.aoRodarCenarioParaTeste = (p, cenario) -> {
                throw new IllegalStateException("INJETADA em " + p);
            };
            java.nio.file.Path d = java.nio.file.Files.createDirectories(tmp.resolve(proto + "-com"));
            RuntimeException e = assertThrows(RuntimeException.class, () -> MVPComparison.main(cli(proto, d, true)), proto);
            Throwable raiz = e;
            boolean achou = false;
            while (raiz != null) {
                achou |= String.valueOf(raiz.getMessage()).contains("INJETADA");
                raiz = raiz.getCause();
            }
            assertTrue(achou, proto + ": a causa injetada aparece na excecao: " + e);
            java.nio.file.Path csv = d.resolve("o/r.csv");
            assertTrue(!java.nio.file.Files.exists(csv) || java.nio.file.Files.readAllLines(csv).stream()
                    .noneMatch(l -> l.startsWith(proto)), proto + ": nenhuma linha de resultado");
            // sem demanda: comportamento legado preservado (nao lanca; a linha sai)
            java.nio.file.Path s = java.nio.file.Files.createDirectories(tmp.resolve(proto + "-sem"));
            assertDoesNotThrow(() -> MVPComparison.main(cli(proto, s, false)), proto + " legado");
        }
    }

    @Test
    void limiteExatoDeGasPassaEUmAMaisFalha() {
        java.util.function.IntFunction<DemandFlags> com = lote -> DemandFlags.parse(Map.of("demand-regime", "poisson",
                "demand-rate-tps", "3", "demand-batch-max", String.valueOf(lote), "demand-tx-bytes", "512", "demand-t0", "5",
                "demand-sat-t", "3", "demand-tx-gas", "25000"), List.of("MCO2"));
        assertDoesNotThrow(() -> com.apply(500)); // 500 x 25000 = 12.500.000 = limite exato
        assertThrows(IllegalArgumentException.class, () -> com.apply(501));
    }
}
