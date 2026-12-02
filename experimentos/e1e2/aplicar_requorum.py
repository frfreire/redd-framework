#!/usr/bin/env python3
"""Emenda 8: substitui nos datasets por replica as celulas PBFT/HotStuff com n%3!=1 (phi=0) pelas reexecutadas com o quorum corrigido.
Os datasets antigos ficam em dataset/pre-quorum/. Idempotente (le sempre do pre-quorum se existir)."""
import csv, shutil, sys
from pathlib import Path
D = Path(__file__).resolve().parent / "resultados" / "dataset"
P = D / "pre-quorum"; P.mkdir(exist_ok=True)
novo = list(csv.DictReader(open(D / "requorum.csv", encoding="utf-8")))
por = {}
for r in novo:
    r = dict(r); orig = r["celula"][3:]; r["celula"] = orig
    por.setdefault(orig, {})[r["rep"]] = r
tot = 0
for b in ("e1", "e1t", "validacao", "cv2", "cv2t", "sensibilidade"):
    f = D / (b + ".csv")
    if not f.exists(): continue
    if not (P / (b + ".csv")).exists(): shutil.copy(f, P / (b + ".csv"))
    rows = list(csv.DictReader(open(P / (b + ".csv"), encoding="utf-8")))
    cols = list(rows[0].keys()); n = 0
    for i, r in enumerate(rows):
        s = por.get(r["celula"], {}).get(r["rep"])
        if s: s["bateria"] = b; rows[i] = s; n += 1
    with open(f, "w", encoding="utf-8", newline="") as fh:
        w = csv.DictWriter(fh, fieldnames=cols); w.writeheader(); w.writerows(rows)
    print(b, "linhas substituidas:", n); tot += n
print("total", tot, "de", len(novo))
