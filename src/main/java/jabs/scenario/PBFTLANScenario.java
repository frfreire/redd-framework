package jabs.scenario;

import jabs.config.ByzantineConfig;
import jabs.consensus.config.PBFTConsensusConfig;
import jabs.log.EnhancedBlockFinalizationLogger;
import jabs.metrics.SimulationMetrics;
import jabs.ledgerdata.pbft.PBFTPrePrepareVote;
import jabs.network.message.VoteMessage;
import jabs.ledgerdata.BlockFactory;
import jabs.network.networks.pbft.PBFTLocalLANNetwork;
import jabs.network.node.nodes.Node;
import jabs.network.node.nodes.pbft.PBFTNode;

import java.io.IOException;
import java.nio.file.Paths;

import static jabs.network.node.nodes.pbft.PBFTNode.PBFT_GENESIS_BLOCK;

public class PBFTLANScenario extends AbstractScenario {
    protected int numNodes;
    protected double simulationStopTime;
    private final SimulationMetrics metrics = new SimulationMetrics();

    public PBFTLANScenario(String name, long seed, int numNodes, double simulationStopTime) {
        super(name, seed);
        this.numNodes = numNodes;
        this.simulationStopTime = simulationStopTime;
        this.metrics.setTotalValidators(numNodes);
        this.metrics.setConsensusType(SimulationMetrics.ConsensusType.VOTING);
    }

    /** Logger de metricas por bloco gravando em {@code outputPath} (mesmo do Tendermint/HotStuff). */
    public void addMetricsLogger(String outputPath) throws IOException {
        this.AddNewLogger(new EnhancedBlockFinalizationLogger(Paths.get(outputPath), this.metrics));
    }

    public SimulationMetrics getMetrics() {
        return metrics;
    }

    public jabs.network.networks.pbft.PBFTLocalLANNetwork getNetwork() {
        return (jabs.network.networks.pbft.PBFTLocalLANNetwork) network;
    }

    private ByzantineConfig byzantineConfig;

    /**
     * Ataque no PBFT puro (E2): a mesma configuracao do ARQ/Casper/Parlia (EQUIVOCATION no PRE_PREPARE, PREPARE e COMMIT).
     * Universo = os n validadores; {@code getTotalValidators()} tem de ser {@code numNodes}. Chame antes de {@code run()}.
     */
    public void setByzantineConfig(ByzantineConfig byzantineConfig) {
        if (byzantineConfig == null) {
            throw new IllegalArgumentException("ByzantineConfig obrigatorio");
        }
        if (byzantineConfig.getTotalValidators() != numNodes) {
            throw new IllegalArgumentException("ByzantineConfig.totalValidators=" + byzantineConfig.getTotalValidators()
                    + " difere de numNodes=" + numNodes);
        }
        this.byzantineConfig = byzantineConfig;
        this.metrics.setByzantineValidators(byzantineConfig.getByzantineCount());
    }

    private Long maxFutureHorizon;
    private PBFTConsensusConfig.LeaderPolicy leaderPolicy;

    private Integer pbftSignatureSizeBytes;
    private Integer pbftMessageOverheadBytes;

    /** Assinatura de cada voto e da proposta do PBFT (ADR-0015 Q2-C): obrigatoria, sem padrao; {@code 0} so se escrito de proposito. */
    public void setPbftSignatureSizeBytes(int bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("pbftSignatureSizeBytes deve ser >= 0: " + bytes);
        }
        this.pbftSignatureSizeBytes = bytes;
    }

    /** Overhead de cabecalho de cada mensagem do PBFT (ADR-0015 Q3-A): obrigatorio, sem padrao. */
    public void setPbftMessageOverheadBytes(int bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("pbftMessageOverheadBytes deve ser >= 0: " + bytes);
        }
        this.pbftMessageOverheadBytes = bytes;
    }

    private void exigeTamanhosPbft() {
        if (pbftSignatureSizeBytes == null || pbftMessageOverheadBytes == null) {
            throw new IllegalStateException("pbftSignatureSizeBytes e pbftMessageOverheadBytes sao obrigatorios e nao tem padrao: "
                    + "chame setPbftSignatureSizeBytes(int) e setPbftMessageOverheadBytes(int) antes de run() (ADR-0015 Q2-C, Q3-A)");
        }
    }

    /** Politica de lideranca do PBFT (PI-14): obrigatoria, sem padrao; chame antes de {@code run()}. */
    public void setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy leaderPolicy) {
        if (leaderPolicy == null) {
            throw new IllegalArgumentException("leaderPolicy e obrigatorio e nao tem padrao (STABLE ou ROTATING)");
        }
        this.leaderPolicy = leaderPolicy;
    }

    /** Teto de retencao do PBFT: obrigatorio, sem padrao; chame antes de {@code run()} (valor do estudo 1000). */
    public void setMaxFutureHorizon(long maxFutureHorizon) {
        if (maxFutureHorizon <= 0L) {
            throw new IllegalArgumentException("maxFutureHorizon deve ser > 0: " + maxFutureHorizon);
        }
        this.maxFutureHorizon = maxFutureHorizon;
    }

    @Override
    public void createNetwork() {
        if (maxFutureHorizon == null) {
            throw new IllegalStateException("maxFutureHorizon e obrigatorio e nao tem padrao: chame setMaxFutureHorizon(long)");
        }
        network = new PBFTLocalLANNetwork(randomnessEngine);
        if (leaderPolicy == null) {
            throw new IllegalStateException("leaderPolicy e obrigatorio e nao tem padrao: chame setLeaderPolicy(...)");
        }
        exigeTamanhosPbft();
        applyUniformBandwidth(network);
        network.populateNetwork(this.simulator, this.numNodes, new PBFTConsensusConfig(maxFutureHorizon, leaderPolicy,
                pbftSignatureSizeBytes, pbftMessageOverheadBytes));
        if (byzantineConfig != null) {
            for (Object o : network.getAllNodes()) {
                // sem try/catch: ataque nao implementado pelo protocolo deve falhar alto (criterio 4)
                ((jabs.network.node.nodes.PeerBlockchainNode<?, ?>) o).getConsensusAlgorithm().setByzantineConfig(byzantineConfig);
            }
        }
    }

    @Override
    protected void insertInitialEvents() {
        // Start continuous consensus rounds via the network with stop time
        ((PBFTLocalLANNetwork) network).startConsensusRound(simulator, this.simulationStopTime);
    }

    @Override
    public boolean simulationStopCondition() {
        return (simulator.getSimulationTime() > this.simulationStopTime);
    }
}
