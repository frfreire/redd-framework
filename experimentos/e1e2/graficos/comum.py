"""Utilitarios comuns dos graficos do experimento E1/E2 (matplotlib; sem veredito: so desenha o que esta nos dados).

Carregamento: `carregar(bateria, raiz_dados)` usa `analisar.dataset` (metricas por replicacao apos o corte do transiente da emenda 2) e
guarda um cache em `<raiz_dados>/.cache-graficos-<bateria>.pkl` (refeito se o manifesto da bateria for mais novo).
"""
import math
import pickle
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402
import yaml  # noqa: E402

AQUI = Path(__file__).resolve().parent
E1E2 = AQUI.parent
sys.path.insert(0, str(E1E2))
import analisar  # noqa: E402

# Okabe-Ito (seguro para daltonismo) por protocolo, e rotulos
COR = {"pbft": "#0072B2", "tendermint": "#009E73", "hotstuff": "#D55E00", "pos_casper": "#CC79A7", "posa_parlia": "#E69F00"}
MARCA = {"pbft": "o", "tendermint": "s", "hotstuff": "^", "pos_casper": "D", "posa_parlia": "v"}
NOME = {"pbft": "pBFT", "tendermint": "Tendermint", "hotstuff": "HotStuff", "pos_casper": "PoS (Casper FFG)", "posa_parlia": "PoSA (Parlia)"}
LB = r"\lambda_{\mathrm{B}}"


def dem(m):
    """Rotulo do nivel de demanda em notacao do artigo."""
    return r"$\bar{\lambda} = %s$" % (LB if m == 1 else r"%d\,%s" % (m, LB))
BFT = ["pbft", "tendermint", "hotstuff"]
TODOS = ["pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"]
NS_E1 = [4, 16, 64, 128]


def estilo():
    plt.rcParams.update({"figure.dpi": 110, "savefig.dpi": 160, "font.size": 9, "axes.grid": True, "grid.alpha": 0.25, "axes.spines.top": False,
                         "axes.spines.right": False, "legend.frameon": False, "axes.titlesize": 10, "figure.constrained_layout.use": True})


def params():
    with open(E1E2 / "parametros-calibrados.yaml", encoding="utf-8") as f:
        return yaml.safe_load(f)


def corte():
    with open(E1E2 / "parametros-analise-emenda2.yaml", encoding="utf-8") as f:
        return yaml.safe_load(f)["corte_transiente_analise_s"]


def carregar(bateria, raiz_dados):
    """Linhas (uma por replicacao) da bateria; cache em pickle. Devolve [] se a bateria nao existe em `raiz_dados`."""
    d = Path(raiz_dados) / {"e1": "e1", "e1t": "e1t", "e2": "e2", "cv2": "cv2", "cv2t": "cv2t", "validacao": "validacao",
                            "sensibilidade": "sensibilidade", "fabric_cmp": "fabric_cmp"}[bateria]
    if not d.exists():  # sem os dados brutos: usa o dataset por replicacao versionado (resultados/dataset/<bateria>.csv, Git LFS)
        import dados
        return dados.carregar(bateria)
    cache = Path(raiz_dados) / (".cache-graficos-%s.pkl" % bateria)
    man = d / "manifesto.jsonl"
    if cache.exists() and man.exists() and cache.stat().st_mtime > man.stat().st_mtime:
        return pickle.loads(cache.read_bytes())
    linhas, _ = analisar.dataset(str(d), bateria, params(), corte())
    cache.write_bytes(pickle.dumps(linhas))
    return linhas


def ic95(v):
    """Media e semi-largura do IC 95% (t de Student) de uma amostra; (nan, nan) se vazia."""
    v = np.asarray([x for x in v if x is not None and not (isinstance(x, float) and math.isnan(x))], float)
    if len(v) == 0:
        return float("nan"), float("nan")
    if len(v) == 1:
        return float(v[0]), 0.0
    from scipy import stats
    return float(v.mean()), float(stats.t.ppf(0.975, len(v) - 1) * v.std(ddof=1) / math.sqrt(len(v)))


def serie(linhas, proto, metrica, por="n", **filtros):
    """{x: (media, ic)} de `metrica` por `por`, filtrando por campos exatos (ex.: mult=10, regime='poisson', W='institucional')."""
    g = {}
    for l in linhas:
        if l["protocolo"] == proto and all(l.get(k) == v for k, v in filtros.items()) and l.get(metrica) is not None:
            g.setdefault(l[por], []).append(l[metrica])
    return {x: ic95(v) for x, v in sorted(g.items())}


def mediana_serie(linhas, proto, metrica, por="n", **filtros):
    """{x: (mediana, q25, q75)} entre replicacoes (para metricas de cauda, onde a media nao representa)."""
    g = {}
    for l in linhas:
        if l["protocolo"] == proto and all(l.get(k) == v for k, v in filtros.items()) and l.get(metrica) is not None:
            g.setdefault(l[por], []).append(l[metrica])
    return {x: (float(np.median(v)), float(np.percentile(v, 25)), float(np.percentile(v, 75))) for x, v in sorted(g.items())}


def linha_ic(ax, s, proto, rotulo=None, ls="-"):
    if not s:
        return
    xs = list(s)
    m = np.array([s[x][0] for x in xs])
    h = np.array([s[x][1] for x in xs])
    ax.plot(xs, m, ls, color=COR[proto], marker=MARCA[proto], ms=4, lw=1.4, label=rotulo or NOME[proto])
    ax.fill_between(xs, m - h, m + h, color=COR[proto], alpha=0.18, lw=0)


def eixo_n(ax, ns, log=True):
    ax.set_xscale("log", base=2)
    ax.set_xticks(ns)
    ax.set_xticklabels([str(n) for n in ns])
    ax.minorticks_off()
    ax.set_xlabel(r"$n$ (validadores)")


def salvar(fig, nome, saida):
    """Grava PNG e SVG em `saida`; devolve o caminho do PNG."""
    from matplotlib.ticker import FuncFormatter, LogLocator, NullFormatter, ScalarFormatter
    virg = FuncFormatter(lambda v, _p: ("%g" % v).replace(".", ","))
    for ax in fig.get_axes():
        if ax.get_label() == "<colorbar>":
            ax.yaxis.set_major_formatter(virg)
            continue
        if ax.get_yscale() == "linear" and isinstance(ax.yaxis.get_major_formatter(), ScalarFormatter):
            ax.yaxis.set_major_formatter(virg)
        elif ax.get_yscale() == "log":
            lo, hi = ax.get_ylim()
            # faixa estreita (menos de duas potencias de 10 visiveis): rotula 1, 2 e 5 x 10^k em decimal
            if math.floor(math.log10(hi)) - math.ceil(math.log10(lo)) < 1:
                ax.yaxis.set_major_locator(LogLocator(base=10, subs=(1.0, 2.0, 5.0)))
                ax.yaxis.set_major_formatter(virg)
                ax.yaxis.set_minor_formatter(NullFormatter())
    out = Path(saida)
    out.mkdir(parents=True, exist_ok=True)
    png = out / (nome + ".png")
    fig.savefig(png)
    fig.savefig(out / (nome + ".svg"))
    plt.close(fig)
    return png


def aviso_sem_dados(nome, motivo):
    print("  [pulado] %s: %s" % (nome, motivo))
    return None
