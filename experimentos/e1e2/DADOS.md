# Dados do estudo: o que existe, onde está e como recuperar (item 6.3)

| Nível | Onde | Como obter | Conteúdo |
|---|---|---|---|
| **Dataset por réplica** (suficiente para todas as análises, tabelas e figuras) | `experimentos/e1e2/resultados/dataset/*.csv` (+ `e2_travadas.csv`, `fabric_ltx.csv`) | **Git LFS** (`git lfs install && git lfs pull`) | uma linha por réplica após o corte do transiente: Tb, Cb, ConfRate (corrigido e do registro), L_tx p95, Θ, ThetaStatus, U_run_max, U_block_max |
| **Consolidados por bateria** | `experimentos/e1e2/resultados/<bateria>/consolidado.csv` | Git LFS | uma linha por réplica com todas as colunas de corrida/demanda/travamento |
| **Pareceres e análises** | `experimentos/e1e2/resultados/**/*.md|json` | git (texto) | tabelas mecânicas, ANOVA/ART, fronteiras, evidências da revisão |
| **Figuras** | `experimentos/e1e2/resultados/graficos/` | Git LFS (SVG/PNG) | 11 figuras |
| **Dados BRUTOS** (CSV por bloco, por nó, por corrida; saídas do simulador) | `resultados-e1e2/<bateria>/<célula>/` (≈ vários GB; **não versionados**) | **regenerar** (determinístico) ou arquivo compactado (ver abaixo) | `*-t<k>.csv` (por bloco), `-corrida.csv`, `-demanda.csv`, `-nos.csv`, `-tt.csv`, `-travado.flag`, manifesto de execução |

## Integridade

```powershell
git lfs pull
python experimentos/e1e2/verificar_dados.py      # confere dados.sha256 (avisa se algum arquivo ainda é ponteiro LFS)
```

Se `verificar_dados.py` acusar `PONTEIRO`, o arquivo é um ponteiro Git LFS: rode `git lfs pull` (requer acesso ao endpoint LFS do GitHub; a cota gratuita limita a banda mensal: em caso de erro de cota, use o arquivo do Zenodo).

## Dados brutos

As simulações são **determinísticas** (sementes fixas em `grade.py`, `-XX:hashCode=3`), então os brutos são regeneráveis com `executar.py` (comandos no `README.md`, §2; E1 completo leva da ordem de 10 h em 8 JVMs paralelas).
Para quem precisa dos brutos sem simular, os autores devem publicar `resultados-e1e2.tar.zst` com um `SHA256SUMS` em repositório de dados com DOI (**pendente: Zenodo/OSF; link a inserir aqui e no manuscrito**).
Os dados brutos **não** são necessários para reproduzir nenhuma tabela ou figura do artigo (só o dataset por réplica).

## Contagem efetiva

`python experimentos/e1e2/contagens.py --raiz resultados-e1e2 --saida CONTAGENS.md` (precisa dos brutos). A contagem registrada está em `resultados/revisao/CONTAGENS.md`.
