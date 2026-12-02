#!/usr/bin/env python3
"""Parecer MECANICO do E1 (sem veredito cientifico): cobertura, ANOVA fatorial (omega2, Holm), tabelas de Tb, Cb, ConfRate e do status de
saturacao por protocolo x n x demanda, e as limitacoes declaradas. Usa analisar.dataset com os cortes da EMENDA 2.

  parecer_e1.py --raiz resultados-e1e2/e1 --saida resultados-e1e2/e1/PARECER-MECANICO.md
"""
import argparse
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analise_lib as al  # noqa: E402
import analisar  # noqa: E402
import grade  # noqa: E402

PROTOS = ["pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"]


def media(linhas, chave):
    v = [l[chave] for l in linhas if l[chave] is not None]
    return (float(np.mean(v)), al.semiamplitude_ic(v), len(v)) if v else (None, None, 0)  # media e semiamplitude do IC 95% (t)


def tabela(linhas, titulo, metrica, filtro, linhas_por, colunas_por, fmt="%.3f"):
    L = ["### " + titulo, "", "| " + " | ".join([linhas_por[0]] + [str(c) for c in colunas_por[1]]) + " |",
         "|" + "---|" * (1 + len(colunas_por[1]))]
    for r in linhas_por[1]:
        cel = []
        for c in colunas_por[1]:
            sel = [l for l in linhas if filtro(l) and l[linhas_por[0]] == r and l[colunas_por[0]] == c]
            m, dp, n = media(sel, metrica)
            cel.append("NAO_MEDIDO" if m is None else (fmt % m + " ± " + fmt % dp))
        L.append("| %s | %s |" % (r, " | ".join(cel)))
    return L + [""]


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    params = yaml.safe_load(open(AQUI / "parametros-calibrados.yaml", encoding="utf-8"))
    pa = yaml.safe_load(open(AQUI / "parametros-analise-emenda2.yaml", encoding="utf-8"))
    corte = pa["corte_transiente_analise_s"]
    linhas, ausentes = analisar.dataset(a.raiz, "e1", params, corte)
    esperadas = 240 * params["replicacoes"]
    rel = analisar.resultados(a.raiz, "e1", params, corte)
    out = ["# PARECER MECÂNICO — E1 (escala e carga), 240 células", "",
           "Rotulado **mecânico**: tabelas, contagens e tamanhos de efeito; **nenhum veredito científico** (seleção, interpretação e conclusões são do humano).",
           "Pré-registro `PREREGISTRO.md` (SHA-256 `ebc141cb…`), emendas 1 e 2. Cortes de transiente da **emenda 2**: %s s." % corte, "",
           "## 1. Cobertura", "",
           "- Células concluídas: **%d de 240** (ausentes: %s)." % (240 - len(ausentes), ausentes or "nenhuma"),
           "- Réplicas esperadas: %d; **analisadas: %d** (réplica sem nenhum bloco após o corte do transiente fica fora; por protocolo: %s)." % (
               esperadas, len(linhas), dict(Counter(l["protocolo"] for l in linhas))),
           "- Trials travados (deadlock): 0 (E1 não tem ataque).", ""]
    out += ["## 2. ANOVA fatorial (Box-Cox, F de HC3, Holm; até 2ª ordem)", "",
            "ω² = tamanho do efeito sobre a variância total (não é o ω² parcial). `p_Holm` ajustado entre todos os termos da métrica. **Efeito grande não é conclusão**: é decomposição de variância.", ""]
    for m, v in rel["metricas"].items():
        if "efeitos" not in v:
            out.append("- **%s:** %s" % (m, v))
            continue
        out += ["**%s** (λ de Box-Cox = %.3f)" % (m, v["lambda_boxcox"]), "", "| termo | gl | F (HC3) | p (Holm) | ω² |", "|---|---|---|---|---|"]
        for k, e in list(v["efeitos"].items())[:8]:
            out.append("| %s | %d | %.1f | %.2g | %.3f |" % (k, e["gl"], e["F_HC3"], e["p_HC3_holm"], e["omega2"]))
        out.append("")
    ns = [4, 16, 64, 128]
    out += ["## 3. Tabelas (média ± semiamplitude do IC 95% da média (t de Student); regime Poisson; enlace institucional)", ""]
    base = lambda l: l["regime"] == "poisson" and l["W"] == "institucional"  # noqa: E731
    for mult in (1, 10, 100):
        out += tabela(linhas, "Tb — latência de finalização (s), demanda ×%d λ_B" % mult, "Tb",
                      lambda l, mult=mult: base(l) and l["mult"] == mult, ("protocolo", PROTOS), ("n", ns), "%.3f")
    for mult in (1, 100):
        out += tabela(linhas, "ConfRate (tx/s), demanda ×%d λ_B" % mult, "ConfRate",
                      lambda l, mult=mult: base(l) and l["mult"] == mult, ("protocolo", PROTOS), ("n", ns), "%.1f")
    out += tabela(linhas, "Cb — tráfego por bloco (MB), demanda ×10 λ_B", "Cb", lambda l: base(l) and l["mult"] == 10,
                  ("protocolo", PROTOS), ("n", ns), "%.4f")
    # status de saturacao
    out += ["### Status de saturação (ThetaStatus), todas as réplicas", "", "| protocolo | demanda | SATURATED | NOT_SATURATED | NOT_MEASURED |", "|---|---|---|---|---|"]
    for p in PROTOS:
        for mult in (1, 10, 100):
            c = Counter(l["ThetaStatus"] for l in linhas if l["protocolo"] == p and l["mult"] == mult)
            out.append("| %s | ×%d | %d | %d | %d |" % (p, mult, c["SATURATED"], c["NOT_SATURATED"], c["NOT_MEASURED"]))
    out += ["", "## 4. Declarações e limitações (não corrigidas)", "",
            "- **Casper e Parlia saturam já em 10·λ_B** (capacidade ~6,7 e ≤ 33 tx/s contra 46 e 461 tx/s oferecidos): nos níveis ≥ 10 a fila cresce sem limite e o Tt desses dois é dominado pela espera na fila. **Parlia com n ≥ 64 já fica abaixo da carga de 1·λ_B** (ConfRate 2,5 e 1,2 tx/s contra 4,6 oferecidos): a fila cresce mesmo na demanda mais baixa.",
            "- **r = %d** executado. **Alerta r > 30 para Casper e Parlia** (r necessário no piloto: %s): os intervalos de confiança das métricas de latência desses dois são mais largos que 5%% relativos." % (
                pa["r_executado"], {k: pa["r_necessario_piloto"][k] for k in ("pos_casper", "posa_parlia")}),
            "- **Corte do Casper provisório (600 s):** sem platô confiável no Welch (~10 blocos por réplica). **Parlia:** poucos blocos por réplica em n alto (n=128: ~25 blocos em 3000 s).",
            "- **ConfRate, Θ e U_run_max do registro** usam a janela da simulação (corte antigo, com transiente): para PBFT, HotStuff e Tendermint o ConfRate desta análise é **recalculado dos blocos** com o corte da emenda 2; Casper e Parlia usam o do registro. ThetaStatus não muda.",
            "- Tx de bloco abandonado não volta à fila; a fila é global; sem tráfego de difusão de transações; sem fechamento por tempo T. `sat_t` não é portável entre protocolos e cargas.",
            "- `-XX:hashCode=3` (decisão do humano): igualdade com `=2` verificada COM demanda; `BlockHashCode` não é reproduzível entre configurações.",
            "- **6 células (n=128, enlace institucional; PBFT d1, Tendermint d1 e d10) foram reexecutadas** com limite de 6 h porque o limite inicial (3600 s) era subdimensionado; mesma configuração e mesmo instrumento.",
            "- **Validação fora da faixa (n = 256, 400, 800), emenda 3:** executada (18 células, r = 10; PBFT, Tendermint e HotStuff). O metamodelo log-log de Tb **não passou**: MAPE 0,64–0,83 contra 0,10 e cobertura do IP 95% de 0,00–0,33 (`ANALISE-COMPLETA.md`). Logo o **n_max(λ) é extrapolação NÃO validada** e não é reportado como estimativa."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    Path(a.saida).with_suffix(".json").write_text(json.dumps(rel, indent=1, ensure_ascii=False), encoding="utf-8")
    print("parecer escrito: %d replicas analisadas" % len(linhas))


if __name__ == "__main__":
    main()
