#!/usr/bin/env python3
"""Piloto (plano-execucao-e1e2.md, passo 4): roda celulas isoladas e a escada de saturacao, e grava o resultado em JSON.

  piloto.py escada --proto pbft --n 128 --W institucional --taxas 400,800,1600,3200 --params P.yaml --saida DIR
  piloto.py celula --proto hotstuff --n 64 --W institucional --taxa 50 --params P.yaml --saida DIR

A escada roda uma corrida por taxa (tx/s, nivel unico: mult=taxa com lambda_B=1) e le o -demanda.csv de cada uma
(ConfRate, Theta, ThetaStatus, Q_end). Nenhum valor de pesquisa e embutido: tudo vem do --params (provisorio no piloto).
"""
import argparse
import csv
import json
import subprocess
import sys
import time
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import grade  # noqa: E402


def _celula(proto, n, w, taxa, regime="poisson"):
    return {"id": "piloto-%s-n%d-%s-%g" % (proto, n, w, taxa), "bateria": "piloto", "protocolo": proto, "n": n,
            "mult": taxa, "regime": regime, "W": w, "phi": 0.0}


def _ler(caminho, delim=","):
    linhas = [l for l in Path(caminho).read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    return list(csv.DictReader(linhas, delimiter=delim))


def rodar(proto, n, w, taxa, params, saida, timeout_s, regime="poisson"):
    """Roda UMA celula do piloto (taxa = tx/s absoluta) e devolve um dict com tempo de parede, Tb/Cb/Tt e o -demanda.csv."""
    cel = _celula(proto, n, w, taxa, regime)
    entrada = grade.carregar_entrada()
    p = dict(params, lambda_B_tps=1.0)  # mult = taxa absoluta
    d = Path(saida) / cel["id"]
    d.mkdir(parents=True, exist_ok=True)
    argv = grade.comando(cel, p, entrada, d)
    t0 = time.time()
    try:
        r = subprocess.run(argv, cwd=grade.RAIZ, capture_output=True, text=True, timeout=timeout_s)
        rc = r.returncode
    except subprocess.TimeoutExpired:
        return {"id": cel["id"], "estado": "TIMEOUT", "segundos": round(time.time() - t0, 1)}
    out = {"id": cel["id"], "proto": proto, "n": n, "W": w, "taxa": taxa, "regime": regime, "rc": rc,
           "segundos": round(time.time() - t0, 1)}
    res = d / "mvp-results.csv"
    if res.exists():
        for l in res.read_text(encoding="utf-8").splitlines():
            if l.startswith(grade.PROTOCOLO_MVP[proto] + ";"):
                v = l.split(";")
                out.update({"Tb": float(v[3]), "Cb": float(v[5]), "Tt": float(v[7])})
    dem = sorted(d.glob("*-demanda.csv"))
    if dem:
        out["demanda"] = _ler(dem[0])[0]
    return out


def escada(proto, n, w, taxas, params, saida, timeout_s):
    """Uma corrida por taxa; para no 1o degrau saturado com platô de ConfRate (|dConfRate| < 5%) no degrau seguinte."""
    linhas = []
    for taxa in taxas:
        r = rodar(proto, n, w, taxa, params, saida, timeout_s)
        linhas.append(r)
        d = r.get("demanda", {})
        print("%s n=%d W=%s taxa=%g: %s ConfRate=%s Theta=%s Q_end=%s (%.1fs)" % (
            proto, n, w, taxa, d.get("ThetaStatus"), d.get("ConfRate_tx_per_s"), d.get("Theta_tx_per_s"), d.get("Q_end"),
            r["segundos"]), flush=True)
    return linhas


def matriz(params, saida, taxa, paralelo, timeout_s, ns=(4, 16, 64, 128), ws=("institucional", "restrito"),
           protos=tuple(sorted(grade.PROTOCOLO_MVP))):
    """5 protocolos x n x W numa taxa unica: custo, Tb/Cb/Tt e se finaliza blocos. Duracao por protocolo em
    params['duracao_por_protocolo'] (senao params['duracao_s'])."""
    from concurrent.futures import ThreadPoolExecutor
    itens = [(p, n, w) for p in protos for n in ns for w in ws]

    def um(item):
        p, n, w = item
        dur = params.get("duracao_por_protocolo", {}).get(p, params["duracao_s"])
        r = rodar(p, n, w, taxa, dict(params, duracao_s=dur), saida, timeout_s)
        d = r.get("demanda", {})
        print("%-11s n=%-3d %-13s %6.1fs Tb=%s Tt=%s %s ConfRate=%s Q_end=%s" % (
            p, n, w, r["segundos"], r.get("Tb"), r.get("Tt"), d.get("ThetaStatus"), d.get("ConfRate_tx_per_s"), d.get("Q_end")),
            flush=True)
        return r

    with ThreadPoolExecutor(max_workers=paralelo) as pool:
        return list(pool.map(um, itens))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    m = sub.add_parser("matriz")
    m.add_argument("--params", required=True)
    m.add_argument("--saida", required=True)
    m.add_argument("--taxa", type=float, required=True)
    m.add_argument("--paralelo", type=int, default=4)
    m.add_argument("--timeout-s", type=float, default=3600.0)
    m.add_argument("--ns", default="4,16,64,128")
    m.add_argument("--ws", default="institucional,restrito")
    m.add_argument("--protos", default=",".join(sorted(grade.PROTOCOLO_MVP)))
    for nome in ("escada", "celula"):
        s = sub.add_parser(nome)
        s.add_argument("--proto", required=True, choices=sorted(grade.PROTOCOLO_MVP))
        s.add_argument("--n", type=int, required=True)
        s.add_argument("--W", default="institucional", choices=["institucional", "restrito"])
        s.add_argument("--params", required=True)
        s.add_argument("--saida", required=True)
        s.add_argument("--timeout-s", type=float, default=1800.0)
        if nome == "escada":
            s.add_argument("--taxas", required=True)
        else:
            s.add_argument("--taxa", type=float, required=True)
            s.add_argument("--regime", default="poisson", choices=["poisson", "mmpp2"])
    a = ap.parse_args(argv)
    params = yaml.safe_load(open(a.params, encoding="utf-8"))
    if a.cmd == "matriz":
        res = matriz(params, a.saida, a.taxa, a.paralelo, a.timeout_s, [int(x) for x in a.ns.split(",")], a.ws.split(","),
                     a.protos.split(","))
        Path(a.saida).mkdir(parents=True, exist_ok=True)
        (Path(a.saida) / "matriz.json").write_text(json.dumps(res, indent=1), encoding="utf-8")
        return 0
    if a.cmd == "escada":
        res = escada(a.proto, a.n, a.W, [float(x) for x in a.taxas.split(",")], params, a.saida, a.timeout_s)
    else:
        res = [rodar(a.proto, a.n, a.W, a.taxa, params, a.saida, a.timeout_s, a.regime)]
    Path(a.saida).mkdir(parents=True, exist_ok=True)
    (Path(a.saida) / ("resultado-%s-n%d-%s.json" % (a.proto, a.n, a.W))).write_text(json.dumps(res, indent=1), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
