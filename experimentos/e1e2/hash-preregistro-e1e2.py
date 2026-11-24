#!/usr/bin/env python3
"""Grava / confere o SHA-256 de experimentos/e1e2/PREREGISTRO.md (PREREGISTRO.sha256) e, com --artefatos, os SHA-256 dos arquivos da tabela
de artefatos DENTRO do PREREGISTRO.md (linhas `| `caminho` | `sha256` |`, caminhos relativos a raiz do repositorio).

Mesmo desenho dos pre-registros anteriores (V-ABC). `gravar` so e AUTORIZADO pelo plano (docs/plano-execucao-e1e2.md, passo 5) com TODAS as
pre-condicoes abaixo; qualquer uma falhando RECUSA e diz qual:
  1. o PREREGISTRO.md tem o pino (COMMIT_PINADO = <sha>, sem 'a definir') e o commit existe;
  2. arvore limpa (sem mudanca nao commitada fora de .swarm/ e piloto-saidas/) e PREREGISTRO.md identico ao do HEAD;
  3. a tabela de artefatos confere sem divergencia (`conferir --artefatos` sobre o texto atual);
  4. as faixas de semente das baterias sao disjuntas entre si e de 1.000.000;
  5. nao ha PREREGISTRO.sha256 (a primeira gravacao e a unica; mudanca = emenda datada em arquivo novo).

  hash-preregistro-e1e2.py estado | gravar | conferir [--artefatos]
"""
import hashlib
import re
import subprocess
import sys
from pathlib import Path

AQUI = Path(__file__).resolve().parent
RAIZ = AQUI.parents[1]
ARQ = AQUI / "PREREGISTRO.md"
SHA = AQUI / "PREREGISTRO.sha256"
MARCA_TABELA = "### Artefatos (SHA-256)"
sys.path.insert(0, str(AQUI))


def sha(p):
    """SHA-256 com fim de linha normalizado para LF (o hash nao pode depender de core.autocrlf); binario como esta."""
    b = Path(p).read_bytes()
    if b"\0" not in b:
        b = b.replace(b"\r\n", b"\n")
    return hashlib.sha256(b).hexdigest()


def git(*a, check=True):
    return subprocess.run(["git", "-C", str(RAIZ), *a], capture_output=True, text=True, check=check)


def tabela():
    texto = ARQ.read_text(encoding="utf-8")
    if MARCA_TABELA in texto:
        texto = texto.split(MARCA_TABELA)[-1]
    return re.findall(r"\|\s*`([^`]+)`\s*\|\s*`([0-9a-f]{64})`\s*\|", texto)


def divergencias_de_artefatos():
    tab = tabela()
    if not tab:
        return ["tabela de artefatos nao encontrada"]
    return [c for c, esperado in tab if not (RAIZ / c).exists() or sha(RAIZ / c) != esperado]


def precondicoes():
    """Lista de motivos que impedem gravar (vazia = pode gravar)."""
    m = []
    texto = ARQ.read_text(encoding="utf-8") if ARQ.exists() else ""
    pino = re.search(r"^COMMIT_PINADO\s*=\s*([0-9a-f]{40})\s*$", texto, re.M)
    if "a definir" in texto or not pino:
        m.append("1: sem pino (COMMIT_PINADO = <sha de 40 hex>) ou ainda com 'a definir'")
    elif git("cat-file", "-e", pino.group(1) + "^{commit}", check=False).returncode != 0:
        m.append("1: o commit pinado nao existe neste repositorio")
    sujo = [l for l in git("status", "--porcelain").stdout.splitlines() if not l[3:].startswith((".swarm/", "piloto-saidas/"))]
    if sujo:
        m.append("2: arvore com mudancas nao commitadas: " + "; ".join(sujo))
    elif git("diff", "--quiet", "HEAD", "--", str(ARQ.relative_to(RAIZ)), check=False).returncode != 0:
        m.append("2: PREREGISTRO.md difere do HEAD (commite o rascunho antes de gravar o hash)")
    div = divergencias_de_artefatos() if ARQ.exists() else ["PREREGISTRO.md ausente"]
    if div:
        m.append("3: artefatos divergentes da tabela: " + ", ".join(div))
    import grade
    bases = sorted(grade.SEMENTE_BASE.values())
    if min(bases) <= 1_000_000 or any(b - a < 1_000_000 for a, b in zip(bases, bases[1:])):
        m.append("4: faixas de semente nao disjuntas")
    if SHA.exists():
        m.append("5: ja existe PREREGISTRO.sha256 (a primeira gravacao e a unica)")
    return m


def main():
    cmd = sys.argv[1:2]
    if cmd == ["estado"]:
        m = precondicoes()
        print("PODE GRAVAR" if not m else "NAO PODE GRAVAR: " + " | ".join(m))
        sys.exit(0 if not m else 1)
    if cmd == ["gravar"]:
        m = precondicoes()
        if m:
            sys.exit("RECUSADO: " + " | ".join(m))
        h = sha(ARQ)
        SHA.write_text("%s  PREREGISTRO.md\n" % h)
        print("gravado", h)
    elif cmd == ["conferir"]:
        if not SHA.exists():
            sys.exit("sem PREREGISTRO.sha256 (rascunho)")
        gravado, atual = SHA.read_text().split()[0], sha(ARQ)
        ok = gravado == atual
        print("PREREGISTRO.md: OK, inalterado" if ok else "PREREGISTRO.md ALTERADO: gravado=%s atual=%s" % (gravado, atual))
        if "--artefatos" in sys.argv:
            tab = tabela()
            if not tab:
                sys.exit("tabela de artefatos nao encontrada no PREREGISTRO.md")
            for caminho, esperado in tab:
                p = RAIZ / caminho
                got = sha(p) if p.exists() else "AUSENTE"
                bom = got == esperado
                ok = ok and bom
                print(("OK       " if bom else "DIVERGE  ") + caminho)
        sys.exit(0 if ok else 1)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
