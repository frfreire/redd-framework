#!/usr/bin/env python3
"""Metodo integrado de dimensionamento e selecao (itens 3.3, 4.4 e 5.2 da revisao).

Entrada: dataset por REPLICACAO (CSV exportado por `exportar_dataset.py`, ou construido dos dados brutos) + os limiares do estudo.
Saida: por (protocolo, demanda) as fronteiras de viabilidade dos TRES criterios, juntas e separadas, com IC bootstrap da mediana por celula;
o fator limitante (qual criterio deixa de valer primeiro); e, para um alvo (n*, demanda*), os mecanismos candidatos a selecao.

Criterios (descritivos; ADR-0015, entrada-decisoes):
  CV1a  capacidade medida Theta_hat >= lambda_pico = (eta*P/W_janela) * demanda            (Theta_hat so existe se o teste de saturacao disparou)
  CV2   L_tx p95 <= L_max                                                                    (mediana entre replicacoes da celula)
  CV3   U_block_max <= U_max                                                                 (idem)
Cada criterio em cada (protocolo, n, demanda) tem estado PASS, FAIL ou INCERTO:
  CV2/CV3: PASS se o limite SUPERIOR do IC95% bootstrap da mediana ja cumpre o limiar; FAIL se o limite INFERIOR o viola; senao INCERTO.
  CV1a:    FAIL se Theta_hat < lambda_pico; PASS se a corrida NAO saturou com carga oferecida >= lambda_pico; senao INDETERMINADO.
Conjunto: PASS so se os tres forem PASS; FAIL se algum for FAIL; senao INCERTO. Fronteira n_max = maior n da grade em que o conjunto e PASS em TODOS
os n menores (observada, sem extrapolacao); `censurada` = a grade toda cumpre. Configuracoes EQUIVALENTES: so celulas com o mesmo (protocolo, n,
demanda, regime, enlace, T) entram em cada comparacao.

  metodo_viabilidade.py --dados experimentos/e1e2/resultados/dataset/e1t.csv experimentos/e1e2/resultados/dataset/cv2t.csv \\
      --lmax 2 5 10 --umax 0.5 0.7 0.9 --saida X.md [--alvo-n 400 --alvo-demanda 10]
"""
import argparse
import csv
import json
import sys
from pathlib import Path

import numpy as np

LAMBDA_B = 4.611111      # tx/s (calibrado; parametros-calibrados.yaml)
RAZAO_PICO = 10.0        # eta*P/W_janela da entrada (0,5 / 0,05)
CAMPOS_NUM = ("n", "mult", "Tb", "Cb", "ConfRate", "Ltx_p95", "U_block_max", "U_run_max", "Theta")


def carregar_csv(caminhos):
    """Linhas (dict) de um ou mais CSV de dataset; vazio/NA vira None."""
    out = []
    for c in caminhos:
        with open(c, encoding="utf-8", newline="") as f:
            for r in csv.DictReader(f):
                for k in CAMPOS_NUM:
                    if k in r:
                        r[k] = None if r[k] in ("", "NA", "None") else float(r[k])
                r["n"] = int(r["n"])
                r["mult"] = int(r["mult"])
                out.append(r)
    return out


def ic_mediana(v, rng, B=2000, alpha=0.05):
    """(mediana, limite inferior, limite superior) bootstrap percentil da mediana entre replicacoes."""
    v = np.asarray([x for x in v if x is not None], float)
    if len(v) == 0:
        return None
    if len(v) == 1:
        return float(v[0]), float(v[0]), float(v[0])
    med = np.median(rng.choice(v, size=(B, len(v)), replace=True), axis=1)
    return float(np.median(v)), float(np.percentile(med, 100 * alpha / 2)), float(np.percentile(med, 100 * (1 - alpha / 2)))


def estado_limiar(ic, limiar):
    if ic is None:
        return "SEM_DADO"
    _, lo, hi = ic
    return "PASS" if hi <= limiar else ("FAIL" if lo > limiar else "INCERTO")


def estado_cv1a(linhas_celula, linhas_n_d100, mult):
    """CV1a: capacidade medida a 100 x lambda_B (se saturou) contra lambda_pico = RAZAO_PICO * mult * lambda_B."""
    pico = RAZAO_PICO * mult * LAMBDA_B
    thetas = [l["Theta"] for l in linhas_n_d100 if l.get("Theta") is not None]
    if thetas:
        return "PASS" if float(np.median(thetas)) >= pico else "FAIL"
    # nao saturou a 100 x lambda_B: capacidade >= carga oferecida (100*lambda_B); decide so se o pico cabe nessa carga
    return "PASS" if pico <= 100 * LAMBDA_B else "INDETERMINADO"


def conjunto(*estados):
    if any(e == "FAIL" for e in estados):
        return "FAIL"
    if all(e == "PASS" for e in estados):
        return "PASS"
    return "INCERTO"


def analisar(linhas, lmax, umax, B=2000, semente=1):
    rng = np.random.default_rng(semente)
    base = [l for l in linhas if l.get("regime", "poisson") == "poisson" and l.get("W", "institucional") == "institucional"]
    protos = sorted({l["protocolo"] for l in base})
    mults = sorted({l["mult"] for l in base})
    ns = sorted({l["n"] for l in base})
    res = {}
    for p in protos:
        for m in mults:
            linhas_pm = [l for l in base if l["protocolo"] == p and l["mult"] == m]
            por_n = {}
            for n in ns:
                cel = [l for l in linhas_pm if l["n"] == n]
                if not cel:
                    continue
                d100 = [l for l in base if l["protocolo"] == p and l["n"] == n and l["mult"] == 100]
                l_ic = ic_mediana([l.get("Ltx_p95") for l in cel], rng, B)
                u_ic = ic_mediana([l.get("U_block_max") for l in cel], rng, B)
                por_n[n] = {"L_tx_p95": l_ic, "U_block_max": u_ic, "CV1a": estado_cv1a(cel, d100, m), "replicacoes": len(cel)}
            res[(p, m)] = por_n
    saida = {}
    for (p, m), por_n in res.items():
        for L in lmax:
            for U in umax:
                est, fr, limitante = {}, None, None
                for n in sorted(por_n):
                    c2 = estado_limiar(por_n[n]["L_tx_p95"], L)
                    c3 = estado_limiar(por_n[n]["U_block_max"], U)
                    c1 = por_n[n]["CV1a"]
                    est[n] = {"CV1a": c1, "CV2": c2, "CV3": c3, "conjunto": conjunto(c1, c2, c3)}
                ns_s = sorted(est)
                ate = None
                for n in ns_s:
                    if est[n]["conjunto"] != "PASS":
                        falhos = [k for k in ("CV1a", "CV2", "CV3") if est[n][k] != "PASS"]
                        limitante = {"n": n, "criterios_nao_PASS": falhos, "estados": {k: est[n][k] for k in falhos}}
                        break
                    ate = n
                saida[(p, m, L, U)] = {"n_max_observado": ate, "censurada": limitante is None, "limitante": limitante, "por_n": est}
    return res, saida


def candidatos(saida, n_alvo, mult_alvo, L, U):
    """Mecanismos candidatos para (n*, demanda*): os que cumprem os tres criterios EM n* (nao so ate n*), com a folga de L_tx p95 e de U."""
    out = []
    for (p, m, LL, UU), v in saida.items():
        if m == mult_alvo and LL == L and UU == U and n_alvo in v["por_n"]:
            e = v["por_n"][n_alvo]
            out.append((p, e["conjunto"], e))
    ordem = {"PASS": 0, "INCERTO": 1, "FAIL": 2}
    return sorted(out, key=lambda x: (ordem[x[1]], x[0]))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dados", nargs="+", required=True, help="CSV de dataset por replicacao (exportar_dataset.py); T e demais fatores devem ser iguais")
    ap.add_argument("--lmax", nargs="+", type=float, default=[2, 5, 10])
    ap.add_argument("--umax", nargs="+", type=float, default=[0.5, 0.7, 0.9])
    ap.add_argument("--bootstrap", type=int, default=2000)
    ap.add_argument("--alvo-n", type=int, default=None)
    ap.add_argument("--alvo-demanda", type=int, default=None)
    ap.add_argument("--saida", required=True)
    ap.add_argument("--json", default=None)
    a = ap.parse_args(argv)
    linhas = carregar_csv(a.dados)
    res, saida = analisar(linhas, a.lmax, a.umax, a.bootstrap)
    out = ["# Fronteiras de viabilidade: três critérios conjuntos, com IC bootstrap da mediana", "",
           "Dados: %s (%d réplicas). Mecânico, sem veredito. Estados: PASS / FAIL / INCERTO (IC 95%% bootstrap da mediana cruza o limiar) / INDETERMINADO (CV1a sem capacidade medida)." % (", ".join(Path(x).name for x in a.dados), len(linhas)), "",
           "| protocolo | demanda | L_max (s) | U_max | n_max conjunto (observado) | fator limitante no 1º n que falha | estados no 1º n que falha |", "|---|---|---|---|---|---|---|"]
    for (p, m, L, U), v in sorted(saida.items()):
        lim = v["limitante"]
        out.append("| %s | ×%d | %g | %g | %s | %s | %s |" % (p, m, L, U, ("%s%s" % (v["n_max_observado"], "+" if v["censurada"] else "")) if v["n_max_observado"] else "nenhum n",
                                                               ("n=%d: %s" % (lim["n"], ", ".join(lim["criterios_nao_PASS"]))) if lim else "—",
                                                               ", ".join("%s=%s" % kv for kv in lim["estados"].items()) if lim else "—"))
    if a.alvo_n and a.alvo_demanda:
        out += ["", "## Mecanismos candidatos para n* = %d, demanda ×%d·λ_B (L_max = %g s, U_max = %g)" % (a.alvo_n, a.alvo_demanda, a.lmax[0], a.umax[0]), "", "| protocolo | conjunto em n* | CV1a | CV2 | CV3 |", "|---|---|---|---|---|"]
        for p, est, e in candidatos(saida, a.alvo_n, a.alvo_demanda, a.lmax[0], a.umax[0]):
            out.append("| %s | %s | %s | %s | %s |" % (p, est, e["CV1a"], e["CV2"], e["CV3"]))
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    if a.json:
        Path(a.json).write_text(json.dumps({"%s|d%d|L%g|U%g" % k: {"n_max_observado": v["n_max_observado"], "censurada": v["censurada"], "limitante": v["limitante"],
                                                                    "por_n": {str(n): e for n, e in v["por_n"].items()}} for k, v in saida.items()}, indent=1, ensure_ascii=False), encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out[:14]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
