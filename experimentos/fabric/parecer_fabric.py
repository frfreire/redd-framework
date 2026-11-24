#!/usr/bin/env python3
"""Parecer MECANICO simulador x Fabric (emenda 5): L_tx p50/p95/p99 do simulador (PBFT n=4, L=10, com e sem T=2 s) contra a carga medida no
api-gateway do Fabric (orderer etcdraft de no unico, BatchSize 10, BatchTimeout 2 s). Sem veredito; o consenso nao e o mesmo (PBFT x Raft).

  parecer_fabric.py --sim resultados-e1e2/fabric_cmp --fabric resultados-e1e2/fabric --saida PARECER.md
"""
import argparse
import csv
import statistics
from pathlib import Path


def ler_tt(p):
    linhas = Path(p).read_text(encoding="utf-8").splitlines()
    r = next(csv.DictReader(linhas, delimiter=";"))
    return {k: (None if r[k] == "NA" else float(r[k])) for k in ("NTx", "Tt_p50_s", "Tt_p95_s", "Tt_p99_s")}


def agreg(lst, k):
    v = [x[k] for x in lst if x[k] is not None]
    if not v:
        return "NAO_MEDIDO"
    return "%.3f ± %.3f" % (statistics.mean(v), statistics.stdev(v) if len(v) > 1 else 0.0)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--sim", required=True)
    ap.add_argument("--fabric", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    out = ["# PARECER MECÂNICO — simulador × Fabric (emenda 5)", "",
           "Sem veredito. **O consenso não é o mesmo** (simulador: PBFT n = 4, líder fixo; Fabric: etcdraft de nó único + 3 peers de endosso). "
           "Parâmetros do orderer iguais: lote máximo L = 10 tx, tempo máximo T = 2 s, t0 = 30 s, demanda Poisson de média ×1 e ×10·λ_B. "
           "Simulador: r = 29, 150 s; Fabric: r = 3, 120 s. L_tx = finalização − chegada (simulador) ou resposta do gateway − disparo agendado (Fabric); em s, média ± desvio entre réplicas.", "",
           "| demanda | sistema | réplicas | NTx por réplica | L_tx p50 | L_tx p95 | L_tx p99 |", "|---|---|---|---|---|---|---|"]
    for mult in (1, 10):
        for var, nome in (("T0", "simulador, sem T"), ("T2", "simulador, T = 2 s")):
            ts = [ler_tt(p) for p in sorted((Path(a.sim) / ("fabcmp-%s-pbft-n4-d%d" % (var, mult))).glob("*-tt.csv"))]
            out.append("| ×%d | %s | %d | %s | %s | %s | %s |" % (mult, nome, len(ts), agreg(ts, "NTx"), agreg(ts, "Tt_p50_s"), agreg(ts, "Tt_p95_s"), agreg(ts, "Tt_p99_s")))
        fs = [ler_tt(p) for p in sorted(Path(a.fabric).glob("poisson-d%d-r*-tt.csv" % mult))]
        out.append("| ×%d | Fabric (Poisson) | %d | %s | %s | %s | %s |" % (mult, len(fs), agreg(fs, "NTx"), agreg(fs, "Tt_p50_s"), agreg(fs, "Tt_p95_s"), agreg(fs, "Tt_p99_s")))
    out += ["", "## Declarações", "",
            "- O simulador **não** modela o lote do orderer do Fabric além de L e T (sem endosso, sem validação/commit no peer, sem gRPC, sem fila de transações no gateway); o Fabric inclui tudo isso. A diferença residual entre as linhas não é atribuível a um só fator.",
            "- O Fabric tem aquecimento (as primeiras respostas levam ~9 s; um aquecimento de 30 s foi descartado e t0 = 30 s corta o resto). r = 3 no Fabric: o desvio entre réplicas tem pouca confiança.",
            "- Fabric a 100·λ_B não foi medido (satura o gateway único); MMPP-2 está em `experimentos/fabric/resultados/resumo.csv`.",
            "- Sem T o simulador fecha o lote no ritmo do protocolo (bloco vazio quando nada espera), por isso o L_tx fica abaixo de T; com T, o L_tx passa a incluir a espera pelo fechamento do lote."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    print("\n".join(out[7:13]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
