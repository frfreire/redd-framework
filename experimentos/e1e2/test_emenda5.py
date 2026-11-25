#!/usr/bin/env python3
"""Testes da emenda 5: bateria fabric_cmp (parametros do orderer do Fabric no simulador) e a linha de comando com T."""
import sys
import unittest
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import grade  # noqa: E402

ENT = grade.carregar_entrada()
P = yaml.safe_load(open(AQUI / "parametros-validacao-emenda3.yaml", encoding="utf-8"))


def cmd(cid):
    c = next(x for x in grade.celulas("fabric_cmp", ENT) if x["id"] == cid)
    return grade.comando(c, P, ENT, "saida")


class FabricCmp(unittest.TestCase):
    def test_grade(self):
        cs = grade.celulas("fabric_cmp", ENT)
        self.assertEqual(sorted(c["id"] for c in cs), sorted("fabcmp-%s-pbft-n4-d%d" % (v, m) for v in ("T0", "T2") for m in (1, 10)))
        self.assertEqual(grade.SEMENTE_BASE["fabric_cmp"], 12_000_000)
        self.assertEqual(len(set(v for k, v in grade.SEMENTE_BASE.items() if k not in ("e1t", "cv2t"))), len(grade.SEMENTE_BASE) - 2)

    def test_T_so_na_variante_T2_e_parametros_iguais_ao_configtx(self):
        t2, t0 = cmd("fabcmp-T2-pbft-n4-d1"), cmd("fabcmp-T0-pbft-n4-d1")
        self.assertIn("--demand-close-time-s=2.0", t2)
        self.assertFalse(any(a.startswith("--demand-close-time-s") for a in t0))
        for c in (t2, t0):
            self.assertIn("--demand-batch-max=10", c)      # MaxMessageCount do configtx.yaml
            self.assertIn("--demand-t0=30.0", c)           # mesmo t0 do rodar_fabric.py
            self.assertIn("--load-record-t0=30.0", c)
            self.assertIn("--validators=4", c)

    def test_sem_variante_nada_muda_nas_outras_baterias(self):
        c = next(x for x in grade.celulas("e1", ENT) if x["protocolo"] == "pbft")
        s = " ".join(grade.comando(c, P, ENT, "saida"))
        self.assertNotIn("close-time", s)
        self.assertIn("--demand-batch-max=100", s)


if __name__ == "__main__":
    unittest.main()
