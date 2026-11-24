# EMENDA 5 ao pré-registro E1/E2 — 2026-11-24

Pré-registro original `PREREGISTRO.md` (SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`) e emendas 1 a 4: **nenhum foi alterado**. Esta emenda é arquivo novo. Decisão do humano (2026-11-24): (1) adotar a **fronteira n_max observada** como artefato oficial no lugar do n_max extrapolado; (3) **implementar no simulador o fechamento de bloco por tempo T** e comparar com o Fabric.

## 1. Decisão 1: a fronteira observada é o artefato oficial

O n_max(λ) por metamodelo **não** é reportado como estimativa: nenhum dos quatro candidatos validou fora da faixa (MAPE 0,21 a 0,83 contra 0,10; emenda 4, `ANALISE-CV.md`). O artefato oficial passa a ser a **fronteira observada**: por protocolo e nível de demanda, o maior n da grade (4 a 800) em que a mediana entre réplicas cumpre o limiar em **todos** os n menores. Mantém as ressalvas já declaradas: não extrapola; `_censurado` quando a grade inteira cumpre; L_tx p95 sob saturação é censurado à direita (subestimado); células ausentes são puladas (`cv2` está completa, 42/42). Nenhum modelo preditivo será ajustado sem nova emenda que o **pré-registre antes de ver dados novos** (forma aditiva banda + fila; validação em n novos, p.ex. 200, 300 e 600).

## 2. Decisão 3: fechamento de lote por tempo T

- **Antes:** o simulador não tinha T. O proponente tirava até L tx da fila no instante de propor (bloco vazio se nada esperava). O Fabric tem `BatchTimeout` de 2 s no orderer (`rede-fabric/configtx/configtx.yaml`: `BatchSize.MaxMessageCount` = 10, `BatchTimeout` = 2 s): a carga medida no gateway mostrou L_tx p95 ≈ 2,05 s a 1·λ_B, que o simulador não reproduzia.
- **Agora (flag `--demand-close-time-s=T`, opcional):** as chegadas vão para um lote **aberto**; o lote fecha ao atingir L tx **ou** T s depois da **primeira** tx dele, e suas tx passam para a fila **pronta**, de onde o proponente tira (`take`). **O proponente não espera:** sem lote pronto propõe bloco vazio, como já ocorria. Sem a flag nada muda: nenhum evento extra, nenhum sorteio consumido; PBFT e HotStuff n = 16, ×10·λ_B com 3 trials saem **idênticos** aos do E1 (só `BlockHashCode`, já declarado como não reproduzível). O fechamento é um evento com *token* (o corte por tamanho invalida o corte por tempo agendado). Arquivos: `DemandSource.java`, `DemandFlags.java`, `MVPComparison.java`; testes `DemandSourceCloseTimeTest` (7) e `MVPComparisonCloseTimeTest` (2).
- **Q(t) muda de significado com T:** a fila medida (`Q`, `Q_end`, `pending()`) passa a incluir o lote **aberto** (prontas + aberto); o balanço `Generated = Q_end + Taken` continua valendo. Nas baterias sem T não há diferença.
- **Critic de contexto limpo: APROVADO_COM_RESSALVAS** (sem bloqueantes; lógica do token, balanço de tx e ausência de efeito sem T conferidos). Tratada a ressalva de teste fraco: novo teste que mata o mutante "corte por tempo sem checar o token" (verificado por mutação: falha com `lote incompleto fechou com 1,09 s < T = 2 s`). O mutante "corte por tamanho sem `batchToken++`" é **equivalente** (o token do lote seguinte, incrementado ao armar o relógio, já invalida o corte antigo). Declarado: o teste "sem T nada muda" compara dois runs do mesmo código (a equivalência real com o E1 foi checada em 2 células, PBFT e HotStuff n = 16 ×10·λ_B).
- **Limite do modelo:** T age no gerador de demanda, não dentro de cada núcleo de consenso. O lote fecha e **espera pelo próximo slot de proposta do protocolo** (o proponente não segura a proposta até o lote fechar, porque PBFT, HotStuff e Tendermint propõem de forma síncrona dentro do núcleo e atrasar a proposta mudaria a lógica de timeouts). A latência com T é, portanto, a espera pelo fechamento **mais** o ritmo do protocolo.

## 3. Célula de comparação com o Fabric (bateria `fabric_cmp`, 4 células, r = 29, semente-base 12 000 000)

Simulador com PBFT n = 4, L = 10, T = 2 s (variante `T2`) e sem T (`T0`), demanda Poisson ×1 e ×10·λ_B, t0 = 30 s, 150 s; o Fabric: `rodar_fabric.py` (r = 3, 120 s, t0 = 30 s). **O consenso não é o mesmo** (PBFT × etcdraft de nó único), e o simulador não modela endosso, validação/commit no peer nem gRPC.

| demanda | sistema | L_tx p50 (s) | p95 | p99 |
|---|---|---|---|---|
| ×1 | simulador, T = 2 s | 0,942 ± 0,051 | 2,058 ± 0,023 | 2,107 ± 0,006 |
| ×1 | Fabric | 0,934 ± 0,091 | 2,047 ± 0,044 | 2,117 ± 0,014 |
| ×10 | simulador, sem T | 0,090 ± 0,001 | 0,120 ± 0,000 | 0,127 ± 0,001 |
| ×10 | simulador, T = 2 s | 0,178 ± 0,002 | 0,333 ± 0,004 | 0,403 ± 0,008 |
| ×10 | Fabric | 0,194 ± 0,003 | 0,357 ± 0,008 | 0,442 ± 0,014 |

Leitura mecânica: sem T o simulador ficava a ~0,12 s a ×10 e dava p95 < 0,5 s a ×1; com T reproduz a forma do Fabric (p95 ≈ T a baixa carga, p95 ≈ 0,35 s a ×10). **A proximidade vem sobretudo de L e T** (ambos os sistemas são dominados pelo fechamento do lote), não valida o consenso nem o custo do endosso: r = 3 no Fabric e um único ponto de operação por nível de demanda. Não há veredito de "o simulador reproduz o Fabric". As baterias do E1, E2, validação e demais **não foram refeitas com T**: seus resultados valem para o simulador **sem T** e isso fica declarado.

## 4. O que a emenda NÃO faz

- Não refaz E1/E2/validação/sensibilidade/cv2 com T. Rodar o E1 com T (L = 100 e T = 2 s da entrada) é decisão separada.
- Não varia T (só T = 2 s) nem L além do configtx; não adiciona Tendermint/HotStuff/Casper/Parlia à comparação com o Fabric.

### Arquivos

| Arquivo | SHA-256 |
|---|---|
| `src/main/java/jabs/demand/DemandSource.java` | `6b9cfc7416ad66e4dcde667ffa8bd8a19a95963c622266b4cba30e5eac4f485f` |
| `src/main/java/jabs/demand/DemandFlags.java` | `b508b5b3d3a7f0be4a72a0e855a95dbb42775d5925f2be257427064ec126d57f` |
| `src/main/java/jabs/example/MVPComparison.java` | `2e3c47104e8f4c6da2f13d3a5575a92a52c50619db82c3c1183c1ed8ce9f2ec8` |
| `src/test/java/jabs/demand/DemandSourceCloseTimeTest.java` | `109fa858693a2cafdc64a0cbb6141ecad1e9115851462d3ea00f69420a79f2f8` |
| `src/test/java/jabs/example/MVPComparisonCloseTimeTest.java` | `a79b52cdeab0e58bc771c70940dea90c58b0c88cb8e87d69972b9a1d332829a9` |
| `experimentos/e1e2/grade.py` | `ccb489a492548643b662ba492d3fca32729914a39ca515f7ae24fb854fc012a3` |
| `experimentos/e1e2/test_emenda5.py` | `da9b6c2ccc9388cb6003b9fce7fba519837097f305aee63b8918421eb4ea2973` |
| `experimentos/fabric/parecer_fabric.py` | `709deef3703832bd70f061bb2baa3e14d5fb2d7cca192cd54fdc60776d13838a` |
