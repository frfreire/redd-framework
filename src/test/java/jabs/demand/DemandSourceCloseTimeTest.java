package jabs.demand;

import jabs.ledgerdata.pbft.PBFTTx;
import jabs.simulator.Simulator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fechamento de lote por tempo T (emenda 5). Os valores numericos sao FIXTURES de teste, nao de pesquisa. */
class DemandSourceCloseTimeTest {
    private static DemandSource<PBFTTx> fonte(Simulator sim, long seed, double rate, int l, double closeTime) {
        DemandSource<PBFTTx> s = DemandSource.poisson(sim, x -> new PBFTTx(512, 32), l, seed, rate);
        if (closeTime > 0) {
            s.setCloseTime(closeTime);
        }
        return s;
    }

    /** Avanca o simulador ate t e, a cada evento, anota (tempo, pronto, aberto, gerado). */
    private static void rodar(DemandSource<PBFTTx> s, Simulator sim, double t) {
        s.start();
        while (sim.isThereMoreEvents() && sim.peekEventTime() < t) {
            sim.executeNextEvent();
        }
    }

    @Test
    void semTNadaMudaAChegadaVaiDireitoParaAFila() {
        Simulator a = new Simulator();
        DemandSource<PBFTTx> sa = fonte(a, 5, 10.0, 100, 0.0);
        rodar(sa, a, 20.0);
        Simulator b = new Simulator();
        DemandSource<PBFTTx> sb = fonte(b, 5, 10.0, 100, 0.0);
        rodar(sb, b, 20.0);
        assertEquals(sa.getGenerated(), sb.getGenerated());
        assertEquals(sa.pending(), sa.getGenerated(), "sem T todas as tx ja estao prontas para tirar");
        assertEquals(sa.pending(), sa.take(1000).size());
    }

    @Test
    void comTOLoteSoFicaProntoDepoisDeTSegundosDaPrimeiraTx() {
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> s = fonte(sim, 9, 5.0, 1000, 2.0); // L alto: so o tempo fecha
        s.start();
        double primeira = -1;
        double primeiroPronto = -1;
        while (sim.isThereMoreEvents() && sim.peekEventTime() < 6.0 && primeiroPronto < 0) {
            sim.executeNextEvent();
            if (primeira < 0 && s.getGenerated() >= 1) {
                primeira = sim.getSimulationTime();
            }
            if (!s.take(1000).isEmpty()) {
                primeiroPronto = sim.getSimulationTime();
            }
        }
        assertTrue(primeira > 0 && primeiroPronto > 0);
        assertEquals(primeira + 2.0, primeiroPronto, 1e-9, "o lote fecha T segundos depois da 1a tx");
    }

    @Test
    void loteFechaAoAtingirLAntesDeT() {
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> s = fonte(sim, 3, 200.0, 10, 1000.0); // T enorme: so L fecha
        s.start();
        while (sim.isThereMoreEvents() && s.getGenerated() < 10) {
            sim.executeNextEvent();
        }
        Set<PBFTTx> lote = s.take(1000);
        assertEquals(10, lote.size(), "o 10o tx completa L e fecha o lote na hora");
    }

    @Test
    void cadaLoteTemNoMaximoLEAEsperaDaPrimeiraNaoPassaDeT() {
        double T = 1.5;
        int L = 8;
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> s = fonte(sim, 11, 4.0, L, T);
        s.start();
        double maiorEspera = 0.0;
        int maiorLote = 0;
        List<Integer> lotes = new ArrayList<>();
        while (sim.isThereMoreEvents() && sim.peekEventTime() < 200.0) {
            sim.executeNextEvent();
            Set<PBFTTx> t = s.take(L);
            if (!t.isEmpty()) {
                lotes.add(t.size());
                maiorLote = Math.max(maiorLote, t.size());
                double agora = sim.getSimulationTime();
                for (PBFTTx x : t) {
                    maiorEspera = Math.max(maiorEspera, agora - x.getArrivalTime());
                }
            }
        }
        assertTrue(maiorLote <= L);
        assertTrue(lotes.size() > 20, "ha varios lotes");
        // a tx mais antiga de um lote espera no maximo T (o corte e um evento em t0 + T; tirar no mesmo instante conta T)
        assertTrue(maiorEspera <= T + 1e-9, "espera maxima " + maiorEspera + " > T=" + T);
        assertTrue(lotes.stream().anyMatch(n -> n < L), "o tempo fecha lotes incompletos a baixa carga");
    }

    @Test
    void loteIncompletoSoFechaDepoisDeTInteiroDesdeASuaPrimeiraTxMesmoAposCorteDeLoteAnterior() {
        // mata o mutante "Cut sem token / cutNow sem invalidar": o Cut velho de um lote fechado por L nao pode fechar o lote seguinte antes de T
        double T = 2.0;
        int L = 3;
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> s = fonte(sim, 17, 1.5, L, T);
        s.start();
        int incompletos = 0;
        int completos = 0;
        while (sim.isThereMoreEvents() && sim.peekEventTime() < 400.0) {
            sim.executeNextEvent();
            Set<PBFTTx> t = s.take(1000);
            if (t.isEmpty()) {
                continue;
            }
            double agora = sim.getSimulationTime();
            double maisAntiga = t.stream().mapToDouble(PBFTTx::getArrivalTime).min().getAsDouble();
            if (t.size() < L) {
                incompletos++;
                assertTrue(agora - maisAntiga >= T - 1e-9, "lote incompleto fechou com " + (agora - maisAntiga) + " s < T=" + T);
            } else {
                completos++;
                assertTrue(agora - maisAntiga <= T + 1e-9);
            }
        }
        assertTrue(incompletos > 5 && completos > 20, "o cenario exercita os dois modos de fechamento: " + incompletos + "/" + completos);
    }

    @Test
    void naoConsomeAleatoriedadeAsChegadasSaoAsMesmasComOuSemT() {
        Simulator a = new Simulator();
        DemandSource<PBFTTx> sa = fonte(a, 21, 15.0, 100, 0.0);
        rodar(sa, a, 50.0);
        Simulator b = new Simulator();
        DemandSource<PBFTTx> sb = fonte(b, 21, 15.0, 100, 2.0);
        rodar(sb, b, 50.0);
        assertEquals(sa.getGenerated(), sb.getGenerated(), "T so muda QUANDO as tx ficam disponiveis, nao quantas chegam");
    }

    @Test
    void pendingContaProntasMaisLoteAberto() {
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> s = fonte(sim, 4, 3.0, 1000, 5.0);
        rodar(s, sim, 3.0);
        assertEquals(s.getGenerated(), s.pending(), "tudo que chegou e nao foi tirado continua pendente (aberto ou pronto)");
        assertEquals(0, s.getTaken());
    }

    @Test
    void closeTimeInvalidoOuTardioFalhaAlto() {
        Simulator sim = new Simulator();
        DemandSource<PBFTTx> s = fonte(sim, 1, 1.0, 10, 0.0);
        assertThrows(IllegalArgumentException.class, () -> s.setCloseTime(-1.0));
        assertThrows(IllegalArgumentException.class, () -> s.setCloseTime(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> s.setCloseTime(Double.POSITIVE_INFINITY));
        s.start();
        assertThrows(IllegalStateException.class, () -> s.setCloseTime(2.0));
    }
}
