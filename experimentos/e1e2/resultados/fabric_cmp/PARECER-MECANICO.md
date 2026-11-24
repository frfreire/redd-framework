# PARECER MECÂNICO — simulador × Fabric (emenda 5)

Sem veredito. **O consenso não é o mesmo** (simulador: PBFT n = 4, líder fixo; Fabric: etcdraft de nó único + 3 peers de endosso). Parâmetros do orderer iguais: lote máximo L = 10 tx, tempo máximo T = 2 s, t0 = 30 s, demanda Poisson de média ×1 e ×10·λ_B. Simulador: r = 29, 150 s; Fabric: r = 3, 120 s. L_tx = finalização − chegada (simulador) ou resposta do gateway − disparo agendado (Fabric); em s, média ± desvio entre réplicas.

| demanda | sistema | réplicas | NTx por réplica | L_tx p50 | L_tx p95 | L_tx p99 |
|---|---|---|---|---|---|---|
| ×1 | simulador, sem T | 29 | 551.517 ± 17.441 | 0.090 ± 0.001 | 0.119 ± 0.001 | 0.126 ± 0.002 |
| ×1 | simulador, T = 2 s | 29 | 551.448 ± 17.934 | 0.942 ± 0.051 | 2.058 ± 0.023 | 2.107 ± 0.006 |
| ×1 | Fabric (Poisson) | 3 | 423.000 ± 23.302 | 0.934 ± 0.091 | 2.047 ± 0.044 | 2.117 ± 0.014 |
| ×10 | simulador, sem T | 29 | 5546.931 ± 79.070 | 0.090 ± 0.001 | 0.120 ± 0.000 | 0.127 ± 0.001 |
| ×10 | simulador, T = 2 s | 29 | 5546.207 ± 78.759 | 0.178 ± 0.002 | 0.333 ± 0.004 | 0.403 ± 0.008 |
| ×10 | Fabric (Poisson) | 3 | 4172.333 ± 31.374 | 0.194 ± 0.003 | 0.357 ± 0.008 | 0.442 ± 0.014 |

## Declarações

- O simulador **não** modela o lote do orderer do Fabric além de L e T (sem endosso, sem validação/commit no peer, sem gRPC, sem fila de transações no gateway); o Fabric inclui tudo isso. A diferença residual entre as linhas não é atribuível a um só fator.
- O Fabric tem aquecimento (as primeiras respostas levam ~9 s; um aquecimento de 30 s foi descartado e t0 = 30 s corta o resto). r = 3 no Fabric: o desvio entre réplicas tem pouca confiança.
- Fabric a 100·λ_B não foi medido (satura o gateway único); MMPP-2 está em `experimentos/fabric/resultados/resumo.csv`.
- Sem T o simulador fecha o lote no ritmo do protocolo (bloco vazio quando nada espera), por isso o L_tx fica abaixo de T; com T, o L_tx passa a incluir a espera pelo fechamento do lote.
