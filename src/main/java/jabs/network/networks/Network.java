package jabs.network.networks;

import jabs.consensus.config.ConsensusAlgorithmConfig;
import jabs.network.stats.NetworkStats;
import jabs.network.node.nodes.Node;
import jabs.simulator.randengine.RandomnessEngine;
import jabs.simulator.Simulator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public abstract class Network<N extends Node, NodeType extends Enum<NodeType>> {
    protected final List<N> nodes = new ArrayList<N>();
    protected final RandomnessEngine randomnessEngine;
    public final NetworkStats<NodeType> networkStats;
    public final HashMap<N, NodeType> nodeTypes = new HashMap<>();

    protected Network(RandomnessEngine randomnessEngine, NetworkStats<NodeType> networkStats) {
        this.randomnessEngine = randomnessEngine;
        this.networkStats = networkStats;
    }

    public N getRandomNode() {
        return nodes.get(randomnessEngine.sampleInt(nodes.size()));
    }

    public List<N> getAllNodes() {
        return nodes;
    }

    public N getNode(int i) {
        return nodes.get(i);
    }

    public double getLatency(N from, N to) {
        return networkStats.getLatency(nodeTypes.get(from), nodeTypes.get(to));
    };

    /**
     * Banda por no UNIFORME (ADR-0015 Q17-A, ADR-0012 item 7): quando definida, TODO no criado por esta rede recebe esta banda
     * (bits/s, subida e descida), qualquer que seja o protocolo. A amostragem original de {@link #networkStats} CONTINUA sendo
     * chamada e seu valor e descartado, para o fluxo de numeros aleatorios (regioes, paises) nao mudar: so a banda muda de
     * saida. {@code null} (padrao) = comportamento anterior, byte a byte. A latencia nao e alterada.
     */
    private Long uniformBandwidthBps = null;

    /**
     * @param bps banda uniforme em bits por segundo, ou {@code null} para voltar a banda de {@link #networkStats}
     * @throws IllegalArgumentException se {@code bps} nao for positivo
     */
    public void setUniformBandwidthBps(Long bps) {
        if (bps != null && bps <= 0L) {
            throw new IllegalArgumentException("banda uniforme deve ser > 0 bits/s: " + bps);
        }
        this.uniformBandwidthBps = bps;
    }

    public Long getUniformBandwidthBps() {
        return uniformBandwidthBps;
    }

    public long sampleDownloadBandwidth(NodeType type) {
        long sampled = networkStats.sampleDownloadBandwidth(type); // sempre chamada: preserva o fluxo aleatorio
        return uniformBandwidthBps != null ? uniformBandwidthBps : sampled;
    };
    public long sampleUploadBandwidth(NodeType type){
        long sampled = networkStats.sampleUploadBandwidth(type); // sempre chamada: preserva o fluxo aleatorio
        return uniformBandwidthBps != null ? uniformBandwidthBps : sampled;
    };

    public abstract void populateNetwork(Simulator simulator, ConsensusAlgorithmConfig consensusAlgorithmConfig);
    public abstract void populateNetwork(Simulator simulator, int numNodes,
                                         ConsensusAlgorithmConfig consensusAlgorithmConfig);
    public abstract void addNode(N node);

    public void addNode(N node, NodeType nodeType) {
        nodes.add(node);
        nodeTypes.put(node, nodeType);
    }

    public RandomnessEngine getRandom() {
        return this.randomnessEngine;
    }
}

