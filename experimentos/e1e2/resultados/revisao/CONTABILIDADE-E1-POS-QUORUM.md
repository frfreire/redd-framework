# Verificação da contabilidade de mensagens (item 1.2)

Raiz: `resultados-e1e2/requorum`. Réplicas: 696. Mecânico, sem veredito.

## (A) Conservação de bytes por réplica: Sent = Recv + DroppedAtDest + Residual − InFlightAtT0

- réplicas verificadas: **696**; violações: **0** (diferença exata, em bytes).

## (B) PBFT: bytes de consenso recebidos pelo primeiro nó a finalizar cada altura, contra os limites analíticos

Limite superior = 74 + 2(n−1)·106; limite inferior = 2(q−1)·106 (q = quórum). Cada linha é um n; `viol. inf.` = alturas abaixo do limite inferior **com o quórum corrigido** e, entre parênteses, com o quórum antigo 2f+1.

| n | f | q corrigido | 2f+1 | alturas | dentro [inf., sup.] | viol. sup. | viol. inf. (q corrigido) | viol. inf. (2f+1) | consenso médio (B) | sup. (B) |
|---|---|---|---|---|---|---|---|---|---|---|
| 128 | 42 | 86 | 85 | 374374 | 100.0% | 0 | 0 | 0 | 22083 | 26998 |

## (C) PBFT: autoentrega (pacote que o nó entrega a si mesmo) por altura no primeiro finalizador

Esperado (por construção do protocolo): `74·[é o líder] + 106·k`, com k ∈ {0, 1, 2} = quantos dos votos próprios (prepare, commit) já foram entregues ao próprio nó quando ele finaliza. O líder também entrega a si mesmo o pré-prepare (74 B sem a carga). Essa parte fica **fora** de Cb (regra do AGENTS.md: só pacote que passou pela rede).
Alturas verificadas: 374374; **fora do conjunto esperado: 0**.

| líder | k = 0 | k = 1 | k = 2 |
|---|---|---|---|
| não | 2311 | 77234 | 255338 |
| sim | 560 | 5654 | 33277 |

## (D) Expoente do tráfego de rede por bloco contra n (SentTotal por bloco; ×10·λ_B, Poisson, institucional)

| protocolo | n usados | expoente b (log-log) | esperado |
|---|---|---|---|

O expoente inclui o termo de disseminação do bloco (linear em n), então fica entre 1 e 2 conforme a razão entre os termos (eq. de decomposição do manuscrito).
