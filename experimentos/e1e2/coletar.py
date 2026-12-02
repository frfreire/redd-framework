#!/usr/bin/env python3
"""Consolida, por bateria, os arquivos por corrida (`*-corrida.csv` do registro de enlace e `*-demanda.csv` do Theta/fila)
numa tabela unica `consolidado.csv`, uma linha por (celula, trial), com os fatores da celula. Nao inventa nada:
arquivo ausente deixa as colunas dele vazias e a linha segue marcada em `faltando`.

  coletar.py e1 --raiz saidas/e1 --saida saidas/e1/consolidado.csv
"""
import argparse
import csv
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import grade  # noqa: E402


def ler_csv(caminho, delimitador=","):
    """Linhas de dados de um CSV com comentarios '#': lista de dict (vazia se nao existe)."""
    p = Path(caminho)
    if not p.exists():
        return []
    linhas = [l for l in p.read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    return list(csv.DictReader(linhas, delimiter=delimitador))


def consolidar(raiz, bateria, entrada=None):
    e = entrada or grade.carregar_entrada()
    saida = []
    for cel in grade.celulas(bateria, e):
        d = Path(raiz) / cel["id"]
        base = {"celula": cel["id"], "bateria": bateria, "protocolo": cel["protocolo"], "n": cel["n"], "mult": cel["mult"],
                "regime": cel["regime"], "W": cel["W"], "phi": cel["phi"], "universo": cel.get("universo", cel["n"]),
                "f": cel.get("f", 0), "phi_efetivo": cel.get("phi_efetivo", cel["phi"])}
        if not (d / ".ok").exists():
            saida.append(dict(base, estado="NAO_MEDIDO", faltando="celula"))
            continue
        # deadlocks do PBFT sob ataque (um arquivo por celula: Protocol;n;trials;trialsDeadlock;trialsMedidos); vira coluna da celula
        dead = {}
        for pd in d.glob("*-deadlock.csv"):
            regs = ler_csv(pd, ";")  # o -deadlock.csv do MVPComparison usa ponto e virgula
            if regs:
                dead = {"deadlock." + k: v for k, v in regs[0].items()}
        corridas = {p.name[:-len("-corrida.csv")]: p for p in d.glob("*-corrida.csv")}
        demandas = {p.name[:-len("-demanda.csv")]: p for p in d.glob("*-demanda.csv")}
        for pref in sorted(set(corridas) | set(demandas)):
            linha = dict(base, estado="OK", trial=pref, faltando="")
            linha.update(dead)
            linha["travado"] = "1" if (d / (pref + "-travado.flag")).exists() else "0"
            falt = []
            for rot, mapa in (("corrida", corridas), ("demanda", demandas)):
                regs = ler_csv(mapa[pref]) if pref in mapa else []
                if not regs:
                    falt.append(rot)
                    continue
                for k, v in regs[0].items():
                    linha[("%s." % rot) + k] = v
            linha["faltando"] = ",".join(falt)
            saida.append(linha)
    return saida


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("bateria", choices=["piloto", "e1", "e2", "validacao", "sensibilidade", "cv2", "reforco", "fabric_cmp", "e1t", "cv2t", "requorum"])
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    linhas = consolidar(a.raiz, a.bateria)
    cols = []
    for l in linhas:
        for k in l:
            if k not in cols:
                cols.append(k)
    with open(a.saida, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, restval="")
        w.writeheader()
        w.writerows(linhas)
    print("%d linhas em %s" % (len(linhas), a.saida))
    return 0


if __name__ == "__main__":
    sys.exit(main())
