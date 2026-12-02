# Sizing Byzantine Consensus for Blockchain-Based REDD+ Registries: Governance, Demand, and Feasibility Frontiers

**Título em português:** *Dimensionamento do Consenso Bizantino em Registros REDD+ Baseados em Blockchain: Governança, Demanda e Fronteiras de Viabilidade.*

Este repositório é o **artefato de reprodução** do artigo: simulador (extensão do [JABS](https://github.com/hyajam/jabs)), protocolo experimental
pré-registrado, dados, scripts de análise e de figuras. O estudo mede, por simulação com tráfego em nível de pacote e validadores bizantinos,
até que número de validadores *n* e a que demanda cada protocolo de consenso (PBFT, Tendermint, HotStuff, Casper FFG, Parlia) cumpre critérios
descritivos de viabilidade (CV1a: capacidade ≥ pico; CV2: latência de transação p95 ≤ L_max; CV3: utilização ≤ U_max).

> Os limiares são **descritivos**, não normativos. Nenhum arquivo deste repositório contém veredito científico: os pareceres são *mecânicos*
> (tabelas, contagens, tamanhos de efeito); a interpretação é dos autores.

## Mapa do repositório

| Caminho | Conteúdo |
|---|---|
| `src/main/java/jabs/` | simulador (JABS 0.2.x) com as extensões do estudo: geração de demanda (`jabs/demand`), PBFT/HotStuff/Tendermint/Casper/Parlia, ataque por equivocação, medição de tráfego e autoentrega, fechamento de lote por tempo |
| `src/test/java/` | testes (≈ 940, JUnit 5) |
| `experimentos/e1e2/` | pacote experimental: `grade.py` (células), `executar.py`, `coletar.py`, `checar-integridade.py`, análises, pareceres, gráficos |
| `experimentos/e1e2/PREREGISTRO*.md` (+ `.sha256`) | pré-registro e emendas 1 a 8, congelados por hash |
| `experimentos/e1e2/resultados/` | consolidados, pareceres mecânicos, análises e figuras (`graficos/`); `dataset/` = **dado por réplica** de cada bateria |
| `experimentos/e1e2/resultados/revisao/` | evidências da revisão técnica (quórum, contabilidade de mensagens, janelas, estatística, pareamento, fronteiras conjuntas, comparação de métodos) |
| `experimentos/fabric/` | ponte de carga para o Hyperledger Fabric (gerador Poisson/MMPP-2, medição de L_tx) |
| `chaincode/`, `api-gateway/`, `rede-fabric/` | aplicação REDD+ (chaincode, API, rede Fabric) usada na ponte |
| `docs/`, `especificacoes/`, `.experimento/` | ADRs, plano de execução, entrada de decisões do estudo |
| `.ia/rodadas/` | registro dos ciclos construtor–crítico–humano (ver "Uso de IA") |

## Requisitos

Java 21, Maven ≥ 3.9, Python ≥ 3.14, Git LFS.
Python: `pip install -r experimentos/e1e2/requirements-analise.txt -r experimentos/e1e2/requirements-graficos.txt` (versões fixadas).

```powershell
git lfs install
git clone https://github.com/frfreire/redd-framework
cd redd-framework
git lfs pull                      # baixa os CSV (dados por réplica, consolidados, resultados)
mvn -q test                       # ≈ 940 testes
```

## 1. Reproduzir as análises, tabelas e figuras SEM rodar simulações

O dado por réplica de cada bateria está em `experimentos/e1e2/resultados/dataset/<bateria>.csv` (Git LFS), com as métricas já calculadas após o
corte do transiente (emenda 2). Verifique a integridade e rode:

```powershell
python experimentos/e1e2/verificar_dados.py                              # confere o SHA-256 dos dados baixados
python experimentos/e1e2/reproduzir_analises.py --saida saida-analises   # todas as análises e tabelas (a partir do dataset)
python experimentos/e1e2/graficos/gerar_todos.py --saida saida-figuras   # as 11 figuras (PNG + SVG)
python experimentos/e1e2/metodo_viabilidade.py --dados experimentos/e1e2/resultados/dataset/e1t.csv experimentos/e1e2/resultados/dataset/cv2t.csv `
    --lmax 5 10 --umax 0.5 0.9 --alvo-n 128 --alvo-demanda 10 --saida fronteiras.md
```

`metodo_viabilidade.py` é o **método integrado**: recebe os dados e os limiares e devolve as fronteiras dos três critérios (juntas e separadas, com IC bootstrap
da mediana), o fator limitante e os mecanismos candidatos para um alvo (n*, demanda*).

## 2. Reproduzir as simulações (dados brutos)

Os dados **brutos** (`resultados-e1e2/`, vários GB) não são versionados: as simulações são **determinísticas** (sementes fixas em `grade.py`,
`-XX:hashCode=3`), então regeneram-se com os comandos abaixo (ou peça o arquivo compactado aos autores / Zenodo, ver `experimentos/e1e2/DADOS.md`).

```powershell
mvn -q -DskipTests package
python experimentos/e1e2/grade.py contagem                                  # células por bateria
python experimentos/e1e2/executar.py e1 --params experimentos/e1e2/parametros-calibrados.yaml --raiz resultados-e1e2/e1 --timeout-s 21600 --paralelo 8
python experimentos/e1e2/coletar.py e1 --raiz resultados-e1e2/e1 --saida resultados-e1e2/e1/consolidado.csv
python experimentos/e1e2/checar-integridade.py e1 --raiz resultados-e1e2/e1
python experimentos/e1e2/exportar_dataset.py --raiz resultados-e1e2 --saida experimentos/e1e2/resultados/dataset
```

| Bateria | Células × réplicas | Parâmetros |
|---|---|---|
| `e1` (E1) | 240 × 29 | `parametros-calibrados.yaml` |
| `e1t` (E1 com T = 2 s) | 240 × 29 | idem |
| `e2` (equivocação) | 30 × 29 | idem |
| `validacao` (n = 256, 400, 800) | 18 × 10 | `parametros-validacao-emenda3.yaml` |
| `cv2`, `cv2t` | 42 × 10, 18 × 10 | idem |
| `sensibilidade` | 26 × 29 | `parametros-sensibilidade-emenda4.yaml` |
| `reforco` (Casper e Parlia) | 96 × 500 | `parametros-reforco-emenda4.yaml` |
| `fabric_cmp` | 4 × 29 | `parametros-validacao-emenda3.yaml` |
| `requorum` (quórum corrigido, emenda 8) | 68 | `parametros-requorum-emenda8.yaml` |

Contagem efetiva em disco: `python experimentos/e1e2/contagens.py --raiz resultados-e1e2 --saida CONTAGENS.md`.
Janela de medição, critérios de saturação e travamento, estatística e fronteiras: ver `experimentos/e1e2/resultados/revisao/`.

## 3. Pré-registro e emendas

`PREREGISTRO.md` (SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`) nunca foi alterado; mudanças são **emendas datadas em arquivo novo**, cada
uma com hash. `python experimentos/e1e2/hash-preregistro-e1e2.py conferir` confere o original.

## 4. Fabric

`experimentos/fabric/carga_fabric.py` gera demanda Poisson/MMPP-2 em malha aberta contra o `api-gateway` e mede L_tx e taxa confirmada (rede Fabric: `rede-fabric/`,
`docker compose --profile app up -d --build api-gateway`). **Mede só L_tx/ConfRate de uma rede fixa**; o consenso do Fabric (etcdraft) não é nenhum dos simulados.

## 5. Limitações declaradas

Sementes compartilhadas entre células de mesmo *n* (ver análise pareada); L_tx p95 censurado à direita sob saturação; líder fixo gera *deadlock* sob ataque (artefato do modelo); r = 29
insuficiente para a precisão relativa de 5% em células com cauda pesada (semiamplitude efetiva em `revisao/ESTATISTICA.md`); Casper e Parlia saturam cedo. Todas as demais constam nas emendas.

## 6. Uso de ferramentas de inteligência artificial

Veja `experimentos/e1e2/USO-DE-IA.md` (descrição do que foi feito com assistente de código, o que foi decidido por humanos e a sugestão de declaração para o manuscrito).

## Citação e créditos

Cite este artefato conforme `CITATION.cff` **e** o simulador original: Yajam, Ebadi, Akhaee, *JABS: A Blockchain Simulator for Researching Consensus Algorithms*, IEEE TNSE, 2023,
doi:10.1109/TNSE.2023.3282916 (código: <https://github.com/hyajam/jabs>, MIT). Os créditos e a licença do JABS são preservados (`LICENSE`).
