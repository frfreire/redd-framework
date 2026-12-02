#!/usr/bin/env python3
"""Analise do E1/E2 (plano-execucao-e1e2.md, passo 6). Usa `analise_lib.py` (numpy, scipy, statsmodels).

  analisar.py piloto --raiz piloto-saidas/matriz-r10 --params parametros-calibrados.yaml --saida relatorio-piloto.json
      Corte do transiente (Welch) e r necessario por celula do piloto de replicacoes (10 trials), e a recomendacao por protocolo:
      fim do transiente = MAIOR corte entre os n do protocolo; r = MAXIMO entre as metricas criticas e as celulas
      (precisao relativa 5%, alerta se r > 30; Q15/B_regras.replicacoes).
  analisar.py selftest
      Roda test_analise.py (efeitos plantados) e sai com o seu codigo.

Metricas criticas por replicacao (apos o corte): latencia de finalizacao L_b = BlockFinalizationTime - BlockCreationTime, Cb por bloco
(TrafficUntilFinalization, MB) e ConfRate. Series de Welch: L_b por bloco finalizado, na ordem de finalizacao.
DESVIO declarado do plano: o plano diz 'o maior corte entre os protocolos'; as escalas de tempo diferem em ordens de grandeza
(PBFT em segundos, Casper em centenas), entao o corte e POR PROTOCOLO (maior entre os n), em segundos simulados.
"""
import argparse
import csv
import json
import math
import subprocess
import sys
from pathlib import Path

import numpy as np
import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import analise_lib as al  # noqa: E402

PRECISAO = 0.05
ALERTA_R = 30


def ler_blocos(caminho):
    """Linhas de dados do CSV por bloco -> arrays (t_final, latencia, cb_mb, tx), ordenados pelo instante de finalizacao.
    ATENCAO ao esquema: `Time` e o instante ABSOLUTO da finalizacao; `BlockFinalizationTime` e a LATENCIA (Time = BlockCreationTime +
    BlockFinalizationTime). `tx` = BlockSize / s_tx (PBFT, HotStuff e Tendermint: tamanho do bloco = numero de tx x s_tx)."""
    linhas = [l for l in Path(caminho).read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    rows = list(csv.DictReader(linhas))
    if not rows:
        z = np.array([])
        return z, z, z, z
    t_abs = np.array([float(r["Time"]) for r in rows])
    lat = np.array([float(r["BlockFinalizationTime"]) for r in rows])
    cb = np.array([float(r["TrafficUntilFinalization"]) / 1e6 for r in rows])
    tx = np.array([float(r["BlockSize"]) for r in rows])
    o = np.argsort(t_abs, kind="stable")
    return t_abs[o], lat[o], cb[o], tx[o]


def _trials(d):
    return sorted(p for p in Path(d).glob("*-t[0-9]*.csv")
                  if not any(s in p.name for s in ("-corrida", "-nos", "-demanda", "-deadlock", "-autoentrega", "-cb", "-tt")))


def welch_celula(dir_celula, duracao_s):
    """Welch de UMA celula sobre a LATENCIA por bloco (varias replicacoes). Devolve dict com estado, corte em segundos simulados e platô.
    'NAO_CONFIAVEL' quando ha poucos blocos por replicacao (< 8) ou o corte cai em mais da metade da corrida (sem platô estavel)."""
    series, tempos = [], []
    for p in _trials(dir_celula):
        tf, lat, _, _ = ler_blocos(p)
        if len(tf):
            series.append(lat)
            tempos.append(tf)
    if len(series) < 3:
        return {"estado": "NAO_MEDIDO", "motivo": "menos de 3 replicacoes com blocos finalizados"}
    m = min(len(s) for s in series)
    if m < 8:
        return {"estado": "NAO_CONFIAVEL", "motivo": "poucos blocos por replicacao (%d): corte nao estimavel" % m}
    w = max(1, min(10, (m - 4) // 4))
    l, plato, _ = al.welch_corte(series, janela=w, tol=PRECISAO)
    corte = float(np.mean([tf[min(l, len(tf) - 1)] for tf in tempos]))
    if corte > 0.5 * duracao_s:
        return {"estado": "NAO_CONFIAVEL", "motivo": "o corte (%.1f s) passa de metade da corrida (%.0f s): sem platô estavel" % (corte, duracao_s),
                "tempo_s": round(corte, 4), "blocos_por_replicacao": m}
    return {"estado": "OK", "indice": l, "tempo_s": round(corte, 4), "plato_latencia_s": round(plato, 6), "janela": w,
            "blocos_por_replicacao": m}


def metricas_pos_corte(dir_celula, t0):
    """Medias por replicacao APOS o corte t0: latencia, Cb (MB por bloco) e ConfRate recalculado das transacoes dos blocos
    (BlockSize/s_tx; vale para PBFT, HotStuff e Tendermint) na janela [t0, t_ultimo_bloco]."""
    lat_m, cb_m, conf = [], [], []
    for p in _trials(dir_celula):
        tf, lat, cb, tam = ler_blocos(p)
        pos = tf >= t0
        if pos.sum() >= 1:
            lat_m.append(float(lat[pos].mean()))
            cb_m.append(float(cb[pos].mean()))
            conf.append(float(tam[pos].sum() / 512.0 / max(tf[-1] - t0, 1e-9)))
    for p in sorted(Path(dir_celula).glob("*-demanda.csv")):
        pass
    return lat_m, cb_m, conf


def piloto(raiz, params):
    """Duas passadas: (1) Welch por celula; o fim do transiente do PROTOCOLO e o MAIOR corte confiavel entre as celulas (n e enlace);
    protocolo sem corte confiavel mantem o t0 provisorio. (2) r por celula com as replicacoes apos esse t0; r do protocolo = maximo."""
    celulas = {}
    for d in sorted(Path(raiz).glob("piloto-*")):
        partes = d.name.split("-")
        celulas[d] = (partes[1], int(partes[2][1:]), partes[3])
    welch = {}
    for d, (proto, n, w) in celulas.items():
        dur = params.get("duracao_por_protocolo", {}).get(proto, params.get("duracao_s"))
        welch[d] = welch_celula(d, dur)
    rec, detalhe = {}, {}
    for proto in sorted({v[0] for v in celulas.values()}):
        cortes = [welch[d]["tempo_s"] for d, v in celulas.items() if v[0] == proto and welch[d].get("estado") == "OK"]
        prov = params.get("janela_t0_por_protocolo", {}).get(proto, params.get("janela_t0_s", 0))
        t0 = max(cortes) if cortes else prov
        rs = []
        for d, v in celulas.items():
            if v[0] != proto:
                continue
            lat_m, cb_m, conf = metricas_pos_corte(d, t0)
            r_por = {nm: al.r_necessario(vals, PRECISAO) for nm, vals in (("latencia_s", lat_m), ("cb_mb", cb_m), ("conf_rate", conf)) if len(vals) >= 3}
            detalhe["%s|%d|%s" % v] = {"welch": welch[d], "r_por_metrica": r_por, "r": max(r_por.values(), default=None)}
            rs += list(r_por.values())
        rec[proto] = {"fim_transiente_s": t0, "origem": "welch (maior corte confiavel entre n e enlace)" if cortes else "PROVISORIO (Welch nao confiavel)",
                      "r": max(rs) if rs else None, "alerta_r": bool(rs and max(rs) > ALERTA_R),
                      "celulas_sem_welch_confiavel": ["%s|%d|%s" % v for d, v in celulas.items() if v[0] == proto and welch[d].get("estado") != "OK"]}
    return {"precisao_relativa": PRECISAO, "alerta_r": ALERTA_R, "celulas": detalhe, "recomendacao_por_protocolo": rec}


CABECALHO_ETH = 543  # bytes de cabecalho de um bloco Ethereum no simulador (BlockSize = 543 + n_tx x s_tx; conferido em Casper e Parlia)


def tx_por_bloco(protocolo, tamanhos, s_tx):
    """Numero de tx por bloco a partir do BlockSize: BFT = tamanho/s_tx; Ethereum (Casper, Parlia) = floor((tamanho - cabecalho)/s_tx)."""
    tamanhos = np.asarray(tamanhos, float)
    if protocolo in ("pos_casper", "posa_parlia"):
        return np.floor(np.maximum(tamanhos - CABECALHO_ETH, 0.0) / s_tx)
    return tamanhos / s_tx


FATORES = ["protocolo", "n", "mult", "regime", "W"]
FATORES_DA_BATERIA = {"cv2t": ["protocolo", "n", "mult"], "e1t": FATORES, "reforco": FATORES, "cv2": ["protocolo", "n", "mult"], "e1": FATORES, "validacao": ["protocolo", "n", "mult"], "e2": ["protocolo", "phi", "regime"]}  # so os que variam


def dataset(raiz, bateria, params, corte=None, excluidas=None):
    """Uma linha por (celula, replicacao): fatores e metricas por replicacao APOS o corte do transiente.
    `corte` = {protocolo: t0_s} da ANALISE (parametros-analise-emenda2.yaml); ausente = o t0 usado na simulacao (params).
    Tb = latencia media dos blocos finalizados em t >= t0; Cb = tracafego medio por bloco (MB). ConfRate (REVISADO, item 2.1/2.2 da revisao):
    UNIFORME nos cinco protocolos = tx dos blocos finalizados em [t0, t_fim] dividido por (t_fim - t0), em que t_fim = fim da janela de
    medicao (WindowEnd_s do -corrida.csv = ultimo evento da simulacao), NAO o instante do ultimo bloco finalizado. tx por bloco:
    BFT = BlockSize/s_tx; Casper e Parlia = floor((BlockSize - 543)/s_tx) (cabecalho do bloco Ethereum). Ficam tambem, para comparacao,
    `ConfRate_registro` (janela da simulacao, t0 antigo) e `ConfRate_ultimo_bloco` (metodo anterior: ate o ultimo bloco).
    Replicacao travada (deadlock) e celula sem .ok ficam fora (esta ultima listada em `ausentes`)."""
    if not Path(raiz).exists():  # sem os dados brutos: dataset por replicacao versionado (resultados/dataset/<bateria>.csv; ver dados.py)
        import dados
        pronto = dados.carregar(bateria)
        if pronto:
            return pronto, []
    import grade
    ent = grade.carregar_entrada()
    linhas, ausentes = [], []
    for cel in grade.celulas(bateria, ent):
        d = Path(raiz) / cel["id"]
        if not (d / ".ok").exists():
            ausentes.append(cel["id"])
            continue
        t0 = (corte or {}).get(cel["protocolo"], grade.resolver_params(params, cel)["janela_t0_s"])
        trav = {f.name[: -len("-travado.flag")] for f in d.glob("*-travado.flag")}
        for pdem in sorted(d.glob("*-demanda.csv")):
            pref = pdem.name[: -len("-demanda.csv")]
            if pref in trav:
                continue
            tf, lat, cb, tam = ler_blocos(d / (pref + ".csv"))
            pos = tf >= t0
            if pos.sum() < 1:
                if excluidas is not None:  # nenhum bloco finalizado apos o corte: fora da analise, mas DECLARADA (nao e deadlock)
                    excluidas.append({"celula": cel["id"], "rep": pref, "protocolo": cel["protocolo"], "phi": cel["phi"]})
                continue
            dem = list(csv.DictReader([x for x in pdem.read_text(encoding="utf-8").splitlines() if x and not x.startswith("#")]))[0]
            conf_reg = float(dem["ConfRate_tx_per_s"])
            s_tx = float(cel.get("tx_B") or 512.0)
            ntx = tx_por_bloco(cel["protocolo"], tam, s_tx)
            cor = d / (pref + "-corrida.csv")
            u = ub = None
            t_fim = float(tf[-1])
            if cor.exists():
                rr = list(csv.DictReader([x for x in cor.read_text(encoding="utf-8").splitlines() if x and not x.startswith("#")]))
                if rr:
                    t_fim = max(float(rr[0]["WindowEnd_s"]), t_fim)  # fim da janela de medicao, nunca antes do ultimo bloco
                u = float(rr[0]["U_run_max"]) if rr else None
                ub = float(rr[0]["U_block_max"]) if rr and "U_block_max" in rr[0] and float(rr[0]["U_block_max"]) >= 0 else None
            ltx = None  # CV2: L_tx p95 exato (so em corridas novas, com -tt.csv; "NA" = nenhuma tx com chegada registrada)
            tt = d / (pref + "-tt.csv")
            if tt.exists():
                tr = list(csv.DictReader(tt.read_text(encoding="utf-8").splitlines(), delimiter=";"))
                ltx = float(tr[0]["Tt_p95_s"]) if tr and tr[0]["Tt_p95_s"] != "NA" else None
            conf = float(ntx[pos].sum() / max(t_fim - t0, 1e-9))
            conf_ub = float(ntx[pos].sum() / max(tf[-1] - t0, 1e-9))
            linhas.append({"celula": cel["id"], "Ltx_p95": ltx, "ConfRate_registro": conf_reg, "ConfRate_ultimo_bloco": conf_ub, "t_fim": t_fim, "protocolo": cel["protocolo"], "n": cel["n"], "mult": cel["mult"],
                           "regime": cel["regime"], "W": cel["W"], "phi": cel["phi"], "rep": pref,
                           "Tb": float(lat[pos].mean()), "Cb": float(cb[pos].mean()), "ConfRate": conf,
                           "ThetaStatus": dem["ThetaStatus"], "U_run_max": u, "U_block_max": ub,
                           "Theta": float(dem["Theta_tx_per_s"]) if dem["ThetaStatus"] == "SATURATED" and float(dem["Theta_tx_per_s"]) > 0 else None})
    return linhas, ausentes


def resultados(raiz, bateria, params, corte=None, ordem=2):
    """Analise mecanica: ANOVA fatorial (Box-Cox, HC3), omega2, ART e Holm por metrica; sem veredito."""
    linhas, ausentes = dataset(raiz, bateria, params, corte)
    saida = {"bateria": bateria, "corte_transiente_analise_s": corte, "replicacoes_analisadas": len(linhas), "celulas_ausentes": ausentes, "metricas": {}}
    fat = {f: np.array([str(l[f]) for l in linhas]) for f in FATORES_DA_BATERIA[bateria]}
    for metrica in ("Tb", "Cb", "ConfRate"):
        y = np.array([l[metrica] for l in linhas], float)
        ok = y > 0
        if ok.sum() < len(y):
            saida["metricas"][metrica] = {"estado": "NAO_ANALISADA", "motivo": "%d valores nao positivos (Box-Cox exige y>0)" % int((~ok).sum())}
            continue
        yt, lam = al.box_cox(y)
        res, mse = al.anova_fatorial(yt, fat, ordem=ordem)
        ps = [v["p_HC3"] for v in res.values()]
        aj = al.holm(ps)
        for (k, v), a in zip(res.items(), aj):
            v["p_HC3_holm"] = float(a)
        saida["metricas"][metrica] = {"lambda_boxcox": lam, "mse": mse,
                                      "efeitos": dict(sorted(res.items(), key=lambda kv: -kv[1]["omega2"]))}
    return saida


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("piloto")
    p.add_argument("--raiz", required=True)
    p.add_argument("--params", required=True)
    p.add_argument("--saida", required=True)
    r = sub.add_parser("resultados")
    r.add_argument("--raiz", required=True)
    r.add_argument("--bateria", required=True, choices=["e1", "e1t", "e2", "validacao", "cv2", "cv2t", "requorum", "reforco"])
    r.add_argument("--params", required=True)
    r.add_argument("--saida", required=True)
    r.add_argument("--corte", default=None, help="YAML com corte_transiente_analise_s por protocolo (parametros-analise-emenda2.yaml)")
    sub.add_parser("selftest")
    a = ap.parse_args(argv)
    if a.cmd == "selftest":
        return subprocess.run([sys.executable, str(Path(__file__).resolve().parent / "test_analise.py")]).returncode
    params = yaml.safe_load(open(a.params, encoding="utf-8"))
    if a.cmd == "resultados":
        corte = yaml.safe_load(open(a.corte, encoding="utf-8"))["corte_transiente_analise_s"] if a.corte else None
        rel = resultados(a.raiz, a.bateria, params, corte)
        Path(a.saida).write_text(json.dumps(rel, indent=1, ensure_ascii=False), encoding="utf-8")
        for m, v in rel["metricas"].items():
            if "efeitos" in v:
                top = list(v["efeitos"].items())[:5]
                print("%-8s lambda_BC=%.3f  maiores efeitos (omega2): %s" % (m, v["lambda_boxcox"], ", ".join("%s=%.3f" % (k, e["omega2"]) for k, e in top)))
            else:
                print(m, v)
        print("replicacoes analisadas: %d; celulas ausentes: %d" % (rel["replicacoes_analisadas"], len(rel["celulas_ausentes"])))
        return 0
    rel = piloto(a.raiz, params)
    Path(a.saida).write_text(json.dumps(rel, indent=1, ensure_ascii=False), encoding="utf-8")
    for proto, r in rel["recomendacao_por_protocolo"].items():
        print("%-12s fim do transiente=%s s (%s)  r=%s%s  sem Welch confiavel: %s" % (proto, r["fim_transiente_s"], r["origem"], r["r"], "  ALERTA r>%d" % ALERTA_R if r["alerta_r"] else "", r["celulas_sem_welch_confiavel"] or "-"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
