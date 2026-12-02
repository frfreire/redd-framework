#!/usr/bin/env python3
"""Contagem EFETIVA de celulas e replicacoes por bateria (item 2.4): confronta o desenho (grade.py) com o que existe em disco.

  contagens.py --raiz resultados-e1e2 --saida experimentos/e1e2/resultados/CONTAGENS.md

Por bateria: celulas previstas (grade), celulas concluidas (`.ok`), replicacoes previstas (celulas x r), replicacoes presentes (um `-corrida.csv`
por replicacao), replicacoes travadas (`-travado.flag`), e r por celula (minimo e maximo encontrados).
"""
import argparse
import sys
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import grade  # noqa: E402

# bateria -> (diretorio em --raiz, arquivo de parametros, chave de replicacoes)
BATERIAS = {
    "piloto": ("piloto-saidas", "parametros-calibrados.yaml", None),
    "e1": ("e1", "parametros-calibrados.yaml", "replicacoes"),
    "e1t": ("e1t", "parametros-calibrados.yaml", "replicacoes"),
    "e2": ("e2", "parametros-calibrados.yaml", "replicacoes"),
    "validacao": ("validacao", "parametros-validacao-emenda3.yaml", "replicacoes_validacao"),
    "cv2": ("cv2", "parametros-validacao-emenda3.yaml", "replicacoes_validacao"),
    "cv2t": ("cv2t", "parametros-validacao-emenda3.yaml", "replicacoes_validacao"),
    "sensibilidade": ("sensibilidade", "parametros-sensibilidade-emenda4.yaml", "replicacoes"),
    "reforco": ("reforco", "parametros-reforco-emenda4.yaml", "replicacoes_reforco"),
    "fabric_cmp": ("fabric_cmp", "parametros-validacao-emenda3.yaml", "replicacoes"),
    "requorum": ("requorum", "parametros-requorum-emenda8.yaml", None),
}


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    ent = grade.carregar_entrada()
    out = ["# Contagem efetiva de células e réplicas por bateria (item 2.4)", "",
           "Gerado por `experimentos/e1e2/contagens.py` a partir dos arquivos em disco (`.ok`, `*-corrida.csv`, `*-travado.flag`).", "",
           "| bateria | células previstas | células concluídas | r por célula (previsto) | réplicas previstas | réplicas presentes | travadas | r mínimo–máximo encontrado |", "|---|---|---|---|---|---|---|---|"]
    for b, (dirn, pfile, chave) in BATERIAS.items():
        d = Path(a.raiz) / dirn
        if not d.exists() and b == "piloto":
            d = Path(a.raiz).parent / "piloto-saidas"  # o piloto grava na raiz do repositorio
        if not d.exists():
            out.append("| %s | — | — | — | — | NAO_MEDIDO (diretório ausente) | — | — |" % b)
            continue
        try:
            cels = grade.celulas(b, ent)
        except ValueError:
            cels = []
        params = yaml.safe_load(open(AQUI / pfile, encoding="utf-8")) if (AQUI / pfile).exists() else {}
        r_prev = params.get(chave) if chave else None
        feitas = [c for c in cels if (d / c["id"] / ".ok").exists()] if cels else [x for x in d.iterdir() if (x / ".ok").exists()]
        pastas = [d / (c["id"] if cels else c.name) for c in feitas]
        reps = [len(list(p.glob("*-corrida.csv"))) for p in pastas]
        trav = sum(len(list(p.glob("*-travado.flag"))) for p in pastas)
        prev_cel = len(cels) if cels else len(feitas)
        out.append("| %s | %d | %d | %s | %s | %d | %d | %s |" % (
            b, prev_cel, len(feitas), r_prev if r_prev else "—", prev_cel * r_prev if r_prev else "—", sum(reps), trav,
            "%d–%d" % (min(reps), max(reps)) if reps else "—"))
    out += ["", "Notas: (i) `piloto` foi executado antes da calibração (r, duração e t0 provisórios, ver `PREREGISTRO.md`); (ii) `requorum` refaz as células PBFT/HotStuff com n = 128 e 800 das demais baterias (emenda 8); "
            "(iii) E2 tem 30 células × 29 = 870 réplicas, das quais as travadas (deadlock) entram na coluna `travadas`; (iv) `fabric_cmp` e a bateria Fabric (`experimentos/fabric/`, r = 3) têm contagens próprias."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    print("\n".join(out))
    return 0


if __name__ == "__main__":
    sys.exit(main())
