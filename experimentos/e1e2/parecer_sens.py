#!/usr/bin/env python3
"""Parecer MECANICO da bateria de sensibilidade (emenda 4): cada variante contra o caso base do E1 (mesmo protocolo, n, demanda, Poisson,
enlace institucional) e os trials travados da ablacao do lider (HotStuff ROTATING sob equivocacao) contra o STABLE do E2. Sem veredito.

  parecer_sens.py --raiz-sens R --raiz-e1 R --raiz-e2 R --saida PARECER-SENSIBILIDADE.md
"""
import argparse
import sys
from pathlib import Path

import numpy as np
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analise_lib as al  # noqa: E402
import analisar  # noqa: E402
import grade  # noqa: E402


def mdp(linhas, chave):
    v = [l[chave] for l in linhas if l.get(chave) is not None]
    return (float(np.mean(v)), al.semiamplitude_ic(v), len(v)) if v else (None, None, 0)  # media e semiamplitude do IC 95% (t)


def fmt(t, c=3):
    return "NAO_MEDIDO" if t[0] is None else ("%." + str(c) + "f ± %." + str(c) + "f") % (t[0], t[1])


def travadas(raiz, cid):
    d = Path(raiz) / cid
    return len(list(d.glob("*-travado.flag"))), len(list(d.glob("*-demanda.csv")))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz-sens", required=True)
    ap.add_argument("--raiz-e1", required=True)
    ap.add_argument("--raiz-e2", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    params = yaml.safe_load(open(AQUI / "parametros-calibrados.yaml", encoding="utf-8"))
    corte = yaml.safe_load(open(AQUI / "parametros-analise-emenda2.yaml", encoding="utf-8"))["corte_transiente_analise_s"]
    ent = grade.carregar_entrada()
    sens, aus = analisar.dataset(a.raiz_sens, "sensibilidade", params, corte)
    e1, _ = analisar.dataset(a.raiz_e1, "e1", params, corte)
    out = ["# PARECER MECÂNICO — Sensibilidades (emenda 4)", "",
           "Rotulado **mecânico**: cada variante contra o caso base do E1 (mesmos protocolo, n, demanda, Poisson, enlace institucional; média ± semiamplitude do IC 95% da média (t), r = 29). **Nenhum veredito.** Células ausentes: %s." % (aus or "nenhuma"), "",
           "## 1. Variantes sem ataque", "",
           "| variante | protocolo | n | demanda | Tb (s) | Tb base (s) | ConfRate (tx/s) | ConfRate base | Cb (MB) | Cb base | L_tx p95 (s) |",
           "|---|---|---|---|---|---|---|---|---|---|---|"]
    for c in grade.celulas("sensibilidade", ent):
        if c["phi"] > 0:
            continue
        s = [l for l in sens if l["celula"] == c["id"]]
        b = [l for l in e1 if l["protocolo"] == c["protocolo"] and l["n"] == c["n"] and l["mult"] == c["mult"]
             and l["regime"] == "poisson" and l["W"] == "institucional"]
        out.append("| %s | %s | %d | ×%d | %s | %s | %s | %s | %s | %s | %s |" % (
            c["variante"], c["protocolo"], c["n"], c["mult"], fmt(mdp(s, "Tb")), fmt(mdp(b, "Tb")), fmt(mdp(s, "ConfRate"), 1),
            fmt(mdp(b, "ConfRate"), 1), fmt(mdp(s, "Cb"), 4), fmt(mdp(b, "Cb"), 4), fmt(mdp(s, "Ltx_p95"))))
    out += ["", "## 2. Ablação do líder: HotStuff ROTATING sob equivocação (n = 16, ×10 λ_B, Poisson) contra STABLE (E2)", "",
            "| φ | f | líder | trials medidos/travados | Tb (s) | ConfRate (tx/s) |", "|---|---|---|---|---|---|"]
    for phi in (0.10, 0.30):
        cid = "sens-rot-hotstuff-n16-d10-phi%g" % phi
        tr, tot = travadas(a.raiz_sens, cid)
        s = [l for l in sens if l["celula"] == cid]
        out.append("| %g | %d | ROTATING | %d/%d | %s | %s |" % (phi, grade.contagem_de_ataque(phi, 16, "hotstuff"), tot - tr, tr, fmt(mdp(s, "Tb")), fmt(mdp(s, "ConfRate"), 1)))
        cid2 = "e2-hotstuff-n16-phi%g-poisson" % phi
        tr2, tot2 = travadas(a.raiz_e2, cid2)
        e2, _ = analisar.dataset(a.raiz_e2, "e2", params, corte)
        s2 = [l for l in e2 if l["celula"] == cid2]
        out.append("| %g | %d | STABLE (E2) | %d/%d | %s | %s |" % (phi, grade.contagem_de_ataque(phi, 16, "hotstuff"), tot2 - tr2, tr2, fmt(mdp(s2, "Tb")), fmt(mdp(s2, "ConfRate"), 1)))
    out += ["", "## 3. Declarações", "",
            "- **T (fechamento de bloco por tempo, `tempo_max_s` = 2 s da entrada) NÃO existe no simulador**: nenhuma célula varre T. A bateria de carga no Fabric (orderer com BatchTimeout) mostrou L_tx p95 ≈ 2 s a 1·λ_B, que é o efeito de T que o simulador não modela.",
            "- L ∈ {10, 500} roda a 100·λ_B (L só pesa na saturação); tx de 4698 e 7031 B a 10·λ_B; ROTATING e AGGREGATED a 10 e 100·λ_B. Timeouts de HotStuff/Tendermint = 2 × Tb medido **por variante** (blocos maiores têm Tb maior): `parametros-sensibilidade-emenda4.yaml`.",
            "- Cortes de transiente: os da emenda 2 por protocolo (não recalibrados para as variantes). O ConfRate dos BFT é recalculado dos blocos com o `s_tx` da própria célula (512, 4698 ou 7031 B).",
            "- Sementes: base 8 000 000 (as do E1 são 5 000 000): variante e base **não** compartilham sementes.", ""]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    print("escrito", a.saida)
    return 0


if __name__ == "__main__":
    sys.exit(main())
