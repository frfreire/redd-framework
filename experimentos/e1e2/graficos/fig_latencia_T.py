"""Graficos do fechamento de lote por tempo T (emendas 5 a 7): fronteira L_tx p95 com T, sem T contra com T, simulador contra Fabric."""
import csv
import statistics
from pathlib import Path

import matplotlib.pyplot as plt
import numpy as np

from comum import BFT, COR, MARCA, NOME, aviso_sem_dados, dem, eixo_n, mediana_serie, salvar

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
            ax.annotate(r"$L_{\max}$ = %d s" % L, (4, L), textcoords="offset points", xytext=(2, -3), va="top", fontsize=7, color="gray")
        ax.set_yscale("log")
        eixo_n(ax, [4, 16, 64, 128, 256, 800])
        ax.set_title(dem(m) + (r" (medido até $n = 128$)" if m == 1 else ""))
    axs[0].set_ylabel(r"$L^{95}_{\mathrm{tx}}$ (s)")
    axs[0].legend(fontsize=7)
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
            for k, (dados, rot, hat) in enumerate(((cv2, r"sem $\tau_{\max}$", ""), (cv2t, r"$\tau_{\max} = 2$ s", "//"))):
                s = mediana_serie(dados, p, "Ltx_p95", mult=m, regime="poisson", W="institucional")
                xs = np.arange(len(ns)) + (i * 2 + k - 2.5) * w
                ax.bar(xs, [s[n][0] if n in s else np.nan for n in ns], w, color=COR[p], alpha=1.0 if k else 0.45, hatch=hat, edgecolor="white",
                       label="%s, %s" % (NOME[p], rot) if m == 10 else None)
        ax.set_xticks(range(len(ns)), [str(n) for n in ns])
        ax.set_yscale("log")
        ax.set_xlabel(r"$n$ (validadores)")
        ax.set_title(dem(m))
    axs[0].set_ylabel(r"$L^{95}_{\mathrm{tx}}$ (s)")
    axs[0].legend(fontsize=6.5, ncol=2)
    return salvar(fig, "fig06_sem_T_vs_com_T", saida)


def _tt(p):
    r = next(csv.DictReader(Path(p).read_text(encoding="utf-8").splitlines(), delimiter=";"))
    return {k: (None if r[k] == "NA" else float(r[k])) for k in ("Tt_p50_s", "Tt_p95_s", "Tt_p99_s")}


def _fabric_de_csv(csv_path, saida):
    """Mesma figura a partir de `fabric_ltx.csv` (fonte, mult, rep, Tt_p50_s, Tt_p95_s, Tt_p99_s)."""
    import csv as _csv
    linhas = list(_csv.DictReader(Path(csv_path).open(encoding="utf-8")))
    fig, axs = plt.subplots(1, 2, figsize=(9.5, 3.6), sharey=False)
    rot = {"simulador_T0": ("simulador, sem T", "#999999"), "simulador_T2": ("simulador, T = 2 s", "#0072B2"), "fabric": ("Fabric (r = 3)", "#D55E00")}
    from comum import ic95
    for ax, m in zip(axs, (1, 10)):
        for i, (fonte, (nome, cor)) in enumerate(rot.items()):
            for j, k in enumerate(("Tt_p50_s", "Tt_p95_s", "Tt_p99_s")):
                v = [float(r[k]) for r in linhas if r["fonte"] == fonte and int(r["mult"]) == m and r[k] not in ("NA", "")]
                if v:
                    mm, h = ic95(v)
                    ax.bar(j + (i - 1) * 0.27, mm, 0.25, yerr=h, color=cor, label=nome if j == 0 else None, capsize=2)
        ax.set_xticks(range(3), ["p50", "p95", "p99"])
        ax.set_title("demanda ×%d·λ_B (L = 10, T = 2 s)" % m)
        ax.set_ylabel("L_tx (s)")
    axs[0].legend(fontsize=7)
    return salvar(fig, "fig07_fabric_vs_simulador", saida)


def fabric_vs_simulador(raiz_sim, raiz_fabric, saida):
    """Barras de L_tx p50/p95/p99: simulador sem T, simulador com T = 2 s e Fabric (L = 10, mesmos parametros do orderer)."""
    sim, fab = Path(raiz_sim), Path(raiz_fabric)
    if not sim.exists() or not fab.exists():
        import dados
        if (dados.DATASET / "fabric_ltx.csv").exists():
            return _fabric_de_csv(dados.DATASET / "fabric_ltx.csv", saida)
        return aviso_sem_dados("fig07_fabric_vs_simulador", "sem fabric_cmp ou resultados do Fabric")
    fig, axs = plt.subplots(1, 2, figsize=(9.5, 3.6), sharey=False)
    for ax, m in zip(axs, (1, 10)):
        fontes = [(r"simulador, sem $\tau_{\max}$", sorted((sim / ("fabcmp-T0-pbft-n4-d%d" % m)).glob("*-tt.csv")), "#999999"),
                  (r"simulador, $\tau_{\max} = 2$ s", sorted((sim / ("fabcmp-T2-pbft-n4-d%d" % m)).glob("*-tt.csv")), "#0072B2"),
                  ("Hyperledger Fabric", sorted(fab.glob("poisson-d%d-r*-tt.csv" % m)), "#D55E00")]
        for i, (rot, arqs, cor) in enumerate(fontes):
            ts = [_tt(p) for p in arqs]
            for j, k in enumerate(("Tt_p50_s", "Tt_p95_s", "Tt_p99_s")):
                v = [t[k] for t in ts if t[k] is not None]
                if v:
                    ax.bar(j + (i - 1) * 0.27, statistics.mean(v), 0.25, yerr=statistics.stdev(v) if len(v) > 1 else 0, color=cor, label=rot if j == 0 else None, capsize=2)
        ax.set_xticks(range(3), ["percentil 50", "percentil 95", "percentil 99"])
        ax.set_title(dem(m))
        ax.set_ylabel(r"$L_{\mathrm{tx}}$ (s)")
    axs[0].legend(fontsize=7)
    return salvar(fig, "fig07_fabric_vs_simulador", saida)
