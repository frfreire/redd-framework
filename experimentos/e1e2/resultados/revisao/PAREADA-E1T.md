# Análise com compartilhamento de sementes: pareamento e blocagem (item 3.4)

Dados: `e1t.csv` (6960 réplicas). Semente = base + n·1000 + trial: o trial i de cada protocolo, no mesmo n, usa a **mesma semente**. Mecânico, sem veredito.

## (A) Correlação entre protocolos (Spearman, desvio por trial; uma por condição e par de protocolos)

| métrica | pares×condições | mediana de ρ | fração com p < 0,05 | fração com ρ > 0,5 |
|---|---|---|---|---|
| Tb | 480 | 0.069 | 19.4% | 15.0% |
| Cb | 480 | 0.062 | 11.2% | 4.8% |
| ConfRate | 480 | 0.110 | 30.8% | 23.8% |

Leitura: ρ ≈ 0 e fração de p < 0,05 próxima de 5% indicam que a mesma semente **não** induz dependência apreciável entre protocolos (os fluxos aleatórios de cada protocolo divergem); ρ alto indica que os testes de amostras independentes devem ser substituídos pelos pareados.

## (B) Comparações par a par de protocolos: independente (Welch) × pareado (t e Wilcoxon), Holm sobre toda a família

| métrica | comparações | significativas (Welch) | significativas (t pareado) | significativas (Wilcoxon) | Welch sim / pareado não | pareado sim / Welch não |
|---|---|---|---|---|---|---|
| Tb | 480 | 469 | 472 | 475 | 0 | 3 |
| Cb | 480 | 447 | 454 | 455 | 0 | 7 |
| ConfRate | 480 | 305 | 308 | 308 | 0 | 3 |

## (C) ANOVA fatorial (Box-Cox) com e sem BLOCO de semente (n × trial): efeito de protocolo

| métrica | modelo | F do protocolo | gl resíduo | R² | ω² do protocolo |
|---|---|---|---|---|---|
| Tb | sem bloco | 13844.3 | 6928 | 0.9111 | 0.710 |
| Tb | com bloco de semente | 13629.1 | 6816 | 0.9112 | 0.751 |
| Cb | sem bloco | 14198.3 | 6928 | 0.9285 | 0.586 |
| Cb | com bloco de semente | 14503.3 | 6816 | 0.9312 | 0.736 |
| ConfRate | sem bloco | 9174.3 | 6928 | 0.9398 | 0.319 |
| ConfRate | com bloco de semente | 9114.3 | 6816 | 0.9405 | 0.341 |

Os scripts de análise **pareada** (B) e **com blocagem** (C) estão neste arquivo; o `analisar_completo.py` (ART, Games–Howell, Holm) trata as réplicas como independentes e deve ser lido com a ressalva de (A).
