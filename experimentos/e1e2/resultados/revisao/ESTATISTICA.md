# Estatística: dimensionamento de r e precisão alcançada (itens 3.1, 3.2 e 3.5)

Bateria `e1` (6960 réplicas, 240 células). t de Student com r−1 graus de liberdade; precisão relativa ε = 5%, confiança 95%. Mecânico, sem veredito.

## 3.1 r necessário pelas três fórmulas (máximo entre as células do protocolo; r0 = 29 réplicas por célula)

| protocolo | métrica | r normal | r t (piloto; usado no código) | r iterativo (t exato) | razão t/normal |
|---|---|---|---|---|---|
| pbft | Tb | 509 | 556 | 511 | 1.09 |
| pbft | Cb | 337 | 368 | 339 | 1.09 |
| pbft | ConfRate | 203 | 222 | 205 | 1.09 |
| tendermint | Tb | 1165 | 1273 | 1168 | 1.09 |
| tendermint | Cb | 389 | 425 | 391 | 1.09 |
| tendermint | ConfRate | 163 | 178 | 165 | 1.09 |
| hotstuff | Tb | 23 | 26 | 26 | 1.13 |
| hotstuff | Cb | 1 | 1 | 3 | 1.00 |
| hotstuff | ConfRate | 176 | 193 | 179 | 1.10 |
| pos_casper | Tb | 16 | 17 | 18 | 1.06 |
| pos_casper | Cb | 77 | 84 | 79 | 1.09 |
| pos_casper | ConfRate | 16 | 17 | 18 | 1.06 |
| posa_parlia | Tb | 13 | 14 | 16 | 1.08 |
| posa_parlia | Cb | 1020 | 1114 | 1022 | 1.09 |
| posa_parlia | ConfRate | 16 | 18 | 19 | 1.12 |

A distribuição t (com a fórmula de um passo, df do piloto) dá r maior que a normal: com r0 = 10, t = 2,262 contra 1,96 (r ×1,33); com r0 = 29, t = 2,048 (×1,09). A fórmula iterativa é a exata para a média; as três coincidem quando r é grande. **O manuscrito deve usar a distribuição t** (ou declarar a normal como aproximação).

## 3.2 Semiamplitude relativa do IC 95% efetivamente alcançada (r = 29 por célula; h = t·s/(√r·média))

| protocolo | métrica | mediana de h | p95 de h | máximo de h | células com h ≤ 5% |
|---|---|---|---|---|---|
| pbft | Tb | 0.11% | 4.92% | 21.88% | 45 de 48 |
| pbft | Cb | 0.41% | 12.13% | 17.79% | 40 de 48 |
| pbft | ConfRate | 1.82% | 11.95% | 13.81% | 32 de 48 |
| tendermint | Tb | 0.06% | 7.33% | 33.12% | 44 de 48 |
| tendermint | Cb | 0.60% | 11.26% | 19.13% | 41 de 48 |
| tendermint | ConfRate | 1.59% | 11.15% | 12.37% | 30 de 48 |
| hotstuff | Tb | 0.08% | 3.66% | 4.65% | 48 de 48 |
| hotstuff | Cb | 0.01% | 0.03% | 0.43% | 48 de 48 |
| hotstuff | ConfRate | 1.34% | 11.11% | 12.87% | 32 de 48 |
| pos_casper | Tb | 3.12% | 3.60% | 3.78% | 48 de 48 |
| pos_casper | Cb | 5.78% | 7.74% | 8.47% | 5 de 48 |
| pos_casper | ConfRate | 3.06% | 3.57% | 3.81% | 48 de 48 |
| posa_parlia | Tb | 0.91% | 3.30% | 3.47% | 48 de 48 |
| posa_parlia | Cb | 10.81% | 30.97% | 30.98% | 6 de 48 |
| posa_parlia | ConfRate | 0.00% | 2.95% | 3.84% | 48 de 48 |

## 3.5 Respostas não positivas e Box-Cox

O Box-Cox exige y > 0 (`analise_lib.box_cox` lança erro se houver y ≤ 0; `analisar.resultados` marca a métrica `NAO_ANALISADA` em vez de deslocar os dados). Réplicas travadas (deadlock, 0 blocos) **não** entram como zero: ficam fora do conjunto, com contagem própria (`-travado.flag`). Contagem de valores ≤ 0 nesta bateria:

| métrica | n valores | valores ≤ 0 |
|---|---|---|
| Tb | 6960 | 0 |
| Cb | 6960 | 0 |
| ConfRate | 6960 | 0 |
