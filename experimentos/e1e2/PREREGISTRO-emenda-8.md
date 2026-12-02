# EMENDA 8 ao pré-registro E1/E2 — 2026-12-01

Pré-registro original `PREREGISTRO.md` (SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`) e emendas 1 a 7: **nenhum foi alterado**. Esta emenda é arquivo novo. Origem: revisão técnica externa (item 1.1).

## 1. Defeito corrigido

O quórum de PBFT e HotStuff era 2f+1, que só garante interseção ≥ f+1 quando n = 3f+1. Em n = 128 (f = 42, 2f+1 = 85) e n = 800 (f = 266, 2f+1 = 533) a interseção era f. Novo quórum: **q = ⌊(n+f)/2⌋+1** (86 e 534), que garante interseção ≥ f+1 e q ≤ n−f para todo n (teste para n = 4..1200). Para n ∈ {4, 16, 64, 256, 400} q = 2f+1 (resultados inalterados). O Tendermint já usava ⌊2n/3⌋+1.

## 2. O que foi refeito

- Bateria `requorum`: **68 células** (PBFT/HotStuff com n ∈ {128, 800}, φ = 0, nas baterias e1, e1t, validacao, cv2, cv2t, sensibilidade), `parametros-requorum-emenda8.yaml`, **mesmas sementes** das originais (comparação pareada por réplica). 68/68 `.ok`, integridade OK, 1668 réplicas.
- Células substituídas nos datasets por réplica (`aplicar_requorum.py`); os antigos ficam em `resultados/dataset/pre-quorum/`. Dados brutos antigos arquivados em `resultados-e1e2/*-pre-quorum/` (não versionados).
- E2 (n = 16) não é afetado.

## 3. Resultados mecânicos (sem veredito) — `resultados/revisao/IMPACTO-QUORUM.md`

- Diferença pareada novo/antigo (1668 réplicas): Tb mediana +0,48% (−25% a +38%, extremos em PBFT n = 800, de alta variância), Cb +0,30% (HotStuff n = 128 e PBFT: +0,3 a +0,5%), ConfRate ≈ 0 (±12% nos extremos), L_tx p95 +0,13%. Status de saturação mudou em 1 réplica.
- **Fronteiras conjuntas (CV1a+CV2+CV3) e fronteira observada do L_tx: idênticas** às anteriores.
- Contabilidade (item 1.2) no E1 corrigido: conservação de bytes 0 violações em 696 réplicas; PBFT n = 128: 374374 alturas, 100% dentro de [limite inferior com q = 86, superior], **0 violações** (antes: 3001 de 375907 abaixo do limite).

## 4. Arquivos (SHA-256)

Ver `PREREGISTRO-emenda-8.sha256` (este arquivo) e `dados.sha256` (datasets).

## 5. Limites

Apenas φ = 0 foi refeito (as células com φ > 0 em n ≠ 3f+1 não existem no estudo). `DAGsper.java` tem a mesma fórmula antiga, não usado no estudo, não alterado. Nenhum veredito científico.
