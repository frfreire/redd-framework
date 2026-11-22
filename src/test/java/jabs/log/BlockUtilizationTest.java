package jabs.log;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ADR-0012 RM-04: U_bloco por intervalo entre primeiras finalizacoes, so aritmetica, com valores fechados a mao. */
class BlockUtilizationTest {

    @Test
    void semIntervaloMedidoVale_menosUm() {
        BlockUtilization b = new BlockUtilization(new double[] {0.0, 0.0}, 5.0);
        assertEquals(-1.0, b.max(), 0.0);
    }

    @Test
    void valoresFechadosPorIntervaloEPicoEntreBlocosENos() {
        // t0 = 10; busy acumulado no no 0 e no no 1
        BlockUtilization b = new BlockUtilization(new double[] {2.0, 1.0}, 10.0);
        // bloco 1 em t=12 (|I|=2): no0 ocupou 1.0 -> 0.5; no1 ocupou 0.2 -> 0.1
        assertTrue(b.onFirstFinalization(12.0, new double[] {3.0, 1.2}));
        assertEquals(0.5, b.max(), 1e-12);
        // bloco 2 em t=16 (|I|=4): no0 +0.4 -> 0.1; no1 +3.2 -> 0.8 (o pico passa para o no 1)
        assertTrue(b.onFirstFinalization(16.0, new double[] {3.4, 4.4}));
        assertEquals(0.8, b.max(), 1e-12);
        // bloco 3 em t=18 (|I|=2): ninguem passa de 0.3 -> o maximo NAO cai (e maximo sobre blocos, nao ultimo bloco)
        assertTrue(b.onFirstFinalization(18.0, new double[] {3.9, 5.0}));
        assertEquals(0.8, b.max(), 1e-12);
    }

    @Test
    void intervaloDeComprimentoZeroNaoEMedidoEOTempoAcumulaNoProximo() {
        BlockUtilization b = new BlockUtilization(new double[] {0.0}, 0.0);
        assertTrue(b.onFirstFinalization(4.0, new double[] {1.0})); // 0.25
        assertFalse(b.onFirstFinalization(4.0, new double[] {1.0})); // mesmo instante: nao medido
        assertEquals(0.25, b.max(), 1e-12);
        assertTrue(b.onFirstFinalization(8.0, new double[] {4.0})); // (4.0-1.0)/4 = 0.75: o inicio nao avancou no vazio
        assertEquals(0.75, b.max(), 1e-12);
    }

    @Test
    void primeiroIntervaloComecaEmT0NaoEmZero() {
        // sem o t0 como inicio, o intervalo seria [0,12] e U = 1.0/12; com t0 = 10 e [10,12] e U = 0.5
        BlockUtilization b = new BlockUtilization(new double[] {0.0}, 10.0);
        b.onFirstFinalization(12.0, new double[] {1.0});
        assertEquals(0.5, b.max(), 1e-12);
    }

    @Test
    void foraDeZeroUmFalhaAltoETempoParaTrasEErro() {
        BlockUtilization b = new BlockUtilization(new double[] {0.0}, 0.0);
        assertThrows(IllegalStateException.class, () -> b.onFirstFinalization(1.0, new double[] {1.5})); // U = 1.5
        BlockUtilization c = new BlockUtilization(new double[] {1.0}, 0.0);
        assertThrows(IllegalStateException.class, () -> c.onFirstFinalization(1.0, new double[] {0.0})); // U = -1
        BlockUtilization d = new BlockUtilization(new double[] {0.0}, 5.0);
        assertThrows(IllegalArgumentException.class, () -> d.onFirstFinalization(4.0, new double[] {0.0}));
        assertThrows(IllegalArgumentException.class, () -> d.onFirstFinalization(6.0, new double[] {0.0, 0.0}));
    }

    @Test
    void tolerancia_numericaNaoFalha() {
        BlockUtilization b = new BlockUtilization(new double[] {0.0}, 0.0);
        assertTrue(b.onFirstFinalization(3.0, new double[] {3.0 + 1e-12})); // arredondamento: dentro da tolerancia
        assertEquals(1.0, b.max(), 0.0);
    }
}
