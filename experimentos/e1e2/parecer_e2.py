#!/usr/bin/env python3
"""Parecer MECANICO do E2 (sem veredito cientifico): tabela por (protocolo, phi, regime) com Tb, Cb, Tt, ConfRate, trials travados e
fracao de tx tiradas e nao confirmadas, lida do consolidado e do mvp-results.csv de cada celula. Celula nao medida = NAO_MEDIDO.

  parecer_e2.py --raiz resultados-e1e2/e2 --saida resultados-e1e2/e2/PARECER-MECANICO.md
"""
import argparse
import csv
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import grade  # noqa: E402


def linha_resultado(d, proto):
    f = Path(d) / "mvp-results.csv"
    if not f.exists():
        return None
    for l in f.read_text(encoding="utf-8").splitlines():
        if l.startswith(grade.PROTOCOLO_MVP[proto] + ";"):
            v = l.split(";")
            return {"trials": int(v[2]), "Tb": float(v[3]), "Tb_dp": float(v[4]), "Cb": float(v[5]), "Cb_dp": float(v[6]),
                    "Tt": float(v[7]), "Tt_dp": float(v[8])}
    return None


def ler(caminho, delim=","):
    ls = [l for l in Path(caminho).read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    return list(csv.DictReader(ls, delimiter=delim))


def fmt(x, casas=3):
    return "NAO_MEDIDO" if x is None or x == -1 else ("%.*f" % (casas, x))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    cel = grade.celulas("e2", grade.carregar_entrada())
    out = ["# PARECER MECÂNICO — E2 (ataque EQUIVOCATION, n=16, demanda ×10 λ_B, W institucional)", "",
           "Rotulado **mecânico**: tabelas e contagens; **nenhum veredito científico**. `NAO_MEDIDO` = célula não executada ou métrica `-1` (nunca zero).",
           "Pré-registro: `experimentos/e1e2/PREREGISTRO.md` (SHA-256 `ebc141cb…`).", "",
           "| protocolo | φ | f (φ efetivo) | regime | trials medidos/travados | Tb (s) | Cb (MB) | Tt (s) | ConfRate (tx/s) | tx tiradas e não confirmadas |",
           "|---|---|---|---|---|---|---|---|---|---|"]
    for c in cel:
        d = Path(a.raiz) / c["id"]
        if not (d / ".ok").exists():
            out.append("| %s | %s | %s (%s) | %s | **NAO_MEDIDO** (célula não concluiu; ver NAO_MEDIDAS-MOTIVO.md) | | | | | |" % (
                c["protocolo"], c["phi"], c["f"], c["phi_efetivo"], c["regime"]))
            continue
        r = linha_resultado(d, c["protocolo"])
        travados_pref = {f.name[:-len("-travado.flag")] for f in d.glob("*-travado.flag")}
        # trial travado (deadlock) fica FORA das medias de ConfRate e de tx nao confirmadas, como ja esta fora de Tb, Cb e Tt
        dem = [ler(p)[0] for p in sorted(d.glob("*-demanda.csv")) if p.name[:-len("-demanda.csv")] not in travados_pref]
        conf = [float(x["ConfRate_tx_per_s"]) for x in dem if float(x["ConfRate_tx_per_s"]) >= 0]
        tomadas = sum(float(x["Taken"]) for x in dem)
        nao_conf = sum(float(x["TakenNotConfirmed"]) for x in dem)
        dl = list(d.glob("*-deadlock.csv"))
        travados = "-"
        if dl:
            v = ler(dl[0], ";")[0]
            travados = "%s/%s" % (v["trialsMedidos"], v["trialsDeadlock"])
        else:
            travados = "%d/0" % (r["trials"] if r else 0)
        out.append("| %s | %s | %s (%s) | %s | %s | %s ± %s | %s ± %s | %s ± %s | %s | %s |" % (
            c["protocolo"], c["phi"], c["f"], c["phi_efetivo"], c["regime"], travados,
            fmt(r["Tb"]) if r else "NAO_MEDIDO", fmt(r["Tb_dp"]) if r else "", fmt(r["Cb"], 4) if r else "NAO_MEDIDO", fmt(r["Cb_dp"], 4) if r else "",
            fmt(r["Tt"], 2) if r else "NAO_MEDIDO", fmt(r["Tt_dp"], 2) if r else "",
            fmt(float(np.mean(conf)), 2) if conf else "NAO_MEDIDO", "%.1f%%" % (100.0 * nao_conf / tomadas) if tomadas else "NAO_MEDIDO"))
    out += ["", "## Declarações", "",
            "- **EMENDA 3 (`PREREGISTRO-emenda-3.md`):** a regra '0 blocos sob ataque é resultado (deadlock)' passou a valer também ao **HotStuff** (líder STABLE, sem rotação na troca de visão: líder bizantino trava a altura 1). As 4 células `hotstuff` com φ>0 foram medidas depois da emenda; a coluna trials mostra medidos/travados.",
            "- **EMENDA 1 (24/11/2026, `PREREGISTRO-emenda-1.md`):** as 4 células `pbft` com φ>0 foram **refeitas** com o instrumento corrigido (o COMMIT equivocado drenava a fila de demanda: 39% de blocos vazios e ConfRate 14,9 tx/s no resultado antigo, **arquivado e descartado**). Depois da correção o PBFT sob equivocação de não-líderes fica ~igual ao baseline em ConfRate; o efeito grande restante é o travamento por líder bizantino (≈ f/n).",
            "- **PBFT e HotStuff:** a coluna trials mostra medidos/travados (deadlock do líder bizantino sem rotação de líder) — é resultado, não falha.",
            "- **Casper e Parlia:** a equivocação quase não tem efeito mensurável (o algoritmo neutraliza o voto duplo por contagem de votante); Parlia φ=0,30 = f=2 de 5 validadores (φ efetivo 0,4, além da faixa BFT).",
            "- **Tt sob ataque é censurado à direita** (tx de bloco abandonado não volta à fila): a coluna 'tx tiradas e não confirmadas' mede a ordem do viés.",
            "- Médias ± desvio padrão **entre as réplicas** (r = 29); sem teste de hipótese neste parecer (a ANOVA/ART/Games-Howell entram na análise, não neste resumo)."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    print("\n".join(out[:40]))


if __name__ == "__main__":
    main()
