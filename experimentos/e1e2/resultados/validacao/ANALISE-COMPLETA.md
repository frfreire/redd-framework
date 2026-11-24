# ANALISE COMPLETA (mecanica) — VALIDACAO

Sem veredito cientifico. Replicacoes analisadas: **180**; celulas ausentes: nenhuma; replicacoes sem bloco apos o corte do transiente (fora da analise, nao sao deadlock): {'total': 0, 'por_protocolo_phi': {}}.

## ART (por termo) com Holm entre os termos da metrica

**Tb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| protocolo*n | 1592.5 | 3.3e-131 | 2e-130 |
| n | 733.0 | 4.1e-83 | 2e-82 |
| mult | 432.2 | 4.5e-48 | 1.3e-47 |
| protocolo | 238.6 | 1.5e-49 | 6e-49 |
| protocolo*mult | 125.2 | 7.2e-34 | 1.4e-33 |
| n*mult | 116.5 | 2.5e-32 | 2.5e-32 |

**Cb**

| termo | F | p | p (Holm) |
|---|---|---|---|
| n | 760.1 | 2.7e-84 | 1.4e-83 |
| protocolo*n | 522.4 | 6.9e-93 | 4.1e-92 |
| mult | 510.6 | 1.6e-52 | 6.4e-52 |
| protocolo | 249.3 | 1e-50 | 3e-50 |
| protocolo*mult | 128.4 | 2e-34 | 4e-34 |
| n*mult | 122.0 | 2.6e-33 | 2.6e-33 |

**ConfRate**

| termo | F | p | p (Holm) |
|---|---|---|---|
| n | 741.0 | 1.8e-83 | 1.1e-82 |
| mult | 412.3 | 7.5e-47 | 1.5e-46 |
| protocolo | 385.5 | 4.1e-63 | 2.1e-62 |
| n*mult | 354.6 | 1.2e-60 | 4.7e-60 |
| protocolo*mult | 229.8 | 1.5e-48 | 4.4e-48 |
| protocolo*n | 4.7 | 0.0013 | 0.0013 |

## Games-Howell entre protocolos (diferenca a - b na unidade da metrica; p de Games-Howell e com Holm sobre os pares)

**Tb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | 0.07079 | 0.91 | 0.91 |
| pbft | hotstuff | -3.716 | 1.9e-10 | 3.8e-10 |
| tendermint | hotstuff | -3.787 | 9.4e-11 | 2.8e-10 |

**Cb**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | -2.242e-05 | 1 | 1 |
| pbft | hotstuff | -0.03007 | 0.012 | 0.036 |
| tendermint | hotstuff | -0.03005 | 0.012 | 0.036 |

**ConfRate**

| a | b | a - b | p | p (Holm) |
|---|---|---|---|---|
| pbft | tendermint | -8.447 | 0.19 | 0.19 |
| pbft | hotstuff | 23.1 | 6.8e-09 | 1.4e-08 |
| tendermint | hotstuff | 31.55 | 1.2e-09 | 3.5e-09 |

## Declaracoes (limites desta analise)

- **Replicacoes travadas (deadlock) ficam FORA dos testes** (nao tem Tb/Cb): contagem por protocolo|phi: {'hotstuff|0': 0, 'pbft|0': 0, 'tendermint|0': 0}. Os testes valem so para as replicacoes que finalizaram blocos (vies de sobrevivencia sob ataque; a fracao travada e o resultado principal e esta no parecer do E2).
- **Sementes comuns:** o simulador usa `semente = base + n*1000 + trial`; celulas com o mesmo n compartilham as sementes de cada trial (entre protocolos, demanda, regime e enlace; no E2 todas). ANOVA, ART e Games-Howell tratam as replicacoes como independentes e nao pareadas; **nao foi verificado** se os fluxos aleatorios dos protocolos sao distintos. Os p-valores podem estar mal calibrados.
- **Games-Howell entre protocolos** junta todas as celulas (n, demanda, regime, enlace, phi): a variancia do grupo inclui o efeito dos demais fatores. O `p (Holm)` aplica Holm por cima do p de Games-Howell (que ja controla o FWER): correcao dupla, conservadora.
- **ConfRate:** BFT = recalculado dos blocos em [t0, ultimo bloco]; Casper e Parlia = o do registro (janela da simulacao). Comparar protocolos nessa metrica mistura janelas diferentes.
- **omega2** e sobre a variancia total (nao o parcial). Metamodelo: so os tres BFT, Poisson, enlace institucional.
- **Nao implementados (declarados):** CV1a (Theta >= lambda_pico) e a fronteira n_max em funcao de U_max (so ha n_max para L_max). A `grade de limiares` usa a **media de Tb por celula** como SUBSTITUTO do CV2 (L_tx p95, que nao e calculado).

