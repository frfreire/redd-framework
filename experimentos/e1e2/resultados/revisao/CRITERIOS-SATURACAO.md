# Critérios de saturação e de travamento: concordância nos dados (item 2.3)

Dados: `e1t.csv` (réplicas Poisson: 3480). `razão = ConfRate / (demanda × λ_B)`: ≈ 1 se a rede acompanha a oferta; ≪ 1 se está saturada. Mecânico, sem veredito.

| protocolo | ThetaStatus | réplicas | razão mediana | razão mín–máx | razão ≥ 0,95 | razão < 0,95 |
|---|---|---|---|---|---|---|
| pbft | NOT_SATURATED | 464 | 1.001 | 0.908–1.118 | 428 | 36 |
| pbft | SATURATED | 174 | 0.765 | 0.081–0.865 | 0 | 174 |
| pbft | NOT_MEASURED | 58 | 0.404 | 0.040–0.404 | 0 | 58 |
| tendermint | NOT_SATURATED | 522 | 1.002 | 0.893–1.081 | 494 | 28 |
| tendermint | SATURATED | 170 | 0.494 | 0.048–0.882 | 0 | 170 |
| tendermint | NOT_MEASURED | 4 | 0.046 | 0.046–0.046 | 0 | 4 |
| hotstuff | NOT_SATURATED | 464 | 1.001 | 0.905–1.096 | 424 | 40 |
| hotstuff | SATURATED | 174 | 0.510 | 0.066–0.760 | 0 | 174 |
| hotstuff | NOT_MEASURED | 58 | 0.293 | 0.027–0.293 | 0 | 58 |
| pos_casper | NOT_SATURATED | 4 | 1.110 | 1.014–1.175 | 4 | 0 |
| pos_casper | SATURATED | 4 | 0.164 | 0.016–0.177 | 0 | 4 |
| pos_casper | NOT_MEASURED | 688 | 0.139 | 0.011–1.170 | 171 | 517 |
| posa_parlia | NOT_SATURATED | 116 | 1.000 | 0.963–1.028 | 116 | 0 |
| posa_parlia | SATURATED | 232 | 0.196 | 0.020–0.722 | 0 | 232 |
| posa_parlia | NOT_MEASURED | 348 | 0.055 | 0.003–0.549 | 0 | 348 |

Concordância esperada: `SATURATED` com razão < 0,95 e `NOT_SATURATED` com razão ≥ 0,95. Linhas com o contrário são **discordâncias do critério** (por exemplo, `NOT_SATURATED` com razão < 0,95 indica fila que cresce devagar demais para o limiar `t > 10`; `NOT_MEASURED` em Casper e Parlia vem de poucas finalizações na 2ª metade da janela, não de falha).

Travamento: no E1/E1T não há ataque e **nenhuma** réplica travou (0 `-travado.flag`); no E2, PBFT e HotStuff com φ > 0 travam quando o líder fixo é sorteado entre os bizantinos (≈ f/n das réplicas) e o Tendermint sofre parada permanente só no limite f = 5 (ver `PARADAS-TENDERMINT.md`).
