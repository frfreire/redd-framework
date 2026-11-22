package jabs.network.node;

import jabs.consensus.algorithm.CasperFFG;
import jabs.consensus.algorithm.HotStuff;
import jabs.consensus.algorithm.Parlia;
import jabs.consensus.algorithm.PBFT;
import jabs.consensus.algorithm.Tendermint;
import jabs.ledgerdata.Block;
import jabs.ledgerdata.bsc.BSCBlockVote;
import jabs.ledgerdata.casper.CasperFFGVote;
import jabs.ledgerdata.hotstuff.HotStuffQcMessage;
import jabs.ledgerdata.hotstuff.HotStuffVote;
import jabs.ledgerdata.pbft.PBFTBlockVote;
import jabs.network.message.DataMessage;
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
 * <p>O anuncio por hash ({@code InvMessage}) nomearia bloco no ADR-0012 RM-02, mas carrega so o hash (a funcao pura nao
 * mapeia hash para altura) e PBFT, HotStuff e Tendermint nao o emitem. DESVIO DECLARADO: Casper e Parlia emitem Inv e
 * RequestData, que ficam como nao atribuidos (no MCO2 ~99,5% dos bytes enviados sao nao atribuidos: gossip de tx e Inv).
 *
 * <p>Atribuicao implementada para PBFT, HotStuff, Tendermint, Casper FFG e Parlia (S3: ver ressalvas abaixo) ({@link #supports(Node)}; os dois ultimos: S3, bloco por {@code DataMessage} e voto; {@code InvMessage}, {@code RequestDataMessage} e gossip de tx ficam como nao atribuido); nos demais protocolos o registro
 * grava {@code -1} (nao medido, RM-09), nunca zero. Funcoes puras: sem {@code hashCode}, sem aleatoriedade, sem evento novo
 * (RM-08); a altura vem de {@code Block.getHeight()}.
 */
public final class SentAttribution {
    /**
     * Ressalvas do S3 (critic, rodada 1): (1) no Casper o voto FFG nomeia o checkpoint a JUSTIFICAR, entao C_no(b) = bloco + votos
     * que justificam b; os votos que finalizam b entram no checkpoint seguinte, ao contrario de PBFT/HotStuff (voto de commit
     * nomeia o proprio b): C_no nao e like-for-like entre familias. (2) Votos de Casper/Parlia entram em C_no mas NAO em C_B
     * (a recepcao so soma DataMessage de bloco): as duas escalas nao sao comparaveis nesses protocolos. (3) No Parlia o
     * produtor finaliza o proprio bloco antes de envia-lo: C_no = 0 medido (nao -1) em algumas alturas.
     */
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
            if (vote instanceof CasperFFGVote) { // voto FFG nomeia o checkpoint a justificar (S3)
                return heightOf(((CasperFFGVote<?>) vote).getLink().getToBeJustified());
            }
            if (vote instanceof BSCBlockVote) { // voto do Parlia/PoSA (S3)
                return heightOf(((BSCBlockVote<?>) vote).getBlock());
            }
            return -1;
        }
        if (message instanceof DataMessage) { // bloco inteiro (Casper/Parlia o difundem assim); tx e outros dados nao nomeiam (S3)
            Object data = ((DataMessage) message).getData();
            return data instanceof Block ? heightOf((Block<?>) data) : -1;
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
        return consensus instanceof PBFT || consensus instanceof HotStuff || consensus instanceof Tendermint
                || consensus instanceof CasperFFG || consensus instanceof Parlia;
    }
}
