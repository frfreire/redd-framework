# EMENDA 6 ao pré-registro E1/E2 — 2026-11-24

Pré-registro original `PREREGISTRO.md` (SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`) e emendas 1 a 5: **nenhum foi alterado**. Esta emenda é arquivo novo. Decisão do humano (2026-11-24): "Sim, refazer E1" com o fechamento de lote por tempo T = 2 s e L = 100 (valores de `fechamento_bloco` da entrada).

## 1. O que foi feito

- **Bateria `e1t`:** as **mesmas 240 células do E1** (5 protocolos × n {4, 16, 64, 128} × demanda {1, 10, 100}·λ_B × {Poisson, MMPP-2} × {institucional, restrito}), r = 29, `--demand-close-time-s=2.0`, mesmos parâmetros calibrados (`parametros-calibrados.yaml`, timeouts inclusive). **Mesmas sementes do E1 de propósito** (`SEMENTE_BASE["e1t"] == e1`): o fluxo de chegadas da demanda é o mesmo, só T muda (comparação pareada). Em 87 pares de réplicas conferidos, `Generated` coincide em 79; nos demais a contagem final difere porque o instante do último evento da corrida muda com T (o fluxo de chegadas é o mesmo; não foi medido quanto).
- **Execução:** 240/240 células `.ok`, 0 falhas, integridade OK, 6960 réplicas analisadas.
- **Resultados do E1 original não foram alterados nem substituídos.** E1 (sem T) e E1T (com T) coexistem e ambos são reportados.

## 2. Resultados mecânicos (sem veredito; `resultados/e1t/PARECER-MECANICO.md`)

- **Tb não muda com T** (a latência de finalização de bloco é a do protocolo): igual ao E1 até a 3ª casa em quase todas as células; a maior diferença é o HotStuff n = 128 a ×10·λ_B (0,304 → 0,326 s) e o PBFT n = 128 a ×10 (0,072 → 0,077 s). ConfRate também praticamente igual.
- **L_tx p95 com T passa a ser dominado por T** nos três BFT: ≈ 2,0 a 2,1 s a ×1 e ×10·λ_B em n = 4, subindo com n (PBFT 2,13 s a ×1 e 2,32 s a ×10 em n = 128; HotStuff 2,46 e 2,76 s). A 100·λ_B o lote enche antes de T e o L_tx p95 volta ao regime de saturação (PBFT n = 64: 33 s).
- **Fronteira n_max observada com T** (L_tx p95, BFT, Poisson, institucional, n 4 a 128): para L_max = 2 s **nenhum protocolo cumpre a 1·λ_B** (o p95 já é ≈ T), e só o Tendermint a ×10 em n = 4; para L_max = 5 e 10 s PBFT, Tendermint e HotStuff cumprem até n = 128 (grade inteira, `+`, censurado) a ×1 e ×10; a ×100 só até n = 16. **Consequência mecânica:** com T = 2 s, `L_max = 2 s` (o primeiro limiar descritivo) é inatingível por construção; os limiares 5 e 10 s é que discriminam.
- **Casper e Parlia:** Tb e ConfRate idênticos ao E1 (o ritmo dos blocos é o do protocolo); L_tx p95 enorme por saturação da fila (Casper ≈ 500 s a ×1, ≈ 2500 s a ×10; Parlia a ×1 em n = 64 já 521 s).

## 3. Limites declarados

- **E1T só vai até n = 128.** A validação (n = 256 a 800), o `cv2` e as sensibilidades rodaram **sem T**; a fronteira com T em n ≥ 256 não foi medida.
- **Timeouts de HotStuff e Tendermint não foram recalibrados para T** (2 × Tb do E1). Com T os blocos a baixa carga levam mais transações; o Tb mudou pouco (acima), e não foi verificada a contagem de timeouts disparados.
- Cortes de transiente da emenda 2, não recalibrados para T. Casper/Parlia: T age só no gerador (efeito do orderer do Fabric não se aplica a eles). Q(t) com T inclui o lote aberto. L_tx p95 sob saturação é censurado à direita (subestimado).
- Mesmas ressalvas estatísticas da emenda 4 (sementes comuns entre células; réplicas travadas — nenhuma no E1T —; Games-Howell e Holm).
- Nenhum veredito científico; aceitação dos resultados é do humano.

### Arquivos

| Arquivo | SHA-256 |
|---|---|
| `experimentos/e1e2/grade.py` | `0c1b81e40930128c8ba2de2db37ddbe47cc2dffff12d0b6ca34563f25e1760f7` |
| `experimentos/e1e2/parecer_e1t.py` | `a0f5f804df51636f8b38607b4b27d2fb87d5e96c7c1aae1e42f88a515c0aae9c` |
| `experimentos/e1e2/test_grade.py` | `23361a8551e45c4d9b67c9722a1fe47cfb8515e09232f7362131c307f0827c91` |
| `experimentos/e1e2/resultados/e1t/consolidado.csv` | `163e433ce14b1bf15861842c5a2d18e51fa1d307335ef400f98679fa78a0397c` |
| `experimentos/e1e2/resultados/e1t/PARECER-MECANICO.md` | `a4cc00fd7bb761e9374a4eb18ac1d584cd684563abeaf36b25f12a0e57faebbc` |
