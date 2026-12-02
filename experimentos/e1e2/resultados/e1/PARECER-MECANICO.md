# PARECER MECÂNICO — E1 (escala e carga), 240 células

Rotulado **mecânico**: tabelas, contagens e tamanhos de efeito; **nenhum veredito científico** (seleção, interpretação e conclusões são do humano).
Pré-registro `PREREGISTRO.md` (SHA-256 `ebc141cb…`), emendas 1 e 2. Cortes de transiente da **emenda 2**: {'pbft': 48, 'tendermint': 32, 'hotstuff': 39, 'posa_parlia': 16, 'pos_casper': 600} s.

## 1. Cobertura

- Células concluídas: **240 de 240** (ausentes: nenhuma).
- Réplicas esperadas: 6960; **analisadas: 6960** (réplica sem nenhum bloco após o corte do transiente fica fora; por protocolo: {'pbft': 1392, 'tendermint': 1392, 'hotstuff': 1392, 'posa_parlia': 1392, 'pos_casper': 1392}).
- Trials travados (deadlock): 0 (E1 não tem ataque).

## 2. ANOVA fatorial (Box-Cox, F de HC3, Holm; até 2ª ordem)

ω² = tamanho do efeito sobre a variância total (não é o ω² parcial). `p_Holm` ajustado entre todos os termos da métrica. **Efeito grande não é conclusão**: é decomposição de variância.

**Tb** (λ de Box-Cox = -0.253)

| termo | gl | F (HC3) | p (Holm) | ω² |
|---|---|---|---|---|
| protocolo | 4 | 39308.2 | 0 | 0.713 |
| n | 3 | 2955.7 | 0 | 0.056 |
| mult | 2 | 4614.1 | 0 | 0.040 |
| W | 1 | 6518.3 | 0 | 0.039 |
| protocolo*mult | 8 | 845.2 | 0 | 0.032 |
| protocolo*n | 12 | 588.1 | 0 | 0.031 |
| protocolo*W | 4 | 1319.3 | 0 | 0.025 |
| n*W | 3 | 480.5 | 1.1e-282 | 0.009 |

**Cb** (λ de Box-Cox = 0.197)

| termo | gl | F (HC3) | p (Holm) | ω² |
|---|---|---|---|---|
| protocolo | 4 | 46127.1 | 0 | 0.587 |
| n | 3 | 10969.5 | 0 | 0.203 |
| mult | 2 | 5624.3 | 0 | 0.054 |
| protocolo*n | 12 | 1165.9 | 0 | 0.043 |
| protocolo*mult | 8 | 1859.8 | 0 | 0.042 |
| protocolo*W | 4 | 712.2 | 0 | 0.028 |
| n*mult | 6 | 145.9 | 8.1e-174 | 0.005 |
| W | 1 | 171.2 | 9.5e-38 | 0.001 |

**ConfRate** (λ de Box-Cox = -0.225)

| termo | gl | F (HC3) | p (Holm) | ω² |
|---|---|---|---|---|
| mult | 2 | 31484.4 | 0 | 0.345 |
| protocolo | 4 | 16837.1 | 0 | 0.320 |
| protocolo*mult | 8 | 2680.6 | 0 | 0.114 |
| protocolo*n | 12 | 1531.7 | 0 | 0.090 |
| n | 3 | 4422.3 | 0 | 0.066 |
| n*mult | 6 | 435.0 | 0 | 0.015 |
| mult*W | 2 | 639.7 | 1.1e-254 | 0.006 |
| W | 1 | 1353.8 | 7.8e-270 | 0.006 |

## 3. Tabelas (média ± desvio entre réplicas; regime Poisson; enlace institucional)

### Tb — latência de finalização (s), demanda ×1 λ_B

| protocolo | 4 | 16 | 64 | 128 |
|---|---|---|---|---|
| pbft | 0.059 ± 0.000 | 0.059 ± 0.000 | 0.060 ± 0.000 | 0.061 ± 0.000 |
| tendermint | 0.054 ± 0.000 | 0.058 ± 0.000 | 0.061 ± 0.000 | 0.063 ± 0.000 |
| hotstuff | 0.117 ± 0.000 | 0.123 ± 0.000 | 0.149 ± 0.000 | 0.238 ± 0.000 |
| pos_casper | 311.174 ± 30.929 | 323.522 ± 25.716 | 333.386 ± 21.603 | 325.064 ± 24.052 |
| posa_parlia | 0.298 ± 0.027 | 0.401 ± 0.012 | 0.419 ± 0.008 | 0.431 ± 0.010 |

### Tb — latência de finalização (s), demanda ×10 λ_B

| protocolo | 4 | 16 | 64 | 128 |
|---|---|---|---|---|
| pbft | 0.059 ± 0.000 | 0.060 ± 0.000 | 0.065 ± 0.000 | 0.072 ± 0.000 |
| tendermint | 0.054 ± 0.000 | 0.059 ± 0.000 | 0.065 ± 0.000 | 0.073 ± 0.000 |
| hotstuff | 0.118 ± 0.000 | 0.125 ± 0.000 | 0.166 ± 0.000 | 0.304 ± 0.002 |
| pos_casper | 312.615 ± 27.594 | 329.993 ± 24.041 | 328.275 ± 26.943 | 326.929 ± 26.444 |
| posa_parlia | 0.302 ± 0.026 | 0.404 ± 0.011 | 0.419 ± 0.008 | 0.431 ± 0.010 |

### Tb — latência de finalização (s), demanda ×100 λ_B

| protocolo | 4 | 16 | 64 | 128 |
|---|---|---|---|---|
| pbft | 0.063 ± 0.000 | 0.076 ± 0.000 | 0.239 ± 0.000 | 0.414 ± 0.000 |
| tendermint | 0.057 ± 0.000 | 0.073 ± 0.000 | 0.240 ± 0.000 | 0.420 ± 0.000 |
| hotstuff | 0.126 ± 0.000 | 0.165 ± 0.000 | 0.375 ± 0.000 | 0.736 ± 0.000 |
| pos_casper | 312.615 ± 27.594 | 329.993 ± 24.041 | 328.274 ± 26.943 | 326.929 ± 26.444 |
| posa_parlia | 0.302 ± 0.026 | 0.404 ± 0.011 | 0.419 ± 0.008 | 0.431 ± 0.010 |

### ConfRate (tx/s), demanda ×1 λ_B

| protocolo | 4 | 16 | 64 | 128 |
|---|---|---|---|---|
| pbft | 4.6 ± 0.2 | 4.6 ± 0.2 | 4.6 ± 0.3 | 4.7 ± 0.2 |
| tendermint | 4.6 ± 0.2 | 4.6 ± 0.2 | 4.6 ± 0.2 | 4.6 ± 0.2 |
| hotstuff | 4.6 ± 0.2 | 4.6 ± 0.2 | 4.6 ± 0.2 | 4.6 ± 0.2 |
| pos_casper | 4.6 ± 0.3 | 4.6 ± 0.3 | 4.6 ± 0.3 | 4.5 ± 0.2 |
| posa_parlia | 4.6 ± 0.1 | 4.6 ± 0.1 | 2.5 ± 0.0 | 1.2 ± 0.0 |

### ConfRate (tx/s), demanda ×100 λ_B

| protocolo | 4 | 16 | 64 | 128 |
|---|---|---|---|---|
| pbft | 461.7 ± 2.0 | 461.7 ± 2.2 | 354.3 ± 0.5 | 183.8 ± 0.3 |
| tendermint | 461.5 ± 1.9 | 461.6 ± 2.0 | 405.9 ± 0.3 | 229.2 ± 0.3 |
| hotstuff | 461.9 ± 2.0 | 461.8 ± 2.1 | 235.6 ± 0.1 | 123.0 ± 0.0 |
| pos_casper | 6.7 ± 0.6 | 6.5 ± 0.5 | 6.6 ± 0.6 | 6.5 ± 0.4 |
| posa_parlia | 33.3 ± 0.0 | 9.1 ± 0.0 | 2.5 ± 0.0 | 1.2 ± 0.0 |

### Cb — tráfego por bloco (MB), demanda ×10 λ_B

| protocolo | 4 | 16 | 64 | 128 |
|---|---|---|---|---|
| pbft | 0.0017 ± 0.0000 | 0.0041 ± 0.0000 | 0.0126 ± 0.0000 | 0.0238 ± 0.0000 |
| tendermint | 0.0015 ± 0.0000 | 0.0041 ± 0.0000 | 0.0126 ± 0.0000 | 0.0240 ± 0.0000 |
| hotstuff | 0.0008 ± 0.0000 | 0.0042 ± 0.0000 | 0.0178 ± 0.0000 | 0.0358 ± 0.0000 |
| pos_casper | 0.1404 ± 0.0183 | 0.1924 ± 0.0276 | 0.2047 ± 0.0371 | 0.2087 ± 0.0315 |
| posa_parlia | 0.0547 ± 0.0235 | 0.1161 ± 0.0242 | 0.1214 ± 0.0145 | 0.1311 ± 0.0213 |

### Status de saturação (ThetaStatus), todas as réplicas

| protocolo | demanda | SATURATED | NOT_SATURATED | NOT_MEASURED |
|---|---|---|---|---|
| pbft | ×1 | 0 | 464 | 0 |
| pbft | ×10 | 30 | 376 | 58 |
| pbft | ×100 | 187 | 219 | 58 |
| tendermint | ×1 | 0 | 464 | 0 |
| tendermint | ×10 | 23 | 433 | 8 |
| tendermint | ×100 | 162 | 262 | 40 |
| hotstuff | ×1 | 0 | 464 | 0 |
| hotstuff | ×10 | 30 | 376 | 58 |
| hotstuff | ×100 | 198 | 208 | 58 |
| pos_casper | ×1 | 0 | 11 | 453 |
| pos_casper | ×10 | 4 | 0 | 460 |
| pos_casper | ×100 | 4 | 0 | 460 |
| posa_parlia | ×1 | 0 | 232 | 232 |
| posa_parlia | ×10 | 192 | 40 | 232 |
| posa_parlia | ×100 | 232 | 0 | 232 |

## 4. Declarações e limitações (não corrigidas)

- **Casper e Parlia saturam já em 10·λ_B** (capacidade ~6,7 e ≤ 33 tx/s contra 46 e 461 tx/s oferecidos): nos níveis ≥ 10 a fila cresce sem limite e o Tt desses dois é dominado pela espera na fila. **Parlia com n ≥ 64 já fica abaixo da carga de 1·λ_B** (ConfRate 2,5 e 1,2 tx/s contra 4,6 oferecidos): a fila cresce mesmo na demanda mais baixa.
- **r = 29** executado. **Alerta r > 30 para Casper e Parlia** (r necessário no piloto: {'pos_casper': 91, 'posa_parlia': 465}): os intervalos de confiança das métricas de latência desses dois são mais largos que 5% relativos.
- **Corte do Casper provisório (600 s):** sem platô confiável no Welch (~10 blocos por réplica). **Parlia:** poucos blocos por réplica em n alto (n=128: ~25 blocos em 3000 s).
- **ConfRate, Θ e U_run_max do registro** usam a janela da simulação (corte antigo, com transiente): para PBFT, HotStuff e Tendermint o ConfRate desta análise é **recalculado dos blocos** com o corte da emenda 2; Casper e Parlia usam o do registro. ThetaStatus não muda.
- Tx de bloco abandonado não volta à fila; a fila é global; sem tráfego de difusão de transações; sem fechamento por tempo T. `sat_t` não é portável entre protocolos e cargas.
- `-XX:hashCode=3` (decisão do humano): igualdade com `=2` verificada COM demanda; `BlockHashCode` não é reproduzível entre configurações.
- **6 células (n=128, enlace institucional; PBFT d1, Tendermint d1 e d10) foram reexecutadas** com limite de 6 h porque o limite inicial (3600 s) era subdimensionado; mesma configuração e mesmo instrumento.
- **Validação fora da faixa (n = 256, 400, 800), emenda 3:** executada (18 células, r = 10; PBFT, Tendermint e HotStuff). O metamodelo log-log de Tb **não passou**: MAPE 0,64–0,83 contra 0,10 e cobertura do IP 95% de 0,00–0,33 (`ANALISE-COMPLETA.md`). Logo o **n_max(λ) é extrapolação NÃO validada** e não é reportado como estimativa.
