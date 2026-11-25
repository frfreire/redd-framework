#!/usr/bin/env python3
"""Testes da grade (contagens, ids, sementes disjuntas, parametros obrigatorios) e fumaca real de 4 celulas."""
import copy
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import grade  # noqa: E402

ENTRADA = grade.carregar_entrada()
# FIXTURE de teste (valores de pesquisa saem do piloto, nao daqui)
P = {"lambda_B_tps": 5.0, "duracao_s": 40, "janela_t0_s": 10, "periodo_s": 20, "sat_t": 6, "replicacoes": 1,
     "pbft_max_future_horizon": 1000, "hs_view_timeout": 10, "hs_max_future_view_horizon": 1000,
     "hs_voter_encoding": "BITMAP", "tm_propose_timeout": 1.0, "tm_prevote_timeout": 1.0, "tm_precommit_timeout": 1.0,
     "tm_max_future_horizon": 1000, "tm_proposer_signature_size": 64, "tx_gas": 21000}


class Grade(unittest.TestCase):
    def test_contagens(self):
        for b, n in grade.contagem_esperada().items():
            self.assertEqual(len(grade.celulas(b, ENTRADA)), n, b)

    def test_e1_cobre_todos_os_niveis(self):
        cs = grade.celulas("e1", ENTRADA)
        self.assertEqual({c["n"] for c in cs}, {4, 16, 64, 128})
        self.assertEqual({c["mult"] for c in cs}, {1, 10, 100})
        self.assertEqual({c["regime"] for c in cs}, {"poisson", "mmpp2"})
        self.assertEqual({c["W"] for c in cs}, {"institucional", "restrito"})
        self.assertEqual({c["protocolo"] for c in cs}, set(grade.PROTOCOLO_MVP))
        self.assertEqual(len({c["id"] for c in cs}), 240)

    def test_e2_todos_os_protocolos_atacaveis(self):
        self.assertTrue(all(c["suporta_ataque"] for c in grade.celulas("e2", ENTRADA)))  # 30 celulas executaveis
        self.assertEqual({c["protocolo"] for c in grade.celulas("e2", ENTRADA) if c["phi"] > 0}, set(grade.PROTOCOLO_MVP))

    def test_sementes_disjuntas(self):
        bases = sorted(v for k, v in grade.SEMENTE_BASE.items() if k not in ("e1t", "cv2t"))  # e1t = e1 de proposito (pareado, emenda 6)
        for a, b in zip(bases, bases[1:]):
            self.assertGreaterEqual(b - a, 1_000_000)
        self.assertGreater(min(bases), 1_000_000)

    def test_parametro_ausente_falha(self):
        cel = grade.celulas("e1", ENTRADA)[0]
        p = dict(P)
        del p["lambda_B_tps"]
        with self.assertRaises(KeyError):
            grade.comando(cel, p, ENTRADA, "out")
        p = dict(P)
        p["pbft_max_future_horizon"] = None
        with self.assertRaises(KeyError):
            grade.comando(cel, p, ENTRADA, "out")

    def test_ataque_gera_as_flags_do_e2(self):
        for c in grade.celulas("e2", ENTRADA):
            a = " ".join(grade.comando(c, P, ENTRADA, "out"))
            if c["phi"] > 0:
                self.assertIn("--attack=EQUIVOCATION", a, c["id"])
                f = grade.contagem_de_ataque(c["phi"], c["n"], c["protocolo"])
                self.assertIn("--byzantine-count=%d " % f if not a.endswith(str(f)) else "--byzantine-count=%d" % f, a, c["id"])
                excede = f > grade.limite_bft(grade.universo_do_sorteio(c["protocolo"], c["n"]))
                self.assertEqual("--allow-beyond-bft-threshold=true" in a, excede, c["id"])
            else:
                self.assertNotIn("--attack", a, c["id"])

    def test_phi_sobre_os_validadores_do_protocolo(self):
        self.assertEqual(grade.universo_do_sorteio("posa_parlia", 16), 5)
        self.assertEqual(grade.universo_do_sorteio("pbft", 16), 16)
        self.assertEqual(grade.universo_do_sorteio("posa_parlia", 4), 1)
        self.assertEqual(grade.universo_do_sorteio("posa_parlia", 128), 38)
        self.assertEqual([grade.contagem_de_ataque(p, 16, "posa_parlia") for p in (0.0, 0.10, 0.30)], [0, 1, 2])
        self.assertEqual([grade.contagem_de_ataque(p, 16, "pos_casper") for p in (0.0, 0.10, 0.30)], [0, 2, 5])
        cs = {(c["protocolo"], c["phi"]): c for c in grade.celulas("e2", ENTRADA)}
        self.assertEqual(cs[("posa_parlia", 0.3)]["f"], 2)
        self.assertEqual(cs[("posa_parlia", 0.3)]["universo"], 5)
        self.assertEqual(cs[("posa_parlia", 0.3)]["phi_efetivo"], 0.4)  # fracao efetiva declarada
        self.assertEqual(cs[("pbft", 0.3)]["phi_efetivo"], round(5 / 16, 4))

    def test_limite_bft(self):
        self.assertEqual([grade.limite_bft(u) for u in (1, 3, 4, 5, 7, 16, 38)], [0, 0, 1, 1, 2, 5, 12])

    def test_contagem_de_ataque(self):
        self.assertEqual(grade.contagem_de_ataque(0.10, 16), 2)
        self.assertEqual(grade.contagem_de_ataque(0.30, 16), 5)
        self.assertEqual(grade.contagem_de_ataque(0.0, 16), 0)

    def test_comando_tem_flags_obrigatorias(self):
        for c in grade.celulas("e1", ENTRADA)[::17]:
            a = " ".join(grade.comando(c, P, ENTRADA, "out"))
            for f in ("--trials=", "--seed=", "--n-semantics=nodes", "-XX:hashCode=3", "--load-record=true", "--demand-regime=",
                      "--demand-rate-tps=", "--node-bandwidth-mbps="):
                self.assertIn(f, a, c["id"])
            self.assertEqual(("--demand-mmpp-eta" in a), c["regime"] == "mmpp2", c["id"])

    def test_taxa_e_multiplicador(self):
        c = next(c for c in grade.celulas("e1", ENTRADA) if c["mult"] == 100 and c["protocolo"] == "pbft")
        self.assertIn("--demand-rate-tps=500.0", grade.comando(c, P, ENTRADA, "out"))


@unittest.skipUnless(os.environ.get("E1E2_FUMACA") == "1", "fumaca real so com E1E2_FUMACA=1 (precisa de mvn compile)")
class Fumaca(unittest.TestCase):
    def test_uma_celula_por_protocolo_roda(self):
        raiz = grade.RAIZ
        cp = (raiz / "target" / "cp.txt").read_text().strip()
        p = dict(P, classpath_extra=cp)
        for proto in ("pbft", "hotstuff", "tendermint", "pos_casper", "posa_parlia"):
            cel = {"id": "fumaca-" + proto, "bateria": "piloto", "protocolo": proto, "n": 4, "mult": 1, "regime": "poisson",
                   "W": "institucional", "phi": 0.0}
            if proto == "pos_casper":
                pass
            with tempfile.TemporaryDirectory() as d:
                pp = dict(p, duracao_s=120 if proto.startswith("pos") else 40)
                r = subprocess.run(grade.comando(cel, pp, ENTRADA, d), cwd=raiz, capture_output=True, text=True)
                self.assertEqual(r.returncode, 0, proto + r.stderr[-400:])
                nomes = [x.name for x in Path(d).rglob("*")]
                self.assertTrue(any(n.endswith("-demanda.csv") for n in nomes), proto + str(nomes))


if __name__ == "__main__":
    unittest.main()
