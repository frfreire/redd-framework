package jabs.example;

import jabs.demand.DemandFlags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Flag --demand-close-time-s (emenda 5): validacao e efeito mensuravel no L_tx (valores = FIXTURES de teste). */
class MVPComparisonCloseTimeTest {
    private static Map<String, String> base() {
        return new java.util.HashMap<>(Map.of("demand-regime", "poisson", "demand-rate-tps", "4", "demand-batch-max", "100",
                "demand-tx-bytes", "512", "demand-t0", "5", "demand-sat-t", "3"));
    }

    @Test
    void flagValidadaFalhaAltoComValorRuim() {
        for (String v : new String[] {"0", "-1", "abc", "Infinity", "NaN"}) {
            Map<String, String> m = base();
            m.put("demand-close-time-s", v);
            assertThrows(IllegalArgumentException.class, () -> DemandFlags.parse(m, List.of("PBFT")), v);
        }
        Map<String, String> ok = base();
        ok.put("demand-close-time-s", "2");
        DemandFlags.parse(ok, List.of("PBFT")); // nao lanca
    }

    private static double tt(Path tmp, String nome, String... extra) throws Exception {
        java.util.List<String> a = new java.util.ArrayList<>(List.of("--protocols=PBFT", "--validators=4", "--trials=1", "--duration=60",
                "--seed=1", "--n-semantics=nodes", "--pbft-max-future-horizon=1000", "--pbft-leader-policy=STABLE",
                "--pbft-signature-size=64", "--pbft-message-overhead=10", "--demand-regime=poisson", "--demand-rate-tps=4",
                "--demand-batch-max=100", "--demand-tx-bytes=512", "--demand-t0=10", "--demand-sat-t=3",
                "--output=" + tmp.resolve(nome), "--csv-out=" + tmp.resolve(nome + "/r.csv")));
        a.addAll(List.of(extra));
        MVPComparison.main(a.toArray(new String[0]));
        List<String> linhas = Files.readAllLines(tmp.resolve(nome + "/pbft-4v-t0-tt.csv"));
        assertEquals("Seed;t0_s;NTx;Tt_p50_s;Tt_p95_s;Tt_p99_s;Tt_max_s", linhas.get(0));
        return Double.parseDouble(linhas.get(1).split(";")[4]);
    }

    @Test
    void comTOLtxP95SobeParaPertoDeTESemTFicaNoRitmoDoProtocolo(@TempDir Path tmp) throws Exception {
        double sem = tt(tmp, "sem");
        double com = tt(tmp, "com", "--demand-close-time-s=2");
        assertTrue(sem < 0.5, "sem T o p95 e o ritmo do protocolo: " + sem);
        assertTrue(com >= 1.9 && com < 2.6, "com T=2 s e a 4 tx/s o p95 fica entre T e T + um ciclo de consenso: " + com);
    }
}
