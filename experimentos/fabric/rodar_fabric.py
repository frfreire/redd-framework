#!/usr/bin/env python3
"""Bateria Fabric (emenda 4): para cada regime e nivel de demanda (multiplo de lambda_B do parametros-calibrados.yaml), r replicacoes da
carga de carga_fabric.py contra o api-gateway; um aquecimento descartado antes. Resume em <saida>/resumo.csv (sem veredito).

  rodar_fabric.py --url http://localhost:8082 --saida resultados-e1e2/fabric --r 3 --duracao 120 --t0 30
"""
import argparse
import csv
import sys
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import carga_fabric as cf  # noqa: E402

SEMENTE_BASE = 11_000_000   # faixa propria (emenda 4)
NIVEIS = (1, 10)            # 100 x lambda_B (461 tx/s) satura o gateway unico: fora desta bateria (declarado)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--url", required=True)
    ap.add_argument("--saida", required=True)
    ap.add_argument("--r", type=int, default=3)
    ap.add_argument("--duracao", type=float, default=120.0)
    ap.add_argument("--t0", type=float, default=30.0)
    ap.add_argument("--workers", type=int, default=128)
    a = ap.parse_args(argv)
    params = yaml.safe_load(open(AQUI.parent / "e1e2" / "parametros-calibrados.yaml", encoding="utf-8"))
    lam = params["lambda_B_tps"]
    cf.executar(a.url, 2.0, "poisson", 30.0, 0.0, SEMENTE_BASE - 1, str(Path(a.saida) / "aquecimento"), a.workers, 60.0)  # descartado
    linhas = []
    for regime in ("poisson", "mmpp2"):
        for mult in NIVEIS:
            for rep in range(a.r):
                seed = SEMENTE_BASE + mult * 100 + rep
                r = cf.executar(a.url, mult * lam, regime, a.duracao, a.t0, seed, "%s/%s-d%d-r%d" % (a.saida, regime, mult, rep), a.workers, 60.0)
                linhas.append({"regime": regime, "mult": mult, "rep": rep, "seed": seed, "taxa_tps": mult * lam, **r})
                print(linhas[-1], flush=True)
    with open(str(Path(a.saida) / "resumo.csv"), "w", newline="", encoding="utf-8") as fh:
        w = csv.DictWriter(fh, fieldnames=list(linhas[0]), delimiter=";")
        w.writeheader()
        w.writerows(linhas)
    return 0


if __name__ == "__main__":
    sys.exit(main())
