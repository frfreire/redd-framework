# EMENDA 2 ao pré-registro E1/E2 — 2026-11-24

Pré-registro original: `PREREGISTRO.md` SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`; emenda 1: `e19f3209a60475ee393e57ae2d1928ab1709b2bb80012b64f7e199651480f6c3`. **Nenhum dos dois foi alterado.** Esta emenda é arquivo novo, com hash próprio.

## 1. O erro (meu) e o que ele invalidou

Na análise do piloto (passo 4) li a coluna `BlockFinalizationTime` do CSV por bloco como **instante** de finalização e subtraí a criação. No esquema real, `Time` é o instante absoluto e `BlockFinalizationTime` é a **latência** (`Time = BlockCreationTime + BlockFinalizationTime`, conferido em 2407 de 2407 linhas). A série do Welch era portanto sem sentido. **Ficam invalidados:** o *corte do transiente* e o *r* do `PREREGISTRO.md` §6–§7 e do `parametros-calibrados.yaml` (`janela_t0_por_protocolo`: PBFT 5, Tendermint 4, HotStuff 7, Casper 435, Parlia 240 s; `replicacoes` = 29, que veio do ConfRate do Casper).

## 2. Valores corrigidos (`parametros-analise-emenda2.yaml`)

| Protocolo | corte do transiente (s) | origem | r necessário no piloto (precisão 5%) |
|---|---|---|---|
| pbft | 48 | Welch (maior corte entre n e os dois enlaces) | 6 |
| tendermint | 32 | Welch (idem) | 15 |
| hotstuff | 39 | Welch (idem) | 3 |
| posa_parlia | 16 | Welch nas celulas confiaveis (n>=16); n=4 sem platô confiavel | 465 |
| pos_casper | 600 | PROVISORIO: Welch nao confiavel (~10 blocos por replicacao, sem platô); 20% da duracao | 91 |

`r` executado = 29. **Suficiente** para PBFT, Tendermint e HotStuff (3–15). **Insuficiente** para Casper e Parlia: alerta `r > 30` (a regra do plano manda registrar o alerta): nessas duas as métricas de latência por réplica variam demais e os intervalos de confiança ficam mais largos que 5% relativos; **isso vai declarado nos resultados**, não foi refeito.

## 3. O que já rodou e como fica

- **As simulações NÃO foram refeitas.** As janelas do registro de carga/demanda (`--load-record-t0`, `--demand-t0`: PBFT 5, Tendermint 4, HotStuff 7, Casper 435, Parlia 240 s) ficaram nas corridas; **ConfRate, Θ e U_run_max do registro incluem parte do transiente** (viés declarado).
- **Na análise:** Tb, Cb e, para PBFT, HotStuff e Tendermint, o ConfRate são **recalculados dos blocos** (`BlockSize/512` por bloco) com o corte corrigido (`analisar.py resultados --corte parametros-analise-emenda2.yaml`). Para Casper e Parlia o ConfRate é o do registro. **ThetaStatus não muda:** o critério usa a segunda metade da janela, que começa depois de qualquer dos cortes corrigidos.
- O corte do Casper (600 s = 20% da duração) é **provisório**: o Welch não tem platô confiável com ~10 blocos por réplica. Toda comparação envolvendo o Casper deve ser lida com isso.

## 4. Divulgação

O erro foi achado porque a análise do E1 produziu `Tb ≤ 0` em 1453 réplicas. Os E1/E2 já estavam coletados quando recalculei; o recálculo **não** escolheu o corte olhando os resultados dos experimentos (usa só os arquivos do piloto, de 23/11/2026). O critério (Welch com tolerância de 5% e platô nos últimos 25%) é o mesmo do plano.

### Arquivos

| Arquivo | SHA-256 |
|---|---|
| `experimentos/e1e2/parametros-analise-emenda2.yaml` | `938c730e82d071b12b962b35b130ecb2ac7a11774c695e709a5c7dd80efde674` |
| `experimentos/e1e2/analisar.py` | `b4d890571d00551a0595016e904680a5e0a5118c98708ca7820581d5493bc4d6` |
| `experimentos/e1e2/test_analisar_dados.py` | `7cb0f4884a2f34fd0b99bfc7286ec95f2fd7533c30ce80e8326e955f77ccb934` |

