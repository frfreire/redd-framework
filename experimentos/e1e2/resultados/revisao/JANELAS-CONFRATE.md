# Janelas de medição e taxa de confirmação (itens 2.1 e 2.2)

Bateria `e1`, 6960 réplicas. Mecânico, sem veredito.

## Janela usada por cada métrica

| métrica | janela | corte do transiente | observação |
|---|---|---|---|
| Tb, Cb | blocos finalizados em t ≥ corte da emenda 2 até o fim | emenda 2 (PBFT 48, Tendermint 32, HotStuff 39, Parlia 16, Casper 600 s) | uniforme nos 5 protocolos |
| ConfRate (**corrigido**) | tx dos blocos finalizados em [corte, fim da janela] / (fim − corte) | emenda 2 | uniforme nos 5 protocolos; `fim` = último evento da simulação (`WindowEnd_s`) |
| ConfRate (registro) | `-demanda.csv`: [t0 da simulação, fim] | t0 antigo (PBFT 5, Tendermint 4, HotStuff 7, Casper 435, Parlia 240 s) | inclui parte do transiente; mantido só para comparação |
| Θ e `ThetaStatus` | inclinação de Q(t) na **2ª metade** da janela [t0 da simulação, fim] | t0 antigo | a 2ª metade começa depois de qualquer corte da emenda 2 (PBFT 77,5 s > 48; HotStuff 78,5 > 39; Tendermint 77 > 32; Casper 1717,5 > 600; Parlia 720 > 16): **sem contaminação pelo transiente** |
| U_run_max | máximo sobre nós da ocupação em [t0 da simulação, fim] | t0 antigo | **inclui parte do transiente** (viés, declarado) |
| U_block_max | por bloco, máximo sobre nós | — | sem janela de transiente (por bloco) |

## Efeito da janela e do instante final sobre o ConfRate (mediana entre réplicas das razões)

| protocolo | n réplicas | registro / corrigido | último-bloco / corrigido | maior desvio do último-bloco (%) | maior desvio do registro (%) |
|---|---|---|---|---|---|
| pbft | 1392 | 1.000 | 1.0005 | 5.34 | 92.53 |
| tendermint | 1392 | 0.998 | 1.0004 | 3.65 | 65.29 |
| hotstuff | 1392 | 0.999 | 1.0014 | 7.08 | 66.52 |
| pos_casper | 1392 | 1.014 | 1.0538 | 25.39 | 16.18 |
| posa_parlia | 1392 | 0.987 | 1.0190 | 4.08 | 8.34 |

Leitura: `último-bloco / corrigido` > 1 mostra o viés para cima de dividir pelo instante do último bloco (e não pelo fim da janela): é desprezível quando os blocos são frequentes (PBFT, Tendermint) e cresce quando o intervalo entre blocos é grande (HotStuff em n alto, Casper, Parlia). `registro / corrigido` ≠ 1 mede o efeito do transiente (t0 antigo).
