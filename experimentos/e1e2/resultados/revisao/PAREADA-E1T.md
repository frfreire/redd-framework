# Análise com compartilhamento de sementes: pareamento e blocagem (item 3.4)

Dados: `e1t.csv` (6960 réplicas). Semente = base + n·1000 + trial: o trial i de cada protocolo, no mesmo n, usa a **mesma semente**. Mecânico, sem veredito.

## (A) Correlação entre protocolos (Spearman, desvio por trial; uma por condição e par de protocolos)

| métrica | pares×condições | mediana de ρ | fração com p < 0,05 | fração com ρ > 0,5 |
|---|---|---|---|---|
| Tb | 480 | 0.069 | 19.4% | 14.8% |
| Cb | 464 | 0.058 | 11.0% | 5.0% |
| ConfRate | 480 | 0.103 | 31.2% | 23.8% |

Leitura: ρ ≈ 0 e fração de p < 0,05 próxima de 5% indicam que a mesma semente **não** induz dependência apreciável entre protocolos (os fluxos aleatórios de cada protocolo divergem); ρ alto indica que os testes de amostras independentes devem ser substituídos pelos pareados.

## (B) Comparações par a par de protocolos: independente (Welch) × pareado (t e Wilcoxon), Holm sobre toda a família

| métrica | comparações | significativas (Welch) | significativas (t pareado) | significativas (Wilcoxon) | Welch sim / pareado não | pareado sim / Welch não |
|---|---|---|---|---|---|---|
| Tb | 480 | 469 | 472 | 475 | 0 | 3 |
| Cb | 480 | 453 | 457 | 457 | 1 | 5 |
| ConfRate | 480 | 305 | 309 | 308 | 0 | 4 |

## (C) ANOVA fatorial (Box-Cox) com e sem BLOCO de semente (n × trial): efeito de protocolo

| métrica | modelo | F do protocolo | gl resíduo | R² | ω² do protocolo |
|---|---|---|---|---|---|
| Tb | sem bloco | 13927.7 | 6928 | 0.9115 | 0.711 |
| Tb | com bloco de semente | 13711.3 | 6816 | 0.9116 | 0.752 |
| Cb | sem bloco | 14211.1 | 6928 | 0.9286 | 0.586 |
| Cb | com bloco de semente | 14516.6 | 6816 | 0.9313 | 0.736 |
| ConfRate | sem bloco | 9178.1 | 6928 | 0.9398 | 0.319 |
| ConfRate | com bloco de semente | 9118.7 | 6816 | 0.9405 | 0.341 |

Os scripts de análise **pareada** (B) e **com blocagem** (C) estão neste arquivo; o `analisar_completo.py` (ART, Games–Howell, Holm) trata as réplicas como independentes e deve ser lido com a ressalva de (A).
