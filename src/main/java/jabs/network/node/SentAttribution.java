package jabs.network.node;

import jabs.consensus.algorithm.HotStuff;
import jabs.consensus.algorithm.PBFT;
import jabs.consensus.algorithm.Tendermint;
import jabs.ledgerdata.Block;
import jabs.ledgerdata.hotstuff.HotStuffQcMessage;
import jabs.ledgerdata.hotstuff.HotStuffVote;
import jabs.ledgerdata.pbft.PBFTBlockVote;
import jabs.network.message.HotStuffProposalMessage;
import jabs.network.message.HotStuffQcNetworkMessage;
import jabs.network.message.Message;
import jabs.network.message.TendermintProposalMessage;
import jabs.network.message.TendermintVoteMessage;
import jabs.network.message.VoteMessage;
import jabs.network.node.nodes.Node;
import jabs.network.node.nodes.PeerBlockchainNode;

/**
 * Atribuicao dos bytes ENVIADOS a um bloco (ADR-0012 RM-02): a que altura pertence a mensagem de um pacote que acabou de
 * sair da fila de envio. Mesmo criterio de "nomear bloco" dos ganchos de RECEPCAO do ADR-0006 ({@code PeerBlockchainNode}):
 * bloco, proposta, voto e QC nomeiam; gossip de tx, pedido de dado, {@code NEW_VIEW} sem QC e voto nil do
 * Tendermint NAO nomeiam, e seus bytes ficam no contador "nao atribuido" do no (dentro de S_i e de U, fora de qualquer
 * C_no(b)).
 *
 * <p>O anuncio por hash ({@code InvMessage}) nomearia bloco no ADR-0012 RM-02, mas PBFT, HotStuff e Tendermint nao o emitem; por
 * isso NAO esta implementado aqui (se um protocolo com InvMessage entrar em {@link #supports}, tratar nesta funcao).
 *
 * <p>Atribuicao implementada SO para PBFT, HotStuff e Tendermint ({@link #supports(Node)}); nos demais protocolos o registro
 * grava {@code -1} (nao medido, RM-09), nunca zero. Funcoes puras: sem {@code hashCode}, sem aleatoriedade, sem evento novo
 * (RM-08); a altura vem de {@code Block.getHeight()}.
 */
public final class SentAttribution {
    private SentAttribution() { }

    /**
     * @return altura do bloco que a mensagem nomeia, ou {@code -1} se a mensagem nao nomeia bloco
     */
    public static int namedHeight(Message message) {
        if (message instanceof VoteMessage) {
            Object vote = ((VoteMessage) message).getVote();
            if (vote instanceof PBFTBlockVote) {
                return heightOf(((PBFTBlockVote<?>) vote).getBlock());
            }
            if (vote instanceof HotStuffVote) {
                return heightOf(((HotStuffVote) vote).getBlock());
            }
            return -1;
        }
        if (message instanceof HotStuffProposalMessage) {
            return heightOf(((HotStuffProposalMessage) message).getBlock());
        }
        if (message instanceof HotStuffQcNetworkMessage) {
            HotStuffQcMessage qcMessage = ((HotStuffQcNetworkMessage) message).getQcMessage();
            return qcMessage.hasQc() ? heightOf(qcMessage.getQc().get().getBlock()) : -1; // NEW_VIEW sem QC nao nomeia
        }
        if (message instanceof TendermintProposalMessage) {
            return heightOf(((TendermintProposalMessage) message).getBlock());
        }
        if (message instanceof TendermintVoteMessage) {
            return heightOf(((TendermintVoteMessage) message).getBlock()); // voto nil: bloco nulo, nao nomeia
        }
        return -1;
    }

    private static int heightOf(Block<?> block) {
        return block == null ? -1 : block.getHeight();
    }

    /** O no roda um consenso para o qual a atribuicao de bytes enviados a bloco esta implementada? */
    public static boolean supports(Node node) {
        if (!(node instanceof PeerBlockchainNode)) {
            return false;
        }
        Object consensus = ((PeerBlockchainNode<?, ?>) node).getConsensusAlgorithm();
        return consensus instanceof PBFT || consensus instanceof HotStuff || consensus instanceof Tendermint;
    }
}
