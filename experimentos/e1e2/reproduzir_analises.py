#!/usr/bin/env python3
"""Reproduz TODAS as analises e tabelas do estudo a partir do dataset por replicacao versionado (`resultados/dataset/*.csv`, Git LFS), SEM dados brutos.

  python experimentos/e1e2/reproduzir_analises.py --saida saida-analises [--pular reforco]

Cada passo grava um .md/.json em --saida; falha de um passo nao interrompe os demais (o resumo final lista o estado de cada um).
"""
import argparse
import subprocess
import sys
from pathlib import Path

AQUI = Path(__file__).resolve().parent
D = AQUI / "resultados" / "dataset"
CORTE = AQUI / "parametros-analise-emenda2.yaml"
PY = sys.executable


def passos(s):
    s = Path(s)
    base = ["-"]  # `--raiz*` inexistente: o carregador usa o dataset versionado
    return [
        ("estatistica-e1", [PY, str(AQUI / "estatistica_revisao.py"), "--bateria", "e1", "--saida", str(s / "ESTATISTICA-E1.md")]),
        ("estatistica-e1t", [PY, str(AQUI / "estatistica_revisao.py"), "--bateria", "e1t", "--saida", str(s / "ESTATISTICA-E1T.md")]),
        ("janelas-confrate", [PY, str(AQUI / "janelas_confrate.py"), "--bateria", "e1", "--saida", str(s / "JANELAS-CONFRATE.md")]),
        ("criterios-saturacao", [PY, str(AQUI / "criterios_saturacao.py"), "--dados", str(D / "e1t.csv"), "--saida", str(s / "CRITERIOS-SATURACAO.md")]),
        ("analise-pareada", [PY, str(AQUI / "analise_pareada.py"), "--dados", str(D / "e1t.csv"), "--saida", str(s / "PAREADA-E1T.md")]),
        ("viabilidade-com-T", [PY, str(AQUI / "metodo_viabilidade.py"), "--dados", str(D / "e1t.csv"), str(D / "cv2t.csv"), "--lmax", "5", "10", "--umax", "0.5", "0.9",
                               "--alvo-n", "128", "--alvo-demanda", "10", "--saida", str(s / "VIABILIDADE-COM-T.md"), "--json", str(s / "VIABILIDADE-COM-T.json")]),
        ("comparar-metodos", [PY, str(AQUI / "comparar_metodos.py"), "--e1t", str(D / "e1t.csv"), "--cv2t", str(D / "cv2t.csv"), "--saida", str(s / "COMPARAR-METODOS.md")]),
        ("analise-cv", [PY, str(AQUI / "analisar_cv.py"), "--raiz-e1", "-", "--raiz-cv2", "-", "--raiz-val", "-", "--raiz-e1t", "-", "--raiz-cv2t", "-", "--corte", str(CORTE),
                        "--saida", str(s / "ANALISE-CV.json")]),
        ("parecer-e1", [PY, str(AQUI / "parecer_e1.py"), "--raiz", "-", "--saida", str(s / "PARECER-E1.md")]),
        ("analise-completa-e1", [PY, str(AQUI / "analisar_completo.py"), "--bateria", "e1", "--raiz", "-", "--raiz-val", "-", "--corte", str(CORTE), "--saida", str(s / "ANALISE-COMPLETA-E1.json")]),
        ("analise-completa-e2", [PY, str(AQUI / "analisar_completo.py"), "--bateria", "e2", "--raiz", "-", "--corte", str(CORTE), "--saida", str(s / "ANALISE-COMPLETA-E2.json")]),
    ]


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--saida", required=True)
    ap.add_argument("--pular", default="", help="prefixos de passos a pular, separados por virgula")
    a = ap.parse_args(argv)
    Path(a.saida).mkdir(parents=True, exist_ok=True)
    pular = [x for x in a.pular.split(",") if x]
    res = []
    for nome, cmd in passos(a.saida):
        if any(nome.startswith(p) for p in pular):
            res.append((nome, "pulado"))
            continue
        r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
        res.append((nome, "ok" if r.returncode == 0 else "FALHOU (rc %d): %s" % (r.returncode, (r.stderr or r.stdout).strip().splitlines()[-1] if (r.stderr or r.stdout).strip() else "")))
        print("%-22s %s" % (nome, res[-1][1]))
    return 0 if all(s in ("ok", "pulado") for _, s in res) else 1


if __name__ == "__main__":
    sys.exit(main())
