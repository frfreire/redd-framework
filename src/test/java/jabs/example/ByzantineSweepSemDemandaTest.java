package jabs.example;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** O ByzantineSweep nao tem demanda: --demand-* falha alto em vez de ser ignorada com aviso (critic S1a, X16). */
class ByzantineSweepSemDemandaTest {
    @Test
    void recusaFlagsDeDemanda(@TempDir Path tmp) {
        assertThrows(IllegalArgumentException.class, () -> ByzantineSweep.run(new String[] {"--type=VOTING", "--validators=10",
                "--max-byz=0", "--trials=0", "--seed=1", "--max-pdv-pct=0.5", "--demand-regime=poisson",
                "--out=" + tmp.resolve("s.csv")}));
        assertFalse(Files.exists(tmp.resolve("s.csv")), "nada gravado");
    }
}
