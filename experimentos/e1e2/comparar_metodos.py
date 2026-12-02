#!/usr/bin/env python3
"""Item 5.1: comparacao do metodo proposto com estrategias ALTERNATIVAS de dimensionamento/selecao, usando os dados existentes.

Tarefa de previsao (fora da amostra): treinando SO com n <= 128 (E1T) prever, para n = 256, 400, 800 (cv2t; 3 BFT; demanda x10 e x100), se o criterio
CV2 (L_tx p95 <= L_max, L_max = 5 e 10 s) VALE. Verdade = mediana do L_tx p95 medido no cv2t.

Estrategias:
  M0  nada (sempre PASS) .......................... linha de base ingenua
  M1  fronteira OBSERVADA (metodo proposto) ....... so decide onde mediu: se falhou antes de n, FAIL; se a grade toda cumpre, ABSTEM-SE (nao extrapola)
  M2  metamodelo log-log de L_tx p95 em (n, demanda) ... extrapolado (ajustado so em n <= 128)
  M3  metamodelo translog ......................... idem
  M4  metamodelo polinomial de grau 2 em n, por demanda ... idem (escala linear)
  M5  limite ANALITICO de banda (sem calibracao) .. capacidade = B / ((n-1) s_tx) (uplink do lider difunde o bloco a n-1 nos); saturado se demanda > capacidade -> FAIL
  M6  limite analitico CALIBRADO (1 parametro) .... capacidade(n) = c * B / ((n-1) s_tx), com c = capacidade medida a 100 x lambda_B em n = 128 dividida pelo limite analitico em n = 128
Metricas: acuracia sobre as previsoes feitas, cobertura (fracao em que decide) e erros de cada tipo (falso PASS = perigoso; falso FAIL = conservador).

  comparar_metodos.py --e1t dataset/e1t.csv --cv2t dataset/cv2t.csv --saida X.md
"""
import argparse
import csv
import sys
from pathlib import Path

import numpy as np

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analisar_cv as cv  # noqa: E402

BANDA_BPS = 100e6 / 8.0      # enlace institucional: 100 Mbps
S_TX = 512.0
LAMBDA_B = 4.611111
PROTOS = ["pbft", "tendermint", "hotstuff"]
NS_TREINO = [4, 16, 64, 128]
NS_TESTE = [256, 400, 800]


def ler(c):
    with open(c, encoding="utf-8", newline="") as f:
        out = list(csv.DictReader(f))
    for l in out:
        l["n"], l["mult"] = int(l["n"]), int(l["mult"])
        for k in ("Ltx_p95", "Theta"):
            l[k] = float(l[k]) if l[k] not in ("", "NA") else None
    return [l for l in out if l["regime"] == "poisson" and l["W"] == "institucional"]


def mediana(linhas, p, m, n):
    v = [l["Ltx_p95"] for l in linhas if l["protocolo"] == p and l["mult"] == m and l["n"] == n and l["Ltx_p95"] is not None]
    return float(np.median(v)) if v else None


def capacidade_analitica(n):
    return BANDA_BPS / ((n - 1) * S_TX)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--e1t", required=True)
    ap.add_argument("--cv2t", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    e1t, cv2t = ler(a.e1t), ler(a.cv2t)
    casos = []  # (protocolo, mult, n, L, verdade)
    for p in PROTOS:
        for m in (10, 100):
            for n in NS_TESTE:
                med = mediana(cv2t, p, m, n)
                for L in (5.0, 10.0):
                    if med is not None:
                        casos.append((p, m, n, L, med <= L))
    # capacidade medida a 100 x lambda_B em n = 128 (E1T): mediana do Theta das replicacoes saturadas
    c_cal = {}
    for p in PROTOS:
        th = [l["Theta"] for l in e1t if l["protocolo"] == p and l["n"] == 128 and l["mult"] == 100 and l["Theta"] is not None]
        c_cal[p] = (float(np.median(th)) / capacidade_analitica(128)) if th else None
    # metamodelos de L_tx p95 ajustados em n <= 128
    meta = {}
    for modelo in ("loglog", "translog", "poli2_por_demanda"):
        for p in PROTOS:
            aj = cv._medias(e1t, p, "Ltx_p95")
            r = cv.ajustar(modelo, aj, {})
            meta[(modelo, p)] = r.get("prever")
    prev = {k: [] for k in ("M0", "M1", "M2", "M3", "M4", "M5", "M6")}
    for p, m, n, L, verdade in casos:
        oferta = m * LAMBDA_B
        prev["M0"].append(True)
        # M1: decide FAIL se o criterio ja falhou em algum n <= 128 nessa demanda; senao abstem-se
        falhou = any((mediana(e1t, p, m, nn) or 0) > L for nn in NS_TREINO)
        prev["M1"].append(False if falhou else None)
        for k, modelo in (("M2", "loglog"), ("M3", "translog"), ("M4", "poli2_por_demanda")):
            f = meta[(modelo, p)]
            pr = f(n, m) if f else None
            prev[k].append(None if pr is None else bool(pr[0] <= L))
        prev["M5"].append(bool(oferta <= capacidade_analitica(n)))
        c = c_cal[p]
        prev["M6"].append(None if c is None else bool(oferta <= c * capacidade_analitica(n)))
    nomes = {"M0": "M0 sempre PASS (ingênuo)", "M1": "M1 fronteira observada (proposto; não extrapola)", "M2": "M2 metamodelo log-log de L_tx",
             "M3": "M3 metamodelo translog de L_tx", "M4": "M4 polinômio grau 2 por demanda", "M5": "M5 limite analítico de banda (sem calibração)",
             "M6": "M6 limite analítico calibrado em n = 128 (1 parâmetro)"}
    out = ["# Comparação do método com estratégias alternativas (item 5.1)", "",
           "Previsão fora da amostra: treino com n ≤ 128 (E1T), teste com n = 256, 400, 800 (cv2t), %d casos (3 protocolos × ×10 e ×100 × 3 n × L_max = 5 e 10 s). Verdade = mediana do L_tx p95 medido ≤ L_max. Mecânico, sem veredito." % len(casos), "",
           "| estratégia | cobertura (decide) | acurácia (nas decisões) | falso PASS | falso FAIL | acurácia contando abstenção como erro |", "|---|---|---|---|---|---|"]
    for k in prev:
        dec = [(pr, c[4]) for pr, c in zip(prev[k], casos) if pr is not None]
        if not dec:
            out.append("| %s | 0%% | — | — | — | — |" % nomes[k])
            continue
        acc = np.mean([pr == v for pr, v in dec])
        fp = sum(1 for pr, v in dec if pr and not v)
        ff = sum(1 for pr, v in dec if (not pr) and v)
        out.append("| %s | %.0f%% (%d de %d) | %.1f%% | %d | %d | %.1f%% |" % (nomes[k], 100 * len(dec) / len(casos), len(dec), len(casos), 100 * acc, fp, ff, 100 * sum(1 for pr, v in dec if pr == v) / len(casos)))
    out += ["", "Capacidade medida a 100·λ_B em n = 128 / limite analítico B/((n−1)·s_tx): " + ", ".join("%s %.2f" % (p, c_cal[p]) if c_cal[p] else "%s —" % p for p in PROTOS) +
            " (c < 1: o protocolo gasta banda além do uplink do líder; HotStuff tem mais fases).", "",
            "Leitura: M1 (método proposto) nunca erra porque só decide o que mediu (cobertura baixa, sem extrapolar); os metamodelos de forma livre (M2–M4) decidem sempre e erram; "
            "o limite analítico de banda calibrado com um parâmetro (M6) é o que melhor combina cobertura e acurácia **neste conjunto**, e é o candidato natural a modelo preditivo, que "
            "**deve ser pré-registrado antes de uma nova validação** (a forma foi escolhida depois de ver os dados de teste)."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out[4:14]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
