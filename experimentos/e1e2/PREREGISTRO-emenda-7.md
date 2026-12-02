# EMENDA 7 ao pré-registro E1/E2 — 2026-11-25

Pré-registro original `PREREGISTRO.md` (SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`) e emendas 1 a 6: **nenhum foi alterado**. Esta emenda é arquivo novo. Decisão do humano (2026-11-24): "Sim, medir" a fronteira com T nos pontos n = 256, 400 e 800.

## 1. O que foi feito

- **Bateria `cv2t` (18 células):** PBFT, Tendermint e HotStuff × n {256, 400, 800} × {10, 100}·λ_B, Poisson, enlace institucional, **T = 2 s, L = 100**, r = 10. **Mesmas sementes do `cv2`** (`SEMENTE_BASE["cv2t"] == cv2`, comparação pareada sem T × com T). Parâmetros e timeouts: `parametros-validacao-emenda3.yaml` (2 × Tb **sem T**, não recalibrados).
- **Execução:** 18/18 células `.ok`, 0 falhas, integridade OK.
- **Análise:** `analisar_cv.py --raiz-e1t … --raiz-cv2t …` junta o E1T (n = 4 a 128, r = 29) e o cv2t (n = 256 a 800, r = 10) numa fronteira n_max **observada** do L_tx p95 com T, em `resultados/ANALISE-CV.md` (seção "Com T = 2 s").

## 2. Resultados mecânicos (sem veredito)

Fronteira observada do L_tx p95 com T (maior n da grade com a mediana ≤ limiar em todos os n menores), L_max = 5 e 10 s (o de 2 s é inatingível por construção, emenda 6):

| protocolo | ×1·λ_B | ×10·λ_B | ×100·λ_B |
|---|---|---|---|
| PBFT | ≥ 128 (censurado; n ≥ 256 não medido a ×1) | 400 (n = 800: 51 s) | 16 |
| Tendermint | ≥ 128 (idem) | 400 (n = 800: 32 s) | 16 |
| HotStuff | ≥ 128 (idem) | 256 (n = 400: 65 s) | 16 |

- **Sem T × com T** (mediana do L_tx p95, mesmas sementes): a ×10 em n = 256 o PBFT vai de 0,21 s para 2,65 s e o Tendermint de 0,22 para 2,64 s; em n = 400 de 0,35 para 3,01 s nos dois; em n = 800 quase não muda (PBFT 49,7 → 51,1 s; Tendermint 31,5 → 32,1 s: já saturado). A ×100 não muda (114 s, 124 s, 133 s no PBFT): o lote enche antes de T.
- **Leitura mecânica:** com T = 2 s o p95 é ≈ T + ritmo do protocolo enquanto a rede não satura; a fronteira de n é então determinada pela **saturação** (n = 800 a ×10 para PBFT e Tendermint, n = 400 para HotStuff), não por T.

## 3. Limites declarados

- **×1·λ_B não foi rodado em n ≥ 256** (o `cv2t` repete só ×10 e ×100, como o `cv2`): a fronteira a ×1 é só censurada em 128.
- Timeouts de HotStuff e Tendermint não recalibrados para T; cortes de transiente da emenda 2; r = 10 no cv2t (a mediana do p95 por célula é de 10 réplicas).
- L_tx p95 sob saturação é censurado à direita (subestimado); a fronteira é observada, sem extrapolação.
- Casper e Parlia fora (não rodaram nos pontos n ≥ 256).
- Nenhum veredito científico; aceitação dos resultados é do humano.

### Arquivos

| Arquivo | SHA-256 |
|---|---|
| `experimentos/e1e2/grade.py` | `115a5e9072c959c89139b3e71d82002b408acef406390da2b22b0cd87b5a2d95` |
| `experimentos/e1e2/analisar_cv.py` | `472202aa3e5a96d14d334c88f710507fc753d871c883f84901f241d0837da24c` |
| `experimentos/e1e2/resultados/cv2t/consolidado.csv` | `6d4481ff99b131a5d65cb3c70d4fd5de3e99ff56c436efa91eb7d525ae9e2ad6` |
| `experimentos/e1e2/resultados/ANALISE-CV.md` | `872513c3af29691bf66d805b356b7409b995ca0ace4ed9f8a69ebae04c2ded59` |
| `experimentos/e1e2/resultados/ANALISE-CV.json` | `ce14cc888d6d27a21ef374de9eea1955f4ceb8393ab97b60b8a4d631b688ddd7` |
