#!/usr/bin/env python3
"""Integridade de uma bateria: contagem de celulas, celulas sem `.ok`, sentinela -1 onde a metrica deveria existir e,
com --comparar, igualdade MD5 entre duas execucoes independentes (duas JVMs) dos mesmos arquivos.

Sai com rc 0 so se nao houver divergencia. Celula faltante so passa se estiver declarada em `nao_suportadas.txt`
(E2 em protocolo que o simulador nao ataca) - nunca em silencio.

  checar-integridade.py e1 --raiz saidas/e1 [--comparar saidas-b/e1]
"""
import argparse
import hashlib
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import coletar  # noqa: E402
import grade  # noqa: E402

# colunas da corrida/demanda que NAO podem ser -1 numa celula integra (Theta, ConfRate e C_nodo podem ser -1 por desenho)
NAO_PODE_SER_MENOS_UM = ["corrida.SentTotal_B", "corrida.RecvTotal_B", "corrida.U_run_max", "demanda.Generated", "demanda.Taken"]


def md5(p):
    return hashlib.md5(Path(p).read_bytes()).hexdigest()


def checar(raiz, bateria, entrada=None):
    e = entrada or grade.carregar_entrada()
    problemas = []
    declaradas = set()
    nd = Path(raiz) / "nao_suportadas.txt"
    if nd.exists():
        declaradas = set(nd.read_text(encoding="utf-8").split())
    esperado = grade.celulas(bateria, e)
    if len(esperado) != grade.contagem_esperada()[bateria]:
        problemas.append("grade com %d celulas (esperado %d)" % (len(esperado), grade.contagem_esperada()[bateria]))
    linhas = coletar.consolidar(raiz, bateria, e)
    for l in linhas:
        if l["estado"] != "OK":
            if l["celula"] not in declaradas:
                problemas.append("%s: celula sem .ok e nao declarada em nao_suportadas.txt" % l["celula"])
            continue
        if l["bateria"] == "e2" and l["protocolo"] in ("pbft", "hotstuff") and l["phi"] > 0 and "deadlock.trialsDeadlock" not in l:
            problemas.append("%s/%s: PBFT/HotStuff sob ataque sem -deadlock.csv (travados nao declarados)" % (l["celula"], l["trial"]))
        if "deadlock.trialsDeadlock" in l:
            flags = sum(1 for x in linhas if x["celula"] == l["celula"] and x.get("travado") == "1")
            if str(flags) != str(l["deadlock.trialsDeadlock"]):
                problemas.append("%s: %s trial(s) marcados travados mas -deadlock.csv declara %s" % (l["celula"], flags, l["deadlock.trialsDeadlock"]))
        if l["faltando"]:
            problemas.append("%s/%s: arquivo(s) ausente(s): %s" % (l["celula"], l["trial"], l["faltando"]))
        if l.get("travado") == "1":
            continue  # trial travado (deadlock do PBFT): corrida e demanda tem valores neutros; o -deadlock.csv e o registro oficial
        for col in NAO_PODE_SER_MENOS_UM:
            v = l.get(col)
            if v is not None and v != "" and float(v) == -1.0:
                problemas.append("%s/%s: %s = -1 (nao medido onde devia existir)" % (l["celula"], l["trial"], col))
    return problemas


def comparar(raiz_a, raiz_b):
    problemas = []
    for p in sorted(Path(raiz_a).rglob("*.csv")):
        q = Path(raiz_b) / p.relative_to(raiz_a)
        if not q.exists():
            problemas.append("so em A: %s" % p.relative_to(raiz_a))
        elif md5(p) != md5(q):
            problemas.append("MD5 difere: %s" % p.relative_to(raiz_a))
    for q in sorted(Path(raiz_b).rglob("*.csv")):
        if not (Path(raiz_a) / q.relative_to(raiz_b)).exists():
            problemas.append("so em B: %s" % q.relative_to(raiz_b))
    return problemas


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("bateria", choices=["piloto", "e1", "e2", "validacao", "sensibilidade", "cv2", "reforco", "fabric_cmp", "e1t", "cv2t", "requorum"])
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--comparar", default=None)
    a = ap.parse_args(argv)
    problemas = checar(a.raiz, a.bateria)
    if a.comparar:
        problemas += comparar(a.raiz, a.comparar)
    for p in problemas:
        print("DIVERGE:", p)
    print("integridade: %s (%d problema(s))" % ("OK" if not problemas else "COM DIVERGENCIA", len(problemas)))
    return 1 if problemas else 0


if __name__ == "__main__":
    sys.exit(main())
