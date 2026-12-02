# ANALISE COMPLETA (mecanica) — E1T

Sem veredito cientifico. Replicacoes analisadas: **6960**; celulas ausentes: nenhuma; replicacoes sem bloco apos o corte do transiente (fora da analise, nao sao deadlock): {'total': 0, 'por_protocolo_phi': {}}.

## ART (por termo) com Holm entre os termos da metrica

**Tb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| W | 3581.1 | 0 | 0 |
| protocolo | 3388.8 | 0 | 0 |
| n | 1623.3 | 0 | 0 |
| n*W | 416.3 | 1.5e-248 | 1.6e-247 |
| protocolo*W | 286.6 | 2.4e-228 | 2.4e-227 |
| protocolo*n | 199.7 | 0 | 0 |
| mult | 183.7 | 1.9e-78 | 1.7e-77 |
| mult*W | 182.0 | 9.1e-78 | 6.4e-77 |
| n*mult | 64.3 | 4.9e-78 | 3.9e-77 |
| protocolo*mult | 13.2 | 4.9e-19 | 2.9e-18 |
| regime | 4.3 | 0.038 | 0.19 |
| n*regime | 0.9 | 0.45 | 1 |
| protocolo*regime | 0.6 | 0.63 | 1 |
| regime*W | 0.5 | 0.48 | 1 |
| mult*regime | 0.1 | 0.91 | 1 |

**Cb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| protocolo | 8385.8 | 0 | 0 |
| n | 3515.5 | 0 | 0 |
| mult | 2562.5 | 0 | 0 |
| protocolo*W | 1351.1 | 0 | 0 |
| W | 804.3 | 1.9e-167 | 1.7e-166 |
| protocolo*mult | 418.7 | 0 | 0 |
| protocolo*n | 190.5 | 0 | 0 |
| n*W | 35.8 | 6.3e-23 | 4.4e-22 |
| n*mult | 29.2 | 8.8e-35 | 7.1e-34 |
| mult*W | 17.7 | 2.1e-08 | 1.2e-07 |
| n*regime | 2.5 | 0.06 | 0.3 |
| regime | 1.9 | 0.17 | 0.66 |
| regime*W | 1.1 | 0.29 | 0.86 |
| protocolo*regime | 1.1 | 0.34 | 0.86 |
| mult*regime | 0.9 | 0.39 | 0.86 |

**ConfRate**

| termo | F | p | p (Holm) |
|---|---|---|---|
| mult | 10800.2 | 0 | 0 |
| protocolo | 2117.5 | 0 | 0 |
| W | 1907.7 | 0 | 0 |
| protocolo*mult | 1759.8 | 0 | 0 |
| mult*W | 1253.7 | 0 | 0 |
| n | 933.6 | 0 | 0 |
| n*mult | 652.6 | 0 | 0 |
| protocolo*W | 224.3 | 2.6e-181 | 1.8e-180 |
| protocolo*n | 81.7 | 1.3e-188 | 1.1e-187 |
| n*W | 51.9 | 3.5e-33 | 2.1e-32 |
| regime | 8.6 | 0.0035 | 0.014 |
| mult*regime | 6.7 | 0.0012 | 0.0061 |
| n*regime | 1.1 | 0.34 | 1 |
| protocolo*regime | 1.0 | 0.43 | 1 |
| regime*W | 0.7 | 0.41 | 1 |

## Games-Howell entre protocolos (diferenca a - b na unidade da metrica; p de Games-Howell e com Holm sobre os pares)

**Tb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 0.1165 | 0.063 | 0.063 |
| pbft | hotstuff | -0.4964 | 8.3e-13 | 3.7e-12 |
| pbft | posa_parlia | 0.2369 | 1.1e-10 | 3.4e-10 |
| pbft | pos_casper | -328.1 | 2.5e-13 | 1.5e-12 |
| tendermint | hotstuff | -0.6129 | 0 | 0 |
| tendermint | posa_parlia | 0.1204 | 0.00012 | 0.00023 |
| tendermint | pos_casper | -328.2 | 0 | 0 |
| hotstuff | posa_parlia | 0.7333 | 0 | 0 |
| hotstuff | pos_casper | -327.6 | 0 | 0 |
| posa_parlia | pos_casper | -328.3 | 7.3e-13 | 3.7e-12 |

**Cb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 0.002986 | 0.0068 | 0.0068 |
| pbft | hotstuff | 0.01088 | 1.2e-12 | 4.8e-12 |
| pbft | posa_parlia | -0.04191 | 1.4e-13 | 8.3e-13 |
| pbft | pos_casper | -0.1433 | 1.5e-12 | 4.8e-12 |
| tendermint | hotstuff | 0.007894 | 1.3e-12 | 4.8e-12 |
| tendermint | posa_parlia | -0.0449 | 0 | 0 |
| tendermint | pos_casper | -0.1463 | 0 | 0 |
| hotstuff | posa_parlia | -0.05279 | 0 | 0 |
| hotstuff | pos_casper | -0.1542 | 0 | 0 |
| posa_parlia | pos_casper | -0.1014 | 1.4e-13 | 8.3e-13 |

**ConfRate**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | -8.089 | 0.65 | 0.65 |
| pbft | hotstuff | 13 | 0.12 | 0.23 |
| pbft | posa_parlia | 92.16 | 3.3e-16 | 3.3e-15 |
| pbft | pos_casper | 95.06 | 4.5e-13 | 2.8e-12 |
| tendermint | hotstuff | 21.09 | 0.0015 | 0.0045 |
| tendermint | posa_parlia | 100.2 | 3.5e-13 | 2.8e-12 |
| tendermint | pos_casper | 103.1 | 6.1e-13 | 2.8e-12 |
| hotstuff | posa_parlia | 79.15 | 3.5e-13 | 2.8e-12 |
| hotstuff | pos_casper | 82.05 | 2.8e-13 | 2.5e-12 |
| posa_parlia | pos_casper | 2.899 | 5e-13 | 2.8e-12 |

## Declaracoes (limites desta analise)

- **Replicacoes travadas (deadlock) ficam FORA dos testes** (nao tem Tb/Cb): contagem por protocolo|phi: {'hotstuff|0': 0, 'pbft|0': 0, 'pos_casper|0': 0, 'posa_parlia|0': 0, 'tendermint|0': 0}. Os testes valem so para as replicacoes que finalizaram blocos (vies de sobrevivencia sob ataque; a fracao travada e o resultado principal e esta no parecer do E2).
- **Sementes comuns:** o simulador usa `semente = base + n*1000 + trial`; celulas com o mesmo n compartilham as sementes de cada trial (entre protocolos, demanda, regime e enlace; no E2 todas). ANOVA, ART e Games-Howell tratam as replicacoes como independentes e nao pareadas; **nao foi verificado** se os fluxos aleatorios dos protocolos sao distintos. Os p-valores podem estar mal calibrados.
- **Games-Howell entre protocolos** junta todas as celulas (n, demanda, regime, enlace, phi): a variancia do grupo inclui o efeito dos demais fatores. O `p (Holm)` aplica Holm por cima do p de Games-Howell (que ja controla o FWER): correcao dupla, conservadora.
- **ConfRate:** BFT = recalculado dos blocos em [t0, ultimo bloco]; Casper e Parlia = o do registro (janela da simulacao). Comparar protocolos nessa metrica mistura janelas diferentes.
- **omega2** e sobre a variancia total (nao o parcial). Metamodelo: so os tres BFT, Poisson, enlace institucional.
- **Nao implementados (declarados):** CV1a (Theta >= lambda_pico) e a fronteira n_max em funcao de U_max (so ha n_max para L_max). A `grade de limiares` usa a **media de Tb por celula** como SUBSTITUTO do CV2 (L_tx p95, que nao e calculado).

