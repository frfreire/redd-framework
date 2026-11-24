#!/usr/bin/env python3
"""Autoteste da biblioteca estatistica: dados sinteticos com efeitos PLANTADOS; a analise tem de recuperar o plantado e nao inventar
o que nao foi plantado (nenhum numero de pesquisa aqui)."""
import itertools
import sys
import unittest
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import analise_lib as al  # noqa: E402


def fatorial(rng, reps=12, efeitos=None, ruido=1.0):
    A = ["a1", "a2", "a3"]
    B = ["b1", "b2"]
    C = ["c1", "c2"]
    fat = {"A": [], "B": [], "C": []}
    y = []
    for a, b, c in itertools.product(A, B, C):
        for _ in range(reps):
            fat["A"].append(a)
            fat["B"].append(b)
            fat["C"].append(c)
            mu = 10.0 + efeitos.get(a, 0) + efeitos.get(b, 0) + efeitos.get(c, 0) + efeitos.get((a, b), 0)
            y.append(mu + rng.normal(0, ruido))
    return np.array(y), {k: np.array(v) for k, v in fat.items()}


class Transiente(unittest.TestCase):
    def test_welch_recupera_o_corte_plantado(self):
        rng = np.random.default_rng(1)
        n = 400
        base = 5.0 + 20.0 * np.exp(-np.arange(n) / 25.0)  # transiente que decai: ~5% do platô em ~ indice 110
        series = [base + rng.normal(0, 0.4, n) for _ in range(10)]
        l, plato, _ = al.welch_corte(series, janela=10, tol=0.05)
        self.assertAlmostEqual(plato, 5.0, delta=0.2)
        self.assertTrue(70 <= l <= 140, l)
        # sem transiente o corte e ~0
        plano = [5.0 + rng.normal(0, 0.4, n) for _ in range(10)]
        self.assertLessEqual(al.welch_corte(plano, janela=10, tol=0.05)[0], 10)

    def test_a_media_entre_replicacoes_e_o_que_acha_o_corte(self):
        # ruido forte: uma serie sozinha oscila alem da tolerancia; a media de 40 replicacoes nao
        rng = np.random.default_rng(11)
        n = 300
        base = 5.0 + 20.0 * np.exp(-np.arange(n) / 25.0)
        series = [base + rng.normal(0, 3.0, n) for _ in range(40)]
        l_media = al.welch_corte(series, janela=10, tol=0.05)[0]
        l_uma = al.welch_corte(series[:1], janela=10, tol=0.05)[0]
        self.assertTrue(70 <= l_media <= 160, l_media)
        self.assertGreater(l_uma, l_media + 20)  # sozinha, o ruido empurra o corte para tarde

    def test_series_curtas_falham_alto(self):
        with self.assertRaises(ValueError):
            al.welch_corte([np.ones(10)], janela=10)


class Replicacoes(unittest.TestCase):
    def test_r_segue_a_formula(self):
        x = np.array([10.0, 12.0, 11.0, 9.0, 10.5, 11.5, 9.5, 10.0, 12.5, 8.5])
        r = al.r_necessario(x, eps=0.05)
        from scipy import stats
        esperado = int(np.ceil((stats.t.ppf(0.975, 9) * x.std(ddof=1) / (0.05 * x.mean())) ** 2))
        self.assertEqual(r, esperado)
        self.assertGreater(al.r_necessario(x, eps=0.02), r)  # mais precisao pede mais replicacoes

    def test_r_cresce_com_a_variabilidade(self):
        rng = np.random.default_rng(2)
        self.assertGreater(al.r_necessario(10 + rng.normal(0, 3, 10)), al.r_necessario(10 + rng.normal(0, 0.3, 10)))

    def test_pouca_amostra_falha_alto(self):
        with self.assertRaises(ValueError):
            al.r_necessario([1.0, 2.0])


class Anova(unittest.TestCase):
    def test_holm(self):
        aj = al.holm([0.01, 0.04, 0.03])
        self.assertTrue(np.allclose(aj, [0.03, 0.06, 0.06]))
        self.assertTrue(all(0 <= v <= 1 for v in al.holm([0.9, 0.99])))
        aj = al.holm([0.001, float("nan"), 0.2])  # NaN fica NaN e nao entra na contagem
        self.assertTrue(np.isnan(aj[1]) and np.allclose([aj[0], aj[2]], [0.002, 0.2]))

    def test_recupera_efeitos_plantados_e_nao_inventa(self):
        rng = np.random.default_rng(3)
        # plantado: efeito grande de A (a3 +4), efeito de B (b2 +2), interacao A*B em (a3,b2) +3; C nao tem efeito
        ef = {"a3": 4.0, "b2": 2.0, ("a3", "b2"): 3.0}
        y, fat = fatorial(rng, efeitos=ef)
        res, mse = al.anova_fatorial(y, fat, ordem=2)
        self.assertLess(res["A"]["p"], 1e-6)
        self.assertLess(res["B"]["p"], 1e-6)
        self.assertLess(res["A*B"]["p"], 1e-3)
        self.assertGreater(res["C"]["p"], 0.01)       # nao plantado
        self.assertGreater(res["A*C"]["p"], 0.01)
        self.assertGreater(res["A"]["omega2"], res["B"]["omega2"])  # A tem o maior efeito
        self.assertLess(res["C"]["omega2"], 0.01)
        self.assertLess(res["A"]["p_HC3"], 1e-6)
        self.assertAlmostEqual(mse, 1.0, delta=0.25)
        # identidades: F = (SS/gl)/MSE e omega2 = max(0, (SS - gl*MSE)/(SS_total + MSE)), com o MSE do modelo cheio
        ss_tot = float(((y - y.mean()) ** 2).sum())
        for nome, v in res.items():
            self.assertAlmostEqual(v["F"], (v["SS"] / v["gl"]) / mse, places=9, msg=nome)
            self.assertAlmostEqual(v["omega2"], max(0.0, (v["SS"] - v["gl"] * mse) / (ss_tot + mse)), places=9, msg=nome)
        self.assertEqual(res["A"]["gl"], 2)  # fator de 3 niveis

    def test_art_recupera_o_plantado(self):
        rng = np.random.default_rng(4)
        y, fat = fatorial(rng, efeitos={"a3": 4.0, "b2": 2.0})
        r = al.art(y, fat, ordem=1)
        self.assertLess(r["A"]["p"], 1e-6)
        self.assertLess(r["B"]["p"], 1e-6)
        self.assertGreater(r["C"]["p"], 0.01)

    def test_box_cox_estabiliza_dados_lognormais(self):
        rng = np.random.default_rng(5)
        y = np.exp(rng.normal(1.0, 0.8, 500))
        yt, lam = al.box_cox(y)
        self.assertAlmostEqual(lam, 0.0, delta=0.2)  # log
        with self.assertRaises(ValueError):
            al.box_cox([1.0, -1.0, 2.0])

    def test_games_howell_com_dois_grupos_e_o_teste_de_welch(self):
        from scipy import stats
        rng = np.random.default_rng(11)
        x, y = rng.normal(0, 1, 30), rng.normal(0.8, 3, 50)
        (_, _, _, p), = al.games_howell({"x": x, "y": y})
        self.assertAlmostEqual(p, stats.ttest_ind(x, y, equal_var=False).pvalue, places=6)  # mata q sem sqrt2, df agrupado, k errado
        self.assertTrue(np.isnan(al.games_howell({"a": [1.0, 1.0], "b": [2.0, 2.0]})[0][3]))

    def test_anova_desbalanceada_bate_com_o_tipo_III_do_statsmodels(self):
        import pandas as pd
        import statsmodels.api as sm
        import statsmodels.formula.api as smf
        rng = np.random.default_rng(12)
        A = np.array(["a1"] * 40 + ["a2"] * 17 + ["a1"] * 9 + ["a2"] * 30)
        B = np.array(["b1"] * 57 + ["b2"] * 39)
        y = 1 + (A == "a2") * 0.7 + (B == "b2") * 0.3 + ((A == "a2") & (B == "b2")) * 0.5 + rng.normal(0, 1, len(A))
        res, _ = al.anova_fatorial(y, {"A": A, "B": B}, ordem=2)
        m = smf.ols("y ~ C(A, Sum) * C(B, Sum)", data=pd.DataFrame({"y": y, "A": A, "B": B})).fit()
        t3 = sm.stats.anova_lm(m, typ=3)
        self.assertAlmostEqual(res["A"]["SS"], t3.loc["C(A, Sum)", "sum_sq"], places=6)
        self.assertAlmostEqual(res["A*B"]["SS"], t3.loc["C(A, Sum):C(B, Sum)", "sum_sq"], places=6)

    def test_art_acha_a_interacao_plantada_e_nao_o_efeito_principal_inexistente(self):
        rng = np.random.default_rng(13)
        A, B = np.repeat(["a1", "a2"], 120), np.tile(np.repeat(["b1", "b2"], 60), 2)
        y = 5 + 2.0 * ((A == "a1") == (B == "b1")) + rng.normal(0, 0.5, 240)  # so interacao (cruzada): sem efeito principal
        r = al.art(y, {"A": A, "B": B}, ordem=2)
        self.assertLess(r["A*B"]["p"], 1e-10)
        self.assertGreater(r["A"]["p"], 0.01)
        self.assertGreater(r["B"]["p"], 0.01)

    def test_games_howell(self):
        rng = np.random.default_rng(6)
        g = {"x": rng.normal(0, 1, 40), "y": rng.normal(0, 3, 40), "z": rng.normal(6, 1, 40)}
        p = {(a, b): pv for a, b, _, pv in al.games_howell(g)}
        self.assertLess(p[("x", "z")], 1e-6)
        self.assertLess(p[("y", "z")], 0.01)
        self.assertGreater(p[("x", "y")], 0.05)


class Metamodelo(unittest.TestCase):
    def test_loglog_recupera_expoentes_e_valida_fora_da_faixa(self):
        rng = np.random.default_rng(7)
        ns = np.array([4, 16, 64, 128] * 15, float)
        lam = np.array([1.0, 10.0, 100.0] * 20, float)
        y = 0.02 * ns ** 1.2 * lam ** 0.5 * np.exp(rng.normal(0, 0.05, len(ns)))
        val_n = np.array([256.0, 400.0, 800.0])
        val_l = np.array([10.0, 10.0, 10.0])
        y_val = 0.02 * val_n ** 1.2 * val_l ** 0.5 * np.exp(rng.normal(0, 0.05, 3))
        r = al.metamodelo_loglog(np.column_stack([ns, lam]), y, np.column_stack([val_n, val_l]), y_val)
        self.assertAlmostEqual(r["coef"][1], 1.2, delta=0.03)
        self.assertAlmostEqual(r["coef"][2], 0.5, delta=0.03)
        self.assertEqual(r["cobertura_ip"], 1.0)
        self.assertLess(r["mape"], 0.1)

    def test_intervalo_de_previsao_cobre_cerca_de_95_por_cento(self):
        rng = np.random.default_rng(12)
        ns = np.array([4, 16, 64, 128] * 15, float)
        y = 0.02 * ns ** 1.2 * np.exp(rng.normal(0, 0.05, len(ns)))
        val_n = np.full(400, 256.0)
        y_val = 0.02 * val_n ** 1.2 * np.exp(rng.normal(0, 0.05, len(val_n)))
        r = al.metamodelo_loglog(ns.reshape(-1, 1), y, val_n.reshape(-1, 1), y_val)
        self.assertTrue(0.88 <= r["cobertura_ip"] <= 1.0, r["cobertura_ip"])  # IP de observacao, nao IC da media

    def test_metamodelo_errado_fora_da_faixa_e_detectado(self):
        rng = np.random.default_rng(8)
        ns = np.array([4, 16, 64, 128] * 10, float)
        y = np.where(ns <= 128, 0.1 * ns, 0.1 * ns) * np.exp(rng.normal(0, 0.02, len(ns)))
        val_n = np.array([256.0, 400.0, 800.0])
        y_val = 0.1 * val_n ** 1.6 / 128 ** 0.6  # o sistema muda de regime fora da faixa
        r = al.metamodelo_loglog(ns.reshape(-1, 1), y, val_n.reshape(-1, 1), y_val)
        self.assertLess(r["cobertura_ip"], 1.0)
        self.assertGreater(r["mape"], 0.2)

    def test_n_max_inverte_o_metamodelo(self):
        coef = [np.log(0.02), 1.2, 0.5]
        lam = 10.0
        outros = 0.5 * np.log(lam)
        nmax = al.n_max(coef, 1.0, outros)
        prev = 0.02 * nmax ** 1.2 * lam ** 0.5
        self.assertAlmostEqual(prev, 1.0, places=9)
        self.assertEqual(al.n_max([0.0, -0.1], 1.0, 0.0), float("inf"))  # sem crescimento em n: sem teto

    def test_grade_de_limiares_descritiva(self):
        g = al.grade_limiares([1.0, 3.0, 4.0, 8.0, 12.0], [2.0, 5.0, 10.0])
        self.assertEqual(g, {2.0: 0.2, 5.0: 0.6, 10.0: 0.8})
        self.assertEqual(al.grade_limiares([1.0, 3.0, 4.0, 8.0], [4.0]), {4.0: 0.75})  # <= : o valor igual ao limiar atende


if __name__ == "__main__":
    unittest.main()
