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

    @Test
    void limiteExatoDeGasPassaEUmAMaisFalha() {
        java.util.function.IntFunction<DemandFlags> com = lote -> DemandFlags.parse(Map.of("demand-regime", "poisson",
                "demand-rate-tps", "3", "demand-batch-max", String.valueOf(lote), "demand-tx-bytes", "512", "demand-t0", "5",
                "demand-sat-t", "3", "demand-tx-gas", "25000"), List.of("MCO2"));
        assertDoesNotThrow(() -> com.apply(500)); // 500 x 25000 = 12.500.000 = limite exato
        assertThrows(IllegalArgumentException.class, () -> com.apply(501));
    }
}
