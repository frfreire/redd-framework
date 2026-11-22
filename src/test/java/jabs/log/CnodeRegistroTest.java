package jabs.log;

import jabs.config.ByzantineConfig;
import jabs.consensus.algorithm.HotStuff;
import jabs.consensus.algorithm.Tendermint;
import jabs.consensus.config.PBFTConsensusConfig;
import jabs.metrics.NetworkHeightLedger;
import jabs.network.node.nodes.PeerBlockchainNode;
import jabs.simulator.event.BlockFinalizationEvent;
import jabs.simulator.event.Event;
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
import java.util.HashSet;
import java.util.Set;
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
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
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
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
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

    /** Casper FFG e Parlia (S3): bloco por DataMessage e voto nomeiam altura; C_no positivo onde ha bloco finalizado; particao fecha. */
    @Test
    void casperEParlia_cnodeMedidoEAParticaoFecha() throws Exception {
        CasperEthereumNetworkScenario c = new CasperEthereumNetworkScenario("cnode-casper", 3L, 200.0, 12.0, 4, 6, 20);
        Path tc = tmp.resolve("casper-t0.csv");
        LinkLoadRecorder rc = roda(c, tc, "CASPER");
        List<String[]> tab = tabela(tc);
        exigeColunasNoFim(tab.get(0));
        int n = tab.get(0).length;
        assertTrue(tab.size() > 1, "Casper finalizou blocos");
        for (String[] linha : tab.subList(1, tab.size())) {
            assertTrue(Long.parseLong(linha[n - 2]) > 0, "C_no Casper medido e positivo: " + String.join(",", linha));
        }
        assertTrue(rc.getResult().unattributedSent >= 0, "nao atribuido medido (nao -1)");
        exigeParticao(c);
        jabs.scenario.ParliaBSCNetworkScenario p = new jabs.scenario.ParliaBSCNetworkScenario("cnode-parlia", 1L, 60.0, 3.0, 3, 21, 4, 8);
        Path tp = tmp.resolve("parlia-t0.csv");
        roda(p, tp, "PARLIA");
        List<String[]> tab2 = tabela(tp);
        int n2 = tab2.get(0).length;
        assertTrue(tab2.size() > 1, "Parlia finalizou blocos");
        for (String[] linha : tab2.subList(1, tab2.size())) {
            assertTrue(Long.parseLong(linha[n2 - 2]) > 0, "C_no Parlia medido e positivo: " + String.join(",", linha));
        }
        exigeParticao(p);
    }

    /** Protocolo sem atribuicao (PoW/Nakamoto): as colunas existem com o registro ligado e valem -1 (nao medido, nunca 0). */
    @Test
    void protocoloSemAtribuicao_colunasEResumoEmMenosUm() throws Exception {
        jabs.scenario.BitcoinGlobalNetworkScenario s = new jabs.scenario.BitcoinGlobalNetworkScenario("cnode-btc", 3L, 3000L, 60.0, 4, 8, 2);
        Path t0 = tmp.resolve("casper-t0.csv");
        LinkLoadRecorder rec = roda(s, t0, "POW");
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
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.STABLE); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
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
        s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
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

    // ------------------------------------------------------------------ oraculo envio x recepcao (HotStuff, Tendermint)

    private static NetworkHeightLedger ledgerDe(Node n) {
        Object consenso = ((PeerBlockchainNode<?, ?>) n).getConsensusAlgorithm();
        if (consenso instanceof HotStuff) {
            return ((HotStuff<?, ?>) consenso).getHeightLedger();
        }
        return ((Tendermint<?, ?>) consenso).getHeightLedger();
    }

    /**
     * ORACULO: a regra de atribuicao de ENVIO tem de coincidir com a de RECEPCAO do ADR-0006 (ledger por altura de cada no).
     * Sem no em crash e sem perda, tudo o que sai da fila chega: para cada altura menos a ultima (pode haver bytes em voo no fim
     * da corrida) a soma sobre os nos do enviado-nomeado e igual a do recebido-nomeado, e o nao atribuido enviado cobre o recebido.
     * Pega altura errada (+1, pai, 0) em qualquer mensagem, que a particao sozinha nao pega.
     */
    private static void exigeOraculoEnvioXRecepcao(AbstractScenario s, String caso) {
        java.util.TreeMap<Long, long[]> porAltura = new java.util.TreeMap<>(); // {enviado, recebido}
        long enviadoNaoAtribuido = 0;
        long recebidoNaoAtribuido = 0;
        for (Object o : s.getNetwork().getAllNodes()) {
            Node n = (Node) o;
            LinkLoadCounters c = n.getNodeNetworkInterface().getLoadCounters();
            NetworkHeightLedger ledger = ledgerDe(n);
            enviadoNaoAtribuido += c.getUnattributedSentBytes();
            recebidoNaoAtribuido += ledger.getUnattributedBytes();
            for (long h = 0; h < 5000; h++) {
                long env = c.getNamedSentForHeight((int) h);
                if (env > 0) {
                    porAltura.computeIfAbsent(h, k -> new long[2])[0] += env;
                }
            }
            for (java.util.Map.Entry<Long, NetworkHeightLedger.Cell> e : ledger.heights().entrySet()) {
                porAltura.computeIfAbsent(e.getKey(), k -> new long[2])[1] += e.getValue().getTotalBytes();
            }
        }
        assertTrue(porAltura.size() > 3, caso + ": ha alturas");
        long ultima = porAltura.lastKey();
        for (java.util.Map.Entry<Long, long[]> e : porAltura.entrySet()) {
            if (e.getKey() == ultima) {
                assertTrue(e.getValue()[0] >= e.getValue()[1], caso + ": ultima altura " + e.getKey() + ": recebido <= enviado");
            } else {
                assertEquals(e.getValue()[1], e.getValue()[0], caso + ": altura " + e.getKey() + ": enviado == recebido (soma dos nos)");
            }
        }
        assertTrue(enviadoNaoAtribuido >= recebidoNaoAtribuido,
                caso + ": nao atribuido enviado " + enviadoNaoAtribuido + " >= recebido " + recebidoNaoAtribuido);
    }

    @Test
    void hotStuff_oraculoEnvioXRecepcao() throws Exception {
        HotStuffLANScenario s = new HotStuffLANScenario("orac-hs", 1L, 4, 30.0, HotStuffTestConfig.config());
        roda(s, tmp.resolve("orac-hs-t0.csv"), "HOTSTUFF");
        exigeOraculoEnvioXRecepcao(s, "HotStuff");
    }

    @Test
    void tendermint_oraculoEnvioXRecepcao() throws Exception {
        TendermintLANScenario s = new TendermintLANScenario("orac-tm", 1L, 4, 30.0, TendermintTestConfig.config());
        roda(s, tmp.resolve("orac-tm-t0.csv"), "TENDERMINT");
        exigeOraculoEnvioXRecepcao(s, "Tendermint");
    }

    /**
     * Com um no em crash desde o inicio o HotStuff troca de visao: ha NEW_VIEW sem QC, que NAO nomeia bloco. O nao atribuido tem
     * de ser > 0 (mata "NEW_VIEW sem QC nomeado como altura 0") e, com t0 > 0, o resumo da janela e menor que o da corrida inteira
     * (mata "nao subtrair o snapshot de t0").
     */
    @Test
    void hotStuffComNoEmCrash_naoAtribuidoPositivoEJanelaSubtraiOSnapshot() throws Exception {
        long[] nao = new long[2];
        long[] self = new long[2];
        long[] total = new long[2];
        double[] t0s = {0.0, 10.0};
        for (int i = 0; i < 2; i++) {
            HotStuffLANScenario s = new HotStuffLANScenario("crash-" + i, 1L, 4, 30.0, HotStuffTestConfig.config(2.0), Set.of(1));
            s.addMetricsLogger(tmp.resolve("crash-" + i + "-t0.csv").toString());
            LinkLoadRecorder rec = new LinkLoadRecorder(tmp.resolve("crash" + i).toString(), "HOTSTUFF", 1L, t0s[i]);
            s.AddNewLogger(rec);
            s.run();
            nao[i] = rec.getResult().unattributedSent;
            self[i] = rec.getResult().selfSentTotal;
            total[i] = rec.getResult().sentTotal;
        }
        assertTrue(nao[0] > 0, "NEW_VIEW sem QC (visao trocada por causa do no em crash) e nao atribuido: " + nao[0]);
        assertTrue(nao[1] < nao[0], "janela [10,30] tem menos nao atribuido que a corrida inteira: " + nao[1] + " < " + nao[0]);
        assertTrue(total[1] < total[0]);
    }

    /** Janela com t0 > 0: o auto-envio da janela e menor que o da corrida inteira (mata "nao subtrair o snapshot"). */
    @Test
    void pbft_janelaComT0SubtraiOSnapshotDeAutoEnvio() throws Exception {
        long[] self = new long[2];
        double[] t0s = {0.0, 15.0};
        for (int i = 0; i < 2; i++) {
            PBFTLANScenario s = new PBFTLANScenario("janela-" + i, 1L, 4, 30.0);
            s.setMaxFutureHorizon(1000L);
            s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
            s.addMetricsLogger(tmp.resolve("janela-" + i + "-t0.csv").toString());
            LinkLoadRecorder rec = new LinkLoadRecorder(tmp.resolve("janela" + i).toString(), "PBFT", 1L, t0s[i]);
            s.AddNewLogger(rec);
            s.run();
            self[i] = rec.getResult().selfSentTotal;
        }
        assertTrue(self[0] > 0 && self[1] > 0 && self[1] < self[0], "auto-envio da janela " + self[1] + " < da corrida " + self[0]);
    }

    /**
     * Tendermint com um proponente EQUIVOCATION (no 1 de 4): rodadas sem consenso geram votos NIL, que nao nomeiam bloco. O nao
     * atribuido enviado tem de ser > 0 (mata "voto nil nomeado como altura 0") e o recebido nao pode superar o enviado.
     */
    @Test
    void tendermintComEquivocation_votoNilVaiParaONaoAtribuido() throws Exception {
        TendermintLANScenario s = new TendermintLANScenario("tm-equiv", 1L, 4, 60.0, TendermintTestConfig.config(),
                new ByzantineConfig(4, Set.of(1), "EQUIVOCATION", 1));
        roda(s, tmp.resolve("tm-equiv-t0.csv"), "TENDERMINT");
        long enviadoNao = 0;
        long recebidoNao = 0;
        for (Object o : s.getNetwork().getAllNodes()) {
            Node n = (Node) o;
            enviadoNao += n.getNodeNetworkInterface().getLoadCounters().getUnattributedSentBytes();
            recebidoNao += ledgerDe(n).getUnattributedBytes();
        }
        assertTrue(enviadoNao > 0, "votos nil (e demais mensagens sem bloco) existem sob equivocacao: " + enviadoNao);
        assertTrue(enviadoNao >= recebidoNao, "enviado " + enviadoNao + " >= recebido " + recebidoNao);
        exigeParticao(s);
    }

    // ------------------------------------------------------------------ oraculo independente do U_bloco

    /** Registra, por primeira finalizacao de altura apos t0, o instante e o tempo ocupado de cada no (codigo proprio, independente do recorder). */
    private static final class OraculoU extends AbstractLogger {
        private final double t0;
        private final List<double[]> busyEm = new ArrayList<>(); // {instante, busy_0, busy_1, ...}
        private double[] busyEmT0;
        private final Set<Integer> vistas = new HashSet<>();

        OraculoU(double t0) {
            this.t0 = t0;
        }

        private LinkLoadCounters[] contadores() {
            List<?> nos = scenario.getNetwork().getAllNodes();
            LinkLoadCounters[] cs = new LinkLoadCounters[nos.size()];
            for (Object o : nos) {
                Node n = (Node) o;
                cs[n.getNodeID()] = n.getNodeNetworkInterface().getLoadCounters();
            }
            return cs;
        }

        @Override public void initialLog() { }

        @Override
        public void logBeforeEachEvent(Event event) {
            if (busyEmT0 == null && scenario.getSimulator().peekEventTime() >= t0) {
                LinkLoadCounters[] cs = contadores();
                busyEmT0 = new double[cs.length];
                for (int i = 0; i < cs.length; i++) {
                    busyEmT0[i] = cs[i].busyTimeAt(t0);
                }
            }
        }

        @Override
        public void logAfterEachEvent(Event event) {
            if (event instanceof BlockFinalizationEvent) {
                int h = ((BlockFinalizationEvent) event).getBlock().getHeight();
                boolean primeira = vistas.add(h);
                double agora = scenario.getSimulator().getSimulationTime();
                if (primeira && busyEmT0 != null) {
                    LinkLoadCounters[] cs = contadores();
                    double[] linha = new double[cs.length + 1];
                    linha[0] = agora;
                    for (int i = 0; i < cs.length; i++) {
                        linha[i + 1] = cs[i].busyTimeAt(agora);
                    }
                    busyEm.add(linha);
                }
            }
        }

        @Override public void finalLog() { }

        double uBlocoMax() {
            double max = -1.0;
            double anterior = t0;
            double[] busyAnterior = busyEmT0;
            for (double[] l : busyEm) {
                double dt = l[0] - anterior;
                if (dt <= 0) {
                    continue;
                }
                for (int i = 1; i < l.length; i++) {
                    max = Math.max(max, (l[i] - busyAnterior[i - 1]) / dt);
                }
                anterior = l[0];
                busyAnterior = java.util.Arrays.copyOfRange(l, 1, l.length);
            }
            return max;
        }
    }

    /** U_block_max do recorder = o de um calculo independente a partir dos mesmos contadores, com t0 DENTRO da corrida. */
    @Test
    void pbft_uBlockMaxIgualAoOraculoIndependenteComT0NoMeio() throws Exception {
        for (double t0 : new double[] {0.0, 12.0}) {
            PBFTLANScenario s = new PBFTLANScenario("orac-u", 1L, 4, 30.0);
            s.setMaxFutureHorizon(1000L);
            s.setLeaderPolicy(PBFTConsensusConfig.LeaderPolicy.ROTATING); s.setPbftSignatureSizeBytes(0); s.setPbftMessageOverheadBytes(10);
            s.addMetricsLogger(tmp.resolve("orac-u-" + t0 + "-t0.csv").toString());
            LinkLoadRecorder rec = new LinkLoadRecorder(tmp.resolve("orac-u-" + t0).toString(), "PBFT", 1L, t0);
            s.AddNewLogger(rec);
            OraculoU oraculo = new OraculoU(t0);
            s.AddNewLogger(oraculo);
            s.run();
            assertTrue(oraculo.uBlocoMax() > 0.0, "o oraculo mediu algum intervalo (t0=" + t0 + ")");
            assertEquals(oraculo.uBlocoMax(), rec.getResult().uBlockMax, 1e-9, "t0=" + t0);
        }
    }

    // ------------------------------------------------------------------ empate do argmax

    @Test
    void empateDoArgmaxVaiParaOMenorNodeIdQualquerQueSejaAOrdem() {
        assertEquals(2L, EnhancedBlockFinalizationLogger.maxComMenorId(new int[] {3, 1, 2, 0}, new long[] {5, 7, 7, 4})[1] + 1,
                "empate entre os nos 1 e 2 (7 B): vence o 1 mesmo vindo depois do 3 na ordem de iteracao");
        long[] r = EnhancedBlockFinalizationLogger.maxComMenorId(new int[] {3, 1, 2, 0}, new long[] {7, 7, 7, 7});
        assertEquals(7L, r[0]);
        assertEquals(0L, r[1], "empate geral: menor NodeID");
        long[] z = EnhancedBlockFinalizationLogger.maxComMenorId(new int[] {2, 0, 1}, new long[] {0, 0, 0});
        assertEquals(0L, z[0]);
        assertEquals(0L, z[1], "todos medidos em 0: o menor NodeID, nao -1");
    }
}
