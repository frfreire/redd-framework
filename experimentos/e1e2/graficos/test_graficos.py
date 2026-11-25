#!/usr/bin/env python3
"""Testes dos graficos: dados SINTETICOS de forma conhecida; verifica que cada figura sai (PNG + SVG), que as funcoes numericas estao certas
e que figura sem dados e PULADA (nunca desenhada vazia). Rodar: python experimentos/e1e2/graficos/test_graficos.py"""
import json
import math
import sys
import tempfile
import unittest
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import comum  # noqa: E402
import fig_ataque  # noqa: E402
import fig_escala  # noqa: E402
import fig_latencia_T  # noqa: E402
import fig_modelos  # noqa: E402

comum.estilo()
RNG = np.random.default_rng(1)


def linhas(protos, ns, mults, fn, reps=4, regime="poisson", W="institucional", phi=0.0, celula="c"):
    out = []
    for p in protos:
        for n in ns:
            for m in mults:
                for _ in range(reps):
                    v = fn(p, n, m)
                    out.append({"celula": "%s-%s-%d-%d" % (celula, p, n, m), "protocolo": p, "n": n, "mult": m, "regime": regime, "W": W, "phi": phi,
                                "Tb": v * (1 + RNG.normal(0, 0.01)), "Cb": 0.01 * n, "ConfRate": 4.6 * m, "Ltx_p95": 2.0 + 0.001 * n * m,
                                "ThetaStatus": "NOT_SATURATED", "U_run_max": 0.1, "U_block_max": 0.1, "Theta": None})
    return out


def tb(p, n, m):
    return 0.05 + 1e-5 * n * m ** 0.5 + 2e-6 * n * n


class Numerica(unittest.TestCase):
    def test_ic95(self):
        m, h = comum.ic95([1.0, 2.0, 3.0, 4.0])
        self.assertAlmostEqual(m, 2.5)
        self.assertAlmostEqual(h, 3.182446305 * np.std([1, 2, 3, 4], ddof=1) / 2.0, places=6)  # t(0,975; 3 gl)
        self.assertEqual(comum.ic95([5.0]), (5.0, 0.0))
        self.assertTrue(math.isnan(comum.ic95([])[0]))

    def test_serie_filtra_e_agrupa(self):
        ls = linhas(["pbft", "hotstuff"], [4, 16], [1, 10], tb)
        s = comum.serie(ls, "pbft", "Tb", mult=10)
        self.assertEqual(list(s), [4, 16])
        self.assertAlmostEqual(s[16][0], tb("pbft", 16, 10), delta=0.01 * tb("pbft", 16, 10) * 3)
        self.assertEqual(comum.serie(ls, "tendermint", "Tb"), {})

    def test_mediana_serie_ignora_cauda(self):
        ls = linhas(["pbft"], [4], [1], tb, reps=5)
        ls[0]["Ltx_p95"] = 1e6  # um outlier
        s = comum.mediana_serie(ls, "pbft", "Ltx_p95")
        self.assertLess(s[4][0], 3.0)


class Figuras(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.out = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def _ok(self, png, nome):
        self.assertIsNotNone(png, nome)
        self.assertTrue(Path(png).exists() and Path(png).stat().st_size > 5000, nome)
        self.assertTrue(Path(png).with_suffix(".svg").exists(), nome)

    def test_escala(self):
        e1 = linhas(comum.TODOS, comum.NS_E1, (1, 10, 100), tb) + linhas(comum.TODOS, comum.NS_E1, (1, 10, 100), tb, W="restrito")
        for f, nome in ((fig_escala.tb_vs_n, "tb"), (fig_escala.confrate_vs_n, "cr"), (fig_escala.cb_vs_n, "cb"), (fig_escala.razao_enlace, "razao")):
            self._ok(f(e1, self.out), nome)

    def test_latencia_T(self):
        e1t = linhas(comum.BFT, [4, 16, 64, 128], (1, 10, 100), tb)
        cv2t = linhas(comum.BFT, [256, 400, 800], (10, 100), tb)
        cv2 = linhas(comum.BFT, [256, 400, 800], (10, 100), tb)
        self._ok(fig_latencia_T.ltx_fronteira(e1t, cv2t, self.out), "fronteira")
        self._ok(fig_latencia_T.sem_t_vs_com_t(cv2, cv2t, self.out), "sem x com T")

    def test_fabric(self):
        raiz = self.out / "dados"
        for var in ("T0", "T2"):
            for m in (1, 10):
                d = raiz / "sim" / ("fabcmp-%s-pbft-n4-d%d" % (var, m))
                d.mkdir(parents=True)
                for i in range(3):
                    (d / ("pbft-4v-t%d-tt.csv" % i)).write_text("Seed;t0_s;NTx;Tt_p50_s;Tt_p95_s;Tt_p99_s;Tt_max_s\n1;30;100;0.5;1.0;1.2;2.0\n")
        (raiz / "fab").mkdir()
        for m in (1, 10):
            for i in range(3):
                (raiz / "fab" / ("poisson-d%d-r%d-tt.csv" % (m, i))).write_text("Seed;t0_s;NTx;Tt_p50_s;Tt_p95_s;Tt_p99_s;Tt_max_s\n1;30;100;0.5;1.0;1.2;2.0\n")
        self._ok(fig_latencia_T.fabric_vs_simulador(raiz / "sim", raiz / "fab", self.out), "fabric")

    def test_ataque(self):
        e2 = []
        for phi in (0.0, 0.1, 0.3):
            e2 += linhas(comum.TODOS, [16], [10], tb, phi=phi)
        raiz = self.out / "e2"
        for p in comum.TODOS:
            for phi in (0.0, 0.1, 0.3):
                d = raiz / ("e2-%s-n16-phi%g-poisson" % (p, phi))
                d.mkdir(parents=True)
                (d / ".ok").write_text("ok")
                for i in range(5):
                    (d / ("x-t%d-demanda.csv" % i)).write_text("x")
                if p == "pbft" and phi > 0:
                    (d / "x-t0-travado.flag").write_text("travado")
        tr = fig_ataque.travadas_por_phi(raiz)
        self.assertEqual(tr[("pbft", 0.1)], (1, 5))
        self.assertEqual(tr[("hotstuff", 0.3)], (0, 5))
        self.assertEqual(tr[("posa_parlia", 0.0)], (0, 5))
        self._ok(fig_ataque.e2_phi(e2, raiz, self.out), "e2")

    def test_sensibilidades(self):
        e1 = linhas(comum.BFT, [64], [10], tb)
        sens = linhas(["hotstuff"], [64], [10], lambda p, n, m: 2 * tb(p, n, m), celula="sens-rot")
        for l in sens:
            l["celula"] = "sens-rot-hotstuff-n64-d10-phi0"
        self._ok(fig_ataque.sensibilidades(sens, e1, self.out), "sens")

    def test_modelos_e_omega2(self):
        e1 = linhas(comum.BFT, [4, 16, 64, 128], (10, 100), tb)
        val = linhas(comum.BFT, [256, 400, 800], (10, 100), tb)
        self._ok(fig_modelos.metamodelos(e1, val, self.out), "metamodelos")
        j = self.out / "p.json"
        j.write_text(json.dumps({"metricas": {m: {"efeitos": {"protocolo": {"omega2": 0.7}, "n": {"omega2": 0.1}}} for m in ("Tb", "Cb", "ConfRate")}}))
        self._ok(fig_modelos.omega2(j, self.out), "omega2")

    def test_sem_dados_e_pulado_nao_desenhado(self):
        self.assertIsNone(fig_escala.tb_vs_n([], self.out))
        self.assertIsNone(fig_latencia_T.ltx_fronteira([], [], self.out))
        self.assertIsNone(fig_modelos.omega2(self.out / "nao-existe.json", self.out))
        self.assertIsNone(fig_latencia_T.fabric_vs_simulador(self.out / "a", self.out / "b", self.out))
        self.assertEqual(list(self.out.glob("*.png")), [])


if __name__ == "__main__":
    unittest.main()
