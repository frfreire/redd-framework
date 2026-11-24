#!/usr/bin/env python3
"""Autoteste da ponte de carga: processos de chegada com media/forma conhecidas e medicao de latencia contra um servidor HTTP falso."""
import http.server
import json
import random
import statistics
import sys
import tempfile
import threading
import time
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import carga_fabric as cf  # noqa: E402


class Chegadas(unittest.TestCase):
    def test_poisson_tem_a_taxa_pedida(self):
        a = cf.chegadas_poisson(random.Random(1), 20.0, 500.0)
        self.assertAlmostEqual(len(a) / 500.0, 20.0, delta=0.6)
        gaps = [y - x for x, y in zip(a, a[1:])]
        self.assertAlmostEqual(statistics.mean(gaps), 1 / 20.0, delta=0.003)
        self.assertAlmostEqual(statistics.stdev(gaps) / statistics.mean(gaps), 1.0, delta=0.05)  # exponencial: CV = 1

    def test_mmpp2_tem_a_mesma_media_e_e_mais_agrupado_que_poisson(self):
        a = cf.chegadas_mmpp2(random.Random(2), 20.0, 4000.0)
        # uma corrida varia ~7% (poucas rajadas); a MEDIA de 40 sementes tem de bater com a pedida (erro padrao ~0,2)
        medias = [len(cf.chegadas_mmpp2(random.Random(100 + s), 20.0, 2000.0)) / 2000.0 for s in range(40)]
        self.assertAlmostEqual(statistics.mean(medias), 20.0, delta=0.8)
        gaps = [y - x for x, y in zip(a, a[1:])]
        self.assertGreater(statistics.stdev(gaps) / statistics.mean(gaps), 1.3)  # rajadas: CV > 1
        # fracao das chegadas dentro de rajada ~ eta = 0,5: janelas de 1 s com mais de 5x a media concentram metade da carga
        ctg = {}
        for t in a:
            ctg[int(t)] = ctg.get(int(t), 0) + 1
        altas = sum(v for v in ctg.values() if v > 5 * 20.0)
        self.assertAlmostEqual(altas / len(a), 0.5, delta=0.12)

    def test_mmpp2_exige_eta_maior_que_w_sobre_p(self):
        with self.assertRaises(ValueError):
            cf.chegadas_mmpp2(random.Random(3), 10.0, 100.0, eta=0.04)

    def test_quantil(self):
        self.assertEqual(cf.quantil(list(range(1, 101)), 95), 95)
        self.assertIsNone(cf.quantil([], 95))


class Servidor(http.server.BaseHTTPRequestHandler):
    def do_POST(self):  # noqa: N802
        self.rfile.read(int(self.headers.get("Content-Length", 0)))
        time.sleep(0.05)
        self.send_response(500 if Servidor.falha else 201)
        self.end_headers()
        self.wfile.write(b"{}")

    def log_message(self, *a):
        pass

    falha = False


class Medicao(unittest.TestCase):
    def setUp(self):
        self.srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Servidor)
        threading.Thread(target=self.srv.serve_forever, daemon=True).start()
        self.url = "http://127.0.0.1:%d" % self.srv.server_address[1]

    def tearDown(self):
        self.srv.shutdown()

    def test_latencia_medida_e_csvs(self):
        Servidor.falha = False
        with tempfile.TemporaryDirectory() as d:
            r = cf.executar(self.url, 20.0, "poisson", 4.0, 1.0, 7, d + "/x", 16, 5.0)
            self.assertEqual(r["erros"], 0)
            self.assertGreater(r["ok"], 30)
            self.assertAlmostEqual(r["Tt_p95_s"], 0.05, delta=0.04)  # o servidor falso demora 50 ms
            tt = (Path(d) / "x-tt.csv").read_text().splitlines()
            self.assertEqual(tt[0], "Seed;t0_s;NTx;Tt_p50_s;Tt_p95_s;Tt_p99_s;Tt_max_s")
            self.assertEqual(len((Path(d) / "x-tx.csv").read_text().splitlines()) - 1, r["geradas"])
            self.assertIn("FABRIC", (Path(d) / "x-demanda.csv").read_text())

    def test_ids_nao_colidem_entre_execucoes_com_a_mesma_semente(self):
        Servidor.falha = False
        vistos = []
        orig = cf.corpo
        cf.corpo = lambda i, s: (vistos.append(json.loads(orig(i, s))["id"]) or orig(i, s))
        try:
            with tempfile.TemporaryDirectory() as d:
                cf.executar(self.url, 10.0, "poisson", 1.0, 0.0, 5, d + "/a", 4, 5.0)
                cf.executar(self.url, 10.0, "mmpp2", 1.0, 0.0, 5, d + "/b", 4, 5.0)
        finally:
            cf.corpo = orig
        self.assertEqual(len(vistos), len(set(vistos)), "ids repetidos entre execucoes: o gateway rejeitaria como duplicados")

    def test_erro_http_nunca_vira_latencia_valida(self):
        Servidor.falha = True
        with tempfile.TemporaryDirectory() as d:
            r = cf.executar(self.url, 20.0, "poisson", 2.0, 0.0, 8, d + "/y", 8, 5.0)
            self.assertEqual(r["ok"], 0)
            self.assertGreater(r["erros"], 10)
            self.assertIn("NA", (Path(d) / "y-tt.csv").read_text())  # nenhuma tx valida: NA, nunca zero
        Servidor.falha = False


if __name__ == "__main__":
    unittest.main()
