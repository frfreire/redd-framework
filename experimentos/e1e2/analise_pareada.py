#!/usr/bin/env python3
"""Item 3.4 da revisao: adequacao dos procedimentos estatisticos ao COMPARTILHAMENTO DE SEMENTES, com analise pareada e com blocagem.

Fato do desenho: a semente de uma replicacao e `base + n*1000 + trial`. Logo, celulas com o mesmo n compartilham as sementes de cada trial
entre protocolos, niveis de demanda, regimes e enlaces: a replicacao i de PBFT e a de Tendermint (mesmo n) usam a mesma semente. Se a
semente governa o mesmo ruido nos dois (latencias de rede), as respostas sao CORRELACIONADAS e os testes de amostras independentes (Welch, ANOVA
sem bloco, ART, Games-Howell) ficam mal calibrados. Este script mede isso e refaz as comparacoes com PAREAMENTO e com BLOCAGEM por semente.

  analise_pareada.py --dados experimentos/e1e2/resultados/dataset/e1t.csv --saida X.md

(A) Correlacao entre protocolos, por condicao (n, demanda, regime, enlace), dos desvios por trial da media da celula (Spearman, 29 pares).
(B) Comparacao par a par de protocolos: Welch (independente) x t pareado x Wilcoxon, com Holm; mede quantas conclusoes mudam.
(C) ANOVA fatorial com e sem BLOCO de semente (bloco = n x trial): efeito de protocolo (F, omega2) nos dois modelos.
"""
import argparse
import csv
import itertools
import sys
from pathlib import Path

import warnings

import numpy as np
from scipy import stats

warnings.filterwarnings("ignore")  # statsmodels avisa de matriz singular em termos constantes (ex.: HotStuff Cb)

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analise_lib as al  # noqa: E402

PROTOS = ["pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"]


def carregar(c):
    with open(c, encoding="utf-8", newline="") as f:
        linhas = list(csv.DictReader(f))
    for l in linhas:
        l["n"], l["mult"] = int(l["n"]), int(l["mult"])
        l["trial"] = int(l["rep"].rsplit("-t", 1)[1])
        for k in ("Tb", "Cb", "ConfRate"):
            l[k] = float(l[k])
    return linhas


def por_condicao(linhas, metrica):
    """{(n, mult, regime, W): {protocolo: vetor por trial}} apenas com trials presentes em todos os protocolos da condicao."""
    g = {}
    for l in linhas:
        g.setdefault((l["n"], l["mult"], l["regime"], l["W"]), {}).setdefault(l["protocolo"], {})[l["trial"]] = l[metrica]
    out = {}
    for k, d in g.items():
        out[k] = d
    return out


def correlacoes(linhas, metrica):
    cond = por_condicao(linhas, metrica)
    rhos, ps = [], []
    for k, d in cond.items():
        for a, b in itertools.combinations([p for p in PROTOS if p in d], 2):
            ts = sorted(set(d[a]) & set(d[b]))
            x, y = np.array([d[a][t] for t in ts]), np.array([d[b][t] for t in ts])
            if len(ts) >= 10 and x.std() > 0 and y.std() > 0:
                r, p = stats.spearmanr(x, y)
                rhos.append(r)
                ps.append(p)
    return np.array(rhos), np.array(ps)


def comparar_pares(linhas, metrica):
    """Para cada condicao e par de protocolos: p de Welch (independente), t pareado e Wilcoxon; Holm dentro da familia (todas as comparacoes)."""
    cond = por_condicao(linhas, metrica)
    reg = []
    for k, d in cond.items():
        for a, b in itertools.combinations([p for p in PROTOS if p in d], 2):
            ts = sorted(set(d[a]) & set(d[b]))
            x, y = np.array([d[a][t] for t in ts]), np.array([d[b][t] for t in ts])
            if len(ts) < 10 or (x.std() == 0 and y.std() == 0):
                continue
            pw = stats.ttest_ind(x, y, equal_var=False).pvalue
            dif = x - y
            pp = stats.ttest_rel(x, y).pvalue if dif.std() > 0 else (1.0 if dif.mean() == 0 else 0.0)
            try:
                pwx = stats.wilcoxon(dif).pvalue if np.any(dif != 0) else 1.0
            except ValueError:
                pwx = 1.0
            reg.append((k, a, b, pw, pp, pwx))
    if not reg:
        return None
    hw = al.holm([r[3] for r in reg])
    hp = al.holm([r[4] for r in reg])
    hx = al.holm([r[5] for r in reg])
    sig_w, sig_p, sig_x = hw < 0.05, hp < 0.05, hx < 0.05
    return {"comparacoes": len(reg), "welch": int(sig_w.sum()), "pareado": int(sig_p.sum()), "wilcoxon": int(sig_x.sum()),
            "welch_sim_pareado_nao": int((sig_w & ~sig_p).sum()), "pareado_sim_welch_nao": int((sig_p & ~sig_w).sum())}


def anova_com_sem_bloco(linhas, metrica):
    """Efeito de protocolo em ANOVA (Box-Cox) sem bloco e com bloco de semente (n x trial). Usa so os fatores que variam."""
    import statsmodels.api as sm
    import statsmodels.formula.api as smf
    import pandas as pd
    df = pd.DataFrame([{"y": l[metrica], "protocolo": l["protocolo"], "n": str(l["n"]), "mult": str(l["mult"]), "regime": l["regime"], "W": l["W"],
                        "bloco": "%d-%d" % (l["n"], l["trial"])} for l in linhas])
    df = df[df["y"] > 0]
    df["yt"] = al.box_cox(df["y"].to_numpy())[0]
    base = "yt ~ C(protocolo) * C(n) + C(protocolo) * C(mult) + C(regime) + C(W)"
    out = {}
    for nome, f in (("sem bloco", base), ("com bloco de semente", base + " + C(bloco)")):
        m = smf.ols(f, data=df).fit()
        t = sm.stats.anova_lm(m, typ=2)
        ss = t.loc["C(protocolo)", "sum_sq"]
        out[nome] = {"F": float(t.loc["C(protocolo)", "F"]), "gl_res": int(m.df_resid), "R2": float(m.rsquared), "omega2_prot": float((ss - t.loc["C(protocolo)", "df"] * m.mse_resid) / (t["sum_sq"].sum() + m.mse_resid))}
    return out


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dados", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    linhas = carregar(a.dados)
    out = ["# Análise com compartilhamento de sementes: pareamento e blocagem (item 3.4)", "",
           "Dados: `%s` (%d réplicas). Semente = base + n·1000 + trial: o trial i de cada protocolo, no mesmo n, usa a **mesma semente**. Mecânico, sem veredito." % (Path(a.dados).name, len(linhas)), "",
           "## (A) Correlação entre protocolos (Spearman, desvio por trial; uma por condição e par de protocolos)", "",
           "| métrica | pares×condições | mediana de ρ | fração com p < 0,05 | fração com ρ > 0,5 |", "|---|---|---|---|---|"]
    for m in ("Tb", "Cb", "ConfRate"):
        r, p = correlacoes(linhas, m)
        if len(r):
            out.append("| %s | %d | %.3f | %.1f%% | %.1f%% |" % (m, len(r), float(np.nanmedian(r)), 100 * np.mean(p < 0.05), 100 * np.mean(r > 0.5)))
    out += ["", "Leitura: ρ ≈ 0 e fração de p < 0,05 próxima de 5% indicam que a mesma semente **não** induz dependência apreciável entre protocolos (os fluxos aleatórios de cada protocolo divergem); "
            "ρ alto indica que os testes de amostras independentes devem ser substituídos pelos pareados.", "",
            "## (B) Comparações par a par de protocolos: independente (Welch) × pareado (t e Wilcoxon), Holm sobre toda a família", "",
            "| métrica | comparações | significativas (Welch) | significativas (t pareado) | significativas (Wilcoxon) | Welch sim / pareado não | pareado sim / Welch não |", "|---|---|---|---|---|---|---|"]
    for m in ("Tb", "Cb", "ConfRate"):
        r = comparar_pares(linhas, m)
        if r:
            out.append("| %s | %d | %d | %d | %d | %d | %d |" % (m, r["comparacoes"], r["welch"], r["pareado"], r["wilcoxon"], r["welch_sim_pareado_nao"], r["pareado_sim_welch_nao"]))
    out += ["", "## (C) ANOVA fatorial (Box-Cox) com e sem BLOCO de semente (n × trial): efeito de protocolo", "", "| métrica | modelo | F do protocolo | gl resíduo | R² | ω² do protocolo |", "|---|---|---|---|---|---|"]
    for m in ("Tb", "Cb", "ConfRate"):
        try:
            res = anova_com_sem_bloco(linhas, m)
            for nome, v in res.items():
                out.append("| %s | %s | %.1f | %d | %.4f | %.3f |" % (m, nome, v["F"], v["gl_res"], v["R2"], v["omega2_prot"]))
        except Exception as e:  # noqa: BLE001
            out.append("| %s | NAO_ANALISADA: %s | | | | |" % (m, type(e).__name__))
    out += ["", "Os scripts de análise **pareada** (B) e **com blocagem** (C) estão neste arquivo; o `analisar_completo.py` (ART, Games–Howell, Holm) trata as réplicas como independentes e deve ser lido com a ressalva de (A)."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out[5:12]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
