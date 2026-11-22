package jabs.scenario;

import jabs.log.AbstractLogger;
import jabs.network.networks.Network;
import jabs.simulator.event.Event;
import jabs.simulator.randengine.RandomnessEngine;
import jabs.simulator.Simulator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * An abstract class for defining a scenario.
 *
 */
public abstract class AbstractScenario {
    /**
     * network which is being used for simulation
     */
    protected Network network;

    /** Banda por no uniforme (bits/s) a aplicar na rede antes de popula-la; {@code null} = a da propria rede (ADR-0015 Q17-A). */
    private Long uniformBandwidthBps = null;

    /**
     * Define a banda por no uniforme (bits/s) de TODOS os nos deste cenario, qualquer que seja o protocolo; {@code null} mantem
     * a banda original. Deve ser chamado antes de {@link #run()}.
     */
    public void setUniformBandwidthBps(Long bps) {
        if (bps != null && bps <= 0L) {
            throw new IllegalArgumentException("banda uniforme deve ser > 0 bits/s: " + bps);
        }
        this.uniformBandwidthBps = bps;
    }

    /**
     * O registro de carga do enlace (ADR-0012) foi anexado a este cenario? Quando sim, os loggers que escrevem colunas
     * proprias do registro (ex.: C_no por bloco no {@code -t0.csv}) as acrescentam. Nao instancia nada.
     */
    public boolean hasLinkLoadRecorder() {
        for (jabs.log.AbstractLogger logger : this.loggers) {
            if (logger instanceof jabs.log.LinkLoadRecorder) {
                return true;
            }
        }
        return false;
    }

    /** Chamado pelo {@code createNetwork} de cada cenario, entre criar a rede e popula-la. */
    @SuppressWarnings({"rawtypes"})
    protected void applyUniformBandwidth(Network net) {
        net.setUniformBandwidthBps(uniformBandwidthBps);
    }
    protected Simulator simulator;
    protected RandomnessEngine randomnessEngine;
    protected List<AbstractLogger> loggers = new ArrayList<>();
    private java.lang.reflect.Field eventQueueField = null;
    long progressMessageIntervals;
    final String name;

    /**
     * Returns the network of the scenario. This can be used for accessing nodes inside the network.
     * @return network of this scenario
     */
    public Network getNetwork() {
        return this.network;
    }

    /**
     * Returns the simulator object that the scenario is using. This can be used to access the events in simulator.
     * @return simulator object of the scenario
     */
    public Simulator getSimulator() {
        return this.simulator;
    }

    /**
     * @return simulator the name of this simulation.
     */
    public String getName() {
        return this.name;
    }

    /**
     * Create the network and set up the simulation environment.
     */
    abstract protected void createNetwork();

    /**
     * Insert initial events into the event queue.
     */
    abstract protected void insertInitialEvents();

    /**
     * runs before each event and checks if simulation should stop.
     * @return true if simulation should not continue to execution of next event.
     */
    abstract protected boolean simulationStopCondition();

    private final long seed;

    /** Semente passada ao motor de aleatoriedade (registrada no cabecalho dos CSV, rodada 4 do D2). */
    public long getSeed() {
        return seed;
    }

    /**
     * creates an abstract scenario with a user defined name
     * @param name scenario name string
     * @param seed this value gives the simulation a randomnessEngine seed
     */
    public AbstractScenario(String name, long seed) {
        this.seed = seed;
        this.randomnessEngine = new RandomnessEngine(seed);
        this.name = name;
        simulator = new Simulator();
        this.progressMessageIntervals = TimeUnit.SECONDS.toNanos(5);
    }

    /**
     * Adds a new logger module to the simulation scenario
     * @param logger the logger module
     */
    public void AddNewLogger(AbstractLogger logger) {
        this.loggers.add(logger);
        // Debug loggers list
        System.err.printf("Logger %s added to scenario %s\n", logger.getClass().getSimpleName(), this.name);
    }

    /**
     * Sets the interval between two in progress messages
     * @param progressMessageIntervals the progress message interval described in nanoseconds
     */
    public void setProgressMessageIntervals(long progressMessageIntervals) {
        this.progressMessageIntervals = progressMessageIntervals;
    }

    /**
     * When called starts the simulation and runs everything to the end of simulation. This also
     * logs events using the logger object.
     * @throws IOException
     */
    public void run() throws IOException {
        System.err.printf("Staring %s...\n", this.name);
        this.createNetwork();
        this.insertInitialEvents();

        // Cache reflection field for performance
        try {
            eventQueueField = simulator.getClass().getDeclaredField("eventQueue");
            eventQueueField.setAccessible(true);
        } catch (Exception ignored) {}

        for (AbstractLogger logger:this.loggers) {
            logger.setScenario(this);
            logger.initialLog();
        }
        long simulationStartingTime = System.nanoTime();
        long lastProgressMessageTime = simulationStartingTime;
        while (simulator.isThereMoreEvents() && !this.simulationStopCondition()) {
            Event event = simulator.peekEvent();
            for (AbstractLogger logger:this.loggers) {
                logger.logBeforeEachEvent(event);
            }
            simulator.executeNextEvent();
            for (AbstractLogger logger:this.loggers) {
                logger.logAfterEachEvent(event);
            }
            if (System.nanoTime() - lastProgressMessageTime > this.progressMessageIntervals) {
                double realTime = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - simulationStartingTime);
                double simulationTime = this.simulator.getSimulationTime();
                // Access event queue size via cached reflection
                int queueSize = 0;
                if (eventQueueField != null) {
                    try {
                        java.util.PriorityQueue<?> queue = (java.util.PriorityQueue<?>) eventQueueField.get(simulator);
                        queueSize = queue.size();
                    } catch (Exception ignored) {}
                }
                System.err.printf(
                        "\rSimulation in progress... " +
                                "Elapsed Real Time: %d:%02d:%02d, Elapsed Simulation Time: %d:%02d:%02d, Queue Size: %d",
                        (long)(realTime / 3600), (long)((realTime % 3600) / 60), (long)(realTime % 60),
                        (long)(simulationTime / 3600), (long)((simulationTime % 3600) / 60), (long)(simulationTime % 60),
                        queueSize
                );
                System.err.flush();
                lastProgressMessageTime = System.nanoTime();
            }
        }
        // Print a newline after progress to avoid overwriting the final message
        System.err.println();
        for (AbstractLogger logger:this.loggers) {
            logger.finalLog();
        }

        System.err.printf("Finished %s.\n", this.name);
    }
}
