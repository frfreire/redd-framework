#!/usr/bin/env python3
"""Analise completa MECANICA do E1/E2/validacao (passo 6 do plano; sem veredito cientifico): ART (com Holm entre termos), Games-Howell
(com Holm entre pares) entre protocolos, metamodelo log-log por protocolo ajustado no E1 e VALIDADO fora da faixa (n = 256, 400, 800),
n_max(lambda) por inversao e a grade descritiva de limiares (L_max, U_max, MAPE_max).

  analisar_completo.py --bateria e2 --raiz resultados-e1e2/e2 --corte parametros-analise-emenda2.yaml --saida X.json
  analisar_completo.py --bateria e1 --raiz resultados-e1e2/e1 --raiz-val resultados-e1e2/validacao --corte ... --saida X.json
"""
import argparse
import json
import sys
from pathlib import Path

import numpy as np
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analise_lib as al  # noqa: E402
import analisar  # noqa: E402

METRICAS = ("Tb", "Cb", "ConfRate")
BFT = ("pbft", "tendermint", "hotstuff")


def art_holm(linhas, metrica, fatores):
    y = np.array([l[metrica] for l in linhas], float)
    fat = {f: np.array([str(l[f]) for l in linhas]) for f in fatores}
    res = al.art(y, fat, ordem=2)
    aj = al.holm([v["p"] for v in res.values()])
    return {k: {"F": v["F"], "p": v["p"], "p_holm": float(a)} for (k, v), a in zip(res.items(), aj)}


def gh_holm(linhas, metrica, fator):
    """Games-Howell entre os niveis de `fator` (diferenca em unidades da metrica) + Holm sobre os p dos pares."""
    grupos = {}
    for l in linhas:
        grupos.setdefault(str(l[fator]), []).append(l[metrica])
    grupos = {k: v for k, v in grupos.items() if len(v) >= 2}
    if len(grupos) < 2:
        return []
    pares = al.games_howell(grupos)
    aj = al.holm([p for _, _, _, p in pares])
    return [{"a": a, "b": b, "diff": d, "p": p, "p_holm": float(h)} for (a, b, d, p), h in zip(pares, aj)]


def testes(linhas, bateria):
    fatores = analisar.FATORES_DA_BATERIA[bateria]
    out = {"fatores": fatores, "art": {}, "games_howell_protocolo": {}}
    for m in METRICAS:
        y = np.array([l[m] for l in linhas], float)
        if not np.all(np.isfinite(y)):
            out["art"][m] = {"estado": "NAO_ANALISADA", "motivo": "valores nao finitos"}
            continue
        out["art"][m] = art_holm(linhas, m, fatores)
        out["games_howell_protocolo"][m] = gh_holm(linhas, m, "protocolo")
    if bateria == "e2":  # phi dentro de cada protocolo
        out["games_howell_phi_por_protocolo"] = {
            m: {p: gh_holm([l for l in linhas if l["protocolo"] == p], m, "phi") for p in sorted({l["protocolo"] for l in linhas})}
            for m in METRICAS}
    return out


def medias_por_celula(linhas, proto, metrica):
    """(n, mult) -> media da metrica entre replicacoes (Poisson, enlace institucional): a unidade do metamodelo."""
    d = {}
    for l in linhas:
        if l["protocolo"] == proto and l["regime"] == "poisson" and l["W"] == "institucional":
            d.setdefault((l["n"], l["mult"]), []).append(l[metrica])
    return {k: float(np.mean(v)) for k, v in d.items()}


def travadas(raiz, bateria):
    """Contagem de replicacoes travadas (-travado.flag) por protocolo|phi, nas celulas concluidas."""
    import grade
    from collections import Counter
    c = Counter()
    if not Path(raiz).exists():  # sem os brutos: tabela exportada (so existe para o E2; nas demais baterias nao houve travamento)
        import csv
        import dados
        f = dados.DATASET / "e2_travadas.csv"
        if bateria == "e2" and f.exists():
            for r in csv.DictReader(f.open(encoding="utf-8")):
                c["%s|%g" % (r["protocolo"], float(r["phi"]))] += int(r["travadas"])
        return dict(sorted(c.items()))
    for cel in grade.celulas(bateria, grade.carregar_entrada()):
        d = Path(raiz) / cel["id"]
        if (d / ".ok").exists():
            c["%s|%g" % (cel["protocolo"], cel["phi"])] += len(list(d.glob("*-travado.flag")))
    return dict(sorted(c.items()))


def metamodelos(e1, val, entrada, metrica="Tb"):
    """Ajuste log-log de `metrica` em (n, mult) por protocolo BFT com o E1; validacao com os pontos de `val` (fora da faixa);
    n_max(lambda) por inversao para cada L_max da entrada. Sem veredito: so cobertura, MAPE e se MAPE <= MAPE_max."""
    lim = entrada["B_regras"]["limiares_descritivos"]
    out = {}
    for proto in BFT:
        aj = medias_por_celula(e1, proto, metrica)
        if len(aj) < 4:
            out[proto] = {"estado": "NAO_MEDIDO", "motivo": "menos de 4 celulas no ajuste"}
            continue
        X = [list(k) for k in aj]
        y = list(aj.values())
        vv = medias_por_celula(val, proto, metrica) if val else {}
        Xv = [list(k) for k in vv] or None
        yv = list(vv.values()) or None
        r = al.metamodelo_loglog(X, y, Xv, yv)
        coef = r["coef"]
        item = {"coef_b0_bn_bmult": coef, "r2_ajuste": r["r2"], "pontos_ajuste": len(aj),
                "pontos_validacao": len(vv) if vv else 0}
        if vv:
            item.update({"cobertura_ip95": r["cobertura_ip"], "mape": r["mape"], "mape_max": lim["MAPE_max"],
                         "mape_dentro_do_limiar": bool(r["mape"] <= lim["MAPE_max"]),
                         "validacao": {"%d|%d" % k: v for k, v in sorted(vv.items())}})
        else:
            item["validacao"] = "NAO_MEDIDO (bateria de validacao ausente)"
        # n_max so vale como estimativa se o metamodelo foi validado fora da faixa dentro do MAPE_max; senao e extrapolacao NAO validada
        item["n_max_validado"] = False  # preenchido abaixo: so vale dentro da faixa de n coberta (ajuste + validacao)
        item["n_max"] = {"%gs" % L: {"d%d" % m: al.n_max(coef, L, coef[2] * np.log(m)) for m in (1, 10, 100)}
                         for L in lim["L_max_s"]}
        nmax_v = max([k[0] for k in vv] or [0])
        nmin = min(k[0] for k in aj)
        item["n_max_faixa_validada"] = [nmin, nmax_v]
        item["n_max_validado"] = {L: {m: bool(vv) and item.get("mape_dentro_do_limiar", False) and nmin <= x <= nmax_v for m, x in d.items()}
                                  for L, d in item["n_max"].items()}
        out[proto] = item
    return out


def limiares(e1, entrada):
    """CV1-CV3 descritivos: fracao das celulas com Tb medio <= L_max e das replicacoes com U_run_max <= U_max, por protocolo."""
    lim = entrada["B_regras"]["limiares_descritivos"]
    out = {}
    for proto in sorted({l["protocolo"] for l in e1}):
        ls = [l for l in e1 if l["protocolo"] == proto]
        celulas = {}
        for l in ls:
            celulas.setdefault(l["celula"], []).append(l["Tb"])
        u = [l["U_run_max"] for l in ls if l["U_run_max"] is not None]
        out[proto] = {"L_max_s": al.grade_limiares([float(np.mean(v)) for v in celulas.values()], lim["L_max_s"]),
                      "U_max": al.grade_limiares(u, lim["U_max"]) if u else "NAO_MEDIDO", "celulas": len(celulas)}
    return out


def renderizar(rel):
    """Markdown MECANICO do relatorio (tabelas e contagens; nenhuma conclusao)."""
    L = ["# ANALISE COMPLETA (mecanica) — %s" % rel["bateria"].upper(), "",
         "Sem veredito cientifico. Replicacoes analisadas: **%d**; celulas ausentes: %s; replicacoes sem bloco apos o corte do transiente (fora da analise, nao sao deadlock): %s." % (
             rel["replicacoes_analisadas"], rel["celulas_ausentes"] or "nenhuma", rel["replicacoes_sem_bloco_apos_corte"]), "",
         "## ART (por termo) com Holm entre os termos da metrica", ""]
    for m, v in rel["testes"]["art"].items():
        if "estado" in v:
            L.append("- **%s:** %s" % (m, v))
            continue
        L += ["**%s**" % m, "", "| termo | F | p | p (Holm) |", "|---|---|---|---|"]
        L += ["| %s | %.1f | %.2g | %.2g |" % (k, x["F"], x["p"], x["p_holm"]) for k, x in sorted(v.items(), key=lambda kv: -kv[1]["F"])]
        L.append("")
    L += ["## Games-Howell entre protocolos (diferenca a - b na unidade da metrica; p de Games-Howell e com Holm sobre os pares)", ""]
    for m, pares in rel["testes"]["games_howell_protocolo"].items():
        L += ["**%s**" % m, "", "| a | b | a - b | p | p (Holm) |", "|---|---|---|---|---|"]
        L += ["| %s | %s | %.4g | %.2g | %.2g |" % (x["a"], x["b"], x["diff"], x["p"], x["p_holm"]) for x in pares]
        L.append("")
    if "games_howell_phi_por_protocolo" in rel["testes"]:
        L += ["## Games-Howell entre niveis de phi, dentro de cada protocolo", ""]
        for m, porp in rel["testes"]["games_howell_phi_por_protocolo"].items():
            L += ["**%s**" % m, "", "| protocolo | phi a | phi b | a - b | p (Holm) |", "|---|---|---|---|---|"]
            L += ["| %s | %s | %s | %.4g | %.2g |" % (p, x["a"], x["b"], x["diff"], x["p_holm"]) for p, ps in porp.items() for x in ps]
            L.append("")
    L += ["## Declaracoes (limites desta analise)", "",
          "- **Replicacoes travadas (deadlock) ficam FORA dos testes** (nao tem Tb/Cb): contagem por protocolo|phi: %s. Os testes valem so para as replicacoes que finalizaram blocos (vies de sobrevivencia sob ataque; a fracao travada e o resultado principal e esta no parecer do E2)." % rel["replicacoes_travadas"],
          "- **Sementes comuns:** o simulador usa `semente = base + n*1000 + trial`; celulas com o mesmo n compartilham as sementes de cada trial (entre protocolos, demanda, regime e enlace; no E2 todas). ANOVA, ART e Games-Howell tratam as replicacoes como independentes e nao pareadas; **nao foi verificado** se os fluxos aleatorios dos protocolos sao distintos. Os p-valores podem estar mal calibrados.",
          "- **Games-Howell entre protocolos** junta todas as celulas (n, demanda, regime, enlace, phi): a variancia do grupo inclui o efeito dos demais fatores. O `p (Holm)` aplica Holm por cima do p de Games-Howell (que ja controla o FWER): correcao dupla, conservadora.",
          "- **ConfRate:** BFT = recalculado dos blocos em [t0, ultimo bloco]; Casper e Parlia = o do registro (janela da simulacao). Comparar protocolos nessa metrica mistura janelas diferentes.",
          "- **omega2** e sobre a variancia total (nao o parcial). Metamodelo: so os tres BFT, Poisson, enlace institucional.",
          "- **Nao implementados (declarados):** CV1a (Theta >= lambda_pico) e a fronteira n_max em funcao de U_max (so ha n_max para L_max). A `grade de limiares` usa a **media de Tb por celula** como SUBSTITUTO do CV2 (L_tx p95, que nao e calculado).", ""]
    if "metamodelo_Tb" in rel:
        L += ["## Metamodelo log-log de Tb (ajuste no E1, validacao fora da faixa)", "",
              "| protocolo | b_n | b_demanda | R2 ajuste | pontos val. | cobertura IP95 | MAPE | MAPE<=limiar | n_max dentro da faixa validada |", "|---|---|---|---|---|---|---|---|---|"]
        for p, v in rel["metamodelo_Tb"].items():
            if "coef_b0_bn_bmult" not in v:
                L.append("| %s | %s |" % (p, v))
                continue
            L.append("| %s | %.3f | %.3f | %.3f | %d | %s | %s | %s | %s |" % (p, v["coef_b0_bn_bmult"][1], v["coef_b0_bn_bmult"][2], v["r2_ajuste"],
                     v["pontos_validacao"], "%.2f" % v["cobertura_ip95"] if "cobertura_ip95" in v else "NAO_MEDIDO",
                     "%.3f" % v["mape"] if "mape" in v else "NAO_MEDIDO", v.get("mape_dentro_do_limiar", "NAO_MEDIDO"),
                     "%d de %d (faixa de n %s)" % (sum(x for d in v["n_max_validado"].values() for x in d.values()), sum(len(d) for d in v["n_max_validado"].values()), v["n_max_faixa_validada"])))
        L += ["", "`n_max(lambda)` (inversao do metamodelo) so e estimativa quando o metamodelo foi validado fora da faixa dentro do MAPE_max; do contrario e extrapolacao NAO validada (valores no JSON).", "",
              "## Grade descritiva de limiares (E1)", "", "| protocolo | fracao das celulas com Tb<=2/5/10 s | fracao das replicacoes com U_run_max<=0,5/0,7/0,9 |", "|---|---|---|"]
        for p, v in rel["limiares_descritivos"].items():
            L.append("| %s | %s | %s |" % (p, " / ".join("%.2f" % x for x in v["L_max_s"].values()),
                                          " / ".join("%.2f" % x for x in v["U_max"].values()) if isinstance(v["U_max"], dict) else v["U_max"]))
    return chr(10).join(L) + chr(10)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--bateria", required=True, choices=["e1", "e1t", "e2", "validacao", "cv2", "cv2t", "requorum", "reforco"])
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--raiz-val", default=None, help="so com --bateria e1: raiz da bateria de validacao (n=256,400,800)")
    ap.add_argument("--corte", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    import grade
    entrada = grade.carregar_entrada()
    params = yaml.safe_load(open(AQUI / "parametros-calibrados.yaml", encoding="utf-8"))
    corte = yaml.safe_load(open(a.corte, encoding="utf-8"))["corte_transiente_analise_s"]
    excl = []
    linhas, ausentes = analisar.dataset(a.raiz, a.bateria, params, corte, excl)
    rel = {"bateria": a.bateria, "replicacoes_analisadas": len(linhas), "celulas_ausentes": ausentes,
           "replicacoes_travadas": travadas(a.raiz, a.bateria),
           "replicacoes_sem_bloco_apos_corte": {"total": len(excl), "por_protocolo_phi": {"%s|%g" % k: v for k, v in sorted(__import__("collections").Counter((x["protocolo"], x["phi"]) for x in excl).items())}},
           "testes": testes(linhas, a.bateria)}
    if a.bateria == "e1":
        val, aus_v = (analisar.dataset(a.raiz_val, "validacao", params, corte) if a.raiz_val else ([], ["bateria nao executada"]))
        rel["validacao_celulas_ausentes"] = aus_v
        rel["metamodelo_Tb"] = metamodelos(linhas, val, entrada)
        rel["limiares_descritivos"] = limiares(linhas, entrada)
    Path(a.saida).write_text(json.dumps(rel, indent=1, ensure_ascii=False), encoding="utf-8")
    Path(a.saida).with_suffix(".md").write_text(renderizar(rel), encoding="utf-8")
    print("analise completa %s: %d replicacoes; celulas ausentes: %d" % (a.bateria, len(linhas), len(ausentes)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
