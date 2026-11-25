"""Graficos do fechamento de lote por tempo T (emendas 5 a 7): fronteira L_tx p95 com T, sem T contra com T, simulador contra Fabric."""
import csv
import statistics
from pathlib import Path

import matplotlib.pyplot as plt
import numpy as np

from comum import BFT, COR, MARCA, NOME, aviso_sem_dados, eixo_n, mediana_serie, salvar

LIMIARES = (2, 5, 10)


def _banda(ax, s, proto, rotulo=None, ls="-"):
    if not s:
        return
    xs = list(s)
    ax.plot(xs, [s[x][0] for x in xs], ls, color=COR[proto], marker=MARCA[proto], ms=4, lw=1.4, label=rotulo or NOME[proto])
    ax.fill_between(xs, [s[x][1] for x in xs], [s[x][2] for x in xs], color=COR[proto], alpha=0.15, lw=0)


def ltx_fronteira(e1t, cv2t, saida):
    """L_tx p95 COM T contra n = 4..800 (E1T n <= 128, cv2t n >= 256), por demanda, com os limiares L_max."""
    if not e1t:
        return aviso_sem_dados("fig05_ltx_fronteira_com_T", "sem E1T")
    dados = e1t + cv2t
    fig, axs = plt.subplots(1, 3, figsize=(11, 3.7), sharey=True)
    for ax, m in zip(axs, (1, 10, 100)):
        for p in BFT:
            _banda(ax, mediana_serie(dados, p, "Ltx_p95", mult=m, regime="poisson", W="institucional"), p)
        for L in LIMIARES:
            ax.axhline(L, color="gray", ls=":", lw=0.9)
            ax.annotate("L_max = %d s" % L, (4, L), textcoords="offset points", xytext=(2, 2), fontsize=7, color="gray")
        ax.set_yscale("log")
        eixo_n(ax, [4, 16, 64, 128, 256, 800])
        ax.set_title("demanda ×%d·λ_B%s" % (m, " (só n ≤ 128)" if m == 1 else ""))
    axs[0].set_ylabel("L_tx p95 (s), mediana ± quartis entre réplicas")
    axs[0].legend(fontsize=7)
    fig.suptitle("L_tx p95 com T = 2 s e L = 100 (Poisson, institucional). Sob saturação o p95 é censurado à direita (subestimado).", fontsize=9)
    return salvar(fig, "fig05_ltx_fronteira_com_T", saida)


def sem_t_vs_com_t(cv2, cv2t, saida):
    """Barras por protocolo e n (x10·λ_B): mediana do L_tx p95 sem T (cv2) e com T (cv2t), mesmas sementes."""
    if not cv2 or not cv2t:
        return aviso_sem_dados("fig06_sem_T_vs_com_T", "sem cv2 ou cv2t")
    fig, axs = plt.subplots(1, 2, figsize=(10, 3.6), sharey=True)
    for ax, m in zip(axs, (10, 100)):
        ns = [256, 400, 800]
        w = 0.13
        for i, p in enumerate(BFT):
            for k, (dados, rot, hat) in enumerate(((cv2, "sem T", ""), (cv2t, "com T", "//"))):
                s = mediana_serie(dados, p, "Ltx_p95", mult=m, regime="poisson", W="institucional")
                xs = np.arange(len(ns)) + (i * 2 + k - 2.5) * w
                ax.bar(xs, [s[n][0] if n in s else np.nan for n in ns], w, color=COR[p], alpha=1.0 if k else 0.45, hatch=hat, edgecolor="white",
                       label="%s, %s" % (NOME[p], rot) if m == 10 else None)
        ax.set_xticks(range(len(ns)), [str(n) for n in ns])
        ax.set_yscale("log")
        ax.set_xlabel("n (validadores)")
        ax.set_title("demanda ×%d·λ_B" % m)
    axs[0].set_ylabel("L_tx p95 (s), mediana")
    axs[0].legend(fontsize=6.5, ncol=2)
    fig.suptitle("Efeito de T = 2 s no L_tx p95 (mesmas sementes): só muda enquanto a rede não satura", fontsize=10)
    return salvar(fig, "fig06_sem_T_vs_com_T", saida)


def _tt(p):
    r = next(csv.DictReader(Path(p).read_text(encoding="utf-8").splitlines(), delimiter=";"))
    return {k: (None if r[k] == "NA" else float(r[k])) for k in ("Tt_p50_s", "Tt_p95_s", "Tt_p99_s")}


def fabric_vs_simulador(raiz_sim, raiz_fabric, saida):
    """Barras de L_tx p50/p95/p99: simulador sem T, simulador com T = 2 s e Fabric (L = 10, mesmos parametros do orderer)."""
    sim, fab = Path(raiz_sim), Path(raiz_fabric)
    if not sim.exists() or not fab.exists():
        return aviso_sem_dados("fig07_fabric_vs_simulador", "sem fabric_cmp ou resultados do Fabric")
    fig, axs = plt.subplots(1, 2, figsize=(9.5, 3.6), sharey=False)
    for ax, m in zip(axs, (1, 10)):
        fontes = [("simulador, sem T", sorted((sim / ("fabcmp-T0-pbft-n4-d%d" % m)).glob("*-tt.csv")), "#999999"),
                  ("simulador, T = 2 s", sorted((sim / ("fabcmp-T2-pbft-n4-d%d" % m)).glob("*-tt.csv")), "#0072B2"),
                  ("Fabric (r = 3)", sorted(fab.glob("poisson-d%d-r*-tt.csv" % m)), "#D55E00")]
        for i, (rot, arqs, cor) in enumerate(fontes):
            ts = [_tt(p) for p in arqs]
            for j, k in enumerate(("Tt_p50_s", "Tt_p95_s", "Tt_p99_s")):
                v = [t[k] for t in ts if t[k] is not None]
                if v:
                    ax.bar(j + (i - 1) * 0.27, statistics.mean(v), 0.25, yerr=statistics.stdev(v) if len(v) > 1 else 0, color=cor, label=rot if j == 0 else None, capsize=2)
        ax.set_xticks(range(3), ["p50", "p95", "p99"])
        ax.set_title("demanda ×%d·λ_B (L = 10, T = 2 s)" % m)
        ax.set_ylabel("L_tx (s)")
    axs[0].legend(fontsize=7)
    fig.suptitle("Simulador (PBFT n = 4) × Fabric (etcdraft): a proximidade vem de L e T, não valida o consenso", fontsize=9)
    return salvar(fig, "fig07_fabric_vs_simulador", saida)
