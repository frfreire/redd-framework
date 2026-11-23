#!/usr/bin/env python3
"""Testes de calibrar.py (regras da entrada aplicadas a dados sinteticos) e do resolvedor de parametros por (protocolo, n, W)."""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import calibrar  # noqa: E402
import grade  # noqa: E402

ENTRADA = grade.carregar_entrada()


def degrau(status, conf):
    return {"demanda": {"ThetaStatus": status, "ConfRate_tx_per_s": str(conf)}}


class Calibrar(unittest.TestCase):
    def test_theta_hat_e_a_mediana_do_plato(self):
        esc = [degrau("NOT_SATURATED", 90), degrau("SATURATED", 182.2), degrau("SATURATED", 184.4), degrau("SATURATED", 184.5)]
        self.assertAlmostEqual(calibrar.theta_hat(esc), 184.4)

    def test_sem_plato_nao_inventa_theta(self):
        self.assertIsNone(calibrar.theta_hat([degrau("SATURATED", 100)]))
        self.assertIsNone(calibrar.theta_hat([degrau("SATURATED", 100), degrau("SATURATED", 150)]))  # dispersao > 5%
        self.assertIsNone(calibrar.theta_hat([degrau("NOT_SATURATED", 100), degrau("NOT_MEASURED", 100)]))

    def test_lambda_b_segue_a_regra_e_os_timeouts_sao_m_vezes_tb(self):
        esc = [degrau("SATURATED", 200.0), degrau("SATURATED", 200.0)]
        matriz = [{"proto": "hotstuff", "n": 16, "W": "restrito", "Tb": 0.75, "rc": 0},
                  {"proto": "tendermint", "n": 4, "W": "institucional", "Tb": 0.05, "rc": 0},
                  {"proto": "pbft", "n": 4, "W": "institucional", "Tb": 0.06, "rc": 0},   # PBFT nao tem timeout
                  {"proto": "hotstuff", "n": 4, "W": "institucional", "rc": 1}]             # sem Tb: ignorada
        r = calibrar.calibrar(esc, matriz, ENTRADA)
        self.assertAlmostEqual(r["lambda_B_tps"], 2.5 * 200.0 / 100.0)
        self.assertEqual(r["por_n_W"]["hotstuff|16|restrito"], {"hs_view_timeout": 1.5})
        self.assertEqual(r["por_n_W"]["tendermint|4|institucional"],
                         {"tm_propose_timeout": 0.1, "tm_prevote_timeout": 0.1, "tm_precommit_timeout": 0.1})
        self.assertEqual(len(r["por_n_W"]), 2)

    def test_resolver_params_sobrescreve_por_n_W_e_por_protocolo(self):
        p = {"hs_view_timeout": 10, "duracao_s": 60, "janela_t0_s": 15,
             "por_n_W": {"hotstuff|16|restrito": {"hs_view_timeout": 1.5}},
             "duracao_por_protocolo": {"pos_casper": 3000}, "janela_t0_por_protocolo": {"pos_casper": 600}}
        c = {"protocolo": "hotstuff", "n": 16, "W": "restrito"}
        self.assertEqual(grade.resolver_params(p, c)["hs_view_timeout"], 1.5)
        self.assertEqual(grade.resolver_params(p, dict(c, n=4))["hs_view_timeout"], 10)
        cc = {"protocolo": "pos_casper", "n": 4, "W": "institucional"}
        r = grade.resolver_params(p, cc)
        self.assertEqual((r["duracao_s"], r["janela_t0_s"]), (3000, 600))


if __name__ == "__main__":
    unittest.main()
