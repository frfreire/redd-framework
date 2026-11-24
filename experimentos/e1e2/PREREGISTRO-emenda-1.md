# EMENDA 1 ao pré-registro E1/E2 — 2026-11-24

Pré-registro original: `experimentos/e1e2/PREREGISTRO.md`, SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f` (pino `a9be90c8…`, SRC_TREE `65a9e6cc…`). **O original NÃO foi alterado.** Esta emenda é um arquivo novo e tem hash próprio.

COMMIT_EMENDA = c626996f4de20f39ea1a454b8100fca9c86c1c8a
SRC_TREE_EMENDA = 988db381400d739a9f3a5849b7ced976eb194e05

## 1. O que mudou no instrumento e por quê

1. **Defeito (meu, introduzido no S1a):** em `PBFT.broadcastEquivocation`, o ramo de **COMMIT equivocado** fabricava seus dois blocos pelo mesmo caminho da proposta real; com demanda, esse caminho retira até L transações da fila para blocos que nunca finalizam. Cada nó bizantino drenava a fila a cada altura e o líder honesto passava a propor blocos vazios. **Efeito medido no E2 original (PBFT, φ>0, trials não travados):** blocos vazios 6% → 39%, tx confirmadas/geradas 1,00 → 0,32, ConfRate 46 → 14,9 tx/s, com 97% dos blocos finalizados.
2. **Correção** (`PBFT.java`, commit `346fa870`; Javadoc em `c626996f`): no COMMIT equivocado COM demanda os dois blocos são fabricados (objeto novo, tamanho do bloco de referência, sem transações) e nada drena a fila. O PRE_PREPARE equivocado do líder, o PREPARE equivocado e o DOUBLE_SIGN não mudam. Sem demanda o caminho é o legado.
3. **Orquestração** (`executar.py`, commit `11c8ada6`): o timeout agora mata a árvore de processos (antes, `subprocess.run` matava só o filho direto e um JVM neto seguia rodando; no E1 um limite de 3600 s virou 19092 s de parede). Não altera nenhuma saída de simulação.

## 2. Evidência e revisão

- Critic de contexto limpo: **APROVADO** na rodada 1 (tarefa `pbft-commit-equivocado-fila`): defeito reproduzido no pai (41% de blocos vazios, 34% das tx confirmadas) e corrigido (7–9%, ~100%); nenhum outro ponto drena a fila; não regressão **byte a byte idêntica** ao instrumento original em sem ataque/sem demanda, sem ataque/com demanda, ataque/sem demanda, ataque/líder bizantino e DOUBLE_SIGN; o efeito do COMMIT equivocado persiste (32 COMMITs por altura nos dois builds); 9 de 11 mutantes mortos (sobreviventes declarados: PRE_PREPARE equivocado com demanda e líder bizantino sem teste; altura +1 do fabricado sem teste).
- Minha verificação: suíte completa verde na cópia; teste novo falha sem a correção (0,47 contra 1,00) e passa com ela; 6 mutantes meus mortos; não regressão em 4 casos.

## 3. Escopo da emenda (o que foi e o que NÃO foi refeito)

- **Refeitas com o instrumento corrigido:** as 4 células do E2 `e2-pbft-n16-phi{0.1,0.3}-{poisson,mmpp2}` (29 réplicas cada, mesmas sementes). Os resultados antigos dessas células ficam **arquivados** (`resultados-e1e2/e2-v0-celulas-com-defeito/`; parecer em `PARECER-MECANICO-v0-com-defeito.md`) e **não entram em nenhuma conclusão**.
- **NÃO refeitas, por não passarem pelo ramo alterado:** as outras 26 células do E2 (PBFT φ=0; Tendermint, HotStuff, Casper e Parlia usam código próprio, verificado pelo critic) e **todo o E1** (sem ataque; não regressão idêntica sem ataque). Elas seguem sob o instrumento original `a9be90c8`.
- **Continua NÃO medido:** as 4 células de HotStuff com φ>0 (um trial sem blocos aborta o instrumento; estender a regra 'deadlock é resultado' exige nova emenda e decisão do humano).

## 4. Divulgação (este arquivo NÃO é cego)

A emenda foi motivada por eu ter **visto** o resultado anômalo do E2 (a pergunta do humano sobre o PBFT). O critério para corrigir foi o defeito mecânico (fila drenada por blocos que nunca finalizam), **independente da direção do efeito**; a correção volta o PBFT ao baseline em tx confirmadas e **não melhora nem piora o ataque por escolha**: o COMMIT equivocado continua sendo enviado e contado. Depois da correção, o PBFT sob equivocação de não-líderes fica praticamente igual ao baseline em ConfRate (46 tx/s); o único efeito grande é o travamento quando o líder fixo é bizantino (fração ≈ f/n, artefato do modelo STABLE sem troca de visão).

### Artefatos alterados (SHA-256 no commit da emenda)

| Arquivo | SHA-256 |
|---|---|
| `src/main/java/jabs/consensus/algorithm/PBFT.java` | `f9c68682c42ef7dde91a94d23626225a11ad1187b8bfc6e1ef1f591bc55f5db7` |
| `src/test/java/jabs/demand/PbftEquivocacaoNaoDrenaFilaTest.java` | `a4a2902224614642c3f16bb86756a037f2a1a5e81a65656ccdf78916832dcce8` |
| `experimentos/e1e2/executar.py` | `667be01f9532da0a79a42da77eb3a7ef9b5d3c4c60ade90d2241caeebbe84689` |
| `experimentos/e1e2/test_orquestracao.py` | `a1a44d2fe96ccc2ca4ca2c402e6a3607f1961a0cd6824e2d50ebd675ccd71424` |

