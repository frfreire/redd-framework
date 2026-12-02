# Estatística: dimensionamento de r e precisão alcançada (itens 3.1, 3.2 e 3.5)

Bateria `e1t` (6960 réplicas, 240 células). t de Student com r−1 graus de liberdade; precisão relativa ε = 5%, confiança 95%. Mecânico, sem veredito.

## 3.1 r necessário pelas três fórmulas (máximo entre as células do protocolo; r0 = 29 réplicas por célula)

| protocolo | métrica | r normal | r t (piloto; usado no código) | r iterativo (t exato) | razão t/normal |
|---|---|---|---|---|---|
| pbft | Tb | 367 | 401 | 369 | 1.09 |
| pbft | Cb | 273 | 298 | 275 | 1.09 |
| pbft | ConfRate | 211 | 231 | 214 | 1.09 |
| tendermint | Tb | 1130 | 1234 | 1132 | 1.09 |
| tendermint | Cb | 420 | 459 | 423 | 1.09 |
| tendermint | ConfRate | 168 | 184 | 171 | 1.10 |
| hotstuff | Tb | 21 | 23 | 24 | 1.10 |
| hotstuff | Cb | 1 | 1 | 3 | 1.00 |
| hotstuff | ConfRate | 184 | 200 | 186 | 1.09 |
| pos_casper | Tb | 17 | 19 | 20 | 1.12 |
| pos_casper | Cb | 68 | 74 | 71 | 1.09 |
| pos_casper | ConfRate | 17 | 18 | 19 | 1.06 |
| posa_parlia | Tb | 13 | 14 | 16 | 1.08 |
| posa_parlia | Cb | 1022 | 1116 | 1024 | 1.09 |
| posa_parlia | ConfRate | 16 | 18 | 19 | 1.12 |

A distribuição t (com a fórmula de um passo, df do piloto) dá r maior que a normal: com r0 = 10, t = 2,262 contra 1,96 (r ×1,33); com r0 = 29, t = 2,048 (×1,09). A fórmula iterativa é a exata para a média; as três coincidem quando r é grande. **O manuscrito deve usar a distribuição t** (ou declarar a normal como aproximação).

## 3.2 Semiamplitude relativa do IC 95% efetivamente alcançada (r = 29 por célula; h = t·s/(√r·média))

| protocolo | métrica | mediana de h | p95 de h | máximo de h | células com h ≤ 5% |
|---|---|---|---|---|---|
| pbft | Tb | 0.21% | 4.34% | 18.58% | 46 de 48 |
| pbft | Cb | 0.64% | 11.79% | 16.01% | 40 de 48 |
| pbft | ConfRate | 1.77% | 11.93% | 14.09% | 32 de 48 |
| tendermint | Tb | 0.06% | 6.49% | 32.61% | 44 de 48 |
| tendermint | Cb | 1.01% | 11.29% | 19.88% | 40 de 48 |
| tendermint | ConfRate | 1.40% | 11.15% | 12.56% | 31 de 48 |
| hotstuff | Tb | 0.08% | 3.61% | 4.43% | 48 de 48 |
| hotstuff | Cb | 0.01% | 0.04% | 0.21% | 48 de 48 |
| hotstuff | ConfRate | 1.43% | 11.26% | 13.13% | 32 de 48 |
| pos_casper | Tb | 3.12% | 3.53% | 3.98% | 48 de 48 |
| pos_casper | Cb | 5.80% | 7.20% | 7.99% | 4 de 48 |
| pos_casper | ConfRate | 3.12% | 3.57% | 3.92% | 48 de 48 |
| posa_parlia | Tb | 0.91% | 3.30% | 3.46% | 48 de 48 |
| posa_parlia | Cb | 10.78% | 30.98% | 31.01% | 6 de 48 |
| posa_parlia | ConfRate | 0.00% | 2.95% | 3.83% | 48 de 48 |

## 3.5 Respostas não positivas e Box-Cox

O Box-Cox exige y > 0 (`analise_lib.box_cox` lança erro se houver y ≤ 0; `analisar.resultados` marca a métrica `NAO_ANALISADA` em vez de deslocar os dados). Réplicas travadas (deadlock, 0 blocos) **não** entram como zero: ficam fora do conjunto, com contagem própria (`-travado.flag`). Contagem de valores ≤ 0 nesta bateria:

| métrica | n valores | valores ≤ 0 |
|---|---|---|
| Tb | 6960 | 0 |
| Cb | 6960 | 0 |
| ConfRate | 6960 | 0 |
