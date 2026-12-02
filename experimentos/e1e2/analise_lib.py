"""Biblioteca estatistica do E1/E2 (plano-execucao-e1e2.md, passo 6). So numpy, scipy e statsmodels (versoes em requirements-analise.txt).

Funcoes (todas puras; `analisar.py` as chama e `test_analise.py` as confere contra efeitos plantados):
  welch_corte        corte do transiente pelo procedimento de Welch (media entre replicacoes + media movel)
  r_necessario       numero de replicacoes para precisao relativa eps do IC de nivel 1-alpha
  holm               ajuste de Holm
  anova_fatorial     ANOVA fatorial (soma de quadrados marginal, codificacao soma-zero) com F de HC3 e omega^2
  box_cox            transformacao de Box-Cox (lambda por maxima verossimilhanca)
  art                aligned rank transform (Wobbrock) por termo, com F da ANOVA nos postos alinhados
  games_howell       comparacoes par a par com variancias desiguais
  metamodelo_loglog  ajuste log-log e validacao fora da faixa (cobertura do IP e MAPE)
  n_max              inversao do metamodelo: maior n com a previsao <= limiar
  grade_limiares     CV1-CV3 descritivos: fracao das celulas que atende cada limiar (nenhum veredito)
"""
import itertools
import math

import numpy as np
from scipy import stats
import statsmodels.api as sm


# ------------------------------------------------------------------ transiente e replicacoes
def welch_corte(series, janela, tol=0.05, fracao_final=0.25):
    """Corte do transiente (em INDICES da serie). `series`: lista de arrays (uma por replicacao). Media entre replicacoes, media
    movel de Welch (janela w: pontos i<=w usam 2i-1 vizinhos; depois 2w+1 centrados) e o menor indice l tal que a media movel
    fica a <= tol (relativo) do platô (media dos ultimos `fracao_final`) em TODO i >= l. Devolve (l, platô, media_movel)."""
    m = min(len(s) for s in series)
    if m < 4 * janela + 4:
        raise ValueError("series curtas demais para a janela: %d < %d" % (m, 4 * janela + 4))
    y = np.mean([np.asarray(s[:m], float) for s in series], axis=0)
    ma = np.empty(m - janela)
    for i in range(m - janela):
        k = min(i, janela)
        ma[i] = y[i - k:i + k + 1].mean()
    plato = ma[int(len(ma) * (1 - fracao_final)):].mean()
    fora = np.where(np.abs(ma - plato) > tol * abs(plato))[0]
    return (int(fora[-1] + 1) if len(fora) else 0), float(plato), ma


def r_necessario(x, eps=0.05, alpha=0.05):
    """r = ceil((t_{1-alpha/2, n0-1} * s / (eps * |media|))^2) a partir de n0 replicacoes piloto (precisao RELATIVA eps)."""
    x = np.asarray(x, float)
    n0 = len(x)
    if n0 < 3:
        raise ValueError("precisa de >= 3 replicacoes piloto")
    m, s = x.mean(), x.std(ddof=1)
    if m == 0:
        return float("inf")
    t = stats.t.ppf(1 - alpha / 2, n0 - 1)
    return int(math.ceil((t * s / (eps * abs(m))) ** 2))


def semiamplitude_ic(x_ou_dp, n=None, alpha=0.05):
    """Semiamplitude do IC (1-alpha) da MEDIA: t_{1-alpha/2, n-1} * s / sqrt(n). Aceita a amostra (n=None) ou o desvio amostral `s` com `n` replicacoes.
    E o que todo "media ± x" das tabelas do estudo significa (NAO o desvio-padrao); n < 2 devolve 0,0."""
    if n is None:
        x = np.asarray(x_ou_dp, float)
        n, s = len(x), (float(x.std(ddof=1)) if len(x) > 1 else 0.0)
    else:
        s = float(x_ou_dp)
    if n < 2:
        return 0.0
    return float(stats.t.ppf(1 - alpha / 2, n - 1) * s / math.sqrt(n))


def holm(p):
    """Ajuste de Holm (passo descendente) dos p-valores; devolve na ordem original."""
    p = np.asarray(p, float)
    aj = np.full(len(p), np.nan)  # p indefinido (NaN) continua indefinido: nao entra na contagem nem herda o maximo acumulado
    ok = np.where(np.isfinite(p))[0]
    o = ok[np.argsort(p[ok], kind="stable")]
    m = len(o)
    maxi = 0.0
    for k, i in enumerate(o):
        maxi = max(maxi, (m - k) * p[i])
        aj[i] = min(1.0, maxi)
    return aj


# ------------------------------------------------------------------ transformacao e ANOVA
def box_cox(y):
    """Box-Cox por maxima verossimilhanca; exige y > 0. Devolve (y_transformado, lambda)."""
    y = np.asarray(y, float)
    if not np.all(y > 0):
        raise ValueError("Box-Cox exige y > 0")
    yt, lam = stats.boxcox(y)
    return yt, float(lam)


def _soma_zero(rotulos):
    """Colunas de contraste soma-zero (k-1) para um fator com k niveis."""
    niveis = sorted(set(rotulos))
    k = len(niveis)
    idx = {v: i for i, v in enumerate(niveis)}
    X = np.zeros((len(rotulos), k - 1))
    for r, v in enumerate(rotulos):
        i = idx[v]
        if i < k - 1:
            X[r, i] = 1.0
        else:
            X[r, :] = -1.0
    return X, niveis


def _termos(fatores, ordem):
    nomes = list(fatores)
    cols = {n: _soma_zero(fatores[n])[0] for n in nomes}
    termos = {}
    for o in range(1, ordem + 1):
        for comb in itertools.combinations(nomes, o):
            blocos = [cols[c] for c in comb]
            M = blocos[0]
            for b in blocos[1:]:
                M = np.einsum("ni,nj->nij", M, b).reshape(len(M), -1)
            termos["*".join(comb)] = M
    return termos


def anova_fatorial(y, fatores, ordem=2):
    """ANOVA fatorial com termos ate `ordem`. Soma de quadrados MARGINAL (cada termo contra o modelo cheio, tipo III em desenho
    balanceado coincide com o sequencial). Para cada termo: gl, SS, F classico, p, F de Wald com covariancia HC3, p_HC3 e omega^2
    (sobre a variancia TOTAL, nao a parcial) = (SS - gl*MSE) / (SS_total + MSE). Devolve dict termo -> dict e o MSE."""
    y = np.asarray(y, float)
    n = len(y)
    termos = _termos(fatores, ordem)
    X = np.column_stack([np.ones(n)] + list(termos.values()))
    cheio = sm.OLS(y, X).fit()
    mse = cheio.ssr / cheio.df_resid
    ss_tot = float(((y - y.mean()) ** 2).sum())
    robusto = sm.OLS(y, X).fit(cov_type="HC3")
    out, pos = {}, 1
    for nome, M in termos.items():
        k = M.shape[1]
        idx = list(range(pos, pos + k))
        pos += k
        keep = [i for i in range(X.shape[1]) if i not in idx]
        red = sm.OLS(y, X[:, keep]).fit()
        ss = float(red.ssr - cheio.ssr)
        f = (ss / k) / mse
        p = float(stats.f.sf(f, k, cheio.df_resid))
        R = np.zeros((k, X.shape[1]))
        for r, i in enumerate(idx):
            R[r, i] = 1.0
        w = robusto.wald_test(R, use_f=True, scalar=True)
        out[nome] = {"gl": k, "SS": ss, "F": float(f), "p": p, "F_HC3": float(w.statistic), "p_HC3": float(w.pvalue),
                     "omega2": float(max(0.0, (ss - k * mse) / (ss_tot + mse)))}
    return out, float(mse)


def art(y, fatores, ordem=2):
    """Aligned Rank Transform por termo: alinha y removendo todos os efeitos MENOS o do termo (estimados pelas medias das celulas
    do proprio termo), ordena os postos e roda a ANOVA no termo. Devolve dict termo -> {F, p}."""
    y = np.asarray(y, float)
    n = len(y)
    termos = _termos(fatores, ordem)
    X = np.column_stack([np.ones(n)] + list(termos.values()))
    res = (y - sm.OLS(y, X).fit().fittedvalues)  # residuo do modelo cheio
    out, pos = {}, 1
    for nome, M in termos.items():
        k = M.shape[1]
        beta_t = sm.OLS(y, X).fit().params[pos:pos + k]
        efeito = M @ beta_t
        pos += k
        postos = stats.rankdata(res + efeito)
        Xr = np.column_stack([np.ones(n)] + list(termos.values()))
        cheio = sm.OLS(postos, Xr).fit()
        idx = list(range(pos - k, pos))
        keep = [i for i in range(Xr.shape[1]) if i not in idx]
        red = sm.OLS(postos, Xr[:, keep]).fit()
        f = ((red.ssr - cheio.ssr) / k) / (cheio.ssr / cheio.df_resid)
        out[nome] = {"F": float(f), "p": float(stats.f.sf(f, k, cheio.df_resid))}
    return out


def games_howell(grupos):
    """Comparacoes par a par (Games-Howell). `grupos`: dict nome -> array. Devolve lista de (a, b, diff, p)."""
    nomes = list(grupos)
    res = []
    for a, b in itertools.combinations(nomes, 2):
        xa, xb = np.asarray(grupos[a], float), np.asarray(grupos[b], float)
        va, vb = xa.var(ddof=1) / len(xa), xb.var(ddof=1) / len(xb)
        if va + vb == 0:  # as duas variancias nulas: o teste nao esta definido (nunca um p numerico inventado)
            res.append((a, b, float(xa.mean() - xb.mean()), float("nan")))
            continue
        se = math.sqrt(va + vb)
        gl = (va + vb) ** 2 / (va ** 2 / (len(xa) - 1) + vb ** 2 / (len(xb) - 1))
        q = abs(xa.mean() - xb.mean()) / (se / math.sqrt(2))
        p = float(stats.studentized_range.sf(q, len(nomes), gl))
        res.append((a, b, float(xa.mean() - xb.mean()), p))
    return res


# ------------------------------------------------------------------ metamodelo
def metamodelo_loglog(X, y, X_val=None, y_val=None, alpha=0.05):
    """log y = b0 + sum b_j log x_j. X: (m, p) com colunas POSITIVAS (n, demanda...). Se X_val/y_val: previsao fora da faixa com
    intervalo de previsao 1-alpha: devolve cobertura (fracao dos y_val dentro do IP) e MAPE. Devolve dict."""
    X, y = np.asarray(X, float), np.asarray(y, float)
    A = sm.add_constant(np.log(X))
    ajuste = sm.OLS(np.log(y), A).fit()
    out = {"coef": ajuste.params.tolist(), "r2": float(ajuste.rsquared), "ajuste": ajuste}
    if X_val is not None:
        Av = sm.add_constant(np.log(np.asarray(X_val, float)), has_constant="add")
        pf = ajuste.get_prediction(Av).summary_frame(alpha=alpha)
        yv = np.asarray(y_val, float)
        lo, hi, mu = np.exp(pf["obs_ci_lower"].to_numpy()), np.exp(pf["obs_ci_upper"].to_numpy()), np.exp(pf["mean"].to_numpy())
        out["cobertura_ip"] = float(np.mean((yv >= lo) & (yv <= hi)))
        out["mape"] = float(np.mean(np.abs(mu - yv) / np.abs(yv)))
    return out


def n_max(coef, limiar, outros_log):
    """Inversao do metamodelo em n: coef = [b0, b_n, b_x2, ...]; `outros_log` = soma b_j*log(x_j) das demais colunas. Maior n real
    com a previsao <= limiar (b_n > 0). Se b_n <= 0 nao ha teto: devolve inf."""
    b0, bn = coef[0], coef[1]
    if bn <= 0:
        return float("inf")
    return float(math.exp((math.log(limiar) - b0 - outros_log) / bn))


def grade_limiares(valores, limiares):
    """CV1-CV3 descritivos: para cada limiar, a fracao das celulas com valor <= limiar. Nao ha veredito."""
    v = np.asarray(valores, float)
    return {float(l): float(np.mean(v <= l)) for l in limiares}
