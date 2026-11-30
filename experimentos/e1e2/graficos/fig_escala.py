"""Graficos de escala e carga do E1 (sem T): Tb, ConfRate, Cb contra n por protocolo e demanda; razao restrito/institucional."""
import matplotlib.pyplot as plt
import numpy as np

from comum import COR, NOME, NS_E1, TODOS, aviso_sem_dados, dem, eixo_n, linha_ic, params, salvar, serie

MULTS = (1, 10, 100)


def _paineis(linhas, metrica, rotulo_y, titulo, nome, saida, fmt_oferta=False, filtros=None):
    filtros = dict({"regime": "poisson", "W": "institucional"}, **(filtros or {}))
    fig, axs = plt.subplots(1, 3, figsize=(11, 3.6), sharey=False)
    lam = params()["lambda_B_tps"]
    for ax, m in zip(axs, MULTS):
        for p in TODOS:
            linha_ic(ax, serie(linhas, p, metrica, mult=m, **filtros), p, ls="--" if p in ("pos_casper", "posa_parlia") else "-")
        if fmt_oferta:
            ax.axhline(m * lam, color="k", ls=":", lw=1)
            ax.annotate("carga oferecida", (NS_E1[0], m * lam), textcoords="offset points", xytext=(2, 3), fontsize=7)
        ax.set_yscale("log")
        eixo_n(ax, NS_E1)
        ax.set_title(dem(m))
    axs[0].set_ylabel(rotulo_y)
    axs[0].legend(fontsize=7, ncol=1)
    return salvar(fig, nome, saida)


def tb_vs_n(e1, saida):
    if not e1:
        return aviso_sem_dados("fig01_tb_vs_n", "sem E1")
    return _paineis(e1, "Tb", r"$T_{\mathrm{b}}$ (s)", "Tb contra n", "fig01_tb_vs_n", saida)


def confrate_vs_n(e1, saida):
    if not e1:
        return aviso_sem_dados("fig02_confrate_vs_n", "sem E1")
    return _paineis(e1, "ConfRate", "taxa de confirmação (tx/s)", "Vazão confirmada contra n", "fig02_confrate_vs_n", saida, fmt_oferta=True)


def cb_vs_n(e1, saida):
    if not e1:
        return aviso_sem_dados("fig03_cb_vs_n", "sem E1")
    return _paineis(e1, "Cb", r"$C_{\mathrm{b}}$ (MB)", "Tráfego por bloco contra n", "fig03_cb_vs_n", saida)


def razao_enlace(e1, saida, mult=10):
    """Mapa de calor: Tb(restrito, 10 Mbps) / Tb(institucional, 100 Mbps) por protocolo e n."""
    if not e1:
        return aviso_sem_dados("fig04_razao_enlace", "sem E1")
    z = np.full((len(TODOS), len(NS_E1)), np.nan)
    for i, p in enumerate(TODOS):
        r = serie(e1, p, "Tb", mult=mult, regime="poisson", W="restrito")
        s = serie(e1, p, "Tb", mult=mult, regime="poisson", W="institucional")
        for j, n in enumerate(NS_E1):
            if n in r and n in s and s[n][0] > 0:
                z[i, j] = r[n][0] / s[n][0]
    fig, ax = plt.subplots(figsize=(5.6, 3.6))
    im = ax.imshow(np.log10(z), cmap="viridis", aspect="auto")
    ax.set_xticks(range(len(NS_E1)), [str(n) for n in NS_E1])
    ax.set_yticks(range(len(TODOS)), [NOME[p] for p in TODOS])
    for i in range(len(TODOS)):
        for j in range(len(NS_E1)):
            if not np.isnan(z[i, j]):
                ax.text(j, i, ("%.2g×" % z[i, j]).replace(".", ","), ha="center", va="center", color="w", fontsize=8)
    ax.grid(False)
    ax.set_xlabel(r"$n$ (validadores)")
    fig.colorbar(im, ax=ax, label=r"$\log_{10}$ da razão")
    return salvar(fig, "fig04_razao_enlace", saida)
