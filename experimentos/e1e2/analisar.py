#!/usr/bin/env python3
"""Analise do E1/E2 (plano-execucao-e1e2.md, passo 6). Usa `analise_lib.py` (numpy, scipy, statsmodels).

  analisar.py piloto --raiz piloto-saidas/matriz-r10 --params parametros-calibrados.yaml --saida relatorio-piloto.json
      Corte do transiente (Welch) e r necessario por celula do piloto de replicacoes (10 trials), e a recomendacao por protocolo:
      fim do transiente = MAIOR corte entre os n do protocolo; r = MAXIMO entre as metricas criticas e as celulas
      (precisao relativa 5%, alerta se r > 30; Q15/B_regras.replicacoes).
  analisar.py selftest
      Roda test_analise.py (efeitos plantados) e sai com o seu codigo.

Metricas criticas por replicacao (apos o corte): latencia de finalizacao L_b = BlockFinalizationTime - BlockCreationTime, Cb por bloco
(TrafficUntilFinalization, MB) e ConfRate. Series de Welch: L_b por bloco finalizado, na ordem de finalizacao.
DESVIO declarado do plano: o plano diz 'o maior corte entre os protocolos'; as escalas de tempo diferem em ordens de grandeza
(PBFT em segundos, Casper em centenas), entao o corte e POR PROTOCOLO (maior entre os n), em segundos simulados.
"""
import argparse
import csv
import json
import math
import subprocess
import sys
from pathlib import Path

import numpy as np
import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import analise_lib as al  # noqa: E402

PRECISAO = 0.05
ALERTA_R = 30


def ler_blocos(caminho):
    """Linhas de dados do CSV por bloco -> arrays (t_final, latencia, cb_mb), ordenados por finalizacao."""
    linhas = [l for l in Path(caminho).read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    rows = list(csv.DictReader(linhas))
    if not rows:
        return np.array([]), np.array([]), np.array([])
    tf = np.array([float(r["BlockFinalizationTime"]) for r in rows])
    cr = np.array([float(r["BlockCreationTime"]) for r in rows])
    cb = np.array([float(r["TrafficUntilFinalization"]) / 1e6 for r in rows])
    o = np.argsort(tf)
    return tf[o], (tf - cr)[o], cb[o]


def analisar_celula(dir_celula, t0_provisorio):
    """Welch e r de UMA celula (varios trials = replicacoes)."""
    d = Path(dir_celula)
    trials = sorted(p for p in d.glob("*-t[0-9]*.csv") if not any(s in p.name for s in ("-corrida", "-nos", "-demanda", "-deadlock", "-autoentrega", "-cb")))
    series_lat, tfs, medias_lat, medias_cb = [], [], [], []
    for p in trials:
        tf, lat, cb = ler_blocos(p)
        if len(tf) == 0:
            continue
        series_lat.append(lat)
        tfs.append(tf)
        pos = tf >= t0_provisorio
        if pos.sum() >= 1:
            medias_lat.append(float(lat[pos].mean()))
            medias_cb.append(float(cb[pos].mean()))
    out = {"trials": len(trials), "com_blocos": len(series_lat)}
    if len(series_lat) < 3:
        out["estado"] = "NAO_MEDIDO"
        out["motivo"] = "menos de 3 replicacoes com blocos finalizados"
        return out
    m = min(len(s) for s in series_lat)
    w = max(1, min(10, (m - 4) // 4))
    if m < 8:
        out["welch"] = {"estado": "NAO_MEDIDO", "motivo": "poucos blocos por replicacao (%d): corte nao estimavel" % m}
    else:
        l, plato, _ = al.welch_corte(series_lat, janela=w, tol=PRECISAO)
        t_corte = float(np.mean([tf[min(l, len(tf) - 1)] for tf in tfs]))
        out["welch"] = {"estado": "OK", "indice": l, "tempo_s": round(t_corte, 4), "plato_latencia_s": round(plato, 6), "janela": w,
                        "blocos_por_replicacao": m}
    conf = []
    for p in sorted(d.glob("*-demanda.csv")):
        linhas = [x for x in p.read_text(encoding="utf-8").splitlines() if x and not x.startswith("#")]
        r = list(csv.DictReader(linhas))
        if r and float(r[0]["ConfRate_tx_per_s"]) >= 0:
            conf.append(float(r[0]["ConfRate_tx_per_s"]))
    rs = {}
    for nome, vals in (("latencia_s", medias_lat), ("cb_mb", medias_cb), ("conf_rate", conf)):
        if len(vals) >= 3:
            rs[nome] = {"r": al.r_necessario(vals, PRECISAO), "media": float(np.mean(vals)), "n0": len(vals)}
    out["r_por_metrica"] = rs
    out["r"] = max([v["r"] for v in rs.values()], default=None)
    out["alerta_r_maior_que_%d" % ALERTA_R] = bool(out["r"] is not None and out["r"] > ALERTA_R)
    out["estado"] = "OK"
    return out


def piloto(raiz, params):
    resultados = {}
    for d in sorted(Path(raiz).glob("piloto-*")):
        partes = d.name.split("-")  # piloto-<proto>-n<N>-<W>-<taxa>; proto pode ter '_' mas nao '-'
        proto, n = partes[1], int(partes[2][1:])
        t0 = params.get("janela_t0_por_protocolo", {}).get(proto, params.get("janela_t0_s", 0))
        resultados["%s|%d" % (proto, n)] = analisar_celula(d, t0)
    rec = {}
    for proto in sorted({k.split("|")[0] for k in resultados}):
        cels = [v for k, v in resultados.items() if k.startswith(proto + "|")]
        cortes = [c["welch"]["tempo_s"] for c in cels if c.get("welch", {}).get("estado") == "OK"]
        rs = [c["r"] for c in cels if c.get("r") is not None]
        rec[proto] = {"fim_transiente_s": max(cortes) if cortes else None, "r": max(rs) if rs else None,
                      "celulas_sem_welch": [k for k, v in resultados.items() if k.startswith(proto + "|") and v.get("welch", {}).get("estado") != "OK"],
                      "alerta_r": any(c.get("alerta_r_maior_que_%d" % ALERTA_R) for c in cels)}
    return {"precisao_relativa": PRECISAO, "alerta_r": ALERTA_R, "celulas": resultados, "recomendacao_por_protocolo": rec}


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("piloto")
    p.add_argument("--raiz", required=True)
    p.add_argument("--params", required=True)
    p.add_argument("--saida", required=True)
    sub.add_parser("selftest")
    a = ap.parse_args(argv)
    if a.cmd == "selftest":
        return subprocess.run([sys.executable, str(Path(__file__).resolve().parent / "test_analise.py")]).returncode
    params = yaml.safe_load(open(a.params, encoding="utf-8"))
    rel = piloto(a.raiz, params)
    Path(a.saida).write_text(json.dumps(rel, indent=1, ensure_ascii=False), encoding="utf-8")
    for proto, r in rel["recomendacao_por_protocolo"].items():
        print("%-12s fim do transiente=%s s  r=%s%s  sem Welch: %s" % (proto, r["fim_transiente_s"], r["r"], "  ALERTA r>%d" % ALERTA_R if r["alerta_r"] else "", r["celulas_sem_welch"] or "-"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
