#!/usr/bin/env python3
"""Item 1.1: impacto do quorum corrigido. Compara, por celula e por replicacao (MESMA semente), o dataset antigo (2f+1) com o novo (requorum).
  impacto_quorum.py --dataset experimentos/e1e2/resultados/dataset --saida X.md
Mecanico, sem veredito. Diferenca relativa por replicacao = novo/antigo - 1; resume por celula a mediana e o IC95 (t) da media das diferencas pareadas."""
import argparse, csv, statistics as st, sys
from pathlib import Path
from math import sqrt
AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
from analise_lib import semiamplitude_ic  # noqa: E402

M = ["Tb", "Cb", "ConfRate", "Ltx_p95"]

def ler(p):
    return list(csv.DictReader(open(p, encoding="utf-8")))

def f(x):
    try: return float(x)
    except (TypeError, ValueError): return None

def main(argv=None):
    ap = argparse.ArgumentParser(); ap.add_argument("--dataset", required=True); ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv); d = Path(a.dataset)
    novo = ler(d / "requorum.csv")
    antigo = {}
    for b in ("e1", "e1t", "validacao", "cv2", "cv2t", "sensibilidade"):
        if (d / (b + ".csv")).exists():
            for r in ler(d / (b + ".csv")):
                antigo[(r["celula"], r["rep"])] = r
    cel = {}
    for r in novo:
        orig = r["celula"][3:]
        o = antigo.get((orig, r["rep"]))
        if o: cel.setdefault(orig, []).append((o, r))
    out = ["# Impacto do quórum corrigido (item 1.1)", "", "Pareado por réplica (mesma semente): antigo = 2f+1, novo = ⌊(n+f)/2⌋+1. Diferença relativa novo/antigo − 1 (média ± semiamplitude IC95, t). Mecânico.", "",
           "| célula | réplicas | Δ%% Tb | Δ%% Cb | Δ%% ConfRate | Δ%% L_tx p95 | status mudou |", "|---|---|---|---|---|---|---|"]
    resumo = {m: [] for m in M}; mud = 0; tot = 0
    for c in sorted(cel):
        cols = []
        for m in M:
            ds = [f(n[m]) / f(o[m]) - 1 for o, n in cel[c] if f(o[m]) and f(n[m]) is not None]
            resumo[m] += ds
            cols.append("%+.3f ± %.3f" % (100 * st.mean(ds), 100 * semiamplitude_ic(ds)) if len(ds) > 1 else "—")
        ch = sum(1 for o, n in cel[c] if o["ThetaStatus"] != n["ThetaStatus"]); mud += ch; tot += len(cel[c])
        out.append("| %s | %d | %s | %d |" % (c, len(cel[c]), " | ".join(cols), ch))
    out += ["", "**Global** (todas as réplicas pareadas, %d; status de saturação diferente em %d):" % (tot, mud), ""]
    for m in M:
        ds = resumo[m]
        if ds: out.append("- %s: mediana %+.3f%%, mín %+.3f%%, máx %+.3f%%" % (m, 100 * st.median(ds), 100 * min(ds), 100 * max(ds)))
    Path(a.saida).write_text("\n".join(out).replace("%%", "%") + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8"); print("\n".join(out[-8:]))

if __name__ == "__main__":
    main()
