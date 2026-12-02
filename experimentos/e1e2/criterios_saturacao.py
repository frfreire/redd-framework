#!/usr/bin/env python3
"""Item 2.3: criterios de SATURACAO e de TRAVAMENTO, com a evidencia de concordancia nos dados.

Saturacao (`DemandRecorder.classify`): na 2a metade da janela [t0, fim] da simulacao, Q(t) (tx geradas e ainda nao tiradas) e agrupada em 8 lotes
consecutivos (batch means, que corrige a autocorrelacao) e regredida no tempo; SATURATED se inclinacao > 0 e t > sat_t (= 10, calibrado no piloto:
0 falsos SATURATED em 130 execucoes estaveis e poder de 100% em 221 saturadas; so BFT); NOT_MEASURED se ha < 16 amostras ou < 8 instantes distintos
na 2a metade (Casper e Parlia atualizam Q so nas finalizacoes: poucas amostras). O limiar e HEURISTICO e so vale para o (protocolo, carga, duracao) calibrado.
Travamento: 0 blocos finalizados com ataque ativo, so em PBFT e HotStuff (lider fixo; emenda 3): e resultado (`-travado.flag`), nunca zero em Tb/Cb/Tt.

Evidencia independente do criterio: razao capacidade/oferta = ConfRate / (demanda x lambda_B). Saturada de fato <=> ConfRate bem abaixo da oferta.

  criterios_saturacao.py --dados dataset/e1t.csv --saida X.md
"""
import argparse
import csv
import sys
from collections import Counter
from pathlib import Path

LAMBDA_B = 4.611111


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dados", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    with open(a.dados, encoding="utf-8", newline="") as f:
        ls = [l for l in csv.DictReader(f) if l["regime"] == "poisson"]
    out = ["# Critérios de saturação e de travamento: concordância nos dados (item 2.3)", "",
           "Dados: `%s` (réplicas Poisson: %d). `razão = ConfRate / (demanda × λ_B)`: ≈ 1 se a rede acompanha a oferta; ≪ 1 se está saturada. Mecânico, sem veredito." % (Path(a.dados).name, len(ls)), "",
           "| protocolo | ThetaStatus | réplicas | razão mediana | razão mín–máx | razão ≥ 0,95 | razão < 0,95 |", "|---|---|---|---|---|---|---|"]
    for p in ("pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"):
        for st in ("NOT_SATURATED", "SATURATED", "NOT_MEASURED"):
            r = sorted(float(l["ConfRate"]) / (int(l["mult"]) * LAMBDA_B) for l in ls if l["protocolo"] == p and l["ThetaStatus"] == st)
            if r:
                out.append("| %s | %s | %d | %.3f | %.3f–%.3f | %d | %d |" % (p, st, len(r), r[len(r) // 2], r[0], r[-1], sum(1 for x in r if x >= 0.95), sum(1 for x in r if x < 0.95)))
    out += ["", "Concordância esperada: `SATURATED` com razão < 0,95 e `NOT_SATURATED` com razão ≥ 0,95. Linhas com o contrário são **discordâncias do critério** (por exemplo, `NOT_SATURATED` com razão < 0,95 "
            "indica fila que cresce devagar demais para o limiar `t > 10`; `NOT_MEASURED` em Casper e Parlia vem de poucas finalizações na 2ª metade da janela, não de falha).", "",
            "Travamento: no E1/E1T não há ataque e **nenhuma** réplica travou (0 `-travado.flag`); no E2, PBFT e HotStuff com φ > 0 travam quando o líder fixo é sorteado entre os bizantinos "
            "(≈ f/n das réplicas) e o Tendermint sofre parada permanente só no limite f = 5 (ver `PARADAS-TENDERMINT.md`)."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out[4:22]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
