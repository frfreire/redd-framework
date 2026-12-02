package jabs.consensus.algorithm;

import jabs.consensus.blockchain.LocalBlockTree;
import jabs.ledgerdata.*;
import jabs.ledgerdata.pbft.*;
import jabs.network.message.VoteMessage;
import jabs.network.node.nodes.Node;
import jabs.network.node.nodes.pbft.PBFTNode;
import jabs.simulator.event.BlockFinalizationEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;

// based on: https://sawtooth.hyperledger.org/docs/pbft/nightly/master/architecture.html
// another good source: http://ug93tad.github.io/pbft/

public class PBFT<B extends SingleParentBlock<B>, T extends Tx<T>> extends AbstractChainBasedConsensus<B, T>
        implements VotingBasedConsensus<B, T>, DeterministicFinalityConsensus<B, T> {
    private final int numAllParticipants;
    private final HashMap<B, HashMap<Node, Vote>> prepareVotes = new HashMap<>();
    private final HashMap<B, HashMap<Node, Vote>> commitVotes = new HashMap<>();
    private final HashSet<B> preparedBlocks = new HashSet<>();
    // ADR-0006 (tarefa 2, rodada 2). Pre-condicoes de fase (Castro & Liskov): um PREPARE so conta para o bloco
    // se este no ja ACEITOU o PRE_PREPARE dele; um COMMIT so conta se o no ja esta PREPARED para o bloco.
    // Aceito = PRE_PREPARE recebido e bloco conectado ao genesis (a mesma condicao sob a qual o no emite o seu PREPARE).
    private final HashSet<B> acceptedPrePrepares = new HashSet<>();
    // Politica escolhida para voto ADIANTADO (a rede simulada pode entregar PREPARE/COMMIT antes do PRE_PREPARE
    // ou antes de o no estar prepared): o voto e RETIDO aqui, nunca descartado, e reavaliado quando a
    // pre-condicao passa a valer. Mapa voter -> voto (duplicata do mesmo no nao conta duas vezes, como nos mapas
    // de votos efetivos). LinkedHashMap: reavaliacao em ordem de chegada, deterministica. Os HashMap de blocos so
    // sofrem get/put/remove por chave, nunca iteracao. Memoria: um voto por (bloco, no); as entradas de um bloco
    // sao liberadas ao reavalia-las e ao finalizar.
    // PBFT-prepare-equivocation (rodada 2, criterio 3): o bloco B fabricado pelo PREPARE equivocado
    // (PBFTConflictingBlock) nunca recebe PRE_PREPARE: nenhum primario o propoe e nenhum caminho do codigo o envia.
    // Reter PREPAREs dele nao muda NENHUMA saida (a pre-condicao de fase nunca valeria) e so consome memoria; por isso
    // o PREPARE de PBFTConflictingBlock sem PRE_PREPARE aceito NAO e retido, e seu trafego nao abre entrada nos mapas
    // blockTraffic/consensusTraffic (B nunca finaliza, logo nunca seria lido nem removido); os BYTES dele entram num
    // contador agregado (conflictingTotalBytes, ver livro de recebimento abaixo): medidos, sem retencao. A tentativa de liberar B
    // "quando o irmao A finaliza" foi medida e e INSUFICIENTE: com PRE_PREPARE equivocado, o A de B vive em ramo que
    // este no nunca finaliza (centenas de B retidos em 60 s).
    // LIMITE RESIDUAL (nao e teto geral; ver tarefa PARIDADE-teto-retencao-pbft-tendermint): PREPAREs de blocos NAO
    // conflitantes que nunca recebem PRE_PREPARE (mecanismo preexistente, nao introduzido por esta mudanca) continuam
    // retidos ate o fim; idem pendingCommits e o alreadySeenVotes do no (que ja tem teto proprio de 50000 votos,
    // preexistente). O B do PREPARE equivocado NAO e retido por A (rodada 4, criterio 8): ver alternativeFor.
    private final HashMap<B, LinkedHashMap<Node, PBFTBlockVote<B>>> pendingPrepares = new HashMap<>();
    private final HashMap<B, LinkedHashMap<Node, PBFTBlockVote<B>>> pendingCommits = new HashMap<>();
    private final HashSet<B> committedBlocks = new HashSet<>();
    /**
     * Soma da REDE por altura (mesmo acumulador do HotStuff/Tendermint; HS-CB-fase2): alimentado no MESMO ponto em que
     * o hook ja conta o pacote (so pacote que atravessou a rede simulada; autoentrega nunca chega aqui), sem corte local
     * e sem ser zerado. Nao altera nenhum contador do protocolo. Trafego alem do teto de retencao NAO cria celula por
     * altura (memoria limitada): vai para o contador sem altura.
     */
    private final jabs.metrics.NetworkHeightLedger heightLedger = new jabs.metrics.NetworkHeightLedger();
    // PBFT-prepare-equivocation (rodada 4, criterio 8): este no NAO guarda o bloco B conflitante fabricado para o
    // PREPARE equivocado de cada A. Antes havia um mapa A -> B que so era podado quando A finalizava neste no; uma
    // sequencia de A que nunca finalizam o fazia crescer sem limite. B e FUNCAO PURA de (A, este no)
    // (PBFTConflictingBlock com equals/hashCode por valor), entao recria-lo a cada PREPARE equivocado da o mesmo
    // objeto logico sem estado: retencao A -> B = 0, sem teto e sem politica de descarte para declarar.
    private int currentViewNumber = 0;
    private long rejectedPrePrepareNotPrimary;
    // ADR-0006 (tarefa 2). Quorum teorico de Castro & Liskov: com n >= 3f+1, f = floor((n-1)/3) e quorum = 2f+1.
    // Antes: (n/3)*2+1 com comparacao estrita '>', que exigia 2f+2 votos quando n = 3f+1 (n=4 exigia 4; n=7 exigia 6).
    private final int maxFaulty;
    private final int requiredVotes;

    // ADR-0006 (tarefa 1). Trafego MEDIDO, convencao "trafego recebido por no": cada instancia de PBFT
    // pertence a um unico no e so acumula bytes de pacotes que ESTE no recebeu (packet.getSize()),
    // vindos de PeerBlockchainNode#processIncomingPacket. Nenhuma formula em n, nenhum ruido.
    // C_B_total: tudo o que o no recebeu sobre o bloco (PRE_PREPARE inclui a carga do bloco).
    private final HashMap<B, Long> blockTraffic = new HashMap<>();
    // C_B_consenso: so mensagens do protocolo de votos (PRE_PREPARE sem a carga do bloco, PREPARE e COMMIT inteiros).
    private final HashMap<B, Long> consensusTraffic = new HashMap<>();

    // TODO: View change should be implemented

    private PBFTMode pbftMode = PBFTMode.NORMAL_MODE;
    private PBFTPhase pbftPhase = PBFTPhase.PRE_PREPARING;

    @Override
    public boolean isBlockFinalized(B block) {
        return false;
    }

    @Override
    public boolean isTxFinalized(T tx) {
        return false;
    }

    @Override
    public int getNumOfFinalizedBlocks() {
        return 0;
    }

    @Override
    public int getNumOfFinalizedTxs() {
        return 0;
    }

    public enum PBFTMode {
        NORMAL_MODE,
        VIEW_CHANGE_MODE
    }

    public enum PBFTPhase {
        PRE_PREPARING,
        PREPARING,
        COMMITTING
    }

    /** Legado, SO PARA TESTES: assinatura 0 e overhead 10 B. */
    @Deprecated
    public PBFT(LocalBlockTree<B> localBlockTree, int numAllParticipants, long maxFutureHorizon,
                jabs.consensus.config.PBFTConsensusConfig.LeaderPolicy leaderPolicy) {
        this(localBlockTree, numAllParticipants, maxFutureHorizon, leaderPolicy, 0,
                jabs.consensus.config.PBFTConsensusConfig.LEGACY_MESSAGE_OVERHEAD_BYTES);
    }

    /**
     * @param maxFutureHorizon     teto de retencao: bloco a mais de {@code maxFutureHorizon} alturas a frente da cabeca da
     *                             cadeia deste no tem o voto descartado sem guardar e seus bytes vao a um contador agregado
     *                             (paridade com o {@code maxFutureViewHorizon} do HotStuff). {@code > 0}, sem padrao.
     * @param signatureSizeBytes   assinatura de cada voto e da proposta (ADR-0015 Q2-C), {@code >= 0}
     * @param messageOverheadBytes overhead de cabecalho de cada mensagem (ADR-0015 Q3-A), {@code >= 0}
     */
    public PBFT(LocalBlockTree<B> localBlockTree, int numAllParticipants, long maxFutureHorizon,
                jabs.consensus.config.PBFTConsensusConfig.LeaderPolicy leaderPolicy, int signatureSizeBytes,
                int messageOverheadBytes) {
        super(localBlockTree);
        if (signatureSizeBytes < 0 || messageOverheadBytes < 0) {
            throw new IllegalArgumentException("signatureSizeBytes e messageOverheadBytes devem ser >= 0");
        }
        this.signatureSizeBytes = signatureSizeBytes;
        this.messageOverheadBytes = messageOverheadBytes;
        if (leaderPolicy == null) {
            throw new IllegalArgumentException("leaderPolicy e obrigatorio e nao tem padrao");
        }
        this.leaderPolicy = leaderPolicy;
        if (maxFutureHorizon <= 0L) {
            throw new IllegalArgumentException("maxFutureHorizon deve ser > 0: " + maxFutureHorizon);
        }
        this.maxFutureHorizon = maxFutureHorizon;
        this.numAllParticipants = numAllParticipants;
        this.maxFaulty = maxFaultyNodes(numAllParticipants);
        this.requiredVotes = quorumSize(numAllParticipants);
        this.currentMainChainHead = localBlockTree.getGenesisBlock();
    }

    /**
     * Ataques com ramo proprio no PBFT (auditoria A.1): SILENT, WITHHOLD, EQUIVOCATION e DOUBLE_SIGN.
     * Cobertura declarada: EQUIVOCATION cobre PRE_PREPARE do primario, PREPARE e COMMIT (PBFT-prepare-equivocation,
     * ADR-0015 B-35 / Q28, lacuna L3 da auditoria; igual ao Tendermint: proposta e cada fase de voto). SILENT,
     * WITHHOLD e DOUBLE_SIGN NAO tem ramo no PREPARE (nao ampliado: a decisao do humano e so a abrangencia do
     * EQUIVOCATION); DOUBLE_SIGN so existe no COMMIT.
     */
    @Override
    protected java.util.Set<jabs.config.ByzantineConfig.AttackType> supportedAttacks() {
        return java.util.EnumSet.of(jabs.config.ByzantineConfig.AttackType.SILENT,
                jabs.config.ByzantineConfig.AttackType.WITHHOLD,
                jabs.config.ByzantineConfig.AttackType.EQUIVOCATION,
                jabs.config.ByzantineConfig.AttackType.DOUBLE_SIGN);
    }

    /** f = floor((n-1)/3): maximo de nos bizantinos tolerados com n participantes (0 se n < 4). */
    public static int maxFaultyNodes(int numAllParticipants) {
        return Math.max(0, (numAllParticipants - 1) / 3);
    }

    /**
     * Quorum minimo que garante que DOIS quorums quaisquer se intersectem em pelo menos f+1 nos (logo, em pelo menos um honesto):
     * {@code q = ceil((n+f+1)/2) = floor((n+f)/2) + 1}, f = floor((n-1)/3). Coincide com 2f+1 quando n = 3f+1 (n=4 -> 3, 7 -> 5, 10 -> 7, 16 -> 11,
     * 64 -> 43, 256 -> 171, 400 -> 267) e e MAIOR que 2f+1 quando n = 3f+2 ou 3f+3 (n=128: 86, nao 85; n=800: 534, nao 533). Com 2f+1 em
     * n = 3f+2 a intersecao e de apenas f nos (podem ser todos bizantinos). Vivacidade: q <= n-f em todo n >= 4.
     * Usado com {@code >=} em {@link #checkVotes} nas fases PREPARE e COMMIT.
     */
    public static int quorumSize(int numAllParticipants) {
        return (numAllParticipants + maxFaultyNodes(numAllParticipants)) / 2 + 1;
    }

    /** Numero de votos (nos distintos) exigido por fase: 2f+1. */
    public int getRequiredVotes() {
        return requiredVotes;
    }

    /** f usado no calculo do quorum. */
    public int getMaxFaulty() {
        return maxFaulty;
    }

    /** O bloco atingiu o quorum de PREPARE neste no. */
    public boolean isPrepared(B block) {
        return preparedBlocks.contains(block);
    }

    /** Este no recebeu e aceitou o PRE_PREPARE do bloco (pre-condicao para contar PREPAREs). */
    public boolean hasAcceptedPrePrepare(B block) {
        return acceptedPrePrepares.contains(block);
    }

    /** Votos PREPARE e COMMIT retidos (adiantados) para o bloco, aguardando a pre-condicao de fase. */
    public int getPendingVoteCount(B block) {
        LinkedHashMap<Node, PBFTBlockVote<B>> p = pendingPrepares.get(block);
        LinkedHashMap<Node, PBFTBlockVote<B>> c = pendingCommits.get(block);
        return (p == null ? 0 : p.size()) + (c == null ? 0 : c.size());
    }

    /** O bloco atingiu o quorum de COMMIT (finalizado localmente) neste no. */
    public boolean isCommitted(B block) {
        return committedBlocks.contains(block);
    }

    // PBFT-prepare-equivocation (rodada 3, criterio 1). LIVRO DE RECEBIMENTO por no, tamanho constante (6 long): todo
    // byte de voto PBFT entregue pela rede a este no cai em EXATAMENTE UMA destas tres categorias, de modo que
    //   bytes entregues = atribuido + posterior + conflitante      (separado para C_B_total e para C_B_consenso)
    //  - atribuido: somado a um bloco que ainda pode finalizar (aberto em blockTraffic ou ja lido por um
    //    BlockFinalizationEvent). E o unico que chega a coluna TrafficUntilFinalization / TrafficConsensus...;
    //  - posterior: chegou depois da finalizacao local do bloco (corte da metrica "ate a finalizacao"; ja era
    //    descartado, agora e contado);
    //  - conflitante: pacote cujo voto nomeia um PBFTConflictingBlock (B do PREPARE equivocado). B nunca finaliza,
    //    logo nenhum evento o leria: abrir entrada por B em blockTraffic/consensusTraffic seria retencao eterna
    //    (rodada 2). O byte e MEDIDO e entra neste contador agregado, sem chave por bloco: memoria O(1) em B.
    // Por que NAO e somado ao C_B de nenhum evento: B nao e A; atribuir ao A irmao seria por palpite (a regra do
    // Tendermint/HotStuff para voto nil) e mudaria colunas/saida. O contador e lido por getConflictingBlockTraffic
    // e fecha o livro em getAccountedVoteBytes, sem tocar CSV nem cabecalho.
    private long attributedTotalBytes;
    private long attributedConsensusBytes;
    private long afterFinalizationTotalBytes;
    private long afterFinalizationConsensusBytes;
    private long conflictingTotalBytes;
    // PARIDADE-teto-retencao-pbft-tendermint: votos de blocos alem do teto de alturas a frente sao descartados e contados
    private final long maxFutureHorizon;
    private final int signatureSizeBytes;
    private final int messageOverheadBytes;
    private final jabs.consensus.config.PBFTConsensusConfig.LeaderPolicy leaderPolicy;
    private long beyondHorizonTotalBytes;
    private long beyondHorizonConsensusBytes;
    private long discardedBeyondHorizon;

    /** Bloco a mais de {@code maxFutureHorizon} alturas a frente da cabeca da cadeia deste no (so olha altura; sem overflow). */
    private boolean beyondHorizon(B block) {
        return (long) block.getHeight() - (long) currentMainChainHead.getHeight() > maxFutureHorizon;
    }

    /** Votos descartados por estarem alem do teto de retencao (nao retidos). */
    /** Soma da rede por altura deste no (HS-CB-fase2); lida por {@link jabs.metrics.CbRedeMedida}. */
    public jabs.metrics.NetworkHeightLedger getHeightLedger() {
        return heightLedger;
    }

    public long getDiscardedBeyondHorizon() {
        return discardedBeyondHorizon;
    }

    public long getMaxFutureHorizon() {
        return maxFutureHorizon;
    }
    private long conflictingConsensusBytes;

    /**
     * Acumula C_B_total (bytes recebidos por este no, incluindo a carga do bloco no PRE_PREPARE).
     * Chamado por {@link jabs.network.node.nodes.PeerBlockchainNode#processIncomingPacket} com
     * {@code packet.getSize()}. Pacotes que chegam depois da finalizacao local do bloco nao entram no C_B do
     * bloco (a metrica e "ate a finalizacao" e isso evita acumulo sem fim), mas vao ao contador agregado
     * "posterior"; pacotes de bloco conflitante vao ao contador agregado "conflitante". Nenhum byte some.
     */
    public void addBlockTraffic(B block, long bytes) {
        if (!(block instanceof PBFTConflictingBlock) && beyondHorizon(block)) {
            heightLedger.addUnattributed(bytes);
        } else {
            heightLedger.addBlockPacket(block.getHeight(), bytes);
        }
        if (block instanceof PBFTConflictingBlock) {
            conflictingTotalBytes += bytes;
            return;
        }
        if (beyondHorizon(block)) {
            beyondHorizonTotalBytes += bytes;
            return;
        }
        if (committedBlocks.contains(block)) {
            afterFinalizationTotalBytes += bytes;
            return;
        }
        attributedTotalBytes += bytes;
        blockTraffic.put(block, blockTraffic.getOrDefault(block, 0L) + bytes);
    }

    /**
     * Acumula C_B_consenso (bytes recebidos por este no que pertencem so ao protocolo de votos,
     * sem a carga do bloco carregada no PRE_PREPARE). Mesma regra de destino de {@link #addBlockTraffic}.
     */
    public void addConsensusMessageTraffic(B block, long bytes) {
        if (block instanceof PBFTConflictingBlock || !beyondHorizon(block)) {
            heightLedger.addConsensusBytes(block.getHeight(), bytes);
        }
        if (block instanceof PBFTConflictingBlock) {
            conflictingConsensusBytes += bytes;
            return;
        }
        if (beyondHorizon(block)) {
            beyondHorizonConsensusBytes += bytes;
            return;
        }
        if (committedBlocks.contains(block)) {
            afterFinalizationConsensusBytes += bytes;
            return;
        }
        attributedConsensusBytes += bytes;
        consensusTraffic.put(block, consensusTraffic.getOrDefault(block, 0L) + bytes);
    }

    @Override
    public boolean separatesSelfDelivery() {
        return true;
    }

    // D2 (ADR-0015, registro de 10/11/2026): AUTOENTREGA = pacote que este no entrega a si mesmo (Packet.getFrom() == este
    // no). No PBFT ela PERCORRE a rede simulada (o broadcast do PBFTP2P inclui o remetente: fila de envio, latencia,
    // fila de recepcao), logo o pacote continua ocupando a fila e a dinamica NAO muda; muda so a CONTABILIDADE: o byte
    // sai de C_B_total/C_B_consenso (regra 6 do AGENTS.md) e vai para estes contadores PROPRIOS, mesma regra de destino
    // (aberto por bloco; posterior; conflitante) e mesmo livro:
    //   bytes de voto entregues a este no = getAccountedVoteBytes() + getAccountedSelfDeliveryBytes()
    private final HashMap<B, Long> selfBlockTraffic = new HashMap<>();
    private final HashMap<B, Long> selfConsensusTraffic = new HashMap<>();
    private long selfAttributedTotalBytes;
    private long selfAttributedConsensusBytes;
    private long selfAfterFinalizationTotalBytes;
    private long selfAfterFinalizationConsensusBytes;
    private long selfConflictingTotalBytes;
    private long selfConflictingConsensusBytes;
    private long selfBeyondHorizonTotalBytes;
    private long selfBeyondHorizonConsensusBytes;

    /** Autoentrega, parte C_B_total (pacote inteiro). Mesma regra de destino de {@link #addBlockTraffic}, contadores proprios. */
    public void addSelfDeliveryBlockTraffic(B block, long bytes) {
        if (block instanceof PBFTConflictingBlock) {
            selfConflictingTotalBytes += bytes;
            return;
        }
        if (beyondHorizon(block)) {
            selfBeyondHorizonTotalBytes += bytes;
            return;
        }
        if (committedBlocks.contains(block)) {
            selfAfterFinalizationTotalBytes += bytes;
            return;
        }
        selfAttributedTotalBytes += bytes;
        selfBlockTraffic.put(block, selfBlockTraffic.getOrDefault(block, 0L) + bytes);
    }

    /** Autoentrega, parte C_B_consenso. Mesma regra de destino de {@link #addConsensusMessageTraffic}. */
    public void addSelfDeliveryConsensusTraffic(B block, long bytes) {
        if (block instanceof PBFTConflictingBlock) {
            selfConflictingConsensusBytes += bytes;
            return;
        }
        if (beyondHorizon(block)) {
            selfBeyondHorizonConsensusBytes += bytes;
            return;
        }
        if (committedBlocks.contains(block)) {
            selfAfterFinalizationConsensusBytes += bytes;
            return;
        }
        selfAttributedConsensusBytes += bytes;
        selfConsensusTraffic.put(block, selfConsensusTraffic.getOrDefault(block, 0L) + bytes);
    }

    /** Fecha o livro da autoentrega (C_B_total): atribuido + posterior + conflitante. */
    public long getAccountedSelfDeliveryBytes() {
        return selfAttributedTotalBytes + selfAfterFinalizationTotalBytes + selfConflictingTotalBytes
                + selfBeyondHorizonTotalBytes;
    }

    /** Fecha o livro da autoentrega (C_B_consenso). */
    public long getAccountedSelfDeliveryConsensusBytes() {
        return selfAttributedConsensusBytes + selfAfterFinalizationConsensusBytes + selfConflictingConsensusBytes
                + selfBeyondHorizonConsensusBytes;
    }

    /** Autoentrega acumulada (aberta) para o bloco, total; 0 se nada. */
    public long getSelfDeliveryTraffic(B block) {
        return selfBlockTraffic.getOrDefault(block, 0L);
    }

    /** Autoentrega acumulada (aberta) para o bloco, so-consenso; 0 se nada. */
    public long getSelfDeliveryConsensusTraffic(B block) {
        return selfConsensusTraffic.getOrDefault(block, 0L);
    }

    /** Entradas abertas nos mapas de autoentrega por bloco (nunca inclui bloco conflitante). */
    public int getOpenSelfDeliveryEntryCount() {
        return selfBlockTraffic.size() + selfConsensusTraffic.size();
    }

    /** Bytes (pacote inteiro) de votos que nomeiam um bloco conflitante (PREPARE equivocado) recebidos por este no. */
    public long getConflictingBlockTraffic() {
        return conflictingTotalBytes;
    }

    /** Parte "consenso" (igual ao pacote, pois PREPARE/COMMIT sao 100% protocolo) do trafego de bloco conflitante. */
    public long getConflictingBlockConsensusTraffic() {
        return conflictingConsensusBytes;
    }

    /** Bytes recebidos depois da finalizacao local do bloco que nomeiam (corte "ate a finalizacao"). */
    public long getAfterFinalizationTraffic() {
        return afterFinalizationTotalBytes;
    }

    /** Bytes atribuidos a blocos que podem finalizar (abertos ou ja lidos por um BlockFinalizationEvent). */
    public long getAttributedTraffic() {
        return attributedTotalBytes;
    }

    /**
     * Fecha o livro: atribuido + posterior + conflitante = bytes de voto PBFT entregues a este no pela rede.
     * Versao C_B_total; {@link #getAccountedConsensusBytes()} e a de C_B_consenso.
     */
    public long getAccountedVoteBytes() {
        return attributedTotalBytes + afterFinalizationTotalBytes + conflictingTotalBytes + beyondHorizonTotalBytes;
    }

    public long getAccountedConsensusBytes() {
        return attributedConsensusBytes + afterFinalizationConsensusBytes + conflictingConsensusBytes
                + beyondHorizonConsensusBytes;
    }

    /** Entradas abertas nos mapas por bloco (blockTraffic): nunca inclui bloco conflitante. */
    public int getOpenTrafficEntryCount() {
        return blockTraffic.size() + consensusTraffic.size();
    }

    /** C_B_total acumulado por este no para o bloco (0 se nada foi recebido). */
    public long getBlockTraffic(B block) {
        return blockTraffic.getOrDefault(block, 0L);
    }

    /** C_B_consenso acumulado por este no para o bloco (0 se nada foi recebido). */
    public long getConsensusMessageTraffic(B block) {
        return consensusTraffic.getOrDefault(block, 0L);
    }

    public void newIncomingVote(Vote vote) {
        if (vote instanceof PBFTBlockVote) { // for the time being, the view change votes are not supported
            PBFTBlockVote<B> blockVote = (PBFTBlockVote<B>) vote;
            B block = blockVote.getBlock();
            if (!(block instanceof PBFTConflictingBlock) && beyondHorizon(block)) {
                discardedBeyondHorizon++; // teto de retencao: nao guarda nem conta o voto
                return;
            }
            switch (blockVote.getVoteType()) {
                case PRE_PREPARE :
                    // T6 / ADR-0007: so o primario da altura do bloco pode propor. O resto e descartado e contado.
                    if (blockVote.getVoter().nodeID != primaryForHeight(block.getHeight())) {
                        rejectedPrePrepareNotPrimary++;
                        break;
                    }
                    if (!this.localBlockTree.contains(block)) {
                        this.localBlockTree.add(block);
                    }
                    if (this.localBlockTree.getLocalBlock(block).isConnectedToGenesis) {
                        boolean firstAcceptance = acceptedPrePrepares.add(block);
                        this.pbftPhase = PBFTPhase.PREPARING;
                        if (isPrepareEquivocator()) {
                            // PBFT-prepare-equivocation (ADR-0015 B-35): PREPARE equivocado. Sem catch: falha de envio
                            // ou rede sem destinatarios honestos disjuntos propaga (criterio 4).
                            broadcastPrepareEquivocation(block);
                        } else {
                            this.peerBlockchainNode.broadcastMessage(
                                    new VoteMessage(
                                            new PBFTPrepareVote<>(this.peerBlockchainNode, blockVote.getBlock(), messageOverheadBytes, signatureSizeBytes)
                                    )
                            );
                        }
                        if (firstAcceptance) {
                            // PREPAREs que chegaram antes do PRE_PREPARE sao reavaliados agora, sem perder voto.
                            LinkedHashMap<Node, PBFTBlockVote<B>> early = pendingPrepares.remove(block);
                            if (early != null) {
                                for (PBFTBlockVote<B> v : early.values()) {
                                    countPrepare(v, block);
                                }
                            }
                        }
                    }
                    break;
                case PREPARE:
                    if (acceptedPrePrepares.contains(block)) {
                        countPrepare(blockVote, block);
                    } else if (block instanceof PBFTConflictingBlock) {
                        // Bloco fabricado pelo ataque, nunca proposto: seu PREPARE nunca poderia ser contado; nao retem.
                    } else {
                        pendingPrepares.computeIfAbsent(block, k -> new LinkedHashMap<>())
                                .put(blockVote.getVoter(), blockVote);
                    }
                    break;
                case COMMIT:
                    if (preparedBlocks.contains(block)) {
                        checkVotes(blockVote, block, commitVotes, committedBlocks, PBFTPhase.PRE_PREPARING);
                    } else {
                        pendingCommits.computeIfAbsent(block, k -> new LinkedHashMap<>())
                                .put(blockVote.getVoter(), blockVote);
                    }
                    break;
            }
        }
    }

    /**
     * Conta um PREPARE de bloco cujo PRE_PREPARE ja foi aceito. Ao atingir o quorum o no fica prepared, emite o
     * seu COMMIT (dentro de {@link #checkVotes}) e so entao reavalia os COMMITs que chegaram adiantados.
     */
    private void countPrepare(PBFTBlockVote<B> vote, B block) {
        boolean wasPrepared = preparedBlocks.contains(block);
        checkVotes(vote, block, prepareVotes, preparedBlocks, PBFTPhase.COMMITTING);
        if (!wasPrepared && preparedBlocks.contains(block)) {
            LinkedHashMap<Node, PBFTBlockVote<B>> early = pendingCommits.remove(block);
            if (early != null) {
                for (PBFTBlockVote<B> v : early.values()) {
                    checkVotes(v, block, commitVotes, committedBlocks, PBFTPhase.PRE_PREPARING);
                }
            }
        }
    }

    /** Blocos CONFLITANTES (B do PREPARE equivocado) com PREPARE retido neste no: deve ser sempre 0. */
    public int getPendingConflictingPrepareBlockCount() {
        int c = 0;
        for (B b : pendingPrepares.keySet()) { // so conta; nao decide comportamento
            if (b instanceof PBFTConflictingBlock) {
                c++;
            }
        }
        return c;
    }

    /**
     * Conta votos por voter distinto (mapa voter -> voto: duplicata do mesmo no nao conta duas vezes) e
     * avanca de fase ao atingir o quorum 2f+1 com {@code >=}. Vale para PREPARE e COMMIT.
     *
     * Contagem adotada (ADR-0006, tarefa 2):
     *  - O broadcast de {@code Node#broadcastMessage} inclui o proprio no entre os vizinhos (PBFTP2P adiciona
     *    todos os nos da rede), logo o proprio voto chega a si mesmo e ENTRA no mapa. Quorum = 2f+1 votos de nos
     *    distintos, incluindo o proprio.
     *  - PREPARE: o PRE_PREPARE nao e contado como voto separado. Ele entra de forma implicita: so envia PREPARE
     *    quem recebeu e aceitou o PRE_PREPARE, e o primario tambem envia o seu PREPARE (recebe o proprio
     *    PRE_PREPARE). Assim "pre-prepare + 2f prepares" do artigo equivale aqui a 2f+1 PREPAREs distintos,
     *    sem contar o PRE_PREPARE duas vezes.
     *  - COMMIT: 2f+1 COMMITs distintos, incluindo o proprio.
     *
     * Pre-condicoes (rodada 2): para PREPARE este metodo so e chamado depois de o PRE_PREPARE do bloco ter sido
     * aceito, e para COMMIT depois de o no estar prepared para o bloco (ver {@link #newIncomingVote}); votos
     * adiantados ficam retidos em pendingPrepares/pendingCommits e voltam aqui quando a pre-condicao vale.
     */
    private void checkVotes(PBFTBlockVote<B> vote, B block, HashMap<B, HashMap<Node, Vote>> votes, HashSet<B> blocks, PBFTPhase nextStep) {
        if (!blocks.contains(block)) {
            if (!votes.containsKey(block)) { // this the first vote received for this block
                votes.put(block, new HashMap<>());
            }
            votes.get(block).put(vote.getVoter(), vote);
            int currentVotes = votes.get(block).size();

            if (currentVotes >= this.requiredVotes) {
                blocks.add(block);
                this.pbftPhase = nextStep;
                switch (nextStep) {
                    case PRE_PREPARING:
                        // T6 / ADR-0007 (opcao 2): a view e a ALTURA decidida, igual em todos os nos corretos (nao mais um
                        // contador local de commits, que divergia entre nos e deixava varios nos se julgarem primario).
                        this.currentViewNumber = Math.max(this.currentViewNumber, block.getHeight());
                        this.currentMainChainHead = block;
                        heightLedger.markFinalized(block.getHeight()); // so rotula (i); o corte nao muda
                        updateChain();

                        // Fire BlockFinalizationEvent for metrics collection
                        if (this.peerBlockchainNode != null && this.peerBlockchainNode.getSimulator() != null) {
                            // Clear vote maps for finalized block to prevent memory leaks
                            prepareVotes.remove(block);
                            commitVotes.remove(block);
                            pendingPrepares.remove(block);
                            pendingCommits.remove(block);
                            // ADR-0006: trafego MEDIDO (bytes recebidos por este no ate a finalizacao local),
                            // decomposto em C_B_total e C_B_consenso. Sentinela -1 nao e usado aqui: 0 e 0 medido.
                            long totalTraffic = blockTraffic.getOrDefault(block, 0L);
                            long consensusOnlyTraffic = consensusTraffic.getOrDefault(block, 0L);
                            blockTraffic.remove(block);
                            consensusTraffic.remove(block);
                            // D2: autoentrega do bloco neste no (medida, fora do C_B principal); zero e zero medido
                            long selfTotalTraffic = selfBlockTraffic.getOrDefault(block, 0L);
                            long selfConsensusOnlyTraffic = selfConsensusTraffic.getOrDefault(block, 0L);
                            selfBlockTraffic.remove(block);
                            selfConsensusTraffic.remove(block);
                            this.peerBlockchainNode.getSimulator().putEvent(
                                new BlockFinalizationEvent(
                                    this.peerBlockchainNode.getSimulator().getSimulationTime(),
                                    this.peerBlockchainNode,
                                    block,
                                    totalTraffic,
                                    consensusOnlyTraffic,
                                    selfTotalTraffic,
                                    selfConsensusOnlyTraffic
                                ),
                                0
                            );
                        }
                        
                        if (this.peerBlockchainNode.nodeID == this.getCurrentPrimaryNumber()) {
                            proposeChildOf(block);
                        }
                        break;
                    case COMMITTING:
                        // Commit broadcasting may be manipulated by Byzantine nodes
                        boolean isByzCommit = isByzantineValidator(this.peerBlockchainNode.nodeID);
                        String attackCommit = (byzantineConfig == null) ? null : byzantineConfig.getAttackType();
                        if (isByzCommit && attackCommit != null) attackCommit = attackCommit.toUpperCase();

                        if (isByzCommit && "SILENT".equals(attackCommit)) {
                            // do nothing
                        } else if (isByzCommit && "WITHHOLD".equals(attackCommit)) {
                            // withhold commit
                        } else if (isByzCommit && "EQUIVOCATION".equals(attackCommit)) {
                            // Sem catch: mesma regra do ramo PRE_PREPARE (falha propaga, criterio 4).
                            broadcastEquivocation(block, false);
                        } else if (isByzCommit && "DOUBLE_SIGN".equals(attackCommit)) {
                            // Broadcast two conflicting commits quickly
                            this.peerBlockchainNode.broadcastMessage(new VoteMessage(new PBFTCommitVote<>(this.peerBlockchainNode, block, messageOverheadBytes, signatureSizeBytes)));
                            this.peerBlockchainNode.broadcastMessage(new VoteMessage(new PBFTCommitVote<>(this.peerBlockchainNode, block, messageOverheadBytes, signatureSizeBytes)));
                        } else {
                            this.peerBlockchainNode.broadcastMessage(
                                    new VoteMessage(
                                            new PBFTCommitVote<>(this.peerBlockchainNode, block, messageOverheadBytes, signatureSizeBytes)
                                    )
                            );
                        }
                        break;
                }
            }
        }
    }

    /**
     * EQUIVOCATION (PRE_PREPARE do primario ou COMMIT; o PREPARE tem {@link #broadcastPrepareEquivocation}): envia DOIS votos conflitantes (sobre dois blocos distintos
     * amostrados) a metades disjuntas dos vizinhos: indices [0, half) recebem o bloco A e [half, n) o bloco B,
     * com {@code half = max(1, n/2)}. Semantica identica a anterior; a diferenca e que NADA e engolido: nenhum
     * {@code catch}, entao falha de envio, de cast ou de amostragem propaga e derruba a simulacao em vez de
     * deixar o ataque deixar de ser aplicado em silencio (criterio 4).
     *
     * Pre-condicao verificada de forma explicita e deterministica em {@link #requireEquivocationSplit}: cada metade
     * precisa ter ao menos um destinatario honesto, senao o conflito nao seria observavel por ninguem honesto e
     * o ataque degradaria para algo diferente de equivocacao. Como a checagem vem antes de qualquer sorteio ou
     * envio, ela nao consome aleatoriedade: execucoes validas continuam com a mesma saida para a mesma semente.
     */
    @SuppressWarnings("unchecked")
    private void broadcastEquivocation(B block, boolean prePrepare) {
        String phase = prePrepare ? "PRE_PREPARE" : "COMMIT";
        java.util.List<Node> neighbors = this.peerBlockchainNode.getP2pConnections().getNeighbors();
        int half = requireEquivocationSplit(neighbors, phase);
        PBFTBlock a;
        PBFTBlock b;
        if (!prePrepare && peerBlockchainNode.getSimulator().getDemandSource() != null) {
            // COMMIT equivocado COM demanda: os dois blocos sao FABRICADOS pelo ataque (nunca propostos). Nenhum deles retira tx da
            // fila: antes, 'a' drenava ate L tx a cada commit de cada no bizantino e o lider honesto propunha bloco vazio
            // (E2: 38% de blocos vazios e so ~33% das tx confirmadas, com 97% dos blocos finalizados).
            a = fabricatedBlock((PBFTBlock) block);
            b = fabricatedBlock((PBFTBlock) block);
        } else {
            a = proposalBlock((PBFTBlock) block);
            b = conflictingProposalBlock((PBFTBlock) block, a);
        }
        for (int i = 0; i < neighbors.size(); i++) {
            Node nb = neighbors.get(i);
            B chosen = (B) ((i < half) ? a : b);
            Vote vote = prePrepare
                    ? new PBFTPrePrepareVote<>(this.peerBlockchainNode, chosen, messageOverheadBytes, signatureSizeBytes)
                    : new PBFTCommitVote<>(this.peerBlockchainNode, chosen, messageOverheadBytes, signatureSizeBytes);
            this.peerBlockchainNode.getNodeNetworkInterface().addToUpLinkQueue(
                    new jabs.network.message.Packet(this.peerBlockchainNode, nb, new VoteMessage(vote)));
        }
    }

    /**
     * Este no e bizantino E o ataque configurado e EQUIVOCATION. Sem config: falso, sem efeito colateral (nao toca
     * o enum AttackType: comparacao por nome, como os demais ramos do PBFT, para o caminho honesto nao mudar).
     */
    private boolean isPrepareEquivocator() {
        return isByzantineValidator(this.peerBlockchainNode.nodeID)
                && "EQUIVOCATION".equals(getByzantineAttackType());
    }

    /**
     * PREPARE equivocado (PBFT-prepare-equivocation; ADR-0015 B-35, lacuna L3): o PREPARE do bloco real A (aquele cujo
     * PRE_PREPARE este no aceitou) vai aos vizinhos [0, half) e um PREPARE de um bloco conflitante B aos demais, com a
     * MESMA particao ({@code half = max(1, n/2)}), a MESMA pre-condicao ({@link #requireEquivocationSplit}) e o mesmo
     * envio (um pacote por vizinho, {@code addToUpLinkQueue}) que PRE_PREPARE e COMMIT equivocados. Mesma forma do
     * Tendermint (A real a uma metade, B alternativo a outra). Sem catch: falha propaga (criterio 4).
     * B vem de {@link #alternativeFor} (uma vez por broadcast: as duas metades veem cada uma um bloco so); nao consome
     * aleatoriedade e nao fica guardado.
     */
    private void broadcastPrepareEquivocation(B block) {
        java.util.List<Node> neighbors = this.peerBlockchainNode.getP2pConnections().getNeighbors();
        int half = requireEquivocationSplit(neighbors, "PREPARE");
        B alternative = alternativeFor(block);
        for (int i = 0; i < neighbors.size(); i++) {
            Vote vote = new PBFTPrepareVote<>(this.peerBlockchainNode, i < half ? block : alternative, messageOverheadBytes, signatureSizeBytes);
            this.peerBlockchainNode.getNodeNetworkInterface().addToUpLinkQueue(
                    new jabs.network.message.Packet(this.peerBlockchainNode, neighbors.get(i), new VoteMessage(vote)));
        }
    }

    /**
     * Bloco B conflitante com {@code real}: mesmo pai, altura, tamanho e instante de criacao, identidade e hash
     * distintos, sem transacoes. Nao consome aleatoriedade e NAO e guardado: {@link PBFTConflictingBlock} e funcao pura
     * de (real, este no) com equals/hashCode por valor, entao chamar de novo para o mesmo A devolve um bloco igual
     * (equals) e a retencao por A deixa de existir. Falha alto se nao ha pai (genesis).
     */
    @SuppressWarnings("unchecked")
    private B alternativeFor(B real) {
        if (real.getParents().isEmpty() || real.getParents().get(0) == null) {
            throw new IllegalStateException("EQUIVOCATION em PREPARE (no " + this.peerBlockchainNode.nodeID
                    + "): bloco real sem pai (genesis?) na altura " + real.getHeight()
                    + "; nao ha como fabricar o conflito");
        }
        PBFTBlock alternative = new PBFTConflictingBlock((PBFTBlock) real, (PBFTNode) this.peerBlockchainNode);
        if (alternative == real) {
            throw new IllegalStateException("EQUIVOCATION em PREPARE: bloco alternativo nao e distinto do real");
        }
        return (B) alternative;
    }

    /**
     * Valida que a rede permite equivocar: ao menos 2 vizinhos (para haver duas metades nao vazias) e ao menos
     * um destinatario HONESTO em cada metade. Caso contrario falha alto com mensagem clara, em vez de degradar
     * o ataque para comportamento honesto ou para um conflito que so bizantinos veem.
     *
     * @return {@code half}, o tamanho da primeira metade (indices [0, half) recebem o bloco A)
     * @throws IllegalStateException se a rede nao tem destinatarios honestos disjuntos suficientes
     */
    private int requireEquivocationSplit(java.util.List<Node> neighbors, String phase) {
        int size = neighbors.size();
        if (size < 2) {
            throw new IllegalStateException("EQUIVOCATION em " + phase + " (no " + this.peerBlockchainNode.nodeID
                    + ") exige ao menos 2 vizinhos para enviar votos conflitantes a destinatarios disjuntos; "
                    + "a rede tem " + size + ". Ataque nao aplicado: simulacao abortada em vez de degradar.");
        }
        int half = Math.max(1, size / 2);
        int honestFirst = 0;
        int honestSecond = 0;
        for (int i = 0; i < size; i++) {
            Node nb = neighbors.get(i);
            if (nb == null) {
                throw new IllegalStateException("EQUIVOCATION em " + phase + " (no " + this.peerBlockchainNode.nodeID
                        + "): vizinho nulo no indice " + i + "; rede mal formada.");
            }
            if (!isByzantineValidator(nb.nodeID)) {
                if (i < half) {
                    honestFirst++;
                } else {
                    honestSecond++;
                }
            }
        }
        if (honestFirst == 0 || honestSecond == 0) {
            throw new IllegalStateException("EQUIVOCATION em " + phase + " (no " + this.peerBlockchainNode.nodeID
                    + ") exige ao menos 1 destinatario honesto em cada metade disjunta dos vizinhos; "
                    + "honestos na 1a metade=" + honestFirst + ", na 2a=" + honestSecond + " (n=" + size
                    + "). Ataque nao aplicado: simulacao abortada em vez de degradar para no honesto.");
        }
        return half;
    }

    @Override
    public void newIncomingBlock(B block) {

    }

    /**
     * @param block
     * @return
     */
    @Override
    public boolean isBlockConfirmed(B block) {
        return false;
    }

    /**
     * @param block
     * @return
     */
    @Override
    public boolean isBlockValid(B block) {
        return false;
    }

    public int getCurrentViewNumber() {
        return this.currentViewNumber;
    }

    /**
     * Primario que propoe o bloco de ALTURA {@code height} (T6 / ADR-0007, opcao 2): {@code (altura decidida + trocas) % n}
     * com {@code trocas = 0} (sem view change). Funcao so da altura e de n: igual em todos os nos corretos.
     */
    public int primaryForHeight(long height) {
        if (leaderPolicy == jabs.consensus.config.PBFTConsensusConfig.LeaderPolicy.STABLE) {
            return jabs.consensus.config.PBFTConsensusConfig.STABLE_LEADER_ID; // lider estavel (PI-14): sempre o mesmo no
        }
        return (int) Math.floorMod(height - 1L, (long) this.numAllParticipants);
    }

    public int getSignatureSizeBytes() {
        return signatureSizeBytes;
    }

    public int getMessageOverheadBytes() {
        return messageOverheadBytes;
    }

    public jabs.consensus.config.PBFTConsensusConfig.LeaderPolicy getLeaderPolicy() {
        return leaderPolicy;
    }

    /** Primario do PROXIMO bloco (altura da cabeca decidida + 1). View = altura decidida, entao {@code view % n}. */
    public int getCurrentPrimaryNumber() {
        return primaryForHeight((long) this.currentViewNumber + 1L);
    }

    /** PRE_PREPAREs rejeitados por nao virem do primario da altura do bloco (T6). Honesto sem ataque: 0. */
    public long getRejectedPrePrepareNotPrimary() {
        return rejectedPrePrepareNotPrimary;
    }

    /**
     * Propoe o filho de {@code parent}, com o comportamento (honesto ou bizantino) do no. Caminho UNICO de proposta:
     * chamado pelo primario da altura apos decidir {@code parent} e pelo agendador da rede para o primeiro bloco.
     */
    @SuppressWarnings("unchecked")
    public void proposeChildOf(B parent) {
        boolean isByz = isByzantineValidator(this.peerBlockchainNode.nodeID);
        String attack = (byzantineConfig == null) ? null : byzantineConfig.getAttackType();
        if (isByz && attack != null) attack = attack.toUpperCase();

        if (isByz && "SILENT".equals(attack)) {
            // Do not broadcast anything
        } else if (isByz && "WITHHOLD".equals(attack)) {
            // Withhold pre-prepare: do nothing
        } else if (isByz && "EQUIVOCATION".equals(attack)) {
            // Send conflicting pre-prepare messages to different halves of neighbors.
            // Sem catch: falha de envio ou rede sem destinatarios honestos disjuntos propaga (criterio 4).
            broadcastEquivocation(parent, true);
        } else {
            // Normal broadcast
            this.peerBlockchainNode.broadcastMessage(
                    new VoteMessage(
                            new PBFTPrePrepareVote<>(this.peerBlockchainNode,
                                    proposalBlock((PBFTBlock) parent)
                            , messageOverheadBytes, signatureSizeBytes)
                    )
            );
        }
    }

    /**
     * Bloco proposto. Sem fonte de demanda no simulador: o de sempre (50 tx, tamanho sorteado). Com fonte (ADR-0013):
     * ate L transacoes da fila, tamanho = soma dos tamanhos (pode ser vazio; o ritmo e o do protocolo).
     */
    @SuppressWarnings("unchecked")
    private PBFTBlock proposalBlock(PBFTBlock parent) {
        jabs.demand.DemandSource<?> src = peerBlockchainNode.getSimulator().getDemandSource();
        if (src == null) {
            return BlockFactory.samplePBFTBlockWithTx(peerBlockchainNode.getSimulator(),
                    peerBlockchainNode.getNetwork().getRandom(), (PBFTNode) this.peerBlockchainNode, parent, 50);
        }
        return BlockFactory.samplePBFTBlockFromQueue(peerBlockchainNode.getSimulator(),
                (PBFTNode) this.peerBlockchainNode, parent,
                (java.util.Set<jabs.ledgerdata.pbft.PBFTTx>) src.take(src.getBatchMax()));
    }

    /** Bloco fabricado pelo ataque: MESMO tamanho do bloco de referencia, sem transacoes, objeto novo (hash distinto). */
    private PBFTBlock fabricatedBlock(PBFTBlock reference) {
        return new jabs.ledgerdata.pbft.PBFTBlockWithTx(reference.getSize(), reference.getHeight() + 1,
                peerBlockchainNode.getSimulator().getSimulationTime(), (PBFTNode) this.peerBlockchainNode, reference,
                new java.util.HashSet<>());
    }

    /** Bloco conflitante da equivocacao: o de sempre; com demanda, MESMO tamanho do real e sem transacoes (nao drena a fila). */
    private PBFTBlock conflictingProposalBlock(PBFTBlock parent, PBFTBlock real) {
        if (peerBlockchainNode.getSimulator().getDemandSource() == null) {
            return BlockFactory.samplePBFTBlockWithTx(peerBlockchainNode.getSimulator(),
                    peerBlockchainNode.getNetwork().getRandom(), (PBFTNode) this.peerBlockchainNode, parent, 50);
        }
        return new jabs.ledgerdata.pbft.PBFTBlockWithTx(real.getSize(), parent.getHeight() + 1,
                peerBlockchainNode.getSimulator().getSimulationTime(), (PBFTNode) this.peerBlockchainNode, parent,
                new java.util.HashSet<>());
    }

    public int getNumAllParticipants() {
        return this.numAllParticipants;
    }

    public PBFTPhase getPbftPhase() {
        return this.pbftPhase;
    }

    @Override
    protected void updateChain() {
        this.confirmedBlocks.add(this.currentMainChainHead);
        // Record acceptance for BFT per-node counters (sem catch: contabilizacao que falha deve falhar alto)
        recordBlockAcceptance(this.currentMainChainHead);
        // Prune local block DAG to free memory for very old blocks
        int threshold = Math.max(0, this.currentMainChainHead.getHeight() - 1000);
        this.localBlockTree.clearObsoleteData(threshold);
    }

    @Override
    protected int getBlockProposer(B block) {
        // Condicao legitima esperada: bloco genesis/sem criador (creator == null) -> proponente 0.
        // Checagem explicita; qualquer outra falha propaga.
        if (block != null && block.getCreator() != null) {
            return block.getCreator().nodeID;
        }
        return 0;
    }
}
