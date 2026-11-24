#!/usr/bin/env python3
"""Testes de executar/coletar/checar-integridade com executor falso (sem JVM) e uma fumaca real opcional (E1E2_FUMACA=1)."""
import importlib.util
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import coletar  # noqa: E402
import executar  # noqa: E402
import grade  # noqa: E402


def carregar(nome, arquivo):
    spec = importlib.util.spec_from_file_location(nome, AQUI / arquivo)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


checar = carregar("checar_integridade", "checar-integridade.py")


class R:
    def __init__(self, rc=0):
        self.returncode, self.stdout, self.stderr = rc, "", ""


CEL = {"id": "x"}


class Timeout(unittest.TestCase):
    def test_timeout_mata_a_arvore_e_nao_trava_nos_pipes_herdados(self):
        import time
        pai = ("import subprocess, sys, time; subprocess.Popen([sys.executable, '-c', 'import time; time.sleep(60)']); time.sleep(60)")
        t0 = time.time()
        with self.assertRaises(subprocess.TimeoutExpired):
            executar.rodar_com_arvore([sys.executable, "-c", pai], timeout=2)
        self.assertLess(time.time() - t0, 20, "o neto que herdou os pipes foi morto junto (subprocess.run puro esperaria ~60 s)")


class Executar(unittest.TestCase):
    def test_sucesso_grava_ok_so_com_resultado(self):
        with tempfile.TemporaryDirectory() as d:
            def runner(argv, **kw):
                (Path(d) / "mvp-results.csv").write_text("x")
                return R(0)
            regs = executar.rodar_celula(CEL, ["x"], d, 5, d, runner)
            self.assertEqual([r["estado"] for r in regs], ["OK"])
            self.assertTrue(executar.feita(d))

    def test_rc_zero_sem_resultado_nao_e_integra_e_repete_uma_vez(self):
        with tempfile.TemporaryDirectory() as d:
            n = []
            regs = executar.rodar_celula(CEL, ["x"], d, 5, d, lambda *a, **k: (n.append(1), R(0))[1])
            self.assertEqual([r["estado"] for r in regs], ["FALHOU", "FALHOU"])
            self.assertEqual(len(n), 2)
            self.assertFalse(executar.feita(d))

    def test_falha_depois_sucesso(self):
        with tempfile.TemporaryDirectory() as d:
            estados = iter([R(1), R(0)])

            def runner(argv, **kw):
                r = next(estados)
                if r.returncode == 0:
                    (Path(d) / "mvp-results.csv").write_text("x")
                return r
            regs = executar.rodar_celula(CEL, ["x"], d, 5, d, runner)
            self.assertEqual([r["estado"] for r in regs], ["FALHOU", "OK"])
            self.assertTrue(executar.feita(d))

    def test_timeout(self):
        with tempfile.TemporaryDirectory() as d:
            def runner(argv, **kw):
                raise subprocess.TimeoutExpired(argv, 1)
            regs = executar.rodar_celula(CEL, ["x"], d, 1, d, runner)
            self.assertEqual([r["estado"] for r in regs], ["TIMEOUT", "TIMEOUT"])
            self.assertFalse(executar.feita(d))


def celula_falsa(raiz, cel, trials=1, menos_um=None):
    d = Path(raiz) / cel["id"]
    d.mkdir(parents=True)
    (d / ".ok").write_text("ok")
    (d / "mvp-results.csv").write_text("x")
    for t in range(trials):
        pref = "p-4v-t%d" % t
        sent = -1 if menos_um == "SentTotal_B" else 1000
        (d / (pref + "-corrida.csv")).write_text("# c\nSeed,SentTotal_B,RecvTotal_B,U_run_max\n1,%s,999,0.5\n" % sent)
        (d / (pref + "-demanda.csv")).write_text("# s\nSeed,Generated,Taken,ThetaStatus\n1,50,40,NOT_SATURATED\n")


class Coletar(unittest.TestCase):
    def test_consolida_e_marca_celula_faltante(self):
        e = grade.carregar_entrada()
        cs = grade.celulas("piloto", e)
        with tempfile.TemporaryDirectory() as d:
            celula_falsa(d, cs[0], trials=2)
            linhas = coletar.consolidar(d, "piloto", e)
            self.assertEqual(len(linhas), 2 + 19)
            ok = [l for l in linhas if l["estado"] == "OK"]
            self.assertEqual(len(ok), 2)
            self.assertEqual(ok[0]["corrida.SentTotal_B"], "1000")
            self.assertEqual(ok[0]["demanda.ThetaStatus"], "NOT_SATURATED")
            self.assertEqual(sum(1 for l in linhas if l["estado"] == "NAO_MEDIDO"), 19)


class Deadlock(unittest.TestCase):
    def test_deadlock_vira_coluna_e_pbft_sob_ataque_exige_o_arquivo(self):
        e = grade.carregar_entrada()
        cs = grade.celulas("e2", e)
        pbft = next(c for c in cs if c["protocolo"] == "pbft" and c["phi"] > 0)
        with tempfile.TemporaryDirectory() as d:
            for c in cs:
                celula_falsa(d, c)
            # sem o arquivo: a celula PBFT sob ataque diverge
            ps = [p for p in checar.checar(d, "e2", e) if pbft["id"] in p]
            self.assertEqual(len(ps), 1)
            self.assertIn("deadlock", ps[0])
            for c in cs:
                if c["protocolo"] in ("pbft", "hotstuff") and c["phi"] > 0:
                    (Path(d) / c["id"] / "r-deadlock.csv").write_text("Protocol;n;trials;trialsDeadlock;trialsMedidos" + chr(10) + "PBFT;16;9;1;8" + chr(10))
                    (Path(d) / c["id"] / "p-4v-t0-travado.flag").write_text("travado")
            # com o arquivo: sem problema, e as colunas aparecem no consolidado
            self.assertEqual(checar.checar(d, "e2", e), [])
            linhas = [l for l in coletar.consolidar(d, "e2", e) if l["celula"] == pbft["id"]]
            self.assertEqual(linhas[0]["deadlock.trialsDeadlock"], "1")
            self.assertEqual(linhas[0]["deadlock.trialsMedidos"], "8")


class Travado(unittest.TestCase):
    def test_marcador_do_trial_travado_e_phi_efetivo_no_consolidado(self):
        e = grade.carregar_entrada()
        cs = grade.celulas("e2", e)
        parlia = next(c for c in cs if c["protocolo"] == "posa_parlia" and c["phi"] == 0.3)
        pbft = next(c for c in cs if c["protocolo"] == "pbft" and c["phi"] > 0)
        with tempfile.TemporaryDirectory() as d:
            for c in cs:
                celula_falsa(d, c, trials=3)
            for c in cs:
                if c["protocolo"] in ("pbft", "hotstuff") and c["phi"] > 0:
                    (Path(d) / c["id"] / "r-deadlock.csv").write_text("Protocol;n;trials;trialsDeadlock;trialsMedidos" + chr(10) + "PBFT;16;3;1;2" + chr(10))
                    if c["id"] != pbft["id"]:
                        (Path(d) / c["id"] / "p-4v-t1-travado.flag").write_text("travado")
            # o trial 1 do PBFT travou: corrida/demanda com valores neutros (-1 em SentTotal seria acusado se nao fosse travado)
            (Path(d) / pbft["id"] / "p-4v-t1-travado.flag").write_text("travado")
            (Path(d) / pbft["id"] / "p-4v-t1-corrida.csv").write_text("# c" + chr(10) + "Seed,SentTotal_B,RecvTotal_B,U_run_max" + chr(10) + "1,-1,-1,-1" + chr(10))
            self.assertEqual(checar.checar(d, "e2", e), [], "trial travado nao e acusado como -1 indevido")
            linhas = [l for l in coletar.consolidar(d, "e2", e) if l["celula"] == pbft["id"]]
            self.assertEqual(sorted(l["travado"] for l in linhas), ["0", "0", "1"])
            lp = next(l for l in coletar.consolidar(d, "e2", e) if l["celula"] == parlia["id"])
            self.assertEqual((lp["universo"], lp["f"], lp["phi_efetivo"]), (5, 2, 0.4))  # fracao efetiva declarada
            # sem o marcador o -1 volta a ser acusado
            (Path(d) / pbft["id"] / "p-4v-t1-travado.flag").unlink()
            self.assertTrue(any("SentTotal_B" in x for x in checar.checar(d, "e2", e)))


class Consistencia(unittest.TestCase):
    def test_flags_devem_bater_com_o_deadlock_csv_e_a_repeticao_limpa_marcadores_velhos(self):
        e = grade.carregar_entrada()
        cs = grade.celulas("e2", e)
        pbft = next(c for c in cs if c["protocolo"] == "pbft" and c["phi"] > 0)
        with tempfile.TemporaryDirectory() as d:
            for c in cs:
                celula_falsa(d, c, trials=3)
                if c["protocolo"] in ("pbft", "hotstuff") and c["phi"] > 0:
                    (Path(d) / c["id"] / "r-deadlock.csv").write_text("Protocol;n;trials;trialsDeadlock;trialsMedidos" + chr(10) + "PBFT;16;3;1;2" + chr(10))
                    (Path(d) / c["id"] / "p-4v-t1-travado.flag").write_text("travado")
            self.assertEqual(checar.checar(d, "e2", e), [])
            (Path(d) / pbft["id"] / "p-4v-t1-travado.flag").unlink()  # flag perdido: o B1 reabriria
            self.assertTrue(any("marcados travados" in x for x in checar.checar(d, "e2", e)))
            (Path(d) / pbft["id"] / "p-4v-t1-travado.flag").write_text("x")
            (Path(d) / pbft["id"] / "p-4v-t2-travado.flag").write_text("x")  # flag a mais
            self.assertTrue(any("marcados travados" in x for x in checar.checar(d, "e2", e)))

    def test_repeticao_apaga_marcadores_da_execucao_anterior(self):
        with tempfile.TemporaryDirectory() as d:
            (Path(d) / "p-4v-t8-travado.flag").write_text("x")
            (Path(d) / "mvp-results-deadlock.csv").write_text("velho")
            vistos = []

            def runner(argv, **kw):
                vistos.append(sorted(p.name for p in Path(d).iterdir()))
                (Path(d) / "mvp-results.csv").write_text("x")
                return R(0)
            executar.rodar_celula(CEL, ["x"], d, 5, d, runner)
            self.assertEqual(vistos[0], [], "antes de rodar, marcador e deadlock velhos foram removidos")


class Integridade(unittest.TestCase):
    def test_faltante_nao_declarada_diverge_e_declarada_passa(self):
        e = grade.carregar_entrada()
        cs = grade.celulas("piloto", e)
        with tempfile.TemporaryDirectory() as d:
            for c in cs:
                celula_falsa(d, c)
            self.assertEqual(checar.checar(d, "piloto", e), [])
            os_ok = Path(d) / cs[3]["id"] / ".ok"
            os_ok.unlink()
            self.assertEqual(len(checar.checar(d, "piloto", e)), 1)
            (Path(d) / "nao_suportadas.txt").write_text(cs[3]["id"] + "\n")
            self.assertEqual(checar.checar(d, "piloto", e), [])

    def test_menos_um_onde_devia_existir(self):
        e = grade.carregar_entrada()
        cs = grade.celulas("piloto", e)
        with tempfile.TemporaryDirectory() as d:
            for i, c in enumerate(cs):
                celula_falsa(d, c, menos_um="SentTotal_B" if i == 0 else None)
            p = checar.checar(d, "piloto", e)
            self.assertEqual(len(p), 1)
            self.assertIn("SentTotal_B", p[0])

    def test_comparar_md5(self):
        with tempfile.TemporaryDirectory() as a, tempfile.TemporaryDirectory() as b:
            (Path(a) / "x.csv").write_text("1")
            (Path(b) / "x.csv").write_text("1")
            self.assertEqual(checar.comparar(a, b), [])
            (Path(b) / "x.csv").write_text("2")
            (Path(b) / "y.csv").write_text("2")
            self.assertEqual(len(checar.comparar(a, b)), 2)


@unittest.skipUnless(os.environ.get("E1E2_FUMACA") == "1", "fumaca real so com E1E2_FUMACA=1")
class Fumaca(unittest.TestCase):
    def test_duas_celulas_do_piloto_de_ponta_a_ponta(self):
        import yaml
        cp = (grade.RAIZ / "target" / "cp.txt").read_text().strip()
        params = dict(lambda_B_tps=5.0, duracao_s=40, janela_t0_s=10, periodo_s=20, sat_t=6, replicacoes=1,
                      pbft_max_future_horizon=1000, hs_view_timeout=10, hs_max_future_view_horizon=1000,
                      hs_voter_encoding="BITMAP", tm_propose_timeout=1.0, tm_prevote_timeout=1.0, tm_precommit_timeout=1.0,
                      tm_max_future_horizon=1000, tm_proposer_signature_size=64, tx_gas=21000, classpath_extra=cp)
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "p.yaml"
            p.write_text(yaml.safe_dump(params))
            raiz = Path(d) / "piloto"
            rc = executar.main(["piloto", "--params", str(p), "--raiz", str(raiz), "--timeout-s", "300", "--paralelo", "2",
                                "--so", "piloto-(pbft|hotstuff)-n4$"])
            self.assertEqual(rc, 0)
            rc2 = executar.main(["piloto", "--params", str(p), "--raiz", str(raiz), "--timeout-s", "300", "--paralelo", "2",
                                 "--so", "piloto-(pbft|hotstuff)-n4$"])  # retomada: nada pendente
            self.assertEqual(rc2, 0)
            self.assertEqual(len((raiz / "manifesto.jsonl").read_text().splitlines()), 2)
            linhas = coletar.consolidar(raiz, "piloto")
            ok = [l for l in linhas if l["estado"] == "OK"]
            self.assertEqual(len(ok), 2)
            self.assertTrue(all(l["faltando"] == "" for l in ok), ok)
            problemas = [x for x in checar.checar(raiz, "piloto") if "piloto-pbft-n4" in x or "piloto-hotstuff-n4" in x]
            self.assertEqual(problemas, [])


if __name__ == "__main__":
    unittest.main()
