"""Graficos do E2 (equivocacao) e das sensibilidades (emenda 4)."""
from pathlib import Path

import matplotlib.pyplot as plt
import numpy as np

import comum
from comum import COR, NOME, TODOS, aviso_sem_dados, ic95, linha_ic, salvar, serie

PHIS = (0.0, 0.1, 0.3)
VARIANTE = {"L10": r"$B_{\max} = 10$", "L500": r"$B_{\max} = 500$", "tx4698": r"$s_{\mathrm{tx}} = 4.698$ B",
            "tx7031": r"$s_{\mathrm{tx}} = 7.031$ B", "rot": "líder rotativo", "agg": "assinatura agregada"}


def travadas_por_phi(raiz_e2):
    """{(protocolo, phi): (travadas, total)} contando `-travado.flag` e `-demanda.csv` por celula do E2 (regime Poisson e MMPP-2 somados).
    Sem os dados brutos, le `resultados/dataset/e2_travadas.csv` (exportar_dataset.py)."""
    out = {}
    if not (raiz_e2 and Path(raiz_e2).exists()):
        import csv
        import dados
        f = dados.DATASET / "e2_travadas.csv"
        if f.exists():
            for r in csv.DictReader(f.open(encoding="utf-8")):
                k = (r["protocolo"], float(r["phi"]))
                t, n = out.get(k, (0, 0))
                out[k] = (t + int(r["travadas"]), n + int(r["replicacoes"]))
        return out
    for d in Path(raiz_e2).glob("e2-*"):
        if not (d / ".ok").exists():
            continue
        partes = d.name.split("-")  # e2-<proto>-n16-phi<phi>-<regime>
        proto = "-".join(partes[1:-3]) if len(partes) > 5 else partes[1]
        phi = float(partes[-2][3:])
        t, n = out.get((proto, phi), (0, 0))
        out[(proto, phi)] = (t + len(list(d.glob("*-travado.flag"))), n + len(list(d.glob("*-demanda.csv"))))
    return out


def e2_phi(e2, raiz_e2, saida):
    """Esq.: ConfRate por phi (replicas que finalizaram blocos). Dir.: fracao de trials travados (deadlock) por phi."""
    if not e2:
        return aviso_sem_dados("fig08_e2_phi", "sem E2")
    fig, axs = plt.subplots(1, 3, figsize=(12, 3.7))
    for p in TODOS:
        linha_ic(axs[0], serie(e2, p, "ConfRate", por="phi", regime="poisson"), p)
        linha_ic(axs[1], serie(e2, p, "Tb", por="phi", regime="poisson"), p)
    axs[0].set_ylabel("taxa de confirmação (tx/s)")
    axs[1].set_ylabel(r"$T_{\mathrm{b}}$ (s)")
    axs[1].set_yscale("log")
    for ax in axs[:2]:
        ax.set_xticks(PHIS, ["0", "0,10", "0,30"])
        ax.set_xlabel(r"$\phi$")
    axs[0].set_title("(a)")
    axs[1].set_title("(b)")
    axs[0].legend(fontsize=7)
    tr = travadas_por_phi(raiz_e2)
    w = 0.16
    for i, p in enumerate(TODOS):
        v = [tr.get((p, ph), (0, 0)) for ph in PHIS]
        axs[2].bar(np.arange(3) + (i - 2) * w, [t / n if n else np.nan for t, n in v], w, color=COR[p], label=NOME[p])
    axs[2].set_xticks(range(3), ["0", "0,10", "0,30"])
    axs[2].set_xlabel(r"$\phi$")
    axs[2].set_ylabel("fração de replicações travadas")
    axs[2].set_title("(c)")
    axs[2].legend(fontsize=7, ncol=2)
    return salvar(fig, "fig08_e2_phi", saida)


def sensibilidades(sens, e1, saida):
    """Razao variante/base de Tb e ConfRate (HotStuff ROTATING e AGGREGATED; L e s_tx nos 3 BFT em n = 64)."""
    if not sens or not e1:
        return aviso_sem_dados("fig09_sensibilidades", "sem sensibilidade ou E1")
    rotulos, tb, cr = [], [], []
    vistos = sorted({(l["celula"], l["protocolo"], l["n"], l["mult"]) for l in sens})
    for cel, p, n, m in vistos:
        var = cel.split("-")[1]
        if cel.endswith("phi0.1") or cel.endswith("phi0.3") or var not in ("rot", "agg", "L10", "L500", "tx4698", "tx7031"):
            continue
        s = [l for l in sens if l["celula"] == cel]
        b = [l for l in e1 if l["protocolo"] == p and l["n"] == n and l["mult"] == m and l["regime"] == "poisson" and l["W"] == "institucional"]
        mb, ms = ic95([l["Tb"] for l in b])[0], ic95([l["Tb"] for l in s])[0]
        cb, cs = ic95([l["ConfRate"] for l in b])[0], ic95([l["ConfRate"] for l in s])[0]
        if mb and cb:
            rotulos.append(r"%s: %s, $n = %d$, $\bar{\lambda} = %d\,\lambda_{\mathrm{B}}$" % (VARIANTE[var], NOME[p], n, m))
            tb.append(ms / mb)
            cr.append(cs / cb)
    if not rotulos:
        return aviso_sem_dados("fig09_sensibilidades", "nenhuma celula pareavel")
    y = np.arange(len(rotulos))
    fig, ax = plt.subplots(figsize=(8.5, 0.28 * len(rotulos) + 1.4))
    ax.barh(y - 0.2, tb, 0.38, color="#0072B2", label=r"$T_{\mathrm{b}}$")
    ax.barh(y + 0.2, cr, 0.38, color="#D55E00", label="taxa de confirmação")
    ax.axvline(1.0, color="k", lw=0.8)
    ax.set_xscale("log")
    ax.set_yticks(y, rotulos, fontsize=7)
    ax.invert_yaxis()
    ax.set_xlabel("razão entre a variante e o caso base")
    ax.legend(fontsize=7)
    return salvar(fig, "fig09_sensibilidades", saida)
