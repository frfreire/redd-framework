#!/usr/bin/env python3
"""Exporta o dataset por REPLICACAO (metricas apos o corte do transiente) de cada bateria para CSV versionavel, para que qualquer pesquisador
reproduza as analises e os graficos SEM os dados brutos (que ficam em Git LFS / Zenodo; ver README).

  exportar_dataset.py --raiz resultados-e1e2 --saida experimentos/e1e2/resultados/dataset [--so e1,e1t]

Colunas: bateria, celula, protocolo, n, mult, regime, W, phi, rep, Tb, Cb, ConfRate (corrigido), ConfRate_registro, ConfRate_ultimo_bloco, t_fim,
Ltx_p95, ThetaStatus, Theta, U_run_max, U_block_max. Replicacoes travadas ficam fora (contadas em CONTAGENS.md).
"""
import argparse
import csv
import sys
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analisar  # noqa: E402

BATERIAS = ["e1", "e1t", "e2", "validacao", "cv2", "cv2t", "sensibilidade", "reforco", "requorum"]
COLUNAS = ["bateria", "celula", "protocolo", "n", "mult", "regime", "W", "phi", "rep", "Tb", "Cb", "ConfRate", "ConfRate_registro", "ConfRate_ultimo_bloco",
           "t_fim", "Ltx_p95", "ThetaStatus", "Theta", "U_run_max", "U_block_max"]


def exportar(raiz, bateria, saida, params, corte):
    d = Path(raiz) / bateria
    if not d.exists():
        print("  [pulado] %s: sem %s" % (bateria, d))
        return None
    linhas, aus = analisar.dataset(str(d), bateria, params, corte)
    destino = Path(saida) / (bateria + ".csv")
    destino.parent.mkdir(parents=True, exist_ok=True)
    with open(destino, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(COLUNAS)
        for l in linhas:
            w.writerow([bateria] + [("" if l.get(c) is None else (repr(l[c]) if isinstance(l.get(c), float) else l.get(c))) for c in COLUNAS[1:]])
    print("  ok %s: %d replicas (%d celulas ausentes) -> %s" % (bateria, len(linhas), len(aus), destino))
    return destino


def exportar_auxiliares(raiz, saida):
    """Tabelas pequenas que os graficos usam alem do dataset: travadas do E2 e L_tx do simulador (fabric_cmp) e do Fabric, por replicacao."""
    raiz, saida = Path(raiz), Path(saida)
    saida.mkdir(parents=True, exist_ok=True)
    e2 = raiz / "e2"
    if e2.exists():
        with open(saida / "e2_travadas.csv", "w", encoding="utf-8", newline="") as f:
            w = csv.writer(f)
            w.writerow(["protocolo", "phi", "regime", "travadas", "replicacoes"])
            for d in sorted(e2.glob("e2-*")):
                if (d / ".ok").exists():
                    p = d.name.split("-")  # e2-<proto>-n16-phi<phi>-<regime>
                    w.writerow(["-".join(p[1:-3]), p[-2][3:], p[-1], len(list(d.glob("*-travado.flag"))), len(list(d.glob("*-demanda.csv")))])
    linhas = []
    for fonte, base, padrao in (("simulador", raiz / "fabric_cmp", "fabcmp-*"), ("fabric", raiz / "fabric", None)):
        if not base.exists():
            continue
        if padrao:
            for d in sorted(base.glob(padrao)):
                var, m = d.name.split("-")[1], int(d.name.rsplit("-d", 1)[1])
                for i, tt in enumerate(sorted(d.glob("*-tt.csv"))):
                    r = next(csv.DictReader(tt.read_text(encoding="utf-8").splitlines(), delimiter=";"))
                    linhas.append((fonte + "_" + var, m, i, r["Tt_p50_s"], r["Tt_p95_s"], r["Tt_p99_s"]))
        else:
            for tt in sorted(base.glob("poisson-d*-r*-tt.csv")):
                m, i = int(tt.name.split("-d")[1].split("-")[0]), int(tt.name.split("-r")[1].split("-")[0])
                r = next(csv.DictReader(tt.read_text(encoding="utf-8").splitlines(), delimiter=";"))
                linhas.append((fonte, m, i, r["Tt_p50_s"], r["Tt_p95_s"], r["Tt_p99_s"]))
    if linhas:
        with open(saida / "fabric_ltx.csv", "w", encoding="utf-8", newline="") as f:
            w = csv.writer(f)
            w.writerow(["fonte", "mult", "rep", "Tt_p50_s", "Tt_p95_s", "Tt_p99_s"])
            w.writerows(linhas)
    print("  ok auxiliares: e2_travadas.csv, fabric_ltx.csv")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--saida", required=True)
    ap.add_argument("--so", default="")
    a = ap.parse_args(argv)
    with open(AQUI / "parametros-calibrados.yaml", encoding="utf-8") as f:
        params = yaml.safe_load(f)
    with open(AQUI / "parametros-analise-emenda2.yaml", encoding="utf-8") as f:
        corte = yaml.safe_load(f)["corte_transiente_analise_s"]
    quero = [x for x in a.so.split(",") if x] or BATERIAS
    for b in quero:
        exportar(a.raiz, b, a.saida, params, corte)
    exportar_auxiliares(a.raiz, a.saida)
    return 0


if __name__ == "__main__":
    sys.exit(main())
