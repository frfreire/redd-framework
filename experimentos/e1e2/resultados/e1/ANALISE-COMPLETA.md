# ANALISE COMPLETA (mecanica) — E1

Sem veredito cientifico. Replicacoes analisadas: **6960**; celulas ausentes: nenhuma; replicacoes sem bloco apos o corte do transiente (fora da analise, nao sao deadlock): {'total': 0, 'por_protocolo_phi': {}}.

## ART (por termo) com Holm entre os termos da metrica

**Tb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| W | 3700.8 | 0 | 0 |
| protocolo | 2931.9 | 0 | 0 |
| n | 1574.1 | 0 | 0 |
| n*W | 457.1 | 6.9e-271 | 7.6e-270 |
| mult | 366.4 | 5.8e-152 | 5.2e-151 |
| protocolo*W | 309.0 | 6.3e-245 | 6.3e-244 |
| mult*W | 239.2 | 3.5e-101 | 2.8e-100 |
| protocolo*n | 185.8 | 0 | 0 |
| n*mult | 72.8 | 2.5e-88 | 1.7e-87 |
| protocolo*mult | 17.7 | 2.4e-26 | 1.5e-25 |
| regime | 2.6 | 0.11 | 0.53 |
| n*regime | 0.9 | 0.45 | 1 |
| regime*W | 0.8 | 0.37 | 1 |
| protocolo*regime | 0.5 | 0.72 | 1 |
| mult*regime | 0.1 | 0.89 | 1 |

**Cb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| protocolo | 8403.9 | 0 | 0 |
| n | 3533.3 | 0 | 0 |
| mult | 2533.7 | 0 | 0 |
| protocolo*W | 1332.9 | 0 | 0 |
| W | 811.8 | 6.4e-169 | 5.8e-168 |
| protocolo*mult | 411.9 | 0 | 0 |
| protocolo*n | 187.8 | 0 | 0 |
| n*mult | 33.6 | 3.7e-40 | 2.9e-39 |
| n*W | 32.4 | 9.2e-21 | 6.5e-20 |
| mult*W | 13.3 | 1.6e-06 | 9.9e-06 |
| regime | 3.4 | 0.065 | 0.32 |
| n*regime | 1.2 | 0.32 | 1 |
| protocolo*regime | 0.7 | 0.56 | 1 |
| regime*W | 0.6 | 0.43 | 1 |
| mult*regime | 0.3 | 0.71 | 1 |

**ConfRate**

| termo | F | p | p (Holm) |
|---|---|---|---|
| mult | 10785.4 | 0 | 0 |
| protocolo | 2115.1 | 0 | 0 |
| W | 1915.3 | 0 | 0 |
| protocolo*mult | 1763.2 | 0 | 0 |
| mult*W | 1253.3 | 0 | 0 |
| n | 935.2 | 0 | 0 |
| n*mult | 651.6 | 0 | 0 |
| protocolo*W | 225.7 | 2.3e-182 | 1.6e-181 |
| protocolo*n | 82.1 | 1e-189 | 8.4e-189 |
| n*W | 51.9 | 3.7e-33 | 2.2e-32 |
| regime | 8.4 | 0.0037 | 0.015 |
| mult*regime | 6.7 | 0.0013 | 0.0064 |
| n*regime | 1.1 | 0.33 | 1 |
| protocolo*regime | 0.9 | 0.44 | 1 |
| regime*W | 0.7 | 0.39 | 1 |

## Games-Howell entre protocolos (diferenca a - b na unidade da metrica; p de Games-Howell e com Holm sobre os pares)

**Tb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 0.1249 | 0.038 | 0.038 |
| pbft | hotstuff | -0.4958 | 2.1e-12 | 8.4e-12 |
| pbft | posa_parlia | 0.2359 | 1.6e-10 | 4.7e-10 |
| pbft | pos_casper | -327.8 | 0 | 0 |
| tendermint | hotstuff | -0.6207 | 0 | 0 |
| tendermint | posa_parlia | 0.111 | 0.00048 | 0.00096 |
| tendermint | pos_casper | -327.9 | 0 | 0 |
| hotstuff | posa_parlia | 0.7317 | 4e-14 | 2e-13 |
| hotstuff | pos_casper | -327.3 | 0 | 0 |
| posa_parlia | pos_casper | -328 | 0 | 0 |

**Cb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 0.003204 | 0.0028 | 0.0028 |
| pbft | hotstuff | 0.01084 | 0 | 0 |
| pbft | posa_parlia | -0.04197 | 0 | 0 |
| pbft | pos_casper | -0.1435 | 7.2e-13 | 1.4e-12 |
| tendermint | hotstuff | 0.00764 | 4.3e-13 | 1.3e-12 |
| tendermint | posa_parlia | -0.04518 | 0 | 0 |
| tendermint | pos_casper | -0.1467 | 0 | 0 |
| hotstuff | posa_parlia | -0.05282 | 0 | 0 |
| hotstuff | pos_casper | -0.1543 | 0 | 0 |
| posa_parlia | pos_casper | -0.1015 | 2e-15 | 8e-15 |

**ConfRate**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | -7.967 | 0.66 | 0.66 |
| pbft | hotstuff | 13.01 | 0.12 | 0.23 |
| pbft | posa_parlia | 92.14 | 0 | 0 |
| pbft | pos_casper | 95.03 | 0 | 0 |
| tendermint | hotstuff | 20.97 | 0.0016 | 0.0049 |
| tendermint | posa_parlia | 100.1 | 0 | 0 |
| tendermint | pos_casper | 103 | 1.5e-13 | 6e-13 |
| hotstuff | posa_parlia | 79.13 | 0 | 0 |
| hotstuff | pos_casper | 82.03 | 0 | 0 |
| posa_parlia | pos_casper | 2.897 | 0 | 0 |

## Declaracoes (limites desta analise)

- **Replicacoes travadas (deadlock) ficam FORA dos testes** (nao tem Tb/Cb): contagem por protocolo|phi: {'hotstuff|0': 0, 'pbft|0': 0, 'pos_casper|0': 0, 'posa_parlia|0': 0, 'tendermint|0': 0}. Os testes valem so para as replicacoes que finalizaram blocos (vies de sobrevivencia sob ataque; a fracao travada e o resultado principal e esta no parecer do E2).
- **Sementes comuns:** o simulador usa `semente = base + n*1000 + trial`; celulas com o mesmo n compartilham as sementes de cada trial (entre protocolos, demanda, regime e enlace; no E2 todas). ANOVA, ART e Games-Howell tratam as replicacoes como independentes e nao pareadas; **nao foi verificado** se os fluxos aleatorios dos protocolos sao distintos. Os p-valores podem estar mal calibrados.
- **Games-Howell entre protocolos** junta todas as celulas (n, demanda, regime, enlace, phi): a variancia do grupo inclui o efeito dos demais fatores. O `p (Holm)` aplica Holm por cima do p de Games-Howell (que ja controla o FWER): correcao dupla, conservadora.
- **ConfRate:** BFT = recalculado dos blocos em [t0, ultimo bloco]; Casper e Parlia = o do registro (janela da simulacao). Comparar protocolos nessa metrica mistura janelas diferentes.
- **omega2** e sobre a variancia total (nao o parcial). Metamodelo: so os tres BFT, Poisson, enlace institucional.
- **Nao implementados (declarados):** CV1a (Theta >= lambda_pico) e a fronteira n_max em funcao de U_max (so ha n_max para L_max). A `grade de limiares` usa a **media de Tb por celula** como SUBSTITUTO do CV2 (L_tx p95, que nao e calculado).

## Metamodelo log-log de Tb (ajuste no E1, validacao fora da faixa)

| protocolo | b_n | b_demanda | R2 ajuste | pontos val. | cobertura IP95 | MAPE | MAPE<=limiar | n_max dentro da faixa validada |
|---|---|---|---|---|---|---|---|---|
| pbft | 0.209 | 0.196 | 0.566 | 6 | 0.33 | 0.650 | False | 0 de 9 (faixa de n [4, 800]) |
| tendermint | 0.240 | 0.193 | 0.591 | 6 | 0.33 | 0.644 | False | 0 de 9 (faixa de n [4, 800]) |
| hotstuff | 0.310 | 0.132 | 0.759 | 6 | 0.00 | 0.834 | False | 0 de 9 (faixa de n [4, 800]) |

`n_max(lambda)` (inversao do metamodelo) so e estimativa quando o metamodelo foi validado fora da faixa dentro do MAPE_max; do contrario e extrapolacao NAO validada (valores no JSON).

## Grade descritiva de limiares (E1)

| protocolo | fracao das celulas com Tb<=2/5/10 s | fracao das replicacoes com U_run_max<=0,5/0,7/0,9 |
|---|---|---|
| hotstuff | 0.79 / 0.92 / 1.00 | 0.54 / 0.54 / 0.71 |
| pbft | 0.92 / 1.00 / 1.00 | 0.62 / 0.67 / 0.72 |
| pos_casper | 0.00 / 0.00 / 0.00 | 1.00 / 1.00 / 1.00 |
| posa_parlia | 1.00 / 1.00 / 1.00 | 1.00 / 1.00 / 1.00 |
| tendermint | 0.92 / 1.00 / 1.00 | 1.00 / 1.00 / 1.00 |
