"""Graficos do E2 (equivocacao) e das sensibilidades (emenda 4)."""
from pathlib import Path

import matplotlib.pyplot as plt
import numpy as np

import comum
from comum import COR, NOME, TODOS, aviso_sem_dados, ic95, linha_ic, salvar, serie

PHIS = (0.0, 0.1, 0.3)


def travadas_por_phi(raiz_e2):
    """{(protocolo, phi): (travadas, total)} contando `-travado.flag` e `-demanda.csv` por celula do E2 (regime Poisson e MMPP-2 somados)."""
    out = {}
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
    axs[0].set_ylabel("ConfRate (tx/s)")
    axs[1].set_ylabel("Tb (s)")
    axs[1].set_yscale("log")
    for ax in axs[:2]:
        ax.set_xticks(PHIS)
        ax.set_xlabel("φ (fração de validadores bizantinos)")
    axs[0].set_title("Vazão (só réplicas que finalizaram)")
    axs[1].set_title("Tb (idem)")
    axs[0].legend(fontsize=7)
    tr = travadas_por_phi(raiz_e2) if raiz_e2 and Path(raiz_e2).exists() else {}
    w = 0.16
    for i, p in enumerate(TODOS):
        v = [tr.get((p, ph), (0, 0)) for ph in PHIS]
        axs[2].bar(np.arange(3) + (i - 2) * w, [t / n if n else np.nan for t, n in v], w, color=COR[p], label=NOME[p])
    axs[2].set_xticks(range(3), ["0", "0,10", "0,30"])
    axs[2].set_xlabel("φ")
    axs[2].set_ylabel("fração de trials travados")
    axs[2].set_title("Deadlock (líder fixo bizantino)")
    axs[2].legend(fontsize=7, ncol=2)
    fig.suptitle("E2: equivocação em n = 16, ×10·λ_B. Travamento = artefato do modelo (sem rotação de líder), não robustez do protocolo real.", fontsize=9)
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
            rotulos.append("%s %s n=%d ×%d" % (var, NOME[p], n, m))
            tb.append(ms / mb)
            cr.append(cs / cb)
    if not rotulos:
        return aviso_sem_dados("fig09_sensibilidades", "nenhuma celula pareavel")
    y = np.arange(len(rotulos))
    fig, ax = plt.subplots(figsize=(8.5, 0.28 * len(rotulos) + 1.4))
    ax.barh(y - 0.2, tb, 0.38, color="#0072B2", label="Tb variante / base")
    ax.barh(y + 0.2, cr, 0.38, color="#D55E00", label="ConfRate variante / base")
    ax.axvline(1.0, color="k", lw=0.8)
    ax.set_xscale("log")
    ax.set_yticks(y, rotulos, fontsize=7)
    ax.invert_yaxis()
    ax.set_xlabel("razão (1 = igual ao caso base do E1)")
    ax.legend(fontsize=7)
    ax.set_title("Sensibilidades (Poisson, institucional; sementes diferentes do E1)")
    return salvar(fig, "fig09_sensibilidades", saida)
