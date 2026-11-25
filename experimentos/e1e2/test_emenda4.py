#!/usr/bin/env python3
"""Testes da emenda 4: grade das baterias novas (sensibilidade, cv2, reforco), linha de comando das variantes e analisar_cv."""
import sys
import unittest
from pathlib import Path

import numpy as np
import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import analisar_cv as cv  # noqa: E402
import grade  # noqa: E402

ENT = grade.carregar_entrada()
P = yaml.safe_load(open(AQUI / "parametros-sensibilidade-emenda4.yaml", encoding="utf-8"))


def cmd(bateria, cid, params=P):
    c = next(x for x in grade.celulas(bateria, ENT) if x["id"] == cid)
    return " ".join(grade.comando(c, params, ENT, "saida"))


class Grade(unittest.TestCase):
    def test_contagens_e_sementes_disjuntas(self):
        self.assertEqual({b: len(grade.celulas(b, ENT)) for b in ("sensibilidade", "cv2", "reforco")},
                         {"sensibilidade": 26, "cv2": 42, "reforco": 96})
        bases = [v for k, v in grade.SEMENTE_BASE.items() if k not in ("e1t", "cv2t")]  # e1t = e1 de proposito (pareado, emenda 6)
        self.assertEqual(len(bases), len(set(bases)))
        self.assertEqual(grade.SEMENTE_BASE["e1t"], grade.SEMENTE_BASE["e1"])
        self.assertEqual(grade.SEMENTE_BASE["cv2t"], grade.SEMENTE_BASE["cv2"])  # pareado (emenda 7)

    def test_ids_unicos_e_variantes_certas(self):
        ids = [c["id"] for c in grade.celulas("sensibilidade", ENT)]
        self.assertEqual(len(ids), len(set(ids)))
        self.assertTrue(all(c["protocolo"] == "hotstuff" for c in grade.celulas("sensibilidade", ENT) if c["variante"] in ("rot", "agg")))
        self.assertEqual(sorted({c["variante"] for c in grade.celulas("sensibilidade", ENT)}), ["L10", "L500", "agg", "rot", "tx4698", "tx7031"])

    def test_variantes_chegam_a_linha_de_comando(self):
        self.assertIn("--hs-leader-policy=ROTATING", cmd("sensibilidade", "sens-rot-hotstuff-n64-d10-phi0"))
        self.assertIn("--hs-signature-mode=AGGREGATED", cmd("sensibilidade", "sens-agg-hotstuff-n64-d100-phi0"))
        s = cmd("sensibilidade", "sens-L10-tendermint-n64-d100-phi0")
        self.assertIn("--demand-batch-max=10", s)
        self.assertIn("--tm-batch-size=10", s)
        s = cmd("sensibilidade", "sens-tx7031-hotstuff-n64-d10-phi0")
        self.assertIn("--demand-tx-bytes=7031", s)
        self.assertIn("--hs-tx-size=7031", s)
        # o caso base nao muda
        base = cmd("e1", "e1-hotstuff-n64-d10-poisson-institucional", P)
        self.assertIn("--hs-leader-policy=STABLE", base)
        self.assertIn("--hs-signature-mode=INDIVIDUAL", base)

    def test_ataque_na_ablacao_do_lider(self):
        s = cmd("sensibilidade", "sens-rot-hotstuff-n16-d10-phi0.1")
        self.assertIn("--attack=EQUIVOCATION", s)
        self.assertIn("--byzantine-count=2", s)
        self.assertIn("--hs-leader-policy=ROTATING", s)

    def test_timeout_por_variante_e_replicacoes_por_bateria(self):
        c = next(x for x in grade.celulas("sensibilidade", ENT) if x["id"] == "sens-tx7031-hotstuff-n64-d10-phi0")
        self.assertGreater(grade.resolver_params(P, c)["hs_view_timeout"], 3.0)  # 2 x Tb de blocos grandes, nao o do caso base
        p2 = dict(P, replicacoes_reforco=500, replicacoes_validacao=10)
        r = next(x for x in grade.celulas("reforco", ENT))
        self.assertEqual(grade.resolver_params(p2, r)["replicacoes"], 500)
        v = next(x for x in grade.celulas("cv2", ENT))
        self.assertEqual(grade.resolver_params(p2, v)["replicacoes"], 10)
        e = next(x for x in grade.celulas("e1", ENT))
        self.assertNotIn(grade.resolver_params(p2, e)["replicacoes"], (500, 10))


def linhas(rng, ns, ms, fn, reps=4, proto="pbft"):
    return [{"celula": "c", "protocolo": proto, "n": n, "mult": m, "regime": "poisson", "W": "institucional", "phi": 0.0,
             "Tb": fn(n, m) * (1 + rng.normal(0, 0.01)), "Theta": None, "U_block_max": 0.01 * n, "Ltx_p95": 0.05 * n}
            for n in ns for m in ms for _ in range(reps)]


class AnaliseCV(unittest.TestCase):
    ENTRADA = {"B_regras": {"limiares_descritivos": {"L_max_s": [2, 5, 10], "U_max": [0.5, 0.7, 0.9], "MAPE_max": 0.10},
                            "razao_pico_media": {"eta": 0.5, "W_janela_sobre_P": 0.05}}}

    def test_poli2_valida_quando_a_verdade_e_polinomial_e_o_loglog_nao(self):
        rng = np.random.default_rng(1)
        f = lambda n, m: 0.05 + 1e-5 * n * m ** 0.5 + 2e-6 * n * n  # noqa: E731  (aditivo: log-log nao captura)
        e1 = linhas(rng, [4, 16, 64, 128], [1, 10, 100], f)
        val = linhas(rng, [256, 400, 800], [10, 100], f)
        r = cv.candidatos(e1, val, self.ENTRADA)["pbft"]
        self.assertLess(r["poli2_por_demanda"]["mape"], r["loglog"]["mape"])
        self.assertTrue(r["poli2_por_demanda"]["mape_dentro_do_limiar"] or r["poli2_por_demanda"]["mape"] < 0.2)

    def test_loglog_valida_quando_a_verdade_e_lei_de_potencia(self):
        rng = np.random.default_rng(2)
        f = lambda n, m: 0.01 * n ** 1.1 * m ** 0.3  # noqa: E731
        r = cv.candidatos(linhas(rng, [4, 16, 64, 128], [1, 10, 100], f), linhas(rng, [256, 400, 800], [10, 100], f), self.ENTRADA)["pbft"]
        for mod in ("loglog", "translog", "por_demanda"):
            self.assertLess(r[mod]["mape"], 0.1, mod)

    def test_fronteira_observada_e_monotona_e_nao_extrapola(self):
        rng = np.random.default_rng(3)
        ls = linhas(rng, [4, 16, 64, 128, 256], [10], lambda n, m: 1.0)
        fr = cv.fronteira_observada(ls, "Ltx_p95", [2, 5], ["pbft"])["pbft|d10"]["n_max_observado"]
        self.assertEqual(fr["2"], 16 if 0.05 * 64 > 2 else 64)   # Ltx = 0,05 n: 3,2 s em n=64 > 2 => para em 16
        self.assertEqual(fr["5"], 64 if 0.05 * 128 > 5 else 128)  # 6,4 s em n=128 > 5 => para em 64
        self.assertEqual(cv.fronteira_observada(ls, "Ltx_p95", [2], ["tendermint"])["tendermint|d10"], "NAO_MEDIDO")

    def test_cv1a_compara_theta_com_lambda_pico(self):
        ls = [{"protocolo": "pbft", "n": 64, "W": "institucional", "mult": 100, "regime": "poisson", "Theta": 300.0},
              {"protocolo": "pbft", "n": 64, "W": "institucional", "mult": 100, "regime": "mmpp2", "Theta": 9999.0},  # nao entra: so Poisson
              {"protocolo": "pbft", "n": 16, "W": "institucional", "mult": 100, "regime": "poisson", "Theta": None}]
        r = cv.cv1a(ls, {"lambda_B_tps": 5.0}, self.ENTRADA)
        self.assertEqual(r["razao_pico_media"], 10.0)
        l64 = next(x for x in r["linhas"] if x["n"] == 64)
        self.assertEqual(l64["theta_ge_lambda_pico"], {"d1": True, "d10": False, "d100": False})  # pico = 10*mult*5: 50, 500, 5000
        self.assertEqual(l64["theta_hat"], 300.0)
        l16 = next(x for x in r["linhas"] if x["n"] == 16)
        self.assertIsNone(l16["theta_hat"])
        self.assertIn("NAO_SATUROU", l16["theta_nota"])


if __name__ == "__main__":
    unittest.main()
