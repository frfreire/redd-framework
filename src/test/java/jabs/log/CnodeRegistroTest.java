package jabs.log;

import jabs.consensus.config.PBFTConsensusConfig;
import jabs.network.networks.hotstuff.HotStuffTestConfig;
import jabs.network.networks.tendermint.TendermintTestConfig;
import jabs.network.node.LinkLoadCounters;
import jabs.network.node.nodes.Node;
import jabs.scenario.AbstractScenario;
import jabs.scenario.CasperEthereumNetworkScenario;
import jabs.scenario.HotStuffLANScenario;
import jabs.scenario.PBFTLANScenario;
import jabs.scenario.TendermintLANScenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADR-0012 RM-02 (C_no por bloco) e RM-04 (U_bloco), tarefa registro-theta-u-cnode: atribuicao dos bytes ENVIADOS a bloco, colunas
 * {@code CnodeSentMax_B} e {@code CnodeSentMaxNodeID} do {@code -t0.csv} e colunas novas dos arquivos do registro. Roda na
 * execucao "hash2" do surefire (ligar o registro exige {@code -XX:hashCode=2}, GarantiaHashCode). Parametros de cenario sao
 * FIXTURES de teste, nao de pesquisa.
 */
class CnodeRegistroTest {
    @TempDir
    Path tmp;

    /** Linhas de dados do CSV (sem os comentarios '#'), cada uma dividida por virgula; a primeira e o cabecalho. */
    private static List<String[]> tabela(Path csv) throws IOException {
        List<String[]> out = new ArrayList<>();
        for (String l : Files.readAllLines(csv)) {
            if (!l.startsWith("#") && !l.isBlank()) {
                out.add(l.split(","));
            }
        }
        return out;
    }

    private static int col(String[] cab, String nome) {
        for (int i = 0; i < cab.length; i++) {
            if (cab[i].equals(nome)) {
                return i;
            }
        }
        throw new AssertionError("coluna ausente: " + nome + " em " + String.join(",", cab));
    }

    /** Roda o cenario com o logger do -t0.csv e o registro, nesta ordem (como o MVPComparison). */
    private LinkLoadRecorder roda(AbstractScenario cenario, Path t0csv, String protocolo) throws Exception {
        try {
            cenario.getClass().getMethod("addMetricsLogger", String.class).invoke(cenario, t0csv.toString());
        } catch (NoSuchMethodException e) { // Casper e afins: a metrica vem de fora
            cenario.getClass().getMethod("addMetricsLogger", String.class, jabs.metrics.SimulationMetrics.class)
                    .invoke(cenario, t0csv.toString(), new jabs.metrics.SimulationMetrics());
        }
        LinkLoadRecorder rec = new LinkLoadRecorder(tmp.resolve("reg").toString(), protocolo, 1L, 0.0);
        cenario.AddNewLogger(rec);
        cenario.run();
        return rec;
    }

    /** Todo byte enviado e atribuido a um bloco OU ao nao atribuido: nenhum byte some nem conta duas vezes. */
    private static void exigeParticao(AbstractScenario cenario) {
        long total = 0;
        for (Object o : cenario.getNetwork().getAllNodes()) {
            LinkLoadCounters c = ((Node) o).getNodeNetworkInterface().getLoadCounters();
            assertEquals(c.getSentBytes(), c.getNamedSentTotal() + c.getUnattributedSentBytes(),
                    "no " + ((Node) o).getNodeID() + ": enviado = atribuido a bloco + nao atribuido");
            total += c.getSentBytes();
        }
        assertTrue(total > 0, "o cenario enviou pacotes");
    }

    private static void exigeColunasNoFim(String[] cab) {
        assertEquals("CnodeSentMax_B", cab[cab.length - 2]);
        assertEquals("CnodeSentMaxNodeID", cab[cab.length - 1]);
    }

    @Test
    void pbftLiderEstavel_cnodeEOLiderEAParticaoFecha() throws Exception {
        PBFTLANScenario s = new PBFTLANScenario("cnode-estavel", 1L, 4, 20.0);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        Path t0 = tmp.resolve("pbft-estavel-t0.csv");
        roda(s, t0, "PBFT");
        List<String[]> tab = tabela(t0);
        String[] cab = tab.get(0);
        exigeColunasNoFim(cab);
        assertTrue(tab.size() > 3, "houve blocos finalizados");
        for (String[] linha : tab.subList(1, tab.size())) {
            assertTrue(Long.parseLong(linha[cab.length - 2]) > 0, "C_no medido e positivo: " + String.join(",", linha));
            assertEquals("0", linha[cab.length - 1], "lider estavel = no 0 envia o bloco: " + String.join(",", linha));
        }
        exigeParticao(s);
    }

    /** Com lider rotativo o argmax de cada altura e o primario daquela altura, (h-1) % n: prova a atribuicao POR ALTURA. */
    @Test
    void pbftLiderRotativo_argmaxEOPrimarioDaAltura() throws Exception {
        PBFTLANScenario s = new PBFTLANScenario("cnode-rotativo", 1L, 4, 20.0);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING);
        Path t0 = tmp.resolve("pbft-rotativo-t0.csv");
        roda(s, t0, "PBFT");
        List<String[]> tab = tabela(t0);
        String[] cab = tab.get(0);
        exigeColunasNoFim(cab);
        int iAltura = col(cab, "BlockHeight");
        assertTrue(tab.size() > 5, "alturas suficientes para percorrer os 4 primarios");
        for (String[] linha : tab.subList(1, tab.size())) {
            int h = Integer.parseInt(linha[iAltura]);
            assertEquals(Integer.toString((h - 1) % 4), linha[cab.length - 1],
                    "altura " + h + ": quem mais enviou para o bloco e o primario");
        }
        exigeParticao(s);
    }

    @Test
    void hotStuff_cnodePositivoEAParticaoFecha() throws Exception {
        HotStuffLANScenario s = new HotStuffLANScenario("cnode-hs", 1L, 4, 20.0, HotStuffTestConfig.config());
        Path t0 = tmp.resolve("hs-t0.csv");
        roda(s, t0, "HOTSTUFF");
        List<String[]> tab = tabela(t0);
        String[] cab = tab.get(0);
        exigeColunasNoFim(cab);
        assertTrue(tab.size() > 2, "houve blocos finalizados");
        for (String[] linha : tab.subList(1, tab.size())) {
            assertTrue(Long.parseLong(linha[cab.length - 2]) > 0, String.join(",", linha));
            int id = Integer.parseInt(linha[cab.length - 1]);
            assertTrue(id >= 0 && id < 4, String.join(",", linha));
        }
        exigeParticao(s);
    }

    @Test
    void tendermint_cnodePositivoEAParticaoFecha() throws Exception {
        TendermintLANScenario s = new TendermintLANScenario("cnode-tm", 1L, 4, 20.0, TendermintTestConfig.config());
        Path t0 = tmp.resolve("tm-t0.csv");
        roda(s, t0, "TENDERMINT");
        List<String[]> tab = tabela(t0);
        String[] cab = tab.get(0);
        exigeColunasNoFim(cab);
        assertTrue(tab.size() > 2, "houve blocos finalizados");
        for (String[] linha : tab.subList(1, tab.size())) {
            assertTrue(Long.parseLong(linha[cab.length - 2]) > 0, String.join(",", linha));
        }
        exigeParticao(s);
    }

    /** Protocolo sem atribuicao (Casper): as colunas existem com o registro ligado e valem -1 (nao medido, nunca 0). */
    @Test
    void protocoloSemAtribuicao_colunasEResumoEmMenosUm() throws Exception {
        CasperEthereumNetworkScenario s = new CasperEthereumNetworkScenario("cnode-casper", 3L, 60.0, 15.0, 4, 6, 20);
        Path t0 = tmp.resolve("casper-t0.csv");
        LinkLoadRecorder rec = roda(s, t0, "CASPER");
        List<String[]> tab = tabela(t0);
        String[] cab = tab.get(0);
        exigeColunasNoFim(cab);
        for (String[] linha : tab.subList(1, tab.size())) {
            assertEquals("-1", linha[cab.length - 2], String.join(",", linha));
            assertEquals("-1", linha[cab.length - 1], String.join(",", linha));
        }
        assertEquals(-1L, rec.getResult().unattributedSent, "UnattributedSent_B nao medido sem atribuicao");
        List<String[]> corrida = tabela(tmp.resolve("reg-corrida.csv"));
        assertEquals("-1", corrida.get(1)[col(corrida.get(0), "UnattributedSent_B")]);
    }

    /** Sem o registro anexado, o -t0.csv nao ganha coluna nenhuma (RM-08). */
    @Test
    void semRegistro_aSaidaNaoGanhaColunas() throws Exception {
        PBFTLANScenario s = new PBFTLANScenario("sem-registro", 1L, 4, 10.0);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE);
        Path t0 = tmp.resolve("sem-t0.csv");
        s.addMetricsLogger(t0.toString());
        s.run();
        String[] cab = tabela(t0).get(0);
        assertFalse(String.join(",", cab).contains("Cnode"), String.join(",", cab));
        assertFalse(Files.readString(t0).contains("CnodeSentMax"));
    }

    /** Fim a fim, arquivos do registro: U_block_max medido em (0,1], nao atribuido >= 0 e a coluna de auto-envio no PBFT. */
    @Test
    void pbft_arquivosDoRegistro_uBlocoUnattributedESelfSent() throws Exception {
        PBFTLANScenario s = new PBFTLANScenario("cnode-corrida", 1L, 4, 30.0);
        s.setMaxFutureHorizon(1000L);
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING);
        LinkLoadRecorder rec = roda(s, tmp.resolve("corrida-t0.csv"), "PBFT");
        LinkLoadRecorder.Result r = rec.getResult();
        assertTrue(r.uBlockMax > 0.0 && r.uBlockMax <= 1.0, "U_block_max = " + r.uBlockMax);
        assertTrue(r.unattributedSent >= 0, "PBFT tem atribuicao: nao atribuido e medido (pode ser 0)");
        assertTrue(r.selfSentTotal > 0, "no PBFT o broadcast inclui o proprio no: ha envio para si");
        assertTrue(r.selfSentTotal < r.sentTotal);
        long soma = 0;
        for (long v : r.selfSent) {
            soma += v;
        }
        assertEquals(r.selfSentTotal, soma);
        List<String[]> corrida = tabela(tmp.resolve("reg-corrida.csv"));
        String[] cab = corrida.get(0);
        assertEquals("SelfSent_B", cab[cab.length - 1]);
        assertEquals(Long.toString(r.selfSentTotal), corrida.get(1)[cab.length - 1]);
        List<String[]> nos = tabela(tmp.resolve("reg-nos.csv"));
        assertEquals("SelfSentBytes", nos.get(0)[nos.get(0).length - 1]);
        // cada no do PBFT envia a si mesmo (PREPARE/COMMIT 42 B e, no primario, o PRE_PREPARE)
        for (String[] linha : nos.subList(1, nos.size())) {
            assertTrue(Long.parseLong(linha[linha.length - 1]) > 0, String.join(",", linha));
        }
    }
}
