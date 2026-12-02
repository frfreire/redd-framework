#!/usr/bin/env python3
"""Confere (ou gera) o SHA-256 dos dados versionados por Git LFS: dataset por replicacao, consolidados e auxiliares.

  python experimentos/e1e2/verificar_dados.py            # confere contra dados.sha256
  python experimentos/e1e2/verificar_dados.py --gerar    # (re)gera dados.sha256 (autores)

Se um arquivo ainda for um ponteiro LFS (texto `version https://git-lfs...`), avisa para rodar `git lfs pull`.
"""
import argparse
import hashlib
import sys
from pathlib import Path

AQUI = Path(__file__).resolve().parent
MANIFESTO = AQUI / "dados.sha256"
PADROES = ["resultados/dataset/*.csv", "resultados/*/consolidado.csv"]


def arquivos():
    out = []
    for p in PADROES:
        out += sorted(AQUI.glob(p))
    return out


def sha(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()


def ponteiro_lfs(p):
    with open(p, "rb") as f:
        return f.read(40).startswith(b"version https://git-lfs")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--gerar", action="store_true")
    a = ap.parse_args(argv)
    if a.gerar:
        MANIFESTO.write_text("".join("%s  %s\n" % (sha(p), p.relative_to(AQUI).as_posix()) for p in arquivos() if not ponteiro_lfs(p)), encoding="utf-8")
        print("gerado:", MANIFESTO, "(%d arquivos)" % len(MANIFESTO.read_text().splitlines()))
        return 0
    if not MANIFESTO.exists():
        print("sem dados.sha256")
        return 2
    ruim = 0
    for l in MANIFESTO.read_text(encoding="utf-8").splitlines():
        h, nome = l.split("  ", 1)
        p = AQUI / nome
        if not p.exists():
            print("AUSENTE   ", nome)
            ruim += 1
        elif ponteiro_lfs(p):
            print("PONTEIRO  ", nome, "-> rode `git lfs pull`")
            ruim += 1
        elif sha(p) != h:
            print("DIVERGE   ", nome)
            ruim += 1
    print("dados: %s (%d arquivo(s) com problema)" % ("OK" if not ruim else "PROBLEMAS", ruim))
    return 1 if ruim else 0


if __name__ == "__main__":
    sys.exit(main())
