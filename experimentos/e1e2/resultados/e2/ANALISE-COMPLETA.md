# ANALISE COMPLETA (mecanica) — E2

Sem veredito cientifico. Replicacoes analisadas: **811**; celulas ausentes: nenhuma; replicacoes sem bloco apos o corte do transiente (fora da analise, nao sao deadlock): {'total': 11, 'por_protocolo_phi': {'tendermint|0.3': 11}}.

## ART (por termo) com Holm entre os termos da metrica

**Tb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| protocolo | 4667.1 | 0 | 0 |
| phi | 246.4 | 7.1e-84 | 3.6e-83 |
| protocolo*phi | 29.3 | 3.1e-40 | 1.3e-39 |
| regime | 0.5 | 0.5 | 1 |
| phi*regime | 0.1 | 0.9 | 1 |
| protocolo*regime | 0.1 | 0.99 | 1 |

**Cb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| protocolo | 1859.2 | 0 | 0 |
| phi | 43.4 | 1.3e-18 | 6.5e-18 |
| protocolo*phi | 12.3 | 1e-16 | 4e-16 |
| regime | 6.7 | 0.0097 | 0.019 |
| protocolo*regime | 4.0 | 0.0034 | 0.01 |
| phi*regime | 0.7 | 0.5 | 0.5 |

**ConfRate**

| termo | F | p | p (Holm) |
|---|---|---|---|
| protocolo | 941.6 | 1.3e-298 | 8e-298 |
| regime | 126.7 | 2.3e-27 | 6.8e-27 |
| phi | 102.9 | 1.9e-40 | 7.7e-40 |
| protocolo*phi | 31.4 | 6.8e-43 | 3.4e-42 |
| protocolo*regime | 31.0 | 5.2e-24 | 1e-23 |
| phi*regime | 0.4 | 0.69 | 0.69 |

## Games-Howell entre protocolos (diferenca a - b na unidade da metrica; p de Games-Howell e com Holm sobre os pares)

**Tb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 0.004117 | 6.2e-05 | 6.2e-05 |
| pbft | hotstuff | -0.05793 | 1.5e-14 | 3e-14 |
| pbft | posa_parlia | -0.3366 | 0 | 0 |
| pbft | pos_casper | -323 | 5.8e-15 | 1.7e-14 |
| tendermint | hotstuff | -0.06204 | 0 | 0 |
| tendermint | posa_parlia | -0.3407 | 0 | 0 |
| tendermint | pos_casper | -323 | 0 | 0 |
| hotstuff | posa_parlia | -0.2787 | 0 | 0 |
| hotstuff | pos_casper | -322.9 | 1.1e-15 | 4.4e-15 |
| posa_parlia | pos_casper | -322.6 | 0 | 0 |

**Cb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | -0.0008929 | 0 | 0 |
| pbft | hotstuff | -7.844e-05 | 0.083 | 0.083 |
| pbft | posa_parlia | -0.1116 | 0 | 0 |
| pbft | pos_casper | -0.2036 | 5.4e-14 | 1.6e-13 |
| tendermint | hotstuff | 0.0008145 | 3.4e-15 | 2.1e-14 |
| tendermint | posa_parlia | -0.1108 | 1.6e-14 | 6.5e-14 |
| tendermint | pos_casper | -0.2027 | 0 | 0 |
| hotstuff | posa_parlia | -0.1116 | 8.5e-15 | 4.3e-14 |
| hotstuff | pos_casper | -0.2035 | 7e-14 | 1.6e-13 |
| posa_parlia | pos_casper | -0.09194 | 0 | 0 |

**ConfRate**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 4.923 | 7.3e-05 | 0.00022 |
| pbft | hotstuff | 0.0799 | 1 | 1 |
| pbft | posa_parlia | 36.48 | 0 | 0 |
| pbft | pos_casper | 38.83 | 7e-14 | 2.8e-13 |
| tendermint | hotstuff | -4.843 | 0.00012 | 0.00023 |
| tendermint | posa_parlia | 31.56 | 0 | 0 |
| tendermint | pos_casper | 33.9 | 3.1e-14 | 1.6e-13 |
| hotstuff | posa_parlia | 36.4 | 1.6e-14 | 9.5e-14 |
| hotstuff | pos_casper | 38.75 | 0 | 0 |
| posa_parlia | pos_casper | 2.345 | 0 | 0 |

## Games-Howell entre niveis de phi, dentro de cada protocolo

**Tb**

| protocolo | phi a | phi b | a - b | p (Holm) |
|---|---|---|---|---|
| hotstuff | 0 | 0.1 | 5.224e-06 | 1 |
| hotstuff | 0 | 0.3 | -1.945e-05 | 1 |
| hotstuff | 0.1 | 0.3 | -2.467e-05 | 1 |
| pbft | 0 | 0.1 | -0.002012 | 1.8e-14 |
| pbft | 0 | 0.3 | -0.0228 | 1.8e-14 |
| pbft | 0.1 | 0.3 | -0.02079 | 8.7e-15 |
| pos_casper | 0 | 0.1 | -2.188 | 1 |
| pos_casper | 0 | 0.3 | 0.09322 | 1 |
| pos_casper | 0.1 | 0.3 | 2.281 | 1 |
| posa_parlia | 0 | 0.1 | -0.001033 | 1 |
| posa_parlia | 0 | 0.3 | 0.0007257 | 1 |
| posa_parlia | 0.1 | 0.3 | 0.001758 | 1 |
| tendermint | 0 | 0.1 | -0.002164 | 0 |
| tendermint | 0 | 0.3 | -0.01094 | 7.1e-15 |
| tendermint | 0.1 | 0.3 | -0.008776 | 4.7e-15 |

**Cb**

| protocolo | phi a | phi b | a - b | p (Holm) |
|---|---|---|---|---|
| hotstuff | 0 | 0.1 | 2.48e-07 | 0.72 |
| hotstuff | 0 | 0.3 | 2.371e-07 | 0.72 |
| hotstuff | 0.1 | 0.3 | -1.089e-08 | 1 |
| pbft | 0 | 0.1 | 3.824e-05 | 0.77 |
| pbft | 0 | 0.3 | -0.0003666 | 6.1e-05 |
| pbft | 0.1 | 0.3 | -0.0004049 | 1.8e-05 |
| pos_casper | 0 | 0.1 | -0.004164 | 1 |
| pos_casper | 0 | 0.3 | -0.002512 | 1 |
| pos_casper | 0.1 | 0.3 | 0.001652 | 1 |
| posa_parlia | 0 | 0.1 | -0.001184 | 1 |
| posa_parlia | 0 | 0.3 | -0.0001001 | 1 |
| posa_parlia | 0.1 | 0.3 | 0.001084 | 1 |
| tendermint | 0 | 0.1 | -0.0008368 | 0 |
| tendermint | 0 | 0.3 | -0.002452 | 3.1e-15 |
| tendermint | 0.1 | 0.3 | -0.001616 | 2e-14 |

**ConfRate**

| protocolo | phi a | phi b | a - b | p (Holm) |
|---|---|---|---|---|
| hotstuff | 0 | 0.1 | 0.1112 | 1 |
| hotstuff | 0 | 0.3 | -0.3219 | 1 |
| hotstuff | 0.1 | 0.3 | -0.4331 | 1 |
| pbft | 0 | 0.1 | 0.2655 | 1 |
| pbft | 0 | 0.3 | -0.09066 | 1 |
| pbft | 0.1 | 0.3 | -0.3561 | 1 |
| pos_casper | 0 | 0.1 | -0.03732 | 1 |
| pos_casper | 0 | 0.3 | -0.1318 | 0.91 |
| pos_casper | 0.1 | 0.3 | -0.09444 | 1 |
| posa_parlia | 0 | 0.1 | 0 | 1 |
| posa_parlia | 0 | 0.3 | 0 | 1 |
| posa_parlia | 0.1 | 0.3 | 0 | 1 |
| tendermint | 0 | 0.1 | 4.102 | 0.031 |
| tendermint | 0 | 0.3 | 11.61 | 2.8e-08 |
| tendermint | 0.1 | 0.3 | 7.508 | 0.00012 |

## Declaracoes (limites desta analise)

- **Replicacoes travadas (deadlock) ficam FORA dos testes** (nao tem Tb/Cb): contagem por protocolo|phi: {'hotstuff|0': 0, 'hotstuff|0.1': 8, 'hotstuff|0.3': 16, 'pbft|0': 0, 'pbft|0.1': 8, 'pbft|0.3': 16, 'pos_casper|0': 0, 'pos_casper|0.1': 0, 'pos_casper|0.3': 0, 'posa_parlia|0': 0, 'posa_parlia|0.1': 0, 'posa_parlia|0.3': 0, 'tendermint|0': 0, 'tendermint|0.1': 0, 'tendermint|0.3': 0}. Os testes valem so para as replicacoes que finalizaram blocos (vies de sobrevivencia sob ataque; a fracao travada e o resultado principal e esta no parecer do E2).
- **Sementes comuns:** o simulador usa `semente = base + n*1000 + trial`; celulas com o mesmo n compartilham as sementes de cada trial (entre protocolos, demanda, regime e enlace; no E2 todas). ANOVA, ART e Games-Howell tratam as replicacoes como independentes e nao pareadas; **nao foi verificado** se os fluxos aleatorios dos protocolos sao distintos. Os p-valores podem estar mal calibrados.
- **Games-Howell entre protocolos** junta todas as celulas (n, demanda, regime, enlace, phi): a variancia do grupo inclui o efeito dos demais fatores. O `p (Holm)` aplica Holm por cima do p de Games-Howell (que ja controla o FWER): correcao dupla, conservadora.
- **ConfRate:** BFT = recalculado dos blocos em [t0, ultimo bloco]; Casper e Parlia = o do registro (janela da simulacao). Comparar protocolos nessa metrica mistura janelas diferentes.
- **omega2** e sobre a variancia total (nao o parcial). Metamodelo: so os tres BFT, Poisson, enlace institucional.
- **Nao implementados (declarados):** CV1a (Theta >= lambda_pico) e a fronteira n_max em funcao de U_max (so ha n_max para L_max). A `grade de limiares` usa a **media de Tb por celula** como SUBSTITUTO do CV2 (L_tx p95, que nao e calculado).

