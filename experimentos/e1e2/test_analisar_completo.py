#!/usr/bin/env python3
"""Autoteste de analisar_completo.py com dados sinteticos de resposta CONHECIDA (nenhum numero de pesquisa)."""
import sys
import unittest
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import analisar_completo as ac  # noqa: E402

ENTRADA = {"B_regras": {"limiares_descritivos": {"L_max_s": [2, 5, 10], "U_max": [0.5, 0.7, 0.9], "MAPE_max": 0.10}}}


def linhas_potencia(rng, ns, mults, a=0.01, bn=1.2, bm=0.3, protos=("pbft", "tendermint", "hotstuff"), reps=6, ruido=0.02):
    out = []
    for p in protos:
        for n in ns:
            for m in mults:
                for r in range(reps):
                    tb = a * n ** bn * m ** bm * np.exp(rng.normal(0, ruido))
                    out.append({"celula": "%s-%d-%d" % (p, n, m), "protocolo": p, "n": n, "mult": m, "regime": "poisson", "W": "institucional",
                                "phi": 0.0, "Tb": tb, "Cb": 1.0, "ConfRate": 5.0, "U_run_max": 0.4})
    return out


class Metamodelo(unittest.TestCase):
    def test_lei_de_potencia_recuperada_e_validada_fora_da_faixa(self):
        rng = np.random.default_rng(1)
        e1 = linhas_potencia(rng, [4, 16, 64, 128], [1, 10, 100])
        val = linhas_potencia(rng, [256, 400, 800], [10, 100])
        r = ac.metamodelos(e1, val, ENTRADA)
        for p in ac.BFT:
            self.assertAlmostEqual(r[p]["coef_b0_bn_bmult"][1], 1.2, delta=0.05)
            self.assertAlmostEqual(r[p]["coef_b0_bn_bmult"][2], 0.3, delta=0.05)
            self.assertLess(r[p]["mape"], 0.05)
            self.assertTrue(r[p]["mape_dentro_do_limiar"])
            self.assertEqual(r[p]["pontos_validacao"], 6)
            # n_max inverte o metamodelo: Tb(n_max) = L
            nm = r[p]["n_max"]["5s"]["d10"]
            self.assertAlmostEqual(0.01 * nm ** 1.2 * 10 ** 0.3, 5.0, delta=0.5)
            self.assertEqual(r[p]["n_max_faixa_validada"], [4, 800])
            self.assertEqual(r[p]["n_max_validado"]["5s"]["d10"], 4 <= nm <= 800)

    def test_modelo_errado_fora_da_faixa_e_detectado(self):
        rng = np.random.default_rng(2)
        e1 = linhas_potencia(rng, [4, 16, 64, 128], [1, 10, 100])
        val = linhas_potencia(rng, [256, 400, 800], [10, 100], bn=2.0)  # o expoente muda fora da faixa
        r = ac.metamodelos(e1, val, ENTRADA)
        self.assertFalse(r["pbft"]["mape_dentro_do_limiar"])
        self.assertFalse(any(x for d in r["pbft"]["n_max_validado"].values() for x in d.values()))
        self.assertLess(r["pbft"]["cobertura_ip95"], 0.5)

    def test_sem_validacao_declara_nao_medido(self):
        rng = np.random.default_rng(3)
        r = ac.metamodelos(linhas_potencia(rng, [4, 16, 64, 128], [1, 10, 100]), [], ENTRADA)
        self.assertIn("NAO_MEDIDO", r["pbft"]["validacao"])


class Testes(unittest.TestCase):
    def test_games_howell_e_art_acham_o_plantado_e_nao_inventam(self):
        rng = np.random.default_rng(4)
        linhas = []
        for p, mu in (("a", 1.0), ("b", 1.0), ("c", 3.0)):
            for phi in (0.0, 0.1):
                for _ in range(30):
                    linhas.append({"protocolo": p, "phi": phi, "regime": "poisson", "Tb": mu + rng.normal(0, 0.2), "Cb": 1.0 + rng.normal(0, 0.1),
                                   "ConfRate": 5.0 + rng.normal(0, 0.1), "n": 16, "mult": 10, "W": "institucional"})
        gh = {(x["a"], x["b"]): x for x in ac.gh_holm(linhas, "Tb", "protocolo")}
        self.assertGreater(gh[("a", "b")]["p_holm"], 0.05)   # a e b iguais: nao inventa diferenca
        self.assertLess(gh[("a", "c")]["p_holm"], 1e-6)
        art = ac.art_holm(linhas, "Tb", ["protocolo", "phi", "regime"][:2])
        self.assertLess(art["protocolo"]["p_holm"], 1e-6)
        self.assertGreater(art["phi"]["p_holm"], 0.05)

    def test_limiares_descritivos_sao_fracoes(self):
        rng = np.random.default_rng(5)
        l = ac.limiares(linhas_potencia(rng, [4, 128], [1], reps=3), ENTRADA)
        self.assertEqual(l["pbft"]["celulas"], 2)
        self.assertEqual(l["pbft"]["U_max"][0.5], 1.0)
        self.assertEqual(l["pbft"]["L_max_s"][2.0], 0.5)  # n=4: 0,02 s <= 2; n=128: 3,4 s > 2
        self.assertEqual(l["pbft"]["L_max_s"][5.0], 1.0)


if __name__ == "__main__":
    unittest.main()
