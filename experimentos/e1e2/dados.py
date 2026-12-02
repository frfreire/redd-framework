"""Carregamento unico de dados das analises: dataset por REPLICACAO a partir de (a) CSV versionado (`resultados/dataset/<bateria>.csv`, Git LFS) ou
(b) dos dados brutos (`resultados-e1e2/<bateria>/`, via `analisar.dataset`). Assim as analises e os graficos rodam SEM os dados brutos.

  linhas = dados.carregar("e1t", origem="experimentos/e1e2/resultados/dataset")   # CSV
  linhas = dados.carregar("e1t", origem="resultados-e1e2")                          # bruto
"""
import csv
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
DATASET = AQUI / "resultados" / "dataset"
NUM = ("n", "mult", "phi", "Tb", "Cb", "ConfRate", "ConfRate_registro", "ConfRate_ultimo_bloco", "t_fim", "Ltx_p95", "Theta", "U_run_max", "U_block_max")


def _csv(caminho):
    with open(caminho, encoding="utf-8", newline="") as f:
        out = list(csv.DictReader(f))
    for l in out:
        for k in NUM:
            if k in l:
                l[k] = None if l[k] in ("", "NA", "None") else float(l[k])
        l["n"], l["mult"] = int(l["n"]), int(l["mult"])
    return out


def carregar(bateria, origem=None):
    """Linhas (dict) da bateria. `origem`: diretorio com `<bateria>.csv` OU raiz dos dados brutos com `<bateria>/`; None = dataset versionado."""
    o = Path(origem) if origem else DATASET
    if (o / (bateria + ".csv")).exists():
        return _csv(o / (bateria + ".csv"))
    if (o / bateria).exists():
        import analisar
        with open(AQUI / "parametros-calibrados.yaml", encoding="utf-8") as f:
            params = yaml.safe_load(f)
        with open(AQUI / "parametros-analise-emenda2.yaml", encoding="utf-8") as f:
            corte = yaml.safe_load(f)["corte_transiente_analise_s"]
        linhas, _ = analisar.dataset(str(o / bateria), bateria, params, corte)
        return linhas
    if o != DATASET and (DATASET / (bateria + ".csv")).exists():
        return _csv(DATASET / (bateria + ".csv"))
    return []
