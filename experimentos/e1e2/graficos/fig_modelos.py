"""Graficos da validacao dos metamodelos de Tb (nenhum validou) e da decomposicao de variancia (omega2) do E1."""
import json
from pathlib import Path

import matplotlib.pyplot as plt
import numpy as np

import analisar_cv as cv
from comum import BFT, COR, NOME, aviso_sem_dados, salvar, serie

CAND = {"loglog": ("-", "log-log"), "translog": ("--", "translog"), "por_demanda": ("-.", "log-log por demanda"), "poli2_por_demanda": (":", "polinômio 2 por demanda")}


def metamodelos(e1, val, saida):
    """Tb observado (E1: n <= 128, ajuste; validacao: n = 256, 400, 800) e as curvas dos 4 candidatos ajustados SO no E1."""
    if not e1 or not val:
        return aviso_sem_dados("fig10_metamodelos_tb", "sem E1 ou validacao")
    fig, axs = plt.subplots(2, 3, figsize=(12, 6.4), sharex=True)
    ns = np.geomspace(4, 800, 60)
    mapes = []
    for r, m in enumerate((10, 100)):
        for c, p in enumerate(BFT):
            ax = axs[r, c]
            aj = cv._medias(e1, p, "Tb")
            vv = cv._medias(val, p, "Tb")
            for mod, (ls, rot) in CAND.items():
                res = cv.ajustar(mod, aj, vv)
                if "prever" not in res:
                    continue
                if "mape" in res:
                    mapes.append(res["mape"])
                y = [(res["prever"](n, m) or (np.nan,))[0] for n in ns]
                ax.plot(ns, y, ls, color="gray", lw=1.1, label=rot if (r, c) == (0, 0) else None)
            so = serie(e1, p, "Tb", mult=m, regime="poisson", W="institucional")
            sv = serie(val, p, "Tb", mult=m, regime="poisson", W="institucional")
            ax.errorbar(list(so), [so[n][0] for n in so], [so[n][1] for n in so], fmt="o", color=COR[p], label="E1 (ajuste)" if (r, c) == (0, 0) else None, capsize=2)
            ax.errorbar(list(sv), [sv[n][0] for n in sv], [sv[n][1] for n in sv], fmt="s", mfc="white", color=COR[p], label="validação (fora da faixa)" if (r, c) == (0, 0) else None, capsize=2)
            ax.axvspan(128, 800, color="k", alpha=0.04)
            ax.set_xscale("log", base=2)
            ax.set_yscale("log")
            ax.set_title("%s, ×%d·λ_B" % (NOME[p], m), fontsize=9)
            if r == 1:
                ax.set_xlabel("n (validadores)")
            if c == 0:
                ax.set_ylabel("Tb (s)")
    axs[0, 0].legend(fontsize=6.5)
    faixa = "MAPE na validação: %.2f a %.2f (limite descritivo 0,10)" % (min(mapes), max(mapes)) if mapes else "sem MAPE"
    fig.suptitle("Metamodelos candidatos de Tb ajustados em n ≤ 128 e previstos em n = 256 a 800. " + faixa, fontsize=10)
    return salvar(fig, "fig10_metamodelos_tb", saida)


def omega2(json_parecer, saida, topo=7):
    """Barras de omega2 (variancia total) dos termos de maior efeito por metrica (ANOVA sobre Box-Cox; E1)."""
    p = Path(json_parecer)
    if not p.exists():
        return aviso_sem_dados("fig11_omega2", "sem %s" % p)
    rel = json.loads(p.read_text(encoding="utf-8"))
    fig, axs = plt.subplots(1, 3, figsize=(12, 3.8))
    for ax, m in zip(axs, ("Tb", "Cb", "ConfRate")):
        ef = rel["metricas"].get(m, {}).get("efeitos")
        if not ef:
            ax.set_title("%s: não analisada" % m)
            continue
        itens = sorted(ef.items(), key=lambda kv: -kv[1]["omega2"])[:topo]
        ax.barh([k for k, _ in itens], [v["omega2"] for _, v in itens], color="#0072B2")
        ax.invert_yaxis()
        ax.set_title(m)
        ax.set_xlabel("ω² (sobre a variância total)")
    fig.suptitle("Decomposição de variância do E1 (ANOVA fatorial sobre Box-Cox; efeito grande não é conclusão)", fontsize=10)
    return salvar(fig, "fig11_omega2", saida)
