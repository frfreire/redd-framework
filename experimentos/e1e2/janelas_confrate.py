#!/usr/bin/env python3
"""Itens 2.1 e 2.2 da revisao: consistencia das janelas de medicao e taxa de confirmacao.

Compara, por protocolo, tres definicoes de ConfRate sobre as mesmas replicacoes:
  registro      janela da SIMULACAO ([t0 antigo, fim]; inclui parte do transiente)
  ultimo_bloco  metodo anterior da analise: tx em [t0 corte, instante do ultimo bloco] / (ultimo bloco - t0)
  corrigido     tx em [t0 corte, fim da janela] / (fim - t0)  (uniforme nos 5 protocolos; ver analisar.dataset)
e lista, por metrica, QUAL janela cada uma usa (tabela de janelas).

  janelas_confrate.py --raiz resultados-e1e2/e1 --bateria e1 --saida X.md
"""
import argparse
import sys
from pathlib import Path

import numpy as np
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import dados  # noqa: E402

PROTOS = ["pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"]


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", default=None, help="diretorio com <bateria>.csv (padrao: dataset versionado) ou raiz dos dados brutos")
    ap.add_argument("--bateria", default="e1")
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    linhas = dados.carregar(a.bateria, a.raiz)
    out = ["# Janelas de medição e taxa de confirmação (itens 2.1 e 2.2)", "",
           "Bateria `%s`, %d réplicas. Mecânico, sem veredito." % (a.bateria, len(linhas)), "",
           "## Janela usada por cada métrica", "",
           "| métrica | janela | corte do transiente | observação |", "|---|---|---|---|",
           "| Tb, Cb | blocos finalizados em t ≥ corte da emenda 2 até o fim | emenda 2 (PBFT 48, Tendermint 32, HotStuff 39, Parlia 16, Casper 600 s) | uniforme nos 5 protocolos |",
           "| ConfRate (**corrigido**) | tx dos blocos finalizados em [corte, fim da janela] / (fim − corte) | emenda 2 | uniforme nos 5 protocolos; `fim` = último evento da simulação (`WindowEnd_s`) |",
           "| ConfRate (registro) | `-demanda.csv`: [t0 da simulação, fim] | t0 antigo (PBFT 5, Tendermint 4, HotStuff 7, Casper 435, Parlia 240 s) | inclui parte do transiente; mantido só para comparação |",
           "| Θ e `ThetaStatus` | inclinação de Q(t) na **2ª metade** da janela [t0 da simulação, fim] | t0 antigo | a 2ª metade começa depois de qualquer corte da emenda 2 (PBFT 77,5 s > 48; HotStuff 78,5 > 39; Tendermint 77 > 32; Casper 1717,5 > 600; Parlia 720 > 16): **sem contaminação pelo transiente** |",
           "| U_run_max | máximo sobre nós da ocupação em [t0 da simulação, fim] | t0 antigo | **inclui parte do transiente** (viés, declarado) |",
           "| U_block_max | por bloco, máximo sobre nós | — | sem janela de transiente (por bloco) |", "",
           "## Efeito da janela e do instante final sobre o ConfRate (mediana entre réplicas das razões)", "",
           "| protocolo | n réplicas | registro / corrigido | último-bloco / corrigido | maior desvio do último-bloco (%) | maior desvio do registro (%) |", "|---|---|---|---|---|---|"]
    for p in PROTOS:
        ls = [l for l in linhas if l["protocolo"] == p and l["ConfRate"] > 0]
        if not ls:
            continue
        rr = np.array([l["ConfRate_registro"] / l["ConfRate"] for l in ls if l["ConfRate_registro"] > 0])
        ru = np.array([l["ConfRate_ultimo_bloco"] / l["ConfRate"] for l in ls])
        out.append("| %s | %d | %.3f | %.4f | %.2f | %.2f |" % (p, len(ls), float(np.median(rr)) if len(rr) else float("nan"), float(np.median(ru)),
                                                              100.0 * float(np.max(np.abs(ru - 1))), 100.0 * float(np.max(np.abs(rr - 1))) if len(rr) else float("nan")))
    out += ["", "Leitura: `último-bloco / corrigido` > 1 mostra o viés para cima de dividir pelo instante do último bloco (e não pelo fim da janela): é desprezível quando os blocos são frequentes "
            "(PBFT, Tendermint) e cresce quando o intervalo entre blocos é grande (HotStuff em n alto, Casper, Parlia). `registro / corrigido` ≠ 1 mede o efeito do transiente (t0 antigo)."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print(chr(10).join(out[-12:]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
