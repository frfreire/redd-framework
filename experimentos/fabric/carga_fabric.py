#!/usr/bin/env python3
"""Ponte JABS -> Fabric (lado da carga): gerador de demanda em MALHA ABERTA contra o api-gateway da REDD+ e medidor de Tt/ConfRate.

Mesmo processo de chegadas do simulador (DemandSource): Poisson de taxa `--rate-tps`, ou MMPP-2 de MESMA media (rajada = 10x a media
com eta = 0,5, W_janela/P = 0,05, P = 20 s; durações exponenciais: rajada media W, repouso media P - W). Cada chegada vira um
`POST /api/v1/projetos` com id unico; a latencia e o tempo entre o disparo AGENDADO e a resposta HTTP (o gateway so responde depois do
commit). Sem coordenacao com a resposta: se o despacho atrasa, o atraso entra na latencia (sem omissao coordenada).

Saidas, no mesmo esquema do simulador (colunas homonimas):
  <prefixo>-tx.csv       uma linha por tx: t_agendado_s, t_resposta_s, latencia_s, http, ok
  <prefixo>-tt.csv       Seed;t0_s;NTx;Tt_p50_s;Tt_p95_s;Tt_p99_s;Tt_max_s  (so tx ok com t_resposta >= t0)
  <prefixo>-demanda.csv  Seed,Protocol,WindowStart_s,WindowEnd_s,Generated,Taken,NConf,ConfRate_tx_per_s,Errors,MaxAtrasoDespacho_s

NAO mede: blocos (Tb, Cb) nem trafego (precisaria do evento de bloco do peer), ataque, nem varia n (a rede Fabric e a que esta no ar).
Uso: carga_fabric.py --url http://localhost:8082 --rate-tps 4.6 --regime poisson --duracao 120 --t0 20 --seed 1 --saida saidas/fab-p
"""
import argparse
import csv
import json
import math
import random
import sys
import threading
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ETA, W_SOBRE_P, PERIODO_S = 0.5, 0.05, 20.0


def chegadas_poisson(rng, taxa, duracao):
    t, out = 0.0, []
    while True:
        t += rng.expovariate(taxa)
        if t >= duracao:
            return out
        out.append(t)


def chegadas_mmpp2(rng, taxa, duracao, eta=ETA, w_sobre_p=W_SOBRE_P, periodo=PERIODO_S):
    """MMPP-2 de media `taxa`: estado 2 (rajada) com taxa eta*taxa/f e duracao media W = f*P; estado 1 com (1-eta)*taxa/(1-f) e media P - W.
    O estado inicial vem do primeiro sorteio do proprio fluxo (estacionario: rajada com probabilidade f)."""
    f = w_sobre_p
    if not eta > f:
        raise ValueError("MMPP-2 exige eta > W_janela/P")
    w = f * periodo
    taxas = {1: (1 - eta) * taxa / (1 - f), 2: eta * taxa / f}
    medias = {1: periodo - w, 2: w}
    estado = 2 if rng.random() < f else 1
    t, fim_estado, out = 0.0, rng.expovariate(1.0 / medias[estado]), []
    while t < duracao:
        prox = t + rng.expovariate(taxas[estado])
        if prox >= fim_estado:  # sem memoria: muda de estado sem consumir a chegada
            t = fim_estado
            estado = 3 - estado
            fim_estado = t + rng.expovariate(1.0 / medias[estado])
            continue
        t = prox
        if t < duracao:
            out.append(t)
    return out


def quantil(v, p):
    if not v:
        return None
    s = sorted(v)
    return s[max(0, min(len(s) - 1, math.ceil(p / 100.0 * len(s)) - 1))]


TOKEN = "%x" % time.time_ns()  # unico por processo: a cadeia e persistente e o id de projeto nao pode repetir entre execucoes


def corpo(i, seed):
    return json.dumps({"id": "CARGA-%s-%d-%06d" % (TOKEN, seed, i), "nome": "carga %d" % i, "areaHectares": 10.0 + (i % 90),
                       "metodologia": "VM0007"}).encode("utf-8")


def disparar(url, i, seed, t_ini, agendado, tempo_limite):
    atraso = time.monotonic() - t_ini - agendado
    req = urllib.request.Request(url.rstrip("/") + "/api/v1/projetos", data=corpo(i, seed), method="POST",
                                 headers={"Content-Type": "application/json"})
    http, ok = 0, False
    try:
        with urllib.request.urlopen(req, timeout=tempo_limite) as r:
            http, ok = r.status, 200 <= r.status < 300
            r.read()
    except urllib.error.HTTPError as e:
        http = e.code
    except Exception:  # noqa: BLE001 - rede/tempo esgotado: conta como erro, nunca como latencia valida
        http = -1
    fim = time.monotonic() - t_ini
    return {"i": i, "t_agendado_s": agendado, "t_resposta_s": fim, "latencia_s": fim - agendado, "http": http, "ok": int(ok), "atraso_despacho_s": atraso}


def executar(url, taxa, regime, duracao, t0, seed, saida, workers, tempo_limite, disparo=disparar):
    global TOKEN
    TOKEN = "%x" % time.time_ns()  # uma execucao = um token (regimes e replicacoes com a mesma semente nao colidem)
    rng = random.Random(seed)
    ch = chegadas_poisson(rng, taxa, duracao) if regime == "poisson" else chegadas_mmpp2(rng, taxa, duracao)
    res, trava = [], threading.Lock()
    t_ini = time.monotonic()
    with ThreadPoolExecutor(max_workers=workers) as ex:
        futs = []
        for i, a in enumerate(ch):
            espera = t_ini + a - time.monotonic()
            if espera > 0:
                time.sleep(espera)
            futs.append(ex.submit(disparo, url, i, seed, t_ini, a, tempo_limite))
        for f in futs:
            r = f.result()
            with trava:
                res.append(r)
    res.sort(key=lambda r: r["i"])
    p = Path(saida)
    p.parent.mkdir(parents=True, exist_ok=True)
    with open(str(p) + "-tx.csv", "w", newline="", encoding="utf-8") as fh:
        w = csv.writer(fh, delimiter=";")
        w.writerow(["i", "t_agendado_s", "t_resposta_s", "latencia_s", "http", "ok"])
        for r in res:
            w.writerow([r["i"], "%.6f" % r["t_agendado_s"], "%.6f" % r["t_resposta_s"], "%.6f" % r["latencia_s"], r["http"], r["ok"]])
    ok = [r for r in res if r["ok"] and r["t_resposta_s"] >= t0]
    lat = [r["latencia_s"] for r in ok]
    f6 = lambda x: "NA" if x is None else "%.6f" % x  # noqa: E731
    Path(str(p) + "-tt.csv").write_text("Seed;t0_s;NTx;Tt_p50_s;Tt_p95_s;Tt_p99_s;Tt_max_s\n%d;%s;%d;%s;%s;%s;%s\n" % (
        seed, t0, len(lat), f6(quantil(lat, 50)), f6(quantil(lat, 95)), f6(quantil(lat, 99)), f6(quantil(lat, 100))), encoding="utf-8")
    fim = max([r["t_resposta_s"] for r in res if r["ok"]] or [duracao])  # ultima resposta OK (timeout/erro lento nao estica a janela)
    conf = len(ok) / max(fim - t0, 1e-9)
    Path(str(p) + "-demanda.csv").write_text(
        "Seed,Protocol,WindowStart_s,WindowEnd_s,Generated,Taken,NConf,ConfRate_tx_per_s,Errors,MaxAtrasoDespacho_s\n%d,FABRIC,%s,%.6f,%d,%d,%d,%.6f,%d,%.6f\n" % (
            seed, t0, fim, len(ch), len(res), len(ok), conf, sum(1 for r in res if not r["ok"]), max([r["atraso_despacho_s"] for r in res] or [0.0])),
        encoding="utf-8")
    return {"geradas": len(ch), "ok": len(ok), "erros": sum(1 for r in res if not r["ok"]), "Tt_p95_s": quantil(lat, 95), "ConfRate": conf}


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--url", required=True)
    ap.add_argument("--rate-tps", type=float, required=True)
    ap.add_argument("--regime", choices=["poisson", "mmpp2"], default="poisson")
    ap.add_argument("--duracao", type=float, required=True)
    ap.add_argument("--t0", type=float, required=True, help="fim do transiente (s): so respostas a partir daqui entram em Tt e ConfRate")
    ap.add_argument("--seed", type=int, required=True)
    ap.add_argument("--saida", required=True)
    ap.add_argument("--workers", type=int, default=64)
    ap.add_argument("--timeout-s", type=float, default=30.0)
    a = ap.parse_args(argv)
    r = executar(a.url, a.rate_tps, a.regime, a.duracao, a.t0, a.seed, a.saida, a.workers, a.timeout_s)
    print(json.dumps(r))
    return 0


if __name__ == "__main__":
    sys.exit(main())
