# PRÉ-REGISTRO: E1 (escala e carga) e E2 (ataque) — REDD+/JABS

**ESTADO: rascunho; o hash NÃO foi gravado.** Gerado por `experimentos/e1e2/gerar-preregistro.py` a partir de arquivos já commitados.
O hash só vale depois do pino. Mudança depois de gravado = emenda datada em arquivo novo; este arquivo é único.

COMMIT_PINADO = a9be90c886c09c892b3309084c9ec6605b30de00
SRC_TREE = 65a9e6cc9478f6d3f7053572fe9d0647815269b2

## 0. Divulgação: o que já foi visto antes de fixar a regra (este pré-registro NÃO é cego)

1. **Piloto de 23/11/2026** (fora do plano de bateria; saídas em `experimentos/e1e2/piloto/`): custo, escada de saturação do PBFT n=128, matriz de 40 células (5 protocolos × n × enlace) em 100·λ_B, e 10 réplicas por célula para Welch e r. Os números do piloto **calibram parâmetros e não entram em nenhuma conclusão**.
2. **O que o piloto mostrou e que orienta a expectativa (não o critério):** (a) Θ̂(PBFT, n=128, W institucional) = 184.44 tx/s; (b) o Parlia finaliza poucos blocos em n alto (n=128: 25 blocos em 3000 s) e o Casper fica em ~5–7 tx/s em todo n; (c) o enlace restrito de 10 Mbps finaliza blocos em todos os protocolos.
3. **Custo do hash de identidade:** `-XX:hashCode=2` tornava n ≥ 64 inviável (68 s contra 1,3 s em n=64); por decisão do humano de 23/11/2026 as baterias usam `-XX:hashCode=3` (determinístico por execução; =2 só na não regressão entre commits). **Limite declarado:** a igualdade com `=2` foi verificada COM demanda; sem demanda, Casper e Parlia diferem; `BlockHashCode` não é reproduzível entre configurações.

## 1. Métricas e definições operacionais (item 1)

Por corrida (após o corte do transiente): **Tb** (tempo de finalização por bloco, s), **Cb** (tráfego por bloco finalizado, MB; consenso e total), **Tt** (latência de confirmação da transação = finalização − chegada à fila, inclui a espera na fila), **ConfRate** (tx distintas finalizadas na janela / duração), **Θ** (= ConfRate somente em corrida SATURADA, senão -1), **U** de enlace (corrida e por bloco) e **C_nó** (bytes enviados por nó atribuíveis ao bloco; Casper e Parlia: bloco + votos que justificam). `-1` = não medido e nunca é zero. **Descritivos, sem veredito:** L_max ∈ [2, 5, 10] s, U_max ∈ [0.5, 0.7, 0.9], MAPE ≤ 0.1 (ADR-0015 Q19-A).

## 2. Limiares de requisito (item 2)

Nenhum limiar é normativo: L_max, U_max e MAPE são **descritivos** (a grade acima). O critério de saturação é a inclinação de Q(t) na segunda metade da janela por *batch means* (8 lotes), com `sat_t = 10` calibrado no piloto (0 falsos SATURATED em 130 execuções estáveis; poder 100% em 221 saturadas, amostra só de BFT).

## 3. Regras de decisão (item 3)

Os pareceres são **mecânicos e rotulados**: nenhuma regra automática produz veredito científico. Seleção de protocolo, interpretação e conclusões são do humano. A análise reporta efeitos (ω²), comparações com Holm e coberturas; **nada é declarado 'melhor'**.

## 4. Critério de comparação (item 4)

ICs sobrepostos ⇒ nenhuma afirmação de diferença. Comparações par a par: Games-Howell com ajuste de Holm. ANOVA fatorial (até 2ª ordem) sobre Box-Cox com F de HC3; ART como robustez; ω² como tamanho do efeito. Metamodelo log-log ajustado em n ≤ 128 e **validado fora da faixa** em n ∈ [256, 400, 800] (cobertura do IP 95% e MAPE), sem refitar com esses pontos.

## 5. Matriz de fatores e níveis (item 5)

| Bateria | Células | Fatores |
|---|---|---|
| Piloto | 20 | protocolo × n ∈ [4, 16, 64, 128] (Poisson, W institucional) |
| **E1** | **240** | protocolo ['pbft', 'tendermint', 'hotstuff', 'posa_parlia', 'pos_casper'] × n [4, 16, 64, 128] × demanda ×[1, 10, 100] λ_B × regime ['poisson', 'mmpp2'] × enlace ['institucional', 'restrito'] |
| **E2** | **30** | protocolo × φ [0, 0.1, 0.3] × regime ['poisson', 'mmpp2'] (n=16, demanda ×10, W institucional) |

**λ_B = 4.611111 tx/s** (regra: 100·λ_B = 2,5 × Θ̂(PBFT, n=128, W institucional); **resultado condicional à calibração**). Níveis: λ_B, 10λ_B, 100λ_B. MMPP-2 de mesma média (η = 0.5, W_janela/P = 0.05, P = 20 s). Lote L = 100 tx, s_tx = 512 B (iguais nos 5 protocolos). Banda de nó: 100 Mbps (institucional) e 10 Mbps (restrito). Hash dos YAML: ver a tabela de artefatos (§9).

Sementes-base (runSeed = base + n·1000 + trial; pareadas entre células de mesmo n por desenho): {'piloto': 4000000, 'e1': 5000000, 'e2': 6000000, 'validacao': 7000000}.

## 6. Número de réplicas r (item 6)

**r = 29** por célula (máximo entre protocolos e métricas críticas — latência, Cb, ConfRate — com precisão relativa de 5%; alerta se > 30: não). Duração por protocolo: {'pbft': 150, 'tendermint': 150, 'hotstuff': 150, 'pos_casper': 3000, 'posa_parlia': 1200} s; ≥ 5 períodos de P.

## 7. Corte do transiente (item 7)

Welch **por protocolo** (desvio declarado do plano: as escalas de tempo diferem em ordens de grandeza), em segundos simulados: {'pbft': 5, 'tendermint': 4, 'hotstuff': 7, 'pos_casper': 435, 'posa_parlia': 240}. **Parlia:** Welch não é confiável (poucos blocos por réplica); mantido 240 s (20% da duração) como provisório declarado.

## 8. Ataque bizantino e escolhas estatísticas (item 8)

**EQUIVOCATION** (único ataque do estudo), f = arredonda-meio-para-cima(φ × universo do sorteio): PBFT, HotStuff, Tendermint e Casper sorteiam entre n; **Parlia entre os mineradores** (n=16 ⇒ 5 validadores: φ=0,10 ⇒ f=1 (φ efetivo 0,2); φ=0,30 ⇒ f=2 (φ efetivo 0,4, **além da faixa BFT**, rotulado com `--allow-beyond-bft-threshold`)). O líder PODE ser bizantino. **PBFT sem troca de visão:** primário bizantino trava o trial; **'0 blocos' é resultado (deadlock), contado em `-deadlock.csv`**, fora de Tb/Cb/Tt. Declarado: a equivocação praticamente não tem efeito mensurável em Casper e Parlia (o algoritmo neutraliza o voto duplo por contagem de votante); o Tt sob ataque é censurado à direita.

## 9. Instrumento, limitações declaradas e tabela de artefatos

- **Comando por célula:** `grade.py comando` (JVM `-XX:+UnlockExperimentalVMOptions -XX:hashCode=3`). Ambiente: Windows 11, Java 21.0.8 (HotSpot), Maven 3.9.11; análise: numpy 2.5.5, scipy 1.18.1, statsmodels 0.15.0.
- **Limitações (declaradas, não corrigidas):** (1) Casper e Parlia saturam já em 10·λ_B (capacidade ~6,7 e ≤ 33 tx/s contra 46 e 461 tx/s oferecidos); (2) Θ do Casper pode sair NOT_MEASURED (finaliza em rajadas por checkpoint); (3) tx de bloco abandonado não volta à fila (`TakenNotConfirmed` declara; Casper de 3% a ~10% do Taken); (4) a fila é global e não há tráfego de difusão de transações nem fechamento por tempo T; (5) o limiar `sat_t` não é portável entre protocolos e cargas; (6) o C_nó do Casper não é comparável com o do PBFT/HotStuff e os votos de Casper/Parlia entram no C_nó mas não no C_B; (7) o ADR-0008 e o ADR-0014 seguem Propostos e não travam o experimento; (8) a duração por protocolo e o período P = 20 s **não derivam de Welch** (só o fim do transiente e r); os timeouts de HotStuff e Tendermint são 2 × Tb medido por (protocolo, n, enlace) no piloto — operacionalização declarada de 'RTT medido'; (9) o humano decidiu manter Casper e Parlia no E1 como estão e declarar a limitação nos resultados; (10) o encadeamento do `analisar.py` com o consolidado das baterias é escrito depois e não altera as regras acima (a biblioteca estatística já está nos artefatos).
- **Não feito por mim:** nenhum veredito científico; nenhuma aprovação em nome do humano.

### Artefatos (SHA-256)

| Arquivo | SHA-256 |
|---|---|
| `.experimento/entrada-decisoes-2026-11-22.yaml` | `053658d57be9fbfb3d0a11a288dd07ce0e26018a80faa87699ce5099d7ce3e79` |
| `.experimento/piloto.yaml` | `cb1e0d9bef60e875701d85b1bdc3ab980e5e2d8b191918a2dc5c3b23dbd44499` |
| `.experimento/bateria1.yaml` | `f75358767faa2c83443b6db9d3a307863b59abf70633d6c053e6eb3723c1129d` |
| `.experimento/bateria2.yaml` | `c9403a1ed78f6bd7a35e293f6eaa9308ebe36d98d1296056ace69246c238abfe` |
| `experimentos/e1e2/parametros-calibrados.yaml` | `873b56b7d830de39b5258f84b3598ea423096fdfd965690b1280b0ce88043ef0` |
| `experimentos/e1e2/grade.py` | `aeabc97ca45b77bdb48016f45ceb559802765a1b06f50a104b763121cf57c314` |
| `experimentos/e1e2/executar.py` | `8ac31e238ee929652b69cc7bf6047ce025460ce70f6d8ce685298aa8bfbfa0db` |
| `experimentos/e1e2/coletar.py` | `812eaba9f28b329f2fd8126a8bf7ccc19173a5e6ee60428897f3952977b10731` |
| `experimentos/e1e2/checar-integridade.py` | `bc7d9bcb597b8e389a77552d09c73fbdaaaa0290a8b17d75348b8cfd4f63b805` |
| `experimentos/e1e2/analise_lib.py` | `e6d4e5f77f2d9d993d0acc9682c3f9fa1639f903ce32fd25ca9d73a320418209` |
| `experimentos/e1e2/analisar.py` | `ae3ba1cc09fd692c0a39ee4c87269a40a5f5d94bdc7d6cb76157aa8df96afd95` |
| `experimentos/e1e2/requirements-analise.txt` | `382121bdede1dfbf8af0bc5793642b5d0fdb4b06c4023b86fd686082ea72e6c8` |
| `pom.xml` | `ddd7d8a9781fd2536daeb82b2b0c461e2a01389dd791ef8215987feddd725e2c` |
| `src/main/java/jabs/demand/DemandSource.java` | `17b4c510a0637c6b95437fb967bc24457fb252c8955f696cf40dec602f089553` |
| `src/main/java/jabs/demand/DemandRecorder.java` | `cd747b711bfee5b3b004fedf057d0706d1d710dbecfa0bb10e970a41cd21d8e9` |
| `src/main/java/jabs/demand/DemandFlags.java` | `7f059b707f14632fdd4fadcfed4f044ba9be16fef2d6db58118a525774f8baa7` |
| `src/main/java/jabs/example/MVPComparison.java` | `1d35597b0db62712512e42a53b05b636aadb2acf079a95037ef9260e7400b74e` |
| `src/main/java/jabs/log/GarantiaHashCode.java` | `8892ef68c695e3c450310ed62f325318496cda55e548348a645ff6984e2723d6` |

