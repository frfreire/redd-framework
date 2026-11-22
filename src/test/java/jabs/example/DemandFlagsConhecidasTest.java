package jabs.example;

import jabs.demand.DemandFlags;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Toda flag da demanda esta na lista de flags conhecidas do MVPComparison (senao seria ignorada com aviso, nao recusada). */
class DemandFlagsConhecidasTest {
    @Test
    void todasAsFlagsDeDemandaSaoConhecidasDoMvp() {
        java.util.Set<String> conhecidas = MVPComparison.knownFlags();
        for (String f : DemandFlags.FLAGS) {
            assertTrue(conhecidas.contains(f), f + " ausente da lista de flags conhecidas");
        }
    }
}
