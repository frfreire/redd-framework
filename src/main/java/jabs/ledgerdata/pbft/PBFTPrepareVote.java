package jabs.ledgerdata.pbft;

import jabs.ledgerdata.Block;
import jabs.network.node.nodes.Node;

public class PBFTPrepareVote<B extends Block<B>> extends PBFTBlockVote<B> {
    /** Legado, SO PARA TESTES: overhead 10 B e assinatura 0. A producao usa o construtor com tamanhos explicitos. */
    @Deprecated
    public PBFTPrepareVote(Node voter, B block) {
        this(voter, block, PBFT_VOTE_SIZE_OVERHEAD, 0);
    }

    /** Tamanho = block.getHash().getSize() + overhead + assinatura (ADR-0015 Q2-C, Q3-A). */
    public PBFTPrepareVote(Node voter, B block, int messageOverheadBytes, int signatureSizeBytes) {
        super(block.getHash().getSize() + messageOverheadBytes + signatureSizeBytes, voter, block, VoteType.PREPARE);
    }
}
