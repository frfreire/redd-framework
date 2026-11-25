package jabs.demand;

import jabs.ledgerdata.Tx;
import jabs.simulator.Simulator;
import jabs.simulator.event.Event;

import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Gerador unico de transacoes + fila de pendentes (ADR-0013, decisoes 1, 4 e 5). Poisson homogeneo ou MMPP-2
 * (Poisson modulado por 2 estados), com fluxo de aleatoriedade PROPRIO ({@link Random} semeado so por
 * {@code seed}): variar regime ou taxa nao desloca nenhum outro sorteio. A fila e FIFO, sem limite, global
 * (uma por simulacao). O proponente tira ate L transacoes na hora de propor ({@link #take}); o tamanho do bloco e
 * a soma dos tamanhos das transacoes tiradas (nunca sorteado).
 *
 * <p>Cada chegada grava o instante em {@link Tx#setArrivalTime}, que o logger le direto (sem registro indexado por Hash), entao o Tt do logger
 * (finalizacao - chegada) inclui a espera na fila. Sem esta classe ligada ao {@link Simulator}, nada muda.
 *
 * <p>Desvios declarados do ADR-0013 (decisao 2): a fila e global (nao por no) e nao ha trafego de difusao de
 * transacoes; o ritmo dos blocos e o do protocolo (SEM T por padrao; com {@link #setCloseTime} ha fechamento de lote por
 * tempo, ver abaixo); transacoes tiradas para um bloco
 * que nao finaliza (equivocacao, troca de visao) NAO voltam a fila. O Tt, portanto, e censurado a direita: nao conta as
 * que ficam na fila no fim da corrida nem as de bloco abandonado (sob ataque isso infla ou deforma o Tt; declarar nos resultados).
 *
 * <p>Aleatoriedade: {@link java.util.Random} PROPRIO (semente do trial ^ sal), fora do {@code RandomnessEngine}, de proposito
 * (ADR-0013 d.1): o fluxo da demanda nao consome nem desloca o fluxo da rede. Isso vale so para o FLUXO da demanda: variar a
 * taxa muda tamanhos de bloco, atrasos e numero de mensagens, e portanto o que o {@code RandomnessEngine} da rede sorteia depois.
 */
public final class DemandSource<T extends Tx<T>> {
    private final Simulator simulator;
    private final IntFunction<T> txFactory; // ignora o argumento: o tamanho vem da fabrica (fixo, s_tx)
    private final int batchMax;
    private final Random rng;
    private final double lambda1;
    private final double lambda2;   // 0 em Poisson (estado unico)
    private final double sigma1;    // taxa de saida do estado 1
    private final double sigma2;    // taxa de saida do estado 2
    private int state;              // 0 ou 1
    private final java.util.ArrayDeque<T> queue = new java.util.ArrayDeque<>();
    private long generated = 0;
    private long taken = 0;
    private boolean started = false;
    // Fechamento de lote por TEMPO T (emenda 5): 0 = desligado (comportamento de sempre, nenhum evento a mais). Ligado, as chegadas
    // vao para o lote ABERTO; o lote fecha ao atingir L tx ou T segundos apos a 1a tx dele (semantica do BatchTimeout do orderer do
    // Fabric), e as tx do lote fechado passam para `queue` (a fila PRONTA, de onde o proponente tira). O proponente nunca espera:
    // sem lote pronto ele propoe bloco vazio, como ja ocorre sem T. Nao consome aleatoriedade.
    private double closeTime = 0.0;
    private final java.util.ArrayList<T> open = new java.util.ArrayList<>();
    private long batchToken = 0;

    private DemandSource(Simulator simulator, IntFunction<T> txFactory, int batchMax, Random rng,
                         double lambda1, double lambda2, double sigma1, double sigma2, int initialState) {
        if (simulator == null || txFactory == null) {
            throw new IllegalArgumentException("simulator e txFactory obrigatorios");
        }
        if (batchMax < 1) {
            throw new IllegalArgumentException("batchMax deve ser >= 1: " + batchMax);
        }
        this.simulator = simulator;
        this.txFactory = txFactory;
        this.batchMax = batchMax;
        this.rng = rng;
        this.lambda1 = lambda1;
        this.lambda2 = lambda2;
        this.sigma1 = sigma1;
        this.sigma2 = sigma2;
        this.state = initialState;
    }

    /** Poisson homogeneo de taxa {@code ratePerSecond} (> 0). */
    public static <T extends Tx<T>> DemandSource<T> poisson(Simulator sim, IntFunction<T> txFactory, int batchMax,
                                                            long seed, double ratePerSecond) {
        requirePositive(ratePerSecond, "ratePerSecond");
        return new DemandSource<>(sim, txFactory, batchMax, new Random(seed), ratePerSecond, 0.0, 0.0, 0.0, 0);
    }

    /**
     * MMPP-2 de MESMA media {@code meanRate} do Poisson (PI-10): estado 2 dura em media {@code windowS} (rajada),
     * estado 1 dura {@code periodS - windowS}; {@code eta} e a fracao das transacoes do periodo que cai na rajada.
     * lambda2 = eta*meanRate*P/W; lambda1 = (1-eta)*meanRate*P/(P-W). Estado inicial sorteado da distribuicao
     * estacionaria (P[estado 2] = W/P).
     */
    public static <T extends Tx<T>> DemandSource<T> mmpp2(Simulator sim, IntFunction<T> txFactory, int batchMax,
                                                          long seed, double meanRate, double eta,
                                                          double windowS, double periodS) {
        requirePositive(meanRate, "meanRate");
        requirePositive(windowS, "windowS");
        if (!(eta > 0.0 && eta < 1.0)) {
            throw new IllegalArgumentException("eta deve estar em (0,1): " + eta);
        }
        if (!(periodS > windowS)) {
            throw new IllegalArgumentException("periodS deve ser > windowS: " + periodS + " <= " + windowS);
        }
        double l2 = eta * meanRate * periodS / windowS;
        double l1 = (1.0 - eta) * meanRate * periodS / (periodS - windowS);
        double s2 = 1.0 / windowS;
        double s1 = 1.0 / (periodS - windowS);
        Random r = new Random(seed);
        int init = r.nextDouble() < windowS / periodS ? 1 : 0; // 1o sorteio do PROPRIO fluxo (estado inicial estacionario)
        return new DemandSource<>(sim, txFactory, batchMax, r, l1, l2, s1, s2, init);
    }

    private static void requirePositive(double v, String nome) {
        if (!(v > 0.0) || Double.isInfinite(v)) {
            throw new IllegalArgumentException(nome + " deve ser finito e > 0: " + v);
        }
    }

    /** So para teste: o estado inicial do MMPP-2 e a rajada (estado 2)? */
    boolean inBurst() {
        return state == 1;
    }

    /** Liga o fechamento de lote por tempo T (s, > 0). Deve ser chamado ANTES de {@link #start()}; 0 desliga. */
    public void setCloseTime(double seconds) {
        if (started) {
            throw new IllegalStateException("setCloseTime depois de start()");
        }
        if (!(seconds >= 0.0) || Double.isInfinite(seconds)) {
            throw new IllegalArgumentException("closeTime deve ser finito e >= 0: " + seconds);
        }
        this.closeTime = seconds;
    }

    public double getCloseTime() {
        return closeTime;
    }

    /** Liga a fonte ao simulador e agenda a primeira chegada. Idempotente nao: chamar duas vezes e erro. */
    public void start() {
        if (started) {
            throw new IllegalStateException("DemandSource ja iniciada");
        }
        started = true;
        simulator.setDemandSource(this);
        scheduleNext();
    }

    private double rate() {
        return state == 0 ? lambda1 : lambda2;
    }

    private double switchRate() {
        return state == 0 ? sigma1 : sigma2;
    }

    private static double exp(Random r, double rate) {
        return -Math.log(1.0 - r.nextDouble()) / rate;
    }

    /** Proximo evento do processo: chegada ou troca de estado (exponenciais concorrentes; sem memoria). */
    private void scheduleNext() {
        double elapsed = 0.0;
        while (true) {
            double total = rate() + switchRate();
            elapsed += exp(rng, total);
            if (rng.nextDouble() * total < rate()) {
                simulator.putEvent(new Arrival(), elapsed);
                return;
            }
            state = 1 - state; // troca de estado: segue sorteando ate a proxima chegada
        }
    }

    private final class Arrival implements Event {
        @Override
        public void execute() {
            T tx = txFactory.apply(0);
            tx.setArrivalTime(simulator.getSimulationTime()); // o Tt do logger = finalizacao - chegada (inclui a fila)
            generated++;
            if (closeTime > 0.0) {
                open.add(tx);
                if (open.size() == 1) { // 1a tx do lote: arma o relogio de T
                    simulator.putEvent(new Cut(++batchToken), closeTime);
                }
                if (open.size() >= batchMax) {
                    cutNow();
                }
            } else {
                queue.addLast(tx);
            }
            scheduleNext();
        }
    }

    private void cutNow() {
        queue.addAll(open);
        open.clear();
        batchToken++; // invalida o corte por tempo ainda agendado
    }

    private final class Cut implements Event {
        private final long token;

        Cut(long token) {
            this.token = token;
        }

        @Override
        public void execute() {
            if (token == batchToken && !open.isEmpty()) {
                cutNow();
            }
        }
    }

    /** Tira ate {@code max} transacoes da fila (FIFO); pode devolver conjunto vazio (bloco vazio). */
    public Set<T> take(int max) {
        Set<T> out = new LinkedHashSet<>();
        while (out.size() < max && !queue.isEmpty()) {
            out.add(queue.pollFirst());
        }
        taken += out.size();
        return out;
    }

    /** L do ADR-0013 para quem nao tem o proprio (PBFT). */
    public int getBatchMax() {
        return batchMax;
    }

    /** Tx ainda nao tiradas: prontas + lote aberto (com T desligado, so a fila). */
    public int pending() {
        return queue.size() + open.size();
    }

    public long getGenerated() {
        return generated;
    }

    public long getTaken() {
        return taken;
    }
}
