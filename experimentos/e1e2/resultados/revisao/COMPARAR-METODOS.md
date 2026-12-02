# Comparação do método com estratégias alternativas (item 5.1)

Previsão fora da amostra: treino com n ≤ 128 (E1T), teste com n = 256, 400, 800 (cv2t), 36 casos (3 protocolos × ×10 e ×100 × 3 n × L_max = 5 e 10 s). Verdade = mediana do L_tx p95 medido ≤ L_max. Mecânico, sem veredito.

| estratégia | cobertura (decide) | acurácia (nas decisões) | falso PASS | falso FAIL | acurácia contando abstenção como erro |
|---|---|---|---|---|---|
| M0 sempre PASS (ingênuo) | 100% (36 de 36) | 27.8% | 26 | 0 | 27.8% |
| M1 fronteira observada (proposto; não extrapola) | 50% (18 de 36) | 100.0% | 0 | 0 | 50.0% |
| M2 metamodelo log-log de L_tx | 100% (36 de 36) | 75.0% | 0 | 9 | 75.0% |
| M3 metamodelo translog de L_tx | 100% (36 de 36) | 72.2% | 0 | 10 | 72.2% |
| M4 polinômio grau 2 por demanda | 100% (36 de 36) | 75.0% | 9 | 0 | 75.0% |
| M5 limite analítico de banda (sem calibração) | 100% (36 de 36) | 94.4% | 2 | 0 | 94.4% |
| M6 limite analítico calibrado em n = 128 (1 parâmetro) | 100% (36 de 36) | 100.0% | 0 | 0 | 100.0% |

Capacidade medida a 100·λ_B em n = 128 / limite analítico B/((n−1)·s_tx): pbft 0.95, tendermint 1.18, hotstuff 0.63 (c < 1: o protocolo gasta banda além do uplink do líder; HotStuff tem mais fases).

Leitura: M1 (método proposto) nunca erra porque só decide o que mediu (cobertura baixa, sem extrapolar); os metamodelos de forma livre (M2–M4) decidem sempre e erram; o limite analítico de banda calibrado com um parâmetro (M6) é o que melhor combina cobertura e acurácia **neste conjunto**, e é o candidato natural a modelo preditivo, que **deve ser pré-registrado antes de uma nova validação** (a forma foi escolhida depois de ver os dados de teste).
