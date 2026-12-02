# PARECER MECÂNICO — E1 × E1T (emenda 6)

Sem veredito. E1T = as mesmas 240 células do E1 com fechamento de lote por tempo T = 2 s (L = 100); **mesmas sementes** (a demanda é o mesmo fluxo; só T muda). Células ausentes no E1T: nenhuma. Réplicas analisadas: E1 6960, E1T 6960 (cortes de transiente da emenda 2, não recalibrados para T). Médias entre réplicas, Poisson, enlace institucional.

## Demanda ×1·λ_B

| protocolo | n | Tb E1 (s) | Tb E1T (s) | ConfRate E1 | ConfRate E1T | L_tx p95 E1T (s) | saturadas E1T |
|---|---|---|---|---|---|---|---|
| pbft | 4 | 0.059 | 0.059 | 4.6 | 4.6 | 2.092 | 0/29 |
| pbft | 16 | 0.059 | 0.059 | 4.6 | 4.6 | 2.096 | 0/29 |
| pbft | 64 | 0.060 | 0.061 | 4.6 | 4.6 | 2.109 | 0/29 |
| pbft | 128 | 0.061 | 0.062 | 4.7 | 4.7 | 2.130 | 0/29 |
| tendermint | 4 | 0.054 | 0.054 | 4.6 | 4.6 | 2.085 | 0/29 |
| tendermint | 16 | 0.058 | 0.058 | 4.6 | 4.6 | 2.094 | 0/29 |
| tendermint | 64 | 0.061 | 0.061 | 4.6 | 4.6 | 2.111 | 0/29 |
| tendermint | 128 | 0.063 | 0.063 | 4.6 | 4.7 | 2.131 | 0/29 |
| hotstuff | 4 | 0.117 | 0.117 | 4.6 | 4.6 | 2.208 | 0/29 |
| hotstuff | 16 | 0.123 | 0.123 | 4.6 | 4.6 | 2.218 | 0/29 |
| hotstuff | 64 | 0.149 | 0.149 | 4.6 | 4.6 | 2.278 | 0/29 |
| hotstuff | 128 | 0.238 | 0.238 | 4.6 | 4.7 | 2.464 | 0/29 |
| pos_casper | 4 | 311.174 | 309.221 | 4.6 | 4.6 | 493.998 | 0/29 |
| pos_casper | 16 | 323.522 | 320.102 | 4.6 | 4.6 | 504.892 | 0/29 |
| pos_casper | 64 | 333.386 | 339.598 | 4.6 | 4.5 | 524.782 | 0/29 |
| pos_casper | 128 | 325.064 | 329.589 | 4.5 | 4.5 | 524.722 | 0/29 |
| posa_parlia | 4 | 0.298 | 0.298 | 4.6 | 4.6 | 4.685 | 0/29 |
| posa_parlia | 16 | 0.401 | 0.401 | 4.6 | 4.6 | 15.699 | 0/29 |
| posa_parlia | 64 | 0.419 | 0.419 | 2.5 | 2.5 | 521.376 | 0/29 |
| posa_parlia | 128 | 0.431 | 0.431 | 1.2 | 1.2 | 839.417 | 0/29 |

## Demanda ×10·λ_B

| protocolo | n | Tb E1 (s) | Tb E1T (s) | ConfRate E1 | ConfRate E1T | L_tx p95 E1T (s) | saturadas E1T |
|---|---|---|---|---|---|---|---|
| pbft | 4 | 0.059 | 0.059 | 46.2 | 46.1 | 2.001 | 0/29 |
| pbft | 16 | 0.060 | 0.061 | 46.1 | 46.0 | 2.035 | 0/29 |
| pbft | 64 | 0.065 | 0.066 | 46.0 | 46.2 | 2.162 | 0/29 |
| pbft | 128 | 0.072 | 0.077 | 45.9 | 46.0 | 2.321 | 0/29 |
| tendermint | 4 | 0.054 | 0.054 | 46.3 | 46.3 | 1.990 | 0/29 |
| tendermint | 16 | 0.059 | 0.060 | 46.2 | 46.2 | 2.027 | 0/29 |
| tendermint | 64 | 0.065 | 0.066 | 46.1 | 46.2 | 2.154 | 0/29 |
| tendermint | 128 | 0.073 | 0.075 | 45.9 | 46.1 | 2.320 | 0/29 |
| hotstuff | 4 | 0.118 | 0.118 | 46.3 | 46.3 | 2.102 | 0/29 |
| hotstuff | 16 | 0.125 | 0.126 | 46.2 | 46.2 | 2.146 | 0/29 |
| hotstuff | 64 | 0.166 | 0.171 | 46.1 | 46.1 | 2.353 | 0/29 |
| hotstuff | 128 | 0.304 | 0.326 | 46.0 | 45.7 | 2.755 | 0/29 |
| pos_casper | 4 | 312.615 | 312.615 | 6.7 | 6.7 | 2500.922 | 1/29 |
| pos_casper | 16 | 329.993 | 329.993 | 6.5 | 6.5 | 2505.454 | 0/29 |
| pos_casper | 64 | 328.275 | 328.275 | 6.6 | 6.6 | 2531.767 | 0/29 |
| pos_casper | 128 | 326.929 | 326.928 | 6.5 | 6.5 | 2470.353 | 0/29 |
| posa_parlia | 4 | 0.302 | 0.302 | 33.3 | 33.3 | 320.949 | 29/29 |
| posa_parlia | 16 | 0.404 | 0.404 | 9.1 | 9.1 | 916.572 | 29/29 |
| posa_parlia | 64 | 0.419 | 0.419 | 2.5 | 2.5 | 1052.467 | 0/29 |
| posa_parlia | 128 | 0.431 | 0.431 | 1.2 | 1.2 | 1123.834 | 0/29 |

## Demanda ×100·λ_B

| protocolo | n | Tb E1 (s) | Tb E1T (s) | ConfRate E1 | ConfRate E1T | L_tx p95 E1T (s) | saturadas E1T |
|---|---|---|---|---|---|---|---|
| pbft | 4 | 0.063 | 0.064 | 461.7 | 461.7 | 0.321 | 0/29 |
| pbft | 16 | 0.076 | 0.078 | 461.7 | 461.9 | 0.356 | 0/29 |
| pbft | 64 | 0.239 | 0.239 | 354.3 | 354.5 | 33.251 | 29/29 |
| pbft | 128 | 0.414 | 0.414 | 183.8 | 183.8 | 86.035 | 29/29 |
| tendermint | 4 | 0.057 | 0.057 | 461.5 | 461.5 | 0.308 | 0/29 |
| tendermint | 16 | 0.073 | 0.074 | 461.6 | 461.6 | 0.349 | 0/29 |
| tendermint | 64 | 0.240 | 0.240 | 405.9 | 405.8 | 17.421 | 29/29 |
| tendermint | 128 | 0.420 | 0.420 | 229.2 | 229.1 | 72.864 | 29/29 |
| hotstuff | 4 | 0.126 | 0.126 | 461.9 | 461.9 | 0.446 | 0/29 |
| hotstuff | 16 | 0.165 | 0.165 | 461.8 | 461.9 | 0.509 | 0/29 |
| hotstuff | 64 | 0.375 | 0.375 | 235.6 | 235.8 | 70.205 | 29/29 |
| hotstuff | 128 | 0.736 | 0.736 | 123.0 | 123.0 | 105.062 | 29/29 |
| pos_casper | 4 | 312.615 | 312.615 | 6.7 | 6.7 | 2836.151 | 1/29 |
| pos_casper | 16 | 329.993 | 329.993 | 6.5 | 6.5 | 2836.332 | 0/29 |
| pos_casper | 64 | 328.274 | 328.274 | 6.6 | 6.6 | 2873.187 | 0/29 |
| pos_casper | 128 | 326.929 | 326.929 | 6.5 | 6.5 | 2806.436 | 0/29 |
| posa_parlia | 4 | 0.302 | 0.302 | 33.3 | 33.3 | 1066.512 | 29/29 |
| posa_parlia | 16 | 0.404 | 0.404 | 9.1 | 9.1 | 1118.013 | 29/29 |
| posa_parlia | 64 | 0.419 | 0.419 | 2.5 | 2.5 | 1107.327 | 0/29 |
| posa_parlia | 128 | 0.431 | 0.431 | 1.2 | 1.2 | 1152.276 | 0/29 |

## Fronteira n_max OBSERVADA com T (L_tx p95; BFT; Poisson, institucional; E1T, n = 4 a 128)

| protocolo | demanda | mediana de L_tx p95 por n | n_max observado para L_max = 2 / 5 / 10 s |
|---|---|---|---|
| pbft | d1 | 4: 2.09, 16: 2.1, 64: 2.11, 128: 2.13 | None, 128+, 128+ |
| pbft | d10 | 4: 2, 16: 2.04, 64: 2.16, 128: 2.32 | None, 128+, 128+ |
| pbft | d100 | 4: 0.321, 16: 0.356, 64: 33.3, 128: 86 | 16, 16, 16 |
| tendermint | d1 | 4: 2.09, 16: 2.09, 64: 2.11, 128: 2.13 | None, 128+, 128+ |
| tendermint | d10 | 4: 1.99, 16: 2.03, 64: 2.16, 128: 2.32 | 4, 128+, 128+ |
| tendermint | d100 | 4: 0.308, 16: 0.349, 64: 17.5, 128: 72.9 | 16, 16, 16 |
| hotstuff | d1 | 4: 2.21, 16: 2.22, 64: 2.28, 128: 2.46 | None, 128+, 128+ |
| hotstuff | d10 | 4: 2.1, 16: 2.15, 64: 2.35, 128: 2.76 | None, 128+, 128+ |
| hotstuff | d100 | 4: 0.446, 16: 0.508, 64: 70.1, 128: 105 | 16, 16, 16 |

## Declarações

- **E1T só vai até n = 128** (a validação e o cv2 em n = 256 a 800 rodaram sem T). `+` = a grade inteira cumpre (o n_max real é ≥ ao maior n medido).
- Timeouts de HotStuff e Tendermint = os do E1 (2 × Tb **sem T**); com T os blocos a baixa carga carregam mais transações (lote de ~9 tx a ×1 em vez de ~0), então o Tb pode ter subido e os timeouts ficaram mais justos. Não recalibrados.
- Em Casper e Parlia T age só no gerador de demanda; o ritmo dos blocos é o do protocolo (15 s, e o do Parlia): o efeito de T neles é pequeno ou nulo e não deve ser lido como o do orderer do Fabric.
- L_tx p95 sob saturação é censurado à direita (só tx finalizadas). Q(t) com T inclui o lote aberto.
- Sem T o L_tx p95 não existe no E1 (o `-tt.csv` só nasceu na emenda 4): a comparação de L_tx é E1T contra o `cv2` (sem T) nos mesmos n e demandas ×10 e ×100, em `ANALISE-CV.md`.
