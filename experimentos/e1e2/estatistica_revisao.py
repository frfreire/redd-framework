#!/usr/bin/env python3
"""Itens 3.1, 3.2 e 3.5 da revisao: dimensionamento de r (t x normal), precisao efetivamente alcancada e Box-Cox com respostas nulas.

  estatistica_revisao.py --raiz resultados-e1e2/e1 --bateria e1 --saida X.md

3.1  Para cada celula e metrica (Tb, Cb, ConfRate): r necessario (precisao relativa eps = 5%, 95%) por tres formulas sobre as r0 replicacoes:
       normal   r = ceil((1,96 s / (eps m))^2)
       t_piloto r = ceil((t_{0,975; r0-1} s / (eps m))^2)               <- o que o codigo (`analise_lib.r_necessario`) faz
       iterativa menor r tal que t_{0,975; r-1} s / sqrt(r) <= eps m    (s e m fixos): a formula exata para a media com t
3.2  Semiamplitude relativa REALMENTE alcancada com as r replicacoes executadas: h = t_{0,975; r-1} s / (sqrt(r) m).
3.5  Contagem de respostas nao positivas por metrica (o Box-Cox exige y > 0).
"""
import argparse
import math
import sys
from pathlib import Path

import numpy as np
import yaml
from scipy import stats

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analise_lib as al  # noqa: E402
import dados  # noqa: E402

METRICAS = ("Tb", "Cb", "ConfRate")
PROTOS = ["pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"]
EPS = 0.05


def r_normal(x, eps=EPS):
    m, s = np.mean(x), np.std(x, ddof=1)
    return float("inf") if m == 0 else int(math.ceil((1.959963984540054 * s / (eps * abs(m))) ** 2))


def r_iterativo(x, eps=EPS, teto=100000):
    """Menor r >= 2 com t_{0,975; r-1} * s / sqrt(r) <= eps * |m| (m e s das replicacoes piloto)."""
    m, s = np.mean(x), np.std(x, ddof=1)
    if m == 0:
        return float("inf")
    for r in range(2, teto):
        if stats.t.ppf(0.975, r - 1) * s / math.sqrt(r) <= eps * abs(m):
            return r
    return teto


def semiamplitude_rel(x):
    x = np.asarray(x, float)
    m, s = x.mean(), x.std(ddof=1)
    return float("nan") if m == 0 else float(stats.t.ppf(0.975, len(x) - 1) * s / (math.sqrt(len(x)) * abs(m)))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", default=None, help="diretorio com <bateria>.csv (padrao: dataset versionado) ou raiz dos dados brutos")
    ap.add_argument("--bateria", default="e1")
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    linhas = dados.carregar(a.bateria, a.raiz)
    cel = {}
    for l in linhas:
        cel.setdefault((l["protocolo"], l["celula"]), []).append(l)
    out = ["# Estatística: dimensionamento de r e precisão alcançada (itens 3.1, 3.2 e 3.5)", "",
           "Bateria `%s` (%d réplicas, %d células). t de Student com r−1 graus de liberdade; precisão relativa ε = 5%%, confiança 95%%. Mecânico, sem veredito." % (a.bateria, len(linhas), len(cel)), "",
           "## 3.1 r necessário pelas três fórmulas (máximo entre as células do protocolo; r0 = %d réplicas por célula)" % (len(next(iter(cel.values()))) if cel else 0), "",
           "| protocolo | métrica | r normal | r t (piloto; usado no código) | r iterativo (t exato) | razão t/normal |", "|---|---|---|---|---|---|"]
    for p in PROTOS:
        for m in METRICAS:
            rs = [(r_normal([l[m] for l in v]), al.r_necessario([l[m] for l in v], EPS), r_iterativo([l[m] for l in v])) for (pp, _), v in cel.items() if pp == p and len(v) >= 3]
            if not rs:
                continue
            rn, rt, ri = (max(x[i] for x in rs) for i in range(3))
            out.append("| %s | %s | %d | %d | %d | %.2f |" % (p, m, rn, rt, ri, rt / rn if rn else float("nan")))
    out += ["", "A distribuição t (com a fórmula de um passo, df do piloto) dá r maior que a normal: com r0 = 10, t = 2,262 contra 1,96 (r ×1,33); com r0 = 29, t = 2,048 (×1,09). "
            "A fórmula iterativa é a exata para a média; as três coincidem quando r é grande. **O manuscrito deve usar a distribuição t** (ou declarar a normal como aproximação).", "",
            "## 3.2 Semiamplitude relativa do IC 95%% efetivamente alcançada (r = %d por célula; h = t·s/(√r·média))" % (len(next(iter(cel.values()))) if cel else 0), "",
            "| protocolo | métrica | mediana de h | p95 de h | máximo de h | células com h ≤ 5% |", "|---|---|---|---|---|---|"]
    for p in PROTOS:
        for m in METRICAS:
            hs = np.array([semiamplitude_rel([l[m] for l in v]) for (pp, _), v in cel.items() if pp == p and len(v) >= 3])
            hs = hs[~np.isnan(hs)]
            if len(hs):
                out.append("| %s | %s | %.2f%% | %.2f%% | %.2f%% | %d de %d |" % (p, m, 100 * np.median(hs), 100 * np.percentile(hs, 95), 100 * hs.max(), int((hs <= EPS).sum()), len(hs)))
    out += ["", "## 3.5 Respostas não positivas e Box-Cox", "",
            "O Box-Cox exige y > 0 (`analise_lib.box_cox` lança erro se houver y ≤ 0; `analisar.resultados` marca a métrica `NAO_ANALISADA` em vez de deslocar os dados). "
            "Réplicas travadas (deadlock, 0 blocos) **não** entram como zero: ficam fora do conjunto, com contagem própria (`-travado.flag`). Contagem de valores ≤ 0 nesta bateria:", "",
            "| métrica | n valores | valores ≤ 0 |", "|---|---|---|"]
    for m in METRICAS:
        y = np.array([l[m] for l in linhas], float)
        out.append("| %s | %d | %d |" % (m, len(y), int((y <= 0).sum())))
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out[:30]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
