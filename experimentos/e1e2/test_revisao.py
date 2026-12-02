#!/usr/bin/env python3
"""Testes dos scripts da revisao tecnica (dados sinteticos de resposta conhecida): ConfRate, semiamplitude do IC, r, metodo integrado, dados."""
import math
import sys
import unittest
from pathlib import Path

import numpy as np
from scipy import stats

sys.path.insert(0, str(Path(__file__).resolve().parent))
import analise_lib as al  # noqa: E402
import analisar  # noqa: E402
import dados  # noqa: E402
import estatistica_revisao as er  # noqa: E402
import metodo_viabilidade as mv  # noqa: E402


class Janelas(unittest.TestCase):
    def test_tx_por_bloco_bft_e_ethereum(self):
        self.assertTrue(np.allclose(analisar.tx_por_bloco("pbft", [2048, 0, 512], 512), [4, 0, 1]))
        self.assertTrue(np.allclose(analisar.tx_por_bloco("hotstuff", [51200], 512), [100]))
        # Casper/Parlia: BlockSize = 543 + n_tx * 512 (51779 tem 36 B extras: floor); bloco so de cabecalho = 0 tx
        self.assertTrue(np.allclose(analisar.tx_por_bloco("pos_casper", [51743, 51779, 543, 100], 512), [100, 100, 0, 0]))
        self.assertTrue(np.allclose(analisar.tx_por_bloco("posa_parlia", [23071], 512), [44]))
        self.assertTrue(np.allclose(analisar.tx_por_bloco("pbft", [4096], 1024), [4]))  # s_tx da celula (variante)


class Estatistica(unittest.TestCase):
    def test_semiamplitude_ic_e_a_formula_t(self):
        x = np.array([10.0, 12.0, 11.0, 13.0, 9.0])
        esperado = stats.t.ppf(0.975, 4) * x.std(ddof=1) / math.sqrt(5)
        self.assertAlmostEqual(al.semiamplitude_ic(x), esperado, places=12)
        self.assertAlmostEqual(al.semiamplitude_ic(x.std(ddof=1), 5), esperado, places=12)  # via desvio e n
        self.assertEqual(al.semiamplitude_ic([3.0]), 0.0)

    def test_r_t_nao_e_menor_que_a_normal_e_o_iterativo_cumpre_a_precisao(self):
        rng = np.random.default_rng(3)
        x = 100 + rng.normal(0, 20, 10)
        rn, rt, ri = er.r_normal(x), al.r_necessario(x, 0.05), er.r_iterativo(x)
        self.assertGreaterEqual(rt, rn)
        m, s = x.mean(), x.std(ddof=1)
        self.assertLessEqual(stats.t.ppf(0.975, ri - 1) * s / math.sqrt(ri), 0.05 * m)
        self.assertGreater(stats.t.ppf(0.975, ri - 2) * s / math.sqrt(ri - 1), 0.05 * m)  # e e o MENOR r que cumpre


class Metodo(unittest.TestCase):
    def linhas(self, protocolo, f_l, f_u, theta=None):
        out = []
        for n in (4, 16, 64, 128):
            for rep in range(12):
                out.append({"protocolo": protocolo, "n": n, "mult": 10, "regime": "poisson", "W": "institucional", "Ltx_p95": f_l(n) + 0.001 * rep,
                            "U_block_max": f_u(n), "Theta": theta})
        return out

    def test_estados_e_conjunto(self):
        rng = np.random.default_rng(1)
        ic = mv.ic_mediana([1.0, 1.1, 0.9, 1.0, 1.05], rng)
        self.assertEqual(mv.estado_limiar(ic, 2.0), "PASS")
        self.assertEqual(mv.estado_limiar(ic, 0.5), "FAIL")
        self.assertEqual(mv.estado_limiar(ic, 1.0), "INCERTO")
        self.assertEqual(mv.estado_limiar(None, 1.0), "SEM_DADO")
        self.assertEqual(mv.conjunto("PASS", "PASS", "PASS"), "PASS")
        self.assertEqual(mv.conjunto("PASS", "FAIL", "INCERTO"), "FAIL")
        self.assertEqual(mv.conjunto("PASS", "INCERTO", "PASS"), "INCERTO")

    def test_fronteira_conjunta_e_fator_limitante(self):
        # L_tx cresce com n (cruza 5 s entre 16 e 64); U so cruza 0,5 em n = 128; CV1a sem Theta e demanda x10 -> INDETERMINADO nao e PASS
        ls = self.linhas("pbft", lambda n: 0.1 * n, lambda n: 0.004 * n)
        for l in ls:
            l["Theta"] = 5000.0  # capacidade acima do pico (461 tx/s): CV1a PASS
            l["mult"] = 100
        # CV1a olha a demanda 100; marca a demanda das celulas como 100 para o teste ser autocontido
        res, saida = mv.analisar(ls, [5.0], [0.5])
        v = saida[("pbft", 100, 5.0, 0.5)]
        # mult = 100 -> pico = 10*100*lambda_B = 4611 <= Theta 5000: PASS; L_tx: n = 4 (0,4), 16 (1,6) passam; n = 64 (6,4) falha em CV2
        self.assertEqual(v["n_max_observado"], 16)
        self.assertEqual(v["limitante"]["n"], 64)
        self.assertEqual(v["limitante"]["criterios_nao_PASS"], ["CV2"])
        self.assertFalse(v["censurada"])

    def test_cv1a_indeterminado_sem_capacidade_medida(self):
        self.assertEqual(mv.estado_cv1a([], [], 100), "INDETERMINADO")  # pico 4611 > carga oferecida a 100 x: nao decide
        self.assertEqual(mv.estado_cv1a([], [], 5), "PASS")            # pico 231 <= 461 e a rede nao saturou a 100 x
        self.assertEqual(mv.estado_cv1a([], [{"Theta": 100.0}], 10), "FAIL")  # capacidade 100 < pico 461


class Dados(unittest.TestCase):
    def test_dataset_versionado_e_carregavel(self):
        ls = dados.carregar("cv2t")
        if not ls:
            self.skipTest("dataset nao baixado (git lfs pull)")
        self.assertEqual(len(ls), 180)
        self.assertIn("Ltx_p95", ls[0])
        self.assertIsInstance(ls[0]["n"], int)

    def test_analisar_dataset_cai_no_csv_quando_nao_ha_bruto(self):
        import yaml
        ls, aus = analisar.dataset("/nao/existe", "cv2t", {}, None)
        if not ls:
            self.skipTest("dataset nao baixado (git lfs pull)")
        self.assertEqual((len(ls), aus), (180, []))


if __name__ == "__main__":
    unittest.main()
