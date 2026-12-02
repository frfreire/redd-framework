#!/usr/bin/env python3
"""Criterios de viabilidade DESCRITIVOS e metamodelos candidatos (emenda 4; sem veredito cientifico).

  CV1a  Theta_hat >= lambda_pico, com lambda_pico = lambda_barra * eta*P/W_janela (ADR-0010 PI-09a; razao = 10 na entrada).
  CV2   L_tx p95 <= L_max   (so em corridas com `-tt.csv`: bateria cv2 e sensibilidade)
  CV3   U_block_max <= U_max
  Fronteira n_max OBSERVADA (sem extrapolacao): maior n da grade ate o qual a mediana entre replicacoes cumpre o limiar em TODOS os n
  menores, por protocolo e demanda.
  Metamodelos candidatos de Tb: loglog, translog, por_demanda (n por nivel de demanda), todos validados fora da faixa; NENHUM e escolhido aqui.

  analisar_cv.py --raiz-e1 R --raiz-cv2 R --raiz-val R --corte C.yaml --saida X.json
"""
import argparse
import json
import sys
from pathlib import Path

import numpy as np
import statsmodels.api as sm
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analisar  # noqa: E402

BFT = ("pbft", "tendermint", "hotstuff")
MODELOS = ("loglog", "translog", "por_demanda", "poli2_por_demanda")


def _feat(modelo, n, m):
    ln, lm = np.log(n), np.log(m)
    if modelo == "loglog":
        return [1.0, ln, lm]
    if modelo == "translog":
        return [1.0, ln, lm, ln * ln, ln * lm]
    if modelo == "poli2_por_demanda":  # escala LINEAR (sem log): Tb = a + b n + c n^2 por nivel de demanda (entrega limitada por banda)
        return [1.0, float(n), float(n) ** 2]
    return [1.0, ln]  # por_demanda: um ajuste por nivel de demanda


def _medias(linhas, proto, metrica):
    d = {}
    for l in linhas:
        if l["protocolo"] == proto and l["regime"] == "poisson" and l["W"] == "institucional" and l.get(metrica) is not None:
            d.setdefault((l["n"], l["mult"]), []).append(l[metrica])
    return {k: float(np.mean(v)) for k, v in d.items()}


def ajustar(modelo, aj, vv, alpha=0.05):
    """Ajusta log y nos pontos `aj` {(n, m): y}; preve os pontos `vv`. Devolve cobertura do IP, MAPE e a funcao `prever`."""
    por_m = modelo in ("por_demanda", "poli2_por_demanda")
    lin = modelo == "poli2_por_demanda"
    chaves = sorted({k[1] for k in aj}) if por_m else [None]
    ajustes = {}
    for m in chaves:
        g = [(k, y) for k, y in aj.items() if m is None or k[1] == m]
        X = np.array([_feat(modelo, *k) for k, _ in g])
        if X.shape[0] <= X.shape[1]:
            return {"estado": "NAO_MEDIDO", "motivo": "pontos de ajuste insuficientes para %d parametros" % X.shape[1]}
        ajustes[m] = sm.OLS(np.array([y for _, y in g]) if lin else np.log([y for _, y in g]), X).fit()

    def prever(n, m):
        a = ajustes.get(m if por_m else None)
        if a is None:
            return None
        pf = a.get_prediction(np.array([_feat(modelo, n, m)])).summary_frame(alpha=alpha)
        f = (lambda v: float(v)) if lin else (lambda v: float(np.exp(v)))
        return f(pf["mean"].iloc[0]), f(pf["obs_ci_lower"].iloc[0]), f(pf["obs_ci_upper"].iloc[0])

    out = {"parametros": int(sum(len(a.params) for a in ajustes.values())), "prever": prever}
    pts = []
    for (n, m), y in sorted(vv.items()):
        p = prever(n, m)
        if p is not None:
            pts.append((n, m, y) + p)
    if pts:
        out["cobertura_ip95"] = float(np.mean([lo <= y <= hi for _, _, y, _, lo, hi in pts]))
        out["mape"] = float(np.mean([abs(mu - y) / abs(y) for _, _, y, mu, _, _ in pts]))
        out["pontos_validacao"] = len(pts)
    return out


def n_max_modelo(prever, m, limiar, nmin, nmax=1e7):
    """Maior n (grade geometrica) com a previsao media <= limiar ANTES da primeira ultrapassagem; inf se nunca ultrapassa; None se ja
    ultrapassa em nmin."""
    ultimo = None
    for n in np.geomspace(nmin, nmax, 400):
        p = prever(n, m)
        if p is None:
            return None
        if p[0] > limiar:
            return ultimo
        ultimo = float(n)
    return float("inf")


def candidatos(e1, val, entrada, metrica="Tb"):
    lim = entrada["B_regras"]["limiares_descritivos"]
    out = {}
    for proto in BFT:
        aj, vv = _medias(e1, proto, metrica), _medias(val, proto, metrica)
        if not aj:
            out[proto] = {"estado": "NAO_MEDIDO", "motivo": "sem dados de ajuste"}
            continue
        nmin = min(k[0] for k in aj)
        nval = max([k[0] for k in vv] or [0])
        out[proto] = {}
        for mod in MODELOS:
            r = ajustar(mod, aj, vv)
            if "estado" in r:
                out[proto][mod] = r
                continue
            prever = r.pop("prever")
            ok = r.get("pontos_validacao", 0) > 0 and r["mape"] <= lim["MAPE_max"]
            r["mape_max"] = lim["MAPE_max"]
            r["mape_dentro_do_limiar"] = bool(ok)
            r["n_max"] = {}
            for L in lim["L_max_s"]:
                for m in (1, 10, 100):
                    x = n_max_modelo(prever, m, L, nmin)
                    # a validacao so tem demanda x10 e x100: d1 nunca e "validado"
                    r["n_max"]["%gs|d%d" % (L, m)] = {"n_max": x, "dentro_da_faixa_validada": bool(ok and m in (10, 100) and x is not None and nmin <= x <= nval)}
            out[proto][mod] = r
    return out


def cv1a(linhas, params, entrada):
    """Theta_hat (mediana do Theta das replicacoes SATURATED a 100 lambda_B, enlace institucional) contra lambda_pico = rho*mult*lambda_B."""
    rp = entrada["B_regras"]["razao_pico_media"]
    rho = rp["eta"] / rp["W_janela_sobre_P"]
    lam = params["lambda_B_tps"]
    res = []
    for proto in sorted({l["protocolo"] for l in linhas}):
        for n in sorted({l["n"] for l in linhas if l["protocolo"] == proto}):
            ths = [l["Theta"] for l in linhas if l["protocolo"] == proto and l["n"] == n and l["W"] == "institucional"
                   and l["regime"] == "poisson" and l["mult"] == 100 and l["Theta"] is not None]
            th = float(np.median(ths)) if ths else None
            res.append({"protocolo": proto, "n": n, "theta_hat": th, "theta_nota": None if th is not None else "NAO_SATUROU (capacidade maior que a carga de 100 lambda_B; nao e NAO_MEDIDO)",
                        "replicacoes_saturadas": len(ths),
                        "lambda_pico": {"d%d" % m: rho * m * lam for m in (1, 10, 100)},
                        "theta_ge_lambda_pico": {"d%d" % m: (None if th is None else bool(th >= rho * m * lam)) for m in (1, 10, 100)}})
    return {"razao_pico_media": rho, "lambda_B_tps": lam, "linhas": res}


def fronteira_observada(linhas, campo, limiares, protos):
    """Por protocolo e demanda: mediana de `campo` por n e o maior n da grade tal que a mediana cumpre o limiar em ESSE n e em todos os menores."""
    out = {}
    for proto in protos:
        for m in (1, 10, 100):
            med = {}
            for l in linhas:
                if l["protocolo"] == proto and l["mult"] == m and l["W"] == "institucional" and l["regime"] == "poisson" and l.get(campo) is not None:
                    med.setdefault(l["n"], []).append(l[campo])
            med = {n: float(np.median(v)) for n, v in sorted(med.items())}
            if not med:
                out["%s|d%d" % (proto, m)] = "NAO_MEDIDO"
                continue
            fr = {}
            for L in limiares:
                ate = None
                for n, v in med.items():
                    if v > L:
                        break
                    ate = n
                fr["%g" % L] = ate
                fr["%g_censurado" % L] = bool(ate == list(med)[-1])  # a grade nao viola o limiar: o n_max real e >= este n
            out["%s|d%d" % (proto, m)] = {"mediana_por_n": med, "n_max_observado": fr}
    return out


def _tem(raiz, bateria):
    """Ha dados da bateria: diretorio bruto OU dataset versionado (dados.py)."""
    import dados
    return Path(raiz).exists() or (dados.DATASET / (bateria + ".csv")).exists()


def reforco(raiz, params, corte):
    """Casper e Parlia com r grande: Welch por celula (fim do transiente = maior corte confiavel) e r necessario (precisao 5%) por metrica,
    com o corte do Welch e com o corte provisorio da emenda 2. Mecanico: nao altera nenhum parametro ja usado."""
    import grade
    import analise_lib as al
    out = {}
    cels = grade.celulas("reforco", grade.carregar_entrada())
    for proto in sorted({c["protocolo"] for c in cels}):
        feitas = [c for c in cels if c["protocolo"] == proto and (Path(raiz) / c["id"] / ".ok").exists()]
        dur = params["duracao_por_protocolo"][proto]
        wel = {c["id"]: analisar.welch_celula(Path(raiz) / c["id"], dur) for c in feitas}
        ok = [w["tempo_s"] for w in wel.values() if w.get("estado") == "OK"]
        item = {"celulas_concluidas": len(feitas), "celulas_com_welch_confiavel": len(ok), "corte_provisorio_emenda2_s": corte[proto]}
        item["corte_welch_maximo_s"] = max(ok) if ok else None
        for rotulo, c0 in (("com_corte_emenda2", corte[proto]), ("com_corte_welch", max(ok) if ok else None)):
            if c0 is None:
                item["r_necessario_" + rotulo] = "NAO_MEDIDO (Welch nao confiavel em nenhuma celula)"
                continue
            linhas, _ = analisar.dataset(raiz, "reforco", params, {proto: c0})
            por = {}
            for l in linhas:
                if l["protocolo"] == proto:
                    for m in ("Tb", "Cb", "ConfRate"):
                        por.setdefault((l["celula"], m), []).append(l[m])
            rs = {}
            for (cid, m), v in por.items():
                if len(v) >= 3:
                    rs.setdefault(m, []).append(al.r_necessario(v, analisar.PRECISAO))
            item["r_necessario_" + rotulo] = {m: {"max": max(v), "mediana": float(np.median(v)), "celulas": len(v)} for m, v in rs.items()}
        out[proto] = item
    return out


def relatorio(raiz_e1, raiz_cv2, raiz_val, corte, params, entrada, raiz_ref=None, raiz_e1t=None, raiz_cv2t=None):
    e1, aus1 = analisar.dataset(raiz_e1, "e1", params, corte)
    val, ausv = analisar.dataset(raiz_val, "validacao", params, corte)
    # CV1a (Poisson, 100 lambda_B) usa tambem os n = 256, 400, 800 da validacao
    lim = entrada["B_regras"]["limiares_descritivos"]
    rel = {"e1_ausentes": aus1, "validacao_ausentes": ausv, "candidatos_Tb": candidatos(e1, val, entrada),
           "CV1a": cv1a(e1 + val, params, entrada), "CV3_fronteira_U_block_max": fronteira_observada(e1 + val, "U_block_max", lim["U_max"], BFT)}
    if raiz_cv2 and _tem(raiz_cv2, "cv2"):
        cv2, auscv = analisar.dataset(raiz_cv2, "cv2", params, corte)
        rel["cv2_ausentes"] = auscv
        rel["CV2_fronteira_Ltx_p95"] = fronteira_observada(cv2, "Ltx_p95", lim["L_max_s"], BFT)
    else:
        rel["CV2_fronteira_Ltx_p95"] = "NAO_MEDIDO (bateria cv2 nao executada)"
    if raiz_e1t and raiz_cv2t and _tem(raiz_e1t, "e1t") and _tem(raiz_cv2t, "cv2t"):
        # com T (emenda 7): E1T cobre n = 4..128 (r = 29) e cv2t n = 256, 400, 800 (r = 10); sem T: cv2 (r = 10)
        e1t, a1 = analisar.dataset(raiz_e1t, "e1t", params, corte)
        c2t, a2 = analisar.dataset(raiz_cv2t, "cv2t", params, corte)
        sem = rel_sem_t = None
        if raiz_cv2 and _tem(raiz_cv2, "cv2"):
            sem, _ = analisar.dataset(raiz_cv2, "cv2", params, corte)
        rel["com_T"] = {"ausentes": a1 + a2,
                        "CV2_fronteira_Ltx_p95_com_T": fronteira_observada(e1t + c2t, "Ltx_p95", lim["L_max_s"], BFT),
                        "Ltx_p95_mediana_sem_T_vs_com_T": {
                            "%s|d%d|n%d" % (p, m, n): {"sem_T": float(np.median([l["Ltx_p95"] for l in sem if l["protocolo"] == p and l["mult"] == m and l["n"] == n and l["Ltx_p95"] is not None] or [np.nan])) if sem else None,
                                                       "com_T": float(np.median([l["Ltx_p95"] for l in c2t if l["protocolo"] == p and l["mult"] == m and l["n"] == n and l["Ltx_p95"] is not None] or [np.nan]))}
                            for p in BFT for m in (10, 100) for n in (256, 400, 800)}}
    if raiz_ref and Path(raiz_ref).exists():
        rel["reforco_casper_parlia"] = reforco(raiz_ref, params, corte)
    return rel


def renderizar(rel):
    """Markdown MECANICO (tabelas; nenhuma conclusao)."""
    L = ["# ANALISE CV (mecanica) — metamodelos candidatos, CV1a, fronteiras observadas, reforco", "",
         "Sem veredito. **Nenhum metamodelo foi escolhido.** Fronteiras = maior n da grade com a mediana dentro do limiar em todos os n menores (sem extrapolacao); `_censurado` = a grade inteira cumpre. L_tx p95 e censurado a direita sob saturacao (so tx finalizadas): subestimado.", "",
         "## Metamodelos candidatos de Tb (ajuste no E1, validacao em n = 256, 400, 800)", "",
         "| protocolo | modelo | parametros | pontos val. | cobertura IP95 | MAPE | MAPE <= 0,10 |", "|---|---|---|---|---|---|---|"]
    for p, ms in rel["candidatos_Tb"].items():
        for m, v in ms.items():
            if "estado" in v:
                L.append("| %s | %s | %s |" % (p, m, v))
            else:
                L.append("| %s | %s | %d | %d | %.2f | %.3f | %s |" % (p, m, v["parametros"], v.get("pontos_validacao", 0), v.get("cobertura_ip95", float("nan")), v.get("mape", float("nan")), v["mape_dentro_do_limiar"]))
    L += ["", "## CV1a: Theta_hat (Poisson, 100 lambda_B) contra lambda_pico = 10 x demanda x lambda_B", "",
          "| protocolo | n | Theta_hat (tx/s) | replicacoes saturadas | Theta >= pico x1 | x10 | x100 |", "|---|---|---|---|---|---|---|"]
    for l in rel["CV1a"]["linhas"]:
        g = l["theta_ge_lambda_pico"]
        L.append("| %s | %d | %s | %d | %s | %s | %s |" % (l["protocolo"], l["n"], "NAO_SATUROU" if l["theta_hat"] is None else "%.1f" % l["theta_hat"], l["replicacoes_saturadas"], g["d1"], g["d10"], g["d100"]))
    for titulo, chave, un in (("CV2: L_tx p95 (s) — mediana por n e n_max observado", "CV2_fronteira_Ltx_p95", "L_max s = 2 / 5 / 10"),
                              ("CV3: U_block_max — mediana por n e n_max observado", "CV3_fronteira_U_block_max", "U_max = 0,5 / 0,7 / 0,9")):
        L += ["", "## " + titulo + " (" + un + ")", ""]
        d = rel[chave]
        if isinstance(d, str):
            L.append(d)
            continue
        L += ["| protocolo|demanda | mediana por n | n_max observado (limiares na ordem) |", "|---|---|---|"]
        for k, v in d.items():
            if isinstance(v, str):
                L.append("| %s | %s | |" % (k, v))
            else:
                L.append("| %s | %s | %s |" % (k, ", ".join("%s: %.3g" % (n, x) for n, x in v["mediana_por_n"].items()),
                                               ", ".join("%s%s" % (v["n_max_observado"][lim], "+" if v["n_max_observado"][lim + "_censurado"] else "") for lim in [x for x in v["n_max_observado"] if not x.endswith("_censurado")])))
    if "com_T" in rel:
        L += ["", "## Com T = 2 s (emenda 7): fronteira n_max OBSERVADA do L_tx p95, n = 4..800 (E1T r = 29 para n <= 128; cv2t r = 10 para n >= 256); L_max = 2 / 5 / 10 s", "",
              "Celulas ausentes: %s" % (rel["com_T"]["ausentes"] or "nenhuma"), "", "| protocolo|demanda | mediana por n | n_max observado |", "|---|---|---|"]
        for k, v in rel["com_T"]["CV2_fronteira_Ltx_p95_com_T"].items():
            if isinstance(v, str):
                L.append("| %s | %s | |" % (k, v))
            else:
                L.append("| %s | %s | %s |" % (k, ", ".join("%s: %.3g" % (n, x) for n, x in v["mediana_por_n"].items()),
                                               ", ".join("%s%s" % (v["n_max_observado"][lim], "+" if v["n_max_observado"][lim + "_censurado"] else "") for lim in [x for x in v["n_max_observado"] if not x.endswith("_censurado")])))
        L += ["", "### L_tx p95 (s), mediana: sem T (cv2) contra com T (cv2t), mesmas sementes", "", "| protocolo|demanda|n | sem T | com T |", "|---|---|---|"]
        for k, v in rel["com_T"]["Ltx_p95_mediana_sem_T_vs_com_T"].items():
            L.append("| %s | %s | %s |" % (k, "NAO_MEDIDO" if v["sem_T"] is None or v["sem_T"] != v["sem_T"] else "%.3g" % v["sem_T"], "NAO_MEDIDO" if v["com_T"] != v["com_T"] else "%.3g" % v["com_T"]))
    if "reforco_casper_parlia" in rel:
        L += ["", "## Reforco de r (Casper e Parlia, r = 500): r necessario (precisao 5%) e fim do transiente por Welch", ""]
        for p, v in rel["reforco_casper_parlia"].items():
            L += ["**%s** — %d celulas, Welch confiavel em %d; corte da emenda 2 = %s s; corte Welch maximo = %s s" % (p, v["celulas_concluidas"], v["celulas_com_welch_confiavel"], v["corte_provisorio_emenda2_s"], v["corte_welch_maximo_s"]), ""]
            for k in ("r_necessario_com_corte_emenda2", "r_necessario_com_corte_welch"):
                L.append("- %s: %s" % (k, v[k]))
            L.append("")
    return chr(10).join(L) + chr(10)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz-e1", required=True)
    ap.add_argument("--raiz-cv2", default=None)
    ap.add_argument("--raiz-val", required=True)
    ap.add_argument("--raiz-e1t", default=None, help="E1 com T (n = 4..128)")
    ap.add_argument("--raiz-cv2t", default=None, help="cv2 com T (n = 256, 400, 800)")
    ap.add_argument("--raiz-ref", default=None, help="bateria reforco (Casper e Parlia com r grande)")
    ap.add_argument("--corte", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    import grade
    entrada = grade.carregar_entrada()
    params = yaml.safe_load(open(AQUI / "parametros-calibrados.yaml", encoding="utf-8"))
    corte = yaml.safe_load(open(a.corte, encoding="utf-8"))["corte_transiente_analise_s"]
    rel = relatorio(a.raiz_e1, a.raiz_cv2, a.raiz_val, corte, params, entrada, a.raiz_ref, a.raiz_e1t, a.raiz_cv2t)
    Path(a.saida).write_text(json.dumps(rel, indent=1, ensure_ascii=False, default=str), encoding="utf-8")
    Path(a.saida).with_suffix(".md").write_text(renderizar(rel), encoding="utf-8")
    print("analise CV escrita em", a.saida)
    return 0


if __name__ == "__main__":
    sys.exit(main())
