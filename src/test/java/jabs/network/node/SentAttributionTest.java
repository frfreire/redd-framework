package jabs.network.node;

import jabs.ledgerdata.bsc.BSCCommitVote;
import jabs.ledgerdata.casper.CasperFFGLink;
import jabs.ledgerdata.casper.CasperFFGVote;
import jabs.ledgerdata.pbft.PBFTBlock;
import jabs.ledgerdata.pbft.PBFTTx;
import jabs.network.message.DataMessage;
import jabs.network.message.InvMessage;
import jabs.network.message.VoteMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** S3: Casper FFG e Parlia nomeiam altura por bloco inteiro (DataMessage) e por voto; o resto nao nomeia (-1). */
class SentAttributionTest {
    private static PBFTBlock bloco(int altura) {
        return new PBFTBlock(1000, altura, 0.0, null, null);
    }

    @Test
    void blocoInteiroNomeiaAAltura() {
        assertEquals(7, SentAttribution.namedHeight(new DataMessage(bloco(7))));
    }

    @Test
    void transacaoNaoNomeia() {
        assertEquals(-1, SentAttribution.namedHeight(new DataMessage(new PBFTTx(512, 32))));
    }

    @Test
    void anuncioPorHashNaoNomeiaAqui() {
        PBFTBlock b = bloco(3);
        assertEquals(-1, SentAttribution.namedHeight(new InvMessage(b.getHash().getSize(), b.getHash())));
    }

    @Test
    void votoCasperNomeiaOCheckpointAJustificar() {
        PBFTBlock finalizar = bloco(4);
        PBFTBlock justificar = bloco(9);
        CasperFFGLink<PBFTBlock> link = new CasperFFGLink<>(finalizar, justificar);
        assertEquals(9, SentAttribution.namedHeight(new VoteMessage(new CasperFFGVote<>(null, link))));
    }

    @Test
    void votoDoParliaNomeiaOBloco() {
        assertEquals(5, SentAttribution.namedHeight(new VoteMessage(new BSCCommitVote<>(null, bloco(5)))));
    }
}
