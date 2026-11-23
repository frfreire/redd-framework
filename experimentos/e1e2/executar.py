#!/usr/bin/env python3
"""Executa as celulas de uma bateria em lote paralelo (<= 8 JVMs), com retomada, timeout por celula e 1 repeticao em falha.

Uma celula so conta como feita se existir o marcador `.ok` (escrito DEPOIS de rc 0 e dos arquivos esperados) no seu diretorio.
O manifesto `manifesto.jsonl` (1 linha por tentativa) fica na raiz da bateria. Nada e substituido nem excluido em silencio:
celula que falha duas vezes fica FALHOU/TIMEOUT no manifesto e entra no relatorio como NAO_MEDIDO (checar-integridade.py).

  executar.py e1 --params parametros-calibrados.yaml --raiz saidas/e1 --timeout-s 3600 --paralelo 4 [--so REGEX] [--dry-run]
"""
import argparse
import json
import re
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import grade  # noqa: E402

MAX_PARALELO = 8
TENTATIVAS = 2  # 1 execucao + 1 repeticao (autorizada pelo plano)


def feita(dir_celula):
    return (Path(dir_celula) / ".ok").exists()


def rodar_celula(cel, argv, dir_celula, timeout_s, raiz, runner=subprocess.run):
    """Roda uma celula (ate TENTATIVAS vezes); devolve a lista de registros do manifesto."""
    regs = []
    for tentativa in range(1, TENTATIVAS + 1):
        for velho in list(Path(dir_celula).glob("*-travado.flag")) + list(Path(dir_celula).glob("*-deadlock.csv")):
            velho.unlink()  # marcador/arquivo de deadlock de execucao anterior nao contamina esta tentativa
        t0 = time.time()
        estado, rc = "OK", 0
        try:
            r = runner(argv, cwd=grade.RAIZ, capture_output=True, text=True, timeout=timeout_s)
            rc = r.returncode
            (Path(dir_celula) / "stdout.txt").write_text(r.stdout or "", encoding="utf-8")
            (Path(dir_celula) / "stderr.txt").write_text(r.stderr or "", encoding="utf-8")
            if rc != 0:
                estado = "FALHOU"
            elif not (Path(dir_celula) / "mvp-results.csv").exists():
                estado = "FALHOU"  # rc 0 mas sem o resultado: nao e celula integra
        except subprocess.TimeoutExpired:
            estado, rc = "TIMEOUT", -1
        regs.append({"id": cel["id"], "tentativa": tentativa, "estado": estado, "rc": rc,
                     "segundos": round(time.time() - t0, 1)})
        if estado == "OK":
            (Path(dir_celula) / ".ok").write_text("ok\n", encoding="utf-8")
            break
    return regs


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("bateria", choices=["piloto", "e1", "e2"])
    ap.add_argument("--params", required=True)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--timeout-s", type=float, required=True)  # 4x o custo medido no piloto de custo (sem padrao)
    ap.add_argument("--paralelo", type=int, required=True)
    ap.add_argument("--so", default=None)
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args(argv)
    if not 1 <= a.paralelo <= MAX_PARALELO:
        ap.error("--paralelo deve estar em [1, %d]" % MAX_PARALELO)
    e = grade.carregar_entrada()
    params = yaml.safe_load(open(a.params, encoding="utf-8"))
    raiz = Path(a.raiz)
    raiz.mkdir(parents=True, exist_ok=True)
    cels = [c for c in grade.celulas(a.bateria, e) if not a.so or re.search(a.so, c["id"])]
    pend, puladas, sem_suporte = [], 0, []
    for c in cels:
        d = raiz / c["id"]
        if feita(d):
            puladas += 1
        elif c.get("suporta_ataque") is False:
            sem_suporte.append(c["id"])  # E2 em protocolo que o MVPComparison nao ataca: NAO_MEDIDO declarado, nao executa
        else:
            pend.append((c, d))
    print("celulas: %d, ja feitas: %d, pendentes: %d, sem suporte a ataque: %d" % (len(cels), puladas, len(pend), len(sem_suporte)))
    if sem_suporte:
        (raiz / "nao_suportadas.txt").write_text("\n".join(sem_suporte) + "\n", encoding="utf-8")
    if a.dry_run:
        for c, d in pend:
            print(" ".join(grade.comando(c, params, e, d)))
        return 0

    def tarefa(item):
        c, d = item
        d.mkdir(parents=True, exist_ok=True)
        return rodar_celula(c, grade.comando(c, params, e, d), d, a.timeout_s, raiz)

    falhas = 0
    with ThreadPoolExecutor(max_workers=a.paralelo) as pool, open(raiz / "manifesto.jsonl", "a", encoding="utf-8") as man:
        for regs in pool.map(tarefa, pend):
            for r in regs:
                man.write(json.dumps(r) + "\n")
            man.flush()
            if regs[-1]["estado"] != "OK":
                falhas += 1
                print("FALHOU:", regs[-1]["id"], regs[-1]["estado"])
    print("falhas apos %d tentativas: %d" % (TENTATIVAS, falhas))
    return 1 if falhas else 0


if __name__ == "__main__":
    sys.exit(main())
