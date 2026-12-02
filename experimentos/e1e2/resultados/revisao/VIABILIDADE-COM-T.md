# Fronteiras de viabilidade: três critérios conjuntos, com IC bootstrap da mediana

Dados: e1t.csv, cv2t.csv (7140 réplicas). Mecânico, sem veredito. Estados: PASS / FAIL / INCERTO (IC 95% bootstrap da mediana cruza o limiar) / INDETERMINADO (CV1a sem capacidade medida).

| protocolo | demanda | L_max (s) | U_max | n_max conjunto (observado) | fator limitante no 1º n que falha | estados no 1º n que falha |
|---|---|---|---|---|---|---|
| hotstuff | ×1 | 5 | 0.5 | 64 | n=128: CV3 | CV3=FAIL |
| hotstuff | ×1 | 5 | 0.9 | 128+ | — | — |
| hotstuff | ×1 | 10 | 0.5 | 64 | n=128: CV3 | CV3=FAIL |
| hotstuff | ×1 | 10 | 0.9 | 128+ | — | — |
| hotstuff | ×10 | 5 | 0.5 | 16 | n=64: CV1a, CV3 | CV1a=FAIL, CV3=FAIL |
| hotstuff | ×10 | 5 | 0.9 | 16 | n=64: CV1a | CV1a=FAIL |
| hotstuff | ×10 | 10 | 0.5 | 16 | n=64: CV1a, CV3 | CV1a=FAIL, CV3=FAIL |
| hotstuff | ×10 | 10 | 0.9 | 16 | n=64: CV1a | CV1a=FAIL |
| hotstuff | ×100 | 5 | 0.5 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| hotstuff | ×100 | 5 | 0.9 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| hotstuff | ×100 | 10 | 0.5 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| hotstuff | ×100 | 10 | 0.9 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| pbft | ×1 | 5 | 0.5 | 16 | n=64: CV3 | CV3=FAIL |
| pbft | ×1 | 5 | 0.9 | 128+ | — | — |
| pbft | ×1 | 10 | 0.5 | 16 | n=64: CV3 | CV3=FAIL |
| pbft | ×1 | 10 | 0.9 | 128+ | — | — |
| pbft | ×10 | 5 | 0.5 | 4 | n=16: CV3 | CV3=FAIL |
| pbft | ×10 | 5 | 0.9 | 16 | n=64: CV1a, CV3 | CV1a=FAIL, CV3=FAIL |
| pbft | ×10 | 10 | 0.5 | 4 | n=16: CV3 | CV3=FAIL |
| pbft | ×10 | 10 | 0.9 | 16 | n=64: CV1a, CV3 | CV1a=FAIL, CV3=FAIL |
| pbft | ×100 | 5 | 0.5 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| pbft | ×100 | 5 | 0.9 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| pbft | ×100 | 10 | 0.5 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| pbft | ×100 | 10 | 0.9 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| pos_casper | ×1 | 5 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×1 | 5 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×1 | 10 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×1 | 10 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×10 | 5 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×10 | 5 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×10 | 10 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×10 | 10 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×100 | 5 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×100 | 5 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×100 | 10 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| pos_casper | ×100 | 10 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×1 | 5 | 0.5 | nenhum n | n=4: CV1a | CV1a=FAIL |
| posa_parlia | ×1 | 5 | 0.9 | nenhum n | n=4: CV1a | CV1a=FAIL |
| posa_parlia | ×1 | 10 | 0.5 | nenhum n | n=4: CV1a | CV1a=FAIL |
| posa_parlia | ×1 | 10 | 0.9 | nenhum n | n=4: CV1a | CV1a=FAIL |
| posa_parlia | ×10 | 5 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×10 | 5 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×10 | 10 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×10 | 10 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×100 | 5 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×100 | 5 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×100 | 10 | 0.5 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| posa_parlia | ×100 | 10 | 0.9 | nenhum n | n=4: CV1a, CV2 | CV1a=FAIL, CV2=FAIL |
| tendermint | ×1 | 5 | 0.5 | 16 | n=64: CV3 | CV3=FAIL |
| tendermint | ×1 | 5 | 0.9 | 128+ | — | — |
| tendermint | ×1 | 10 | 0.5 | 16 | n=64: CV3 | CV3=FAIL |
| tendermint | ×1 | 10 | 0.9 | 128+ | — | — |
| tendermint | ×10 | 5 | 0.5 | 4 | n=16: CV3 | CV3=FAIL |
| tendermint | ×10 | 5 | 0.9 | 16 | n=64: CV1a, CV3 | CV1a=FAIL, CV3=FAIL |
| tendermint | ×10 | 10 | 0.5 | 4 | n=16: CV3 | CV3=FAIL |
| tendermint | ×10 | 10 | 0.9 | 16 | n=64: CV1a, CV3 | CV1a=FAIL, CV3=FAIL |
| tendermint | ×100 | 5 | 0.5 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| tendermint | ×100 | 5 | 0.9 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| tendermint | ×100 | 10 | 0.5 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |
| tendermint | ×100 | 10 | 0.9 | nenhum n | n=4: CV1a | CV1a=INDETERMINADO |

## Mecanismos candidatos para n* = 128, demanda ×10·λ_B (L_max = 5 s, U_max = 0.5)

| protocolo | conjunto em n* | CV1a | CV2 | CV3 |
|---|---|---|---|---|
| hotstuff | FAIL | FAIL | PASS | FAIL |
| pbft | FAIL | FAIL | PASS | FAIL |
| pos_casper | FAIL | PASS | FAIL | PASS |
| posa_parlia | FAIL | PASS | FAIL | PASS |
| tendermint | FAIL | FAIL | PASS | FAIL |
