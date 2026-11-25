#!/usr/bin/env python3
"""Gera todos os graficos do experimento E1/E2 a partir dos dados brutos (resultados-e1e2/) e dos pareceres versionados.

  python experimentos/e1e2/graficos/gerar_todos.py [--raiz-dados resultados-e1e2] [--saida experimentos/e1e2/resultados/graficos] [--so fig01,fig05]

Figuras (PNG + SVG; as que faltam dados sao puladas com aviso, nunca desenhadas com valor inventado):
  fig01 Tb x n | fig02 ConfRate x n | fig03 Cb x n | fig04 razao restrito/institucional
  fig05 L_tx p95 com T (n 4..800) | fig06 sem T x com T | fig07 simulador x Fabric
  fig08 E2 (phi) e deadlock | fig09 sensibilidades | fig10 metamodelos de Tb (validacao) | fig11 omega2 do E1
Os graficos so DESCREVEM os dados: nenhuma legenda ou titulo afirma veredito cientifico.
"""
import argparse
import sys
from pathlib import Path

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import comum  # noqa: E402
import fig_ataque  # noqa: E402
import fig_escala  # noqa: E402
import fig_latencia_T  # noqa: E402
import fig_modelos  # noqa: E402

RAIZ = AQUI.parents[2]


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz-dados", default=str(RAIZ / "resultados-e1e2"))
    ap.add_argument("--saida", default=str(RAIZ / "experimentos" / "e1e2" / "resultados" / "graficos"))
    ap.add_argument("--so", default="", help="lista separada por virgula de prefixos (ex.: fig01,fig05)")
    a = ap.parse_args(argv)
    comum.estilo()
    raiz = Path(a.raiz_dados)
    quero = [x for x in a.so.split(",") if x]
    ok = lambda nome: not quero or any(nome.startswith(q) for q in quero)  # noqa: E731
    d = {}

    def dados(b):
        if b not in d:
            print("carregando", b, "...")
            d[b] = comum.carregar(b, raiz)
        return d[b]

    tarefas = [
        ("fig01", lambda: fig_escala.tb_vs_n(dados("e1"), a.saida)),
        ("fig02", lambda: fig_escala.confrate_vs_n(dados("e1"), a.saida)),
        ("fig03", lambda: fig_escala.cb_vs_n(dados("e1"), a.saida)),
        ("fig04", lambda: fig_escala.razao_enlace(dados("e1"), a.saida)),
        ("fig05", lambda: fig_latencia_T.ltx_fronteira(dados("e1t"), dados("cv2t"), a.saida)),
        ("fig06", lambda: fig_latencia_T.sem_t_vs_com_t(dados("cv2"), dados("cv2t"), a.saida)),
        ("fig07", lambda: fig_latencia_T.fabric_vs_simulador(raiz / "fabric_cmp", raiz / "fabric", a.saida)),
        ("fig08", lambda: fig_ataque.e2_phi(dados("e2"), raiz / "e2", a.saida)),
        ("fig09", lambda: fig_ataque.sensibilidades(dados("sensibilidade"), dados("e1"), a.saida)),
        ("fig10", lambda: fig_modelos.metamodelos(dados("e1"), dados("validacao"), a.saida)),
        ("fig11", lambda: fig_modelos.omega2(RAIZ / "experimentos" / "e1e2" / "resultados" / "e1" / "PARECER-MECANICO.json", a.saida)),
    ]
    feitos = []
    for nome, f in tarefas:
        if ok(nome):
            r = f()
            if r:
                feitos.append(r)
                print("  ok", r)
    print("%d figura(s) em %s" % (len(feitos), a.saida))
    return 0


if __name__ == "__main__":
    sys.exit(main())
