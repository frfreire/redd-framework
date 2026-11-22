#!/usr/bin/env python3
"""Porta do passo 1 do plano E1/E2: os YAML de .experimento/ carregam, nao tem valor nulo e as contagens de celulas batem.
Uso: validar_yaml.py [raiz]   Saida 0 = tudo certo. So le arquivos; nao simula."""
import math
import sys
from pathlib import Path

import yaml

RAIZ = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[2]
ESPERADO = {"piloto": 20, "bateria1": 240, "bateria2": 30}   # 5x4 ; 5x4x3x2x2 ; 5x3x2


def nulos(no, caminho=""):
    if no is None:
        yield caminho
    elif isinstance(no, dict):
        for k, v in no.items():
            yield from nulos(v, f"{caminho}.{k}" if caminho else str(k))
    elif isinstance(no, list):
        for i, v in enumerate(no):
            yield from nulos(v, f"{caminho}[{i}]")


def celulas(fatores):
    return math.prod(len(v) for v in fatores.values())


def main():
    erros = []
    for nome, esperado in ESPERADO.items():
        arq = RAIZ / ".experimento" / f"{nome}.yaml"
        d = yaml.safe_load(arq.read_text(encoding="utf-8"))
        for caminho in nulos(d):
            erros.append(f"{nome}: valor nulo em {caminho}")
        n = celulas(d["fatores"])
        if n != esperado:
            erros.append(f"{nome}: {n} celulas pelos fatores, esperado {esperado}")
        if d.get("celulas_esperadas") != esperado:
            erros.append(f"{nome}: celulas_esperadas={d.get('celulas_esperadas')}, esperado {esperado}")
        if nome != "piloto" and "sazonal" in str(d.get("fatores")):
            erros.append(f"{nome}: perfil sazonal nos fatores (PI-11 NAO USADO)")
    b1 = yaml.safe_load((RAIZ / ".experimento" / "bateria1.yaml").read_text(encoding="utf-8"))
    if b1["fatores"]["n"] != [4, 16, 64, 128]:
        erros.append("bateria1: n fora da faixa do ADR-0000")
    if not b1["demanda"]["eta"] > 0.05:
        erros.append("bateria1: eta deve ser > W_janela/P = 0,05")
    for e in erros:
        print("ERRO:", e)
    print("OK" if not erros else f"{len(erros)} erro(s)", "- piloto 20, E1 240, E2 30")
    return 1 if erros else 0


if __name__ == "__main__":
    sys.exit(main())
