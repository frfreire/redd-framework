#!/usr/bin/env python3
"""Conta as linhas de `.ia/rodadas/*.jsonl` por (papel, veredito): evidencia do uso de IA e da revisao independente (item 6.7)."""
import collections
import json
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]


def main():
    c, por_arq = collections.Counter(), {}
    for f in sorted((RAIZ / ".ia" / "rodadas").glob("*.jsonl")):
        n = 0
        for l in f.read_text(encoding="utf-8").splitlines():
            try:
                r = json.loads(l)
            except ValueError:
                continue
            c[(r.get("papel"), r.get("veredicto"))] += 1
            n += 1
        por_arq[f.name] = n
    sys.stdout.reconfigure(encoding="utf-8")
    print("linhas por arquivo:", por_arq)
    for (papel, ver), n in sorted(c.items(), key=lambda kv: -kv[1]):
        print("%-8s %-28s %d" % (papel, ver, n))


if __name__ == "__main__":
    main()
