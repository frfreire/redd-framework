#!/usr/bin/env python3
"""Testes da leitura do CSV por bloco e da montagem do dataset (esquema: Time = instante ABSOLUTO; BlockFinalizationTime = LATENCIA)."""
import sys
import tempfile
import unittest
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import analisar  # noqa: E402

CAB = ("Time,NodeID,BlockHeight,BlockHashCode,BlockSize,BlockCreationTime,BlockCreator,BlockFinalizationTime,TrafficUntilFinalization,"
       "Tb_AvgFinalizationTime_s,Cb_AvgTraffic_MB,BFT_ByzantineTolerance_pct,Pdv_DoubleSend_SuccessProbability_pct")


def escreve(caminho, blocos):
    """blocos: lista de (criacao, latencia, tx, trafego_bytes). Time = criacao + latencia (identidade do esquema real)."""
    linhas = ["# comentario", CAB]
    for i, (cr, lat, tx, tr) in enumerate(blocos):
        cr, lat = float(cr), float(lat)  # numpy 2 faz repr(np.float64) = "np.float64(...)"
        linhas.append("%r,0,%d,1,%d,%r,0,%r,%d,0,0,100.0,0.0" % (cr + lat, i + 1, tx * 512, cr, lat, tr))
    Path(caminho).write_text("\n".join(linhas) + "\n", encoding="utf-8")


class LerBlocos(unittest.TestCase):
    def test_time_e_o_instante_absoluto_e_a_outra_coluna_e_a_latencia(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "b.csv"
            escreve(p, [(0.0, 0.06, 3, 2000), (0.5, 0.10, 2, 3000), (1.0, 0.20, 0, 4000)])
            t, lat, cb, tx = analisar.ler_blocos(p)
            self.assertTrue(np.allclose(t, [0.06, 0.60, 1.20]))       # absoluto = criacao + latencia
            self.assertTrue(np.allclose(lat, [0.06, 0.10, 0.20]))      # latencia NAO e instante
            self.assertTrue(np.allclose(cb, [0.002, 0.003, 0.004]))
            self.assertTrue(np.allclose(tx / 512.0, [3, 2, 0]))

    def test_ordena_por_instante_de_finalizacao(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "b.csv"
            escreve(p, [(5.0, 0.1, 1, 1), (0.0, 0.1, 1, 1)])
            t, _, _, _ = analisar.ler_blocos(p)
            self.assertTrue(np.all(np.diff(t) > 0))

    def test_arquivo_sem_blocos(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "b.csv"
            p.write_text("# c\n" + CAB + "\n", encoding="utf-8")
            t, lat, cb, tx = analisar.ler_blocos(p)
            self.assertEqual(len(t), 0)


class WelchCelula(unittest.TestCase):
    def test_acha_o_transiente_plantado_em_segundos_absolutos(self):
        rng = np.random.default_rng(1)
        with tempfile.TemporaryDirectory() as d:
            for k in range(6):
                blocos = []
                for i in range(400):
                    cr = i * 0.1
                    lat = 0.05 + 0.5 * np.exp(-i / 25.0) + rng.normal(0, 0.003)   # transiente de latencia
                    blocos.append((cr, max(lat, 0.001), 2, 1000))
                escreve(Path(d) / ("x-4v-t%d.csv" % k), blocos)
            r = analisar.welch_celula(d, duracao_s=40.0)
            self.assertEqual(r["estado"], "OK", r)
            # latencia chega a ~5% do platô por volta do bloco ~60-110 => ~6-11 s de simulacao (Time absoluto)
            self.assertTrue(4.0 <= r["tempo_s"] <= 16.0, r)

    def test_poucos_blocos_nao_e_confiavel(self):
        with tempfile.TemporaryDirectory() as d:
            for k in range(4):
                escreve(Path(d) / ("x-4v-t%d.csv" % k), [(i, 1.0, 1, 1) for i in range(5)])
            self.assertEqual(analisar.welch_celula(d, 100.0)["estado"], "NAO_CONFIAVEL")

    def test_corte_depois_da_metade_da_corrida_nao_e_confiavel(self):
        rng = np.random.default_rng(2)
        with tempfile.TemporaryDirectory() as d:
            for k in range(6):   # latencia que cresce sempre: nao ha platô
                escreve(Path(d) / ("x-4v-t%d.csv" % k), [(i * 0.1, 0.01 + 0.01 * i + rng.normal(0, 0.001), 1, 1) for i in range(200)])
            r = analisar.welch_celula(d, duracao_s=20.0)
            self.assertEqual(r["estado"], "NAO_CONFIAVEL", r)


if __name__ == "__main__":
    unittest.main()
