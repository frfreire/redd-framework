# Verificação da contabilidade de mensagens (item 1.2)

Raiz: `resultados-e1e2/e1`. Réplicas: 6960. Mecânico, sem veredito.

## (A) Conservação de bytes por réplica: Sent = Recv + DroppedAtDest + Residual − InFlightAtT0

- réplicas verificadas: **6960**; violações: **0** (diferença exata, em bytes).

## (B) PBFT: bytes de consenso recebidos pelo primeiro nó a finalizar cada altura, contra os limites analíticos

Limite superior = 74 + 2(n−1)·106; limite inferior = 2(q−1)·106 (q = quórum). Cada linha é um n; `viol. inf.` = alturas abaixo do limite inferior **com o quórum corrigido** e, entre parênteses, com o quórum antigo 2f+1.

| n | f | q corrigido | 2f+1 | alturas | dentro [inf., sup.] | viol. sup. | viol. inf. (q corrigido) | viol. inf. (2f+1) | consenso médio (B) | sup. (B) |
|---|---|---|---|---|---|---|---|---|---|---|
| 4 | 1 | 3 | 3 | 725595 | 100.0% | 0 | 0 | 0 | 602 | 710 |
| 16 | 5 | 11 | 11 | 649515 | 100.0% | 0 | 0 | 0 | 2701 | 3254 |
| 64 | 21 | 43 | 43 | 440981 | 100.0% | 0 | 0 | 0 | 10939 | 13430 |
| 128 | 42 | 86 | 85 | 375907 | 99.2% | 0 | 3001 | 0 | 21964 | 26998 |

## (C) PBFT: autoentrega (pacote que o nó entrega a si mesmo) por altura no primeiro finalizador

Esperado (por construção do protocolo): `74·[é o líder] + 106·k`, com k ∈ {0, 1, 2} = quantos dos votos próprios (prepare, commit) já foram entregues ao próprio nó quando ele finaliza. O líder também entrega a si mesmo o pré-prepare (74 B sem a carga). Essa parte fica **fora** de Cb (regra do AGENTS.md: só pacote que passou pela rede).
Alturas verificadas: 2191998; **fora do conjunto esperado: 0**.

| líder | k = 0 | k = 1 | k = 2 |
|---|---|---|---|
| não | 19057 | 483082 | 1351374 |
| sim | 3032 | 74999 | 260454 |

## (D) Expoente do tráfego de rede por bloco contra n (SentTotal por bloco; ×10·λ_B, Poisson, institucional)

| protocolo | n usados | expoente b (log-log) | esperado |
|---|---|---|---|
| pbft | [128, 16, 4, 64] | 1.72 | ≈ 2 |
| tendermint | [128, 16, 4, 64] | 1.81 | ≈ 2 |
| hotstuff | [128, 16, 4, 64] | 1.63 | ≈ 1 |

O expoente inclui o termo de disseminação do bloco (linear em n), então fica entre 1 e 2 conforme a razão entre os termos (eq. de decomposição do manuscrito).
