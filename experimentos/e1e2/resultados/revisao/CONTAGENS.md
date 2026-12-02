# Contagem efetiva de células e réplicas por bateria (item 2.4)

Gerado por `experimentos/e1e2/contagens.py` a partir dos arquivos em disco (`.ok`, `*-corrida.csv`, `*-travado.flag`).

| bateria | células previstas | células concluídas | r por célula (previsto) | réplicas previstas | réplicas presentes | travadas | r mínimo–máximo encontrado |
|---|---|---|---|---|---|---|---|
| piloto | 20 | 0 | — | — | 0 | 0 | — |
| e1 | 240 | 240 | 29 | 6960 | 6960 | 0 | 29–29 |
| e1t | 240 | 240 | 29 | 6960 | 6960 | 0 | 29–29 |
| e2 | 30 | 30 | 29 | 870 | 870 | 48 | 29–29 |
| validacao | 18 | 18 | 10 | 180 | 180 | 0 | 10–10 |
| cv2 | 42 | 42 | 10 | 420 | 420 | 0 | 10–10 |
| cv2t | 18 | 18 | 10 | 180 | 180 | 0 | 10–10 |
| sensibilidade | 26 | 26 | 29 | 754 | 754 | 0 | 29–29 |
| reforco | 96 | 96 | 500 | 48000 | 48000 | 0 | 500–500 |
| fabric_cmp | 4 | 4 | 29 | 116 | 116 | 0 | 29–29 |
| requorum | 68 | 18 | — | — | 522 | 0 | 29–29 |

Notas: (i) `piloto` foi executado antes da calibração (r, duração e t0 provisórios, ver `PREREGISTRO.md`); (ii) `requorum` refaz as células PBFT/HotStuff com n = 128 e 800 das demais baterias (emenda 8); (iii) E2 tem 30 células × 29 = 870 réplicas, das quais as travadas (deadlock) entram na coluna `travadas`; (iv) `fabric_cmp` e a bateria Fabric (`experimentos/fabric/`, r = 3) têm contagens próprias.
