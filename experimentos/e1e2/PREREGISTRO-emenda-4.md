# EMENDA 4 ao pré-registro E1/E2 — 2026-11-24

Pré-registro original `PREREGISTRO.md` (SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`) e emendas 1, 2 e 3 (`e19f3209a604…`, `76dba594bb1c…`, `PREREGISTRO-emenda-3.sha256`): **nenhum foi alterado**. Esta emenda é arquivo novo. Decisão do humano (pedido de 2026-11-24): "implemente tudo aquilo que está faltando para a execução desses experimentos". Resultados, quando existem, estão nos pareceres mecânicos (sem veredito); esta emenda só define o que foi acrescentado e declara limites.

## 1. O que a emenda acrescenta

| Item | O que é | Onde |
|---|---|---|
| L_tx exato (CV2) | `MVPComparison` grava, por trial com demanda, `<prefixo>-tt.csv` (p50/p95/p99/max da latência por tx **com chegada registrada**, finalizadas em t ≥ t0, sem o fallback por criação do bloco). Arquivo novo: nenhuma saída existente muda (verificado: trials 0–2 do PBFT n=16 ×10λ_B idênticos ao E1, exceto `BlockHashCode`, já declarado como não reproduzível) | `SimulationMetrics`, `EnhancedBlockFinalizationLogger`, `MVPComparison.escreverTtExato` |
| Bateria `cv2` | BFT × n {4, 16, 64, 128, 256, 400, 800} × {10, 100}·λ_B, Poisson, institucional, r = 10, semente-base 9 000 000: dá o L_tx p95 em todo n já medido | `grade.py`, `parametros-validacao-emenda3.yaml` |
| Bateria `sensibilidade` | 26 células, r = 29, semente-base 8 000 000: HotStuff ROTATING e AGGREGATED (n 16/64/128 × 10 e 100·λ_B); HotStuff ROTATING sob equivocação (n = 16, φ 0,10 e 0,30); L ∈ {10, 500} (100·λ_B) e tx 4698/7031 B (10·λ_B) nos 3 BFT, n = 64. Timeouts 2 × Tb **por variante** (1 trial com timeouts de 20 s) | `parametros-sensibilidade-emenda4.yaml` |
| Bateria `reforco` | Casper e Parlia, as 96 células do E1, **r = 500** (o piloto pedia 91 e 465), semente-base 10 000 000 | `parametros-reforco-emenda4.yaml` |
| Análise CV | CV1a (Θ̂ ≥ λ_pico = 10 · mult · λ_B, razão η/(W/P) da entrada), CV3 (U_block_max) e CV2 (L_tx p95) como **fronteira n_max observada** (sem extrapolação), metamodelos candidatos de Tb (`loglog`, `translog`, `por_demanda`, `poli2_por_demanda`) validados fora da faixa; **nenhum é escolhido** | `analisar_cv.py` |
| Ponte Fabric | `carga_fabric.py` (demanda Poisson/MMPP-2 em malha aberta contra o api-gateway; Tt p50/p95/p99 e ConfRate no mesmo esquema do simulador) e `rodar_fabric.py` (r = 3, 120 s, t0 = 30 s, regimes × {1, 10}·λ_B; semente-base 11 000 000) | `experimentos/fabric/` |

## 2. O que a emenda NÃO faz (declarado)

- **T (fechamento de bloco por tempo, 2 s) continua inexistente no simulador.** Nenhuma célula varre T. A carga no Fabric (orderer com tempo máximo de lote) mostra o efeito que o simulador omite.
- **A ponte Fabric mede só Tt/ConfRate** de uma rede fixa (3 organizações, 1 orderer): não varia n, não mede Tb/Cb (precisaria dos eventos de bloco do peer), não injeta ataque, e o consenso do Fabric não é nenhum dos cinco protocolos simulados. Serve para **calibrar/validar o simulador contra um sistema real**, não para comparar protocolos. 100·λ_B (461 tx/s) fica fora: satura o gateway único.
- **L_tx p95 sob saturação é censurado à direita:** só entram tx finalizadas, então o p95 de células saturadas (ex.: PBFT ×100λ_B, n ≥ 64) é **subestimado**. A fronteira observada marca `_censurado` quando a grade inteira cumpre o limiar (o n_max real é ≥ o maior n medido) e **não pode ser publicada antes de a bateria `cv2` terminar** (n ausentes são pulados).
- CV1a usa só Poisson a 100·λ_B (E1 + validação); `theta_hat` ausente = **não saturou** (capacidade maior que a carga), não é não medido. `dentro_da_faixa_validada` nunca vale para ×1 (a validação só tem ×10 e ×100).
- A fronteira n_max por U_max e por L_max é **observada** (maior n da grade com a mediana dentro do limiar em todos os n menores); não há extrapolação validada.
- Cortes de transiente das variantes e do reforço: os da emenda 2, **não** recalibrados (o reforço calcula o Welch com r = 500 e reporta o corte, sem alterá-lo retroativamente).
- Sementes de baterias diferentes não são compartilhadas (variante e base não são pareadas).

## 4. Resultados mecânicos (sem veredito; detalhes nos pareceres)

- **Baterias concluídas, integridade OK:** `sensibilidade` 26/26 (r = 29), `cv2` 42/42 (r = 10), `reforco` 96/96 (r = 500). Fabric: 12 execuções (r = 3), 0 erros HTTP.
- **Metamodelos candidatos de Tb:** nenhum dos quatro (`loglog`, `translog`, `por_demanda`, `poli2_por_demanda`) atingiu MAPE ≤ 0,10 na validação (melhor: HotStuff `poli2`, ver `ANALISE-CV.md`). O n_max(λ) segue **sem estimativa validada**; só a fronteira **observada** é reportada.
- **CV2 (L_tx p95, observado), 10·λ_B:** PBFT e Tendermint ≤ 10 s até n = 400 (n = 800: 49,7 e 31,5 s); HotStuff ≤ 2 s até n = 128 e ≤ 10 s até n = 256. A 100·λ_B toda célula com n ≥ 64 passa de 17 s (saturada; subestimado por censura).
- **Sensibilidades:** o ROTATING do HotStuff **elimina** o deadlock sob equivocação (29/0 medidos/travados contra 25/4 e 21/8 do STABLE) ao custo de ConfRate (40,9 e 32,1 tx/s contra 46,0). AGGREGATED reduz Tb e aumenta Cb. Blocos de 4698/7031 B elevam Tb de ~0,07 para 1,1–3,7 s em n = 64.
- **Reforço (r = 500):** o Welch por célula é confiável nas 48 células do Casper (fim do transiente máximo 462 s; a emenda 2 usou 600 s provisório) e do Parlia (15,4 s). O r necessário (precisão 5%) é ≤ 18 para Tb e ≤ 15 para ConfRate nos dois, mas **Cb do Parlia chega a 673 numa célula** (mediana 107): r = 500 não cobre essa métrica nessa célula.
- **Fabric (r = 3, 120 s, t0 = 30 s), L_tx p95 (s) por réplica:** Poisson ×1 2.07/2.07/2.00; Poisson ×10 0.35/0.36/0.36; MMPP-2 ×1 2.09/2.08/2.10; MMPP-2 ×10 5.97/11.34/10.13. O ~2 s a 1·λ_B é o tempo máximo de lote do orderer (o `T` que o simulador não modela).

## 5. Defeitos meus achados e corrigidos durante a execução

- **Fabric:** a primeira rodada reutilizava o mesmo id de projeto entre regimes com a mesma semente; o gateway rejeitou como duplicado (mmpp2 saiu com 0 transações aceitas). Id agora leva um token único por execução, com teste; a rodada defeituosa está arquivada em `resultados-e1e2/fabric-v0-ids-duplicados/`.
- **ConfRate das variantes tx_B:** o código de análise dividia por 512 B fixo; agora divide pelo `s_tx` da célula.

### Arquivos

| Arquivo | SHA-256 |
|---|---|
| `experimentos/e1e2/grade.py` | `5c6358553225c91c6918915b271d2e2c73a4537eb179b39ed6b6a077024ecc84` |
| `experimentos/e1e2/analisar.py` | `60b7fa73d7d05dbea3ca16fd2634b5be0430b29c03e0abe8d8ddf43ee9c1a778` |
| `experimentos/e1e2/analisar_cv.py` | `00df9db98e36c503e501f1c1a012b639b90b6ca39cbd05c8c6d422ac90a419b5` |
| `experimentos/e1e2/parecer_sens.py` | `0767099403cabb859e713aceb52e104ac19722d2f566ac34f2a17f089d34e826` |
| `experimentos/e1e2/test_emenda4.py` | `8fe58554ecd6e5091ca88a71ec23f7b7719da03a8effc0af6a8ad0ef6a4d943f` |
| `experimentos/e1e2/parametros-sensibilidade-emenda4.yaml` | `24d9d2fba020f6fccbbcc84d1c7a8ff25ea79b9dad5dfb75f8c0ccd0dc07c78d` |
| `experimentos/e1e2/parametros-reforco-emenda4.yaml` | `909eaeb7c50dc1f64fdfb59c56837bb6b9004d45ec9dd03fc7725ac9442f7486` |
| `experimentos/fabric/carga_fabric.py` | `98a117464fa49c08ce19c665ec9ce7cd29fd7a91f24577628fec77f6c2faadf5` |
| `experimentos/fabric/rodar_fabric.py` | `718c761f6dae90a203a76d1eea0e5d07fca966fe637a98bcf3e9a72400bdb7ad` |
| `src/main/java/jabs/example/MVPComparison.java` | `c49b4bf25798ee44b80aa15e0c8fd36a05dad4472049d8970dd420aa93ca332b` |
| `src/main/java/jabs/metrics/SimulationMetrics.java` | `14b4196974bb98f4064b526bb6de416d0d7e5abd6e8f8bffdfc0812376f70d0d` |
