# ANALISE CV (mecanica) — metamodelos candidatos, CV1a, fronteiras observadas, reforco

Sem veredito. **Nenhum metamodelo foi escolhido.** Fronteiras = maior n da grade com a mediana dentro do limiar em todos os n menores (sem extrapolacao); `_censurado` = a grade inteira cumpre. L_tx p95 e censurado a direita sob saturacao (so tx finalizadas): subestimado.

## Metamodelos candidatos de Tb (ajuste no E1, validacao em n = 256, 400, 800)

| protocolo | modelo | parametros | pontos val. | cobertura IP95 | MAPE | MAPE <= 0,10 |
|---|---|---|---|---|---|---|
| pbft | loglog | 3 | 6 | 0.33 | 0.650 | False |
| pbft | translog | 5 | 6 | 1.00 | 0.603 | False |
| pbft | por_demanda | 6 | 6 | 0.67 | 0.500 | False |
| pbft | poli2_por_demanda | 9 | 6 | 0.83 | 0.282 | False |
| tendermint | loglog | 3 | 6 | 0.33 | 0.644 | False |
| tendermint | translog | 5 | 6 | 1.00 | 0.568 | False |
| tendermint | por_demanda | 6 | 6 | 0.50 | 0.470 | False |
| tendermint | poli2_por_demanda | 9 | 6 | 1.00 | 0.377 | False |
| hotstuff | loglog | 3 | 6 | 0.00 | 0.834 | False |
| hotstuff | translog | 5 | 6 | 0.50 | 0.518 | False |
| hotstuff | por_demanda | 6 | 6 | 0.50 | 0.783 | False |
| hotstuff | poli2_por_demanda | 9 | 6 | 0.83 | 0.209 | False |

## CV1a: Theta_hat (Poisson, 100 lambda_B) contra lambda_pico = 10 x demanda x lambda_B

| protocolo | n | Theta_hat (tx/s) | replicacoes saturadas | Theta >= pico x1 | x10 | x100 |
|---|---|---|---|---|---|---|
| hotstuff | 4 | NAO_SATUROU | 0 | None | None | None |
| hotstuff | 16 | NAO_SATUROU | 0 | None | None | None |
| hotstuff | 64 | 235.0 | 29 | True | False | False |
| hotstuff | 128 | 122.4 | 29 | True | False | False |
| hotstuff | 256 | 51.0 | 10 | True | False | False |
| hotstuff | 400 | 25.9 | 10 | False | False | False |
| hotstuff | 800 | NAO_SATUROU | 0 | None | None | None |
| pbft | 4 | NAO_SATUROU | 0 | None | None | None |
| pbft | 16 | NAO_SATUROU | 0 | None | None | None |
| pbft | 64 | 354.5 | 29 | True | False | False |
| pbft | 128 | 183.4 | 29 | True | False | False |
| pbft | 256 | 93.8 | 10 | True | False | False |
| pbft | 400 | 60.3 | 10 | True | False | False |
| pbft | 800 | 30.3 | 10 | False | False | False |
| pos_casper | 4 | 7.6 | 1 | False | False | False |
| pos_casper | 16 | NAO_SATUROU | 0 | None | None | None |
| pos_casper | 64 | NAO_SATUROU | 0 | None | None | None |
| pos_casper | 128 | NAO_SATUROU | 0 | None | None | None |
| posa_parlia | 4 | 33.3 | 29 | False | False | False |
| posa_parlia | 16 | 9.1 | 29 | False | False | False |
| posa_parlia | 64 | NAO_SATUROU | 0 | None | None | None |
| posa_parlia | 128 | NAO_SATUROU | 0 | None | None | None |
| tendermint | 4 | NAO_SATUROU | 0 | None | None | None |
| tendermint | 16 | NAO_SATUROU | 0 | None | None | None |
| tendermint | 64 | 406.2 | 29 | True | False | False |
| tendermint | 128 | 227.4 | 29 | True | False | False |
| tendermint | 256 | 119.2 | 10 | True | False | False |
| tendermint | 400 | 71.9 | 10 | True | False | False |
| tendermint | 800 | 37.0 | 10 | False | False | False |

## CV2: L_tx p95 (s) — mediana por n e n_max observado (L_max s = 2 / 5 / 10)

| protocolo|demanda | mediana por n | n_max observado (limiares na ordem) |
|---|---|---|
| pbft|d1 | NAO_MEDIDO | |
| pbft|d10 | 4: 0.119, 16: 0.12, 64: 0.13, 128: 0.149, 256: 0.208, 400: 0.348, 800: 49.7 | 400, 400, 400 |
| pbft|d100 | 4: 0.128, 16: 0.152, 64: 33.6, 128: 85.7, 256: 114, 400: 124, 800: 133 | 16, 16, 16 |
| tendermint|d1 | NAO_MEDIDO | |
| tendermint|d10 | 4: 0.11, 16: 0.118, 64: 0.131, 128: 0.152, 256: 0.217, 400: 0.354, 800: 31.5 | 400, 400, 400 |
| tendermint|d100 | 4: 0.116, 16: 0.146, 64: 17.6, 128: 72.6, 256: 106, 400: 120, 800: 131 | 16, 16, 16 |
| hotstuff|d1 | NAO_MEDIDO | |
| hotstuff|d10 | 4: 0.269, 16: 0.284, 64: 0.373, 128: 0.684, 256: 3.24, 400: 63.9, 800: 123 | 128, 256, 256 |
| hotstuff|d100 | 4: 0.286, 16: 0.388, 64: 70.4, 128: 105, 256: 127, 400: 135, 800: 146 | 16, 16, 16 |

## CV3: U_block_max — mediana por n e n_max observado (U_max = 0,5 / 0,7 / 0,9)

| protocolo|demanda | mediana por n | n_max observado (limiares na ordem) |
|---|---|---|
| pbft|d1 | 4: 0.0104, 16: 0.0392, 64: 0.145, 128: 0.267 | 128+, 128+, 128+ |
| pbft|d10 | 4: 0.0289, 16: 0.109, 64: 0.381, 128: 0.611, 256: 0.934, 400: 1, 800: 1 | 64, 128, 128 |
| pbft|d100 | 4: 0.129, 16: 0.465, 64: 1, 128: 1, 256: 1, 400: 1, 800: 1 | 16, 16, 16 |
| tendermint|d1 | 4: 0.00841, 16: 0.0381, 64: 0.144, 128: 0.309 | 128+, 128+, 128+ |
| tendermint|d10 | 4: 0.0226, 16: 0.102, 64: 0.354, 128: 0.599, 256: 0.931, 400: 1, 800: 1 | 64, 128, 128 |
| tendermint|d100 | 4: 0.1, 16: 0.422, 64: 1, 128: 1, 256: 1, 400: 1, 800: 1 | 16, 16, 16 |
| hotstuff|d1 | 4: 0.00557, 16: 0.0416, 64: 0.344, 128: 0.77 | 64, 64, 128+ |
| hotstuff|d10 | 4: 0.0154, 16: 0.0884, 64: 0.481, 128: 0.856, 256: 1, 400: 1, 800: 1 | 64, 64, 128 |
| hotstuff|d100 | 4: 0.0794, 16: 0.333, 64: 0.78, 128: 0.927, 256: 1, 400: 1, 800: 1 | 16, 16, 64 |

## Reforco de r (Casper e Parlia, r = 500): r necessario (precisao 5%) e fim do transiente por Welch

**pos_casper** — 48 celulas, Welch confiavel em 48; corte da emenda 2 = 600 s; corte Welch maximo = 462.0054 s

- r_necessario_com_corte_emenda2: {'Tb': {'max': 18, 'mediana': 10.0, 'celulas': 48}, 'Cb': {'max': 72, 'mediana': 52.0, 'celulas': 48}, 'ConfRate': {'max': 13, 'mediana': 10.0, 'celulas': 48}}
- r_necessario_com_corte_welch: {'Tb': {'max': 17, 'mediana': 10.0, 'celulas': 48}, 'Cb': {'max': 70, 'mediana': 49.5, 'celulas': 48}, 'ConfRate': {'max': 13, 'mediana': 10.0, 'celulas': 48}}

**posa_parlia** — 48 celulas, Welch confiavel em 48; corte da emenda 2 = 16 s; corte Welch maximo = 15.4243 s

- r_necessario_com_corte_emenda2: {'Tb': {'max': 11, 'mediana': 1.0, 'celulas': 48}, 'Cb': {'max': 673, 'mediana': 107.0, 'celulas': 48}, 'ConfRate': {'max': 15, 'mediana': 1.0, 'celulas': 48}}
- r_necessario_com_corte_welch: {'Tb': {'max': 11, 'mediana': 1.0, 'celulas': 48}, 'Cb': {'max': 673, 'mediana': 107.0, 'celulas': 48}, 'ConfRate': {'max': 15, 'mediana': 1.0, 'celulas': 48}}

