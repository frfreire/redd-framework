#!/usr/bin/env python3
"""Item 4.1: replicacoes SEM finalizacao apos o transiente (Tendermint, E2, phi = 0,30: 11 das 58) = PARADA PERMANENTE (stall) da cadeia.

Definicao: replicacao cujo ultimo bloco finalizado ocorre antes do corte do transiente (32 s no Tendermint). Nao e o deadlock "0 blocos" do PBFT/HotStuff
(a altura 1 nunca finaliza): aqui a cadeia anda por alguns segundos e PARA para sempre.

  paradas_tendermint.py --raiz resultados-e1e2/e2 --saida X.md [--simular resultados-e1e2/diag-tm]

Com --simular, roda 2 diagnosticos extras (n = 16, f = 3 e f = 4, 29 trials, mesmos parametros do E2) para mostrar que a parada so aparece em f = 5
(honestos = 11 = quorum 2n/3+1 exato): uma unica resposta honesta perdida basta para nao formar quorum.
"""
import argparse
import csv
import subprocess
import sys
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import grade  # noqa: E402

CORTE_TM = 32.0
EXCLUIR = ("-corrida", "-demanda", "-nos", "-tt", "-autoentrega", "-cb", "-deadlock")


def rd(p):
    return list(csv.DictReader([l for l in Path(p).read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]))


def ler_replicas(d):
    out = []
    for f in sorted(Path(d).glob("tendermint-16v-t*.csv")):
        if any(s in f.name for s in EXCLUIR):
            continue
        tf = [float(r["Time"]) for r in rd(f)]
        out.append((f.stem, len(tf), max(tf) if tf else -1.0))
    return out


def simular(destino, f_bizantinos):
    ent = grade.carregar_entrada()
    with open(AQUI / "parametros-calibrados.yaml", encoding="utf-8") as fh:
        params = yaml.safe_load(fh)
    cel = next(c for c in grade.celulas("e2", ent) if c["id"] == "e2-tendermint-n16-phi0.3-poisson")
    out = Path(destino) / ("f%d" % f_bizantinos)
    out.mkdir(parents=True, exist_ok=True)
    cmd = []
    for a in grade.comando(cel, params, ent, out):
        a = a.replace("--byzantine-count=5", "--byzantine-count=%d" % f_bizantinos)
        cmd.append(a)
    subprocess.run(cmd, stdout=open(out / "stdout.txt", "w"), stderr=open(out / "stderr.txt", "w"), check=True)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--saida", required=True)
    ap.add_argument("--simular", default=None, help="diretorio onde rodar/ler os diagnosticos f = 3 e f = 4")
    a = ap.parse_args(argv)
    if a.simular:
        for f in (3, 4):
            if not any((Path(a.simular) / ("f%d" % f)).glob("tendermint-16v-t*.csv")):
                simular(a.simular, f)
    out = ["# Parada permanente da cadeia no Tendermint sob equivocação (item 4.1)", "",
           "Replicação **parada** = último bloco finalizado antes de %g s (corte do transiente do Tendermint). Mecânico, sem veredito." % CORTE_TM, "",
           "| célula | f | réplicas | paradas | blocos antes de parar (min–máx) | instante da última finalização (s) |", "|---|---|---|---|---|---|"]
    for cid, f in (("e2-tendermint-n16-phi0.1-poisson", 2), ("e2-tendermint-n16-phi0.1-mmpp2", 2), ("e2-tendermint-n16-phi0.3-poisson", 5), ("e2-tendermint-n16-phi0.3-mmpp2", 5)):
        rs = ler_replicas(Path(a.raiz) / cid)
        if not rs:
            continue
        st = [r for r in rs if r[2] < CORTE_TM]
        out.append("| %s | %d | %d | **%d** | %s | %s |" % (cid, f, len(rs), len(st), ("%d–%d" % (min(r[1] for r in st), max(r[1] for r in st))) if st else "—",
                                                            ("%.1f–%.1f" % (min(r[2] for r in st), max(r[2] for r in st))) if st else "—"))
    if a.simular:
        for f in (3, 4):
            rs = ler_replicas(Path(a.simular) / ("f%d" % f))
            st = [r for r in rs if r[2] < CORTE_TM]
            out.append("| diagnóstico (E2 com f = %d) | %d | %d | **%d** | — | — |" % (f, f, len(rs), len(st)))
    out += ["", "Contagem do E2 com φ = 0,30: 6 de 29 (Poisson) + 5 de 29 (MMPP-2) = **11 de 58**. Com φ = 0,10 (f = 2) nenhuma.", "",
            "**Leitura.** A parada só ocorre no limite da tolerância (n = 16, f = 5): o número de honestos (11) é exatamente o quórum 2n/3 + 1 = 11, então basta uma resposta honesta atrasada ou "
            "descartada por uma rodada com proponente equivocador para que o quórum não se forme; com f = 3 e f = 4 (diagnóstico) não há parada. Essas réplicas **ficam fora** das médias "
            "pós-transiente (não há bloco depois do corte) e agora são **contadas aqui como parada**, em paralelo ao deadlock de PBFT e HotStuff. A causa exata (propriedade do protocolo "
            "no limite ou comportamento do modelo na recuperação de rodada) **não foi diagnosticada**: o resultado vale para o simulador, não para o Tendermint real."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out[4:12]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
