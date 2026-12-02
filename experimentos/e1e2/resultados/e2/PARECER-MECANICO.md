# PARECER MECÂNICO — E2 (ataque EQUIVOCATION, n=16, demanda ×10 λ_B, W institucional)

Rotulado **mecânico**: tabelas e contagens; **nenhum veredito científico**. `NAO_MEDIDO` = célula não executada ou métrica `-1` (nunca zero).
Pré-registro: `experimentos/e1e2/PREREGISTRO.md` (SHA-256 `ebc141cb…`).

| protocolo | φ | f (φ efetivo) | regime | trials medidos/travados | Tb (s) | Cb (MB) | Tt (s) | ConfRate (tx/s) | tx tiradas e não confirmadas |
|---|---|---|---|---|---|---|---|---|---|
| pbft | 0 | 0 (0.0) | poisson | 29/0 | 0.060 ± 0.000 | 0.0039 ± 0.0000 | 0.09 ± 0.00 | 46.09 | 0.0% |
| pbft | 0 | 0 (0.0) | mmpp2 | 29/0 | 0.060 ± 0.000 | 0.0039 ± 0.0003 | 0.10 ± 0.00 | 45.34 | 0.1% |
| pbft | 0.1 | 2 (0.125) | poisson | 25/4 | 0.062 ± 0.000 | 0.0039 ± 0.0000 | 0.10 ± 0.00 | 46.05 | 0.0% |
| pbft | 0.1 | 2 (0.125) | mmpp2 | 25/4 | 0.062 ± 0.000 | 0.0038 ± 0.0003 | 0.11 ± 0.00 | 44.66 | 0.1% |
| pbft | 0.3 | 5 (0.3125) | poisson | 21/8 | 0.083 ± 0.001 | 0.0042 ± 0.0000 | 0.13 ± 0.00 | 46.06 | 0.1% |
| pbft | 0.3 | 5 (0.3125) | mmpp2 | 21/8 | 0.083 ± 0.002 | 0.0042 ± 0.0005 | 0.14 ± 0.01 | 45.50 | 0.2% |
| tendermint | 0 | 0 (0.0) | poisson | 29/0 | 0.059 ± 0.000 | 0.0039 ± 0.0000 | 0.09 ± 0.00 | 46.09 | 0.0% |
| tendermint | 0 | 0 (0.0) | mmpp2 | 29/0 | 0.059 ± 0.000 | 0.0039 ± 0.0003 | 0.10 ± 0.00 | 45.42 | 0.1% |
| tendermint | 0.1 | 2 (0.125) | poisson | 29/0 | 0.062 ± 0.000 | 0.0047 ± 0.0001 | 0.16 ± 0.01 | 42.10 | 8.7% |
| tendermint | 0.1 | 2 (0.125) | mmpp2 | 29/0 | 0.062 ± 0.001 | 0.0047 ± 0.0005 | 0.19 ± 0.04 | 41.22 | 9.6% |
| tendermint | 0.3 | 5 (0.3125) | poisson | 29/0 | 0.070 ± 0.001 | 0.0063 ± 0.0003 | 0.22 ± 0.01 | 23.25 | 27.0% |
| tendermint | 0.3 | 5 (0.3125) | mmpp2 | 29/0 | 0.070 ± 0.001 | 0.0061 ± 0.0009 | 0.30 ± 0.07 | 22.58 | 28.5% |
| hotstuff | 0 | 0 (0.0) | poisson | 29/0 | 0.125 ± 0.000 | 0.0040 ± 0.0000 | 0.21 ± 0.00 | 46.07 | 0.1% |
| hotstuff | 0 | 0 (0.0) | mmpp2 | 29/0 | 0.125 ± 0.001 | 0.0040 ± 0.0000 | 0.23 ± 0.01 | 45.30 | 0.2% |
| hotstuff | 0.1 | 2 (0.125) | poisson | 25/4 | 0.125 ± 0.000 | 0.0040 ± 0.0000 | 0.21 ± 0.00 | 46.03 | 0.1% |
| hotstuff | 0.1 | 2 (0.125) | mmpp2 | 25/4 | 0.125 ± 0.001 | 0.0040 ± 0.0000 | 0.23 ± 0.01 | 44.64 | 0.1% |
| hotstuff | 0.3 | 5 (0.3125) | poisson | 21/8 | 0.125 ± 0.000 | 0.0040 ± 0.0000 | 0.21 ± 0.00 | 46.06 | 0.1% |
| hotstuff | 0.3 | 5 (0.3125) | mmpp2 | 21/8 | 0.125 ± 0.001 | 0.0040 ± 0.0000 | 0.23 ± 0.01 | 45.48 | 0.2% |
| posa_parlia | 0 | 0 (0.0) | poisson | 29/0 | 0.404 ± 0.011 | 0.1093 ± 0.0229 | 482.70 ± 1.50 | 9.06 | 0.0% |
| posa_parlia | 0 | 0 (0.0) | mmpp2 | 29/0 | 0.404 ± 0.011 | 0.1093 ± 0.0229 | 478.33 ± 25.11 | 9.06 | 0.0% |
| posa_parlia | 0.1 | 1 (0.2) | poisson | 29/0 | 0.405 ± 0.011 | 0.1101 ± 0.0231 | 482.70 ± 1.50 | 9.06 | 0.0% |
| posa_parlia | 0.1 | 1 (0.2) | mmpp2 | 29/0 | 0.405 ± 0.011 | 0.1101 ± 0.0231 | 478.33 ± 25.11 | 9.06 | 0.0% |
| posa_parlia | 0.3 | 2 (0.4) | poisson | 29/0 | 0.404 ± 0.010 | 0.1092 ± 0.0239 | 482.70 ± 1.50 | 9.06 | 0.0% |
| posa_parlia | 0.3 | 2 (0.4) | mmpp2 | 29/0 | 0.404 ± 0.010 | 0.1092 ± 0.0239 | 478.33 ± 25.10 | 9.06 | 0.0% |
| pos_casper | 0 | 0 (0.0) | poisson | 29/0 | 318.261 ± 23.732 | 0.1964 ± 0.0375 | 1452.74 ± 65.42 | 6.66 | 11.4% |
| pos_casper | 0 | 0 (0.0) | mmpp2 | 29/0 | 318.261 ± 23.732 | 0.1964 ± 0.0375 | 1447.73 ± 63.37 | 6.66 | 11.4% |
| pos_casper | 0.1 | 2 (0.125) | poisson | 29/0 | 323.926 ± 26.431 | 0.2003 ± 0.0421 | 1463.86 ± 73.77 | 6.70 | 11.6% |
| pos_casper | 0.1 | 2 (0.125) | mmpp2 | 29/0 | 323.926 ± 26.431 | 0.2002 ± 0.0421 | 1459.57 ± 77.19 | 6.70 | 11.6% |
| pos_casper | 0.3 | 5 (0.3125) | poisson | 29/0 | 320.477 ± 24.456 | 0.1982 ± 0.0425 | 1480.02 ± 72.05 | 6.79 | 11.6% |
| pos_casper | 0.3 | 5 (0.3125) | mmpp2 | 29/0 | 320.477 ± 24.456 | 0.1982 ± 0.0425 | 1475.60 ± 72.35 | 6.79 | 11.6% |

## Declarações

- **EMENDA 3 (`PREREGISTRO-emenda-3.md`):** a regra '0 blocos sob ataque é resultado (deadlock)' passou a valer também ao **HotStuff** (líder STABLE, sem rotação na troca de visão: líder bizantino trava a altura 1). As 4 células `hotstuff` com φ>0 foram medidas depois da emenda; a coluna trials mostra medidos/travados.
- **EMENDA 1 (24/11/2026, `PREREGISTRO-emenda-1.md`):** as 4 células `pbft` com φ>0 foram **refeitas** com o instrumento corrigido (o COMMIT equivocado drenava a fila de demanda: 39% de blocos vazios e ConfRate 14,9 tx/s no resultado antigo, **arquivado e descartado**). Depois da correção o PBFT sob equivocação de não-líderes fica ~igual ao baseline em ConfRate; o efeito grande restante é o travamento por líder bizantino (≈ f/n).
- **PBFT e HotStuff:** a coluna trials mostra medidos/travados (deadlock do líder bizantino sem rotação de líder) — é resultado, não falha.
- **Casper e Parlia:** a equivocação quase não tem efeito mensurável (o algoritmo neutraliza o voto duplo por contagem de votante); Parlia φ=0,30 = f=2 de 5 validadores (φ efetivo 0,4, além da faixa BFT).
- **Tt sob ataque é censurado à direita** (tx de bloco abandonado não volta à fila): a coluna 'tx tiradas e não confirmadas' mede a ordem do viés.
- Médias ± desvio padrão **entre as réplicas** (r = 29); sem teste de hipótese neste parecer (a ANOVA/ART/Games-Howell entram na análise, não neste resumo).
