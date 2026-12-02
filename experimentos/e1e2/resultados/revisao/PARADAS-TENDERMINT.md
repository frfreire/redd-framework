# Parada permanente da cadeia no Tendermint sob equivocação (item 4.1)

Replicação **parada** = último bloco finalizado antes de 32 s (corte do transiente do Tendermint). Mecânico, sem veredito.

| célula | f | réplicas | paradas | blocos antes de parar (min–máx) | instante da última finalização (s) |
|---|---|---|---|---|---|
| e2-tendermint-n16-phi0.1-poisson | 2 | 29 | **0** | — | — |
| e2-tendermint-n16-phi0.1-mmpp2 | 2 | 29 | **0** | — | — |
| e2-tendermint-n16-phi0.3-poisson | 5 | 29 | **6** | 27–77 | 6.3–17.3 |
| e2-tendermint-n16-phi0.3-mmpp2 | 5 | 29 | **5** | 27–110 | 6.3–21.2 |
| diagnóstico (E2 com f = 3) | 3 | 29 | **0** | — | — |
| diagnóstico (E2 com f = 4) | 4 | 29 | **0** | — | — |

Contagem do E2 com φ = 0,30: 6 de 29 (Poisson) + 5 de 29 (MMPP-2) = **11 de 58**. Com φ = 0,10 (f = 2) nenhuma.

**Leitura.** A parada só ocorre no limite da tolerância (n = 16, f = 5): o número de honestos (11) é exatamente o quórum 2n/3 + 1 = 11, então basta uma resposta honesta atrasada ou descartada por uma rodada com proponente equivocador para que o quórum não se forme; com f = 3 e f = 4 (diagnóstico) não há parada. Essas réplicas **ficam fora** das médias pós-transiente (não há bloco depois do corte) e agora são **contadas aqui como parada**, em paralelo ao deadlock de PBFT e HotStuff. A causa exata (propriedade do protocolo no limite ou comportamento do modelo na recuperação de rodada) **não foi diagnosticada**: o resultado vale para o simulador, não para o Tendermint real.
