#!/usr/bin/env python3
"""Parecer MECANICO E1 x E1T (emenda 6): as mesmas 240 celulas, mesmas sementes (pareadas), sem T (E1) e com T = 2 s e L = 100 (E1T).
Tabelas de Tb, ConfRate e L_tx p95 (so E1T tem `-tt.csv`), fronteira n_max OBSERVADA com T e a ANOVA/ART das metricas no E1T. Sem veredito.

  parecer_e1t.py --raiz-e1 R --raiz-e1t R --saida PARECER-MECANICO-E1T.md
"""
import argparse
import sys
from collections import Counter
from pathlib import Path

import numpy as np
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analisar  # noqa: E402
import analisar_cv as cv  # noqa: E402
import grade  # noqa: E402

PROTOS = ["pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"]
NS = [4, 16, 64, 128]


def med(linhas, chave):
    v = [l[chave] for l in linhas if l.get(chave) is not None]
    return float(np.mean(v)) if v else None


def f(x, c=3):
    return "NAO_MEDIDO" if x is None else ("%." + str(c) + "f") % x


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz-e1", required=True)
    ap.add_argument("--raiz-e1t", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    params = yaml.safe_load(open(AQUI / "parametros-calibrados.yaml", encoding="utf-8"))
    corte = yaml.safe_load(open(AQUI / "parametros-analise-emenda2.yaml", encoding="utf-8"))["corte_transiente_analise_s"]
    ent = grade.carregar_entrada()
    e1, _ = analisar.dataset(a.raiz_e1, "e1", params, corte)
    e1t, aus = analisar.dataset(a.raiz_e1t, "e1t", params, corte)
    out = ["# PARECER MECÂNICO — E1 × E1T (emenda 6)", "",
           "Sem veredito. E1T = as mesmas 240 células do E1 com fechamento de lote por tempo T = 2 s (L = 100); **mesmas sementes** (a demanda é o mesmo fluxo; só T muda). Células ausentes no E1T: %s. Réplicas analisadas: E1 %d, E1T %d (cortes de transiente da emenda 2, não recalibrados para T). Médias entre réplicas, Poisson, enlace institucional." % (aus or "nenhuma", len(e1), len(e1t)), ""]
    for mult in (1, 10, 100):
        out += ["## Demanda ×%d·λ_B" % mult, "", "| protocolo | n | Tb E1 (s) | Tb E1T (s) | ConfRate E1 | ConfRate E1T | L_tx p95 E1T (s) | saturadas E1T |", "|---|---|---|---|---|---|---|---|"]
        for p in PROTOS:
            for n in NS:
                s1 = [l for l in e1 if l["protocolo"] == p and l["n"] == n and l["mult"] == mult and l["regime"] == "poisson" and l["W"] == "institucional"]
                st = [l for l in e1t if l["protocolo"] == p and l["n"] == n and l["mult"] == mult and l["regime"] == "poisson" and l["W"] == "institucional"]
                sat = Counter(l["ThetaStatus"] for l in st)["SATURATED"]
                out.append("| %s | %d | %s | %s | %s | %s | %s | %d/%d |" % (p, n, f(med(s1, "Tb")), f(med(st, "Tb")), f(med(s1, "ConfRate"), 1), f(med(st, "ConfRate"), 1), f(med(st, "Ltx_p95")), sat, len(st)))
        out.append("")
    lim = ent["B_regras"]["limiares_descritivos"]
    fr = cv.fronteira_observada(e1t, "Ltx_p95", lim["L_max_s"], ["pbft", "tendermint", "hotstuff"])
    out += ["## Fronteira n_max OBSERVADA com T (L_tx p95; BFT; Poisson, institucional; E1T, n = 4 a 128)", "",
            "| protocolo | demanda | mediana de L_tx p95 por n | n_max observado para L_max = %s s |" % " / ".join("%g" % x for x in lim["L_max_s"]), "|---|---|---|---|"]
    for k, v in fr.items():
        if isinstance(v, str):
            out.append("| %s | %s | |" % (k.split("|")[0], k.split("|")[1] + " " + v))
        else:
            out.append("| %s | %s | %s | %s |" % (k.split("|")[0], k.split("|")[1], ", ".join("%d: %.3g" % (n, x) for n, x in v["mediana_por_n"].items()),
                                               ", ".join("%s%s" % (v["n_max_observado"]["%g" % L], "+" if v["n_max_observado"]["%g_censurado" % L] else "") for L in lim["L_max_s"])))
    out += ["", "## Declarações", "",
            "- **E1T só vai até n = 128** (a validação e o cv2 em n = 256 a 800 rodaram sem T). `+` = a grade inteira cumpre (o n_max real é ≥ ao maior n medido).",
            "- Timeouts de HotStuff e Tendermint = os do E1 (2 × Tb **sem T**); com T os blocos a baixa carga carregam mais transações (lote de ~9 tx a ×1 em vez de ~0), então o Tb pode ter subido e os timeouts ficaram mais justos. Não recalibrados.",
            "- Em Casper e Parlia T age só no gerador de demanda; o ritmo dos blocos é o do protocolo (15 s, e o do Parlia): o efeito de T neles é pequeno ou nulo e não deve ser lido como o do orderer do Fabric.",
            "- L_tx p95 sob saturação é censurado à direita (só tx finalizadas). Q(t) com T inclui o lote aberto.",
            "- Sem T o L_tx p95 não existe no E1 (o `-tt.csv` só nasceu na emenda 4): a comparação de L_tx é E1T contra o `cv2` (sem T) nos mesmos n e demandas ×10 e ×100, em `ANALISE-CV.md`."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    print("escrito", a.saida)
    return 0


if __name__ == "__main__":
    sys.exit(main())
