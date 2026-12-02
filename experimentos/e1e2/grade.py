#!/usr/bin/env python3
"""Grade de celulas e linha de comando das baterias E1/E2 e do piloto (plano-execucao-e1e2.md, passo 3).

Sem valor embutido de pesquisa: tudo vem da entrada (.experimento/entrada-decisoes-2026-11-22.yaml) e dos parametros
calibrados pelo piloto (parametros-calibrados.yaml). Chave de parametro ausente = erro (nada de padrao silencioso).

Uso:
  grade.py contagem                      # 20 / 240 / 30
  grade.py listar e1                     # id das celulas
  grade.py comando e1 <id> --params P.yaml --saida DIR
"""
import argparse
import itertools
import os
import sys
from pathlib import Path

import yaml

RAIZ = Path(__file__).resolve().parents[2]
ENTRADA = RAIZ / ".experimento" / "entrada-decisoes-2026-11-22.yaml"

# protocolo do estudo -> nome no MVPComparison
PROTOCOLO_MVP = {"pbft": "PBFT", "tendermint": "TENDERMINT", "hotstuff": "HOTSTUFF",
                 "posa_parlia": "AMBIFY", "pos_casper": "MCO2"}
# protocolos que o MVPComparison ataca (isAttackCapable): os cinco do estudo (PBFT puro, Casper e Parlia desde o E2).
ATAQUE_SUPORTADO = {"pbft", "tendermint", "hotstuff", "pos_casper", "posa_parlia"}
# faixas de semente-base (runSeed = base + n*1000 + trial): disjuntas entre si e das validacoes anteriores (< 1_000_000)
SEMENTE_BASE = {"piloto": 4_000_000, "e1": 5_000_000, "e2": 6_000_000, "validacao": 7_000_000, "sensibilidade": 8_000_000, "cv2": 9_000_000, "reforco": 10_000_000, "fabric_cmp": 12_000_000, "e1t": 5_000_000, "cv2t": 9_000_000}  # e1t = e1 e cv2t = cv2 DE PROPOSITO (pareados)
VALIDACAO_PROTOCOLOS = ["pbft", "tendermint", "hotstuff"]   # emenda 3
SENS_N_HS, SENS_MULT = [16, 64, 128], [10, 100]            # emenda 4: HotStuff ROTATING e AGGREGATED
SENS_VARIANTES_BFT = [("L10", {"L": 10}), ("L500", {"L": 500}), ("tx4698", {"tx_B": 4698}), ("tx7031", {"tx_B": 7031})]  # entrada: L e tx_B
VALIDACAO_MULT = [10, 100]
FABRIC_L, FABRIC_T, FABRIC_T0, FABRIC_MULT = 10, 2.0, 30.0, [1, 10]  # emenda 5: = configtx do orderer e rodar_fabric.py (t0 = 30 s)
REFORCO_PROTOCOLOS = ["pos_casper", "posa_parlia"]                # emenda 4
CV2_N, CV2_MULT = [4, 16, 64, 128, 256, 400, 800], [10, 100]   # emenda 4                                  # emenda 3 (Poisson, enlace institucional)
NIVEIS_DEMANDA_PILOTO = 1  # o piloto roda 1 nivel de demanda (lambda_B) so para custo e transiente

PARAMS_COMUNS = ["lambda_B_tps", "duracao_s", "janela_t0_s", "periodo_s", "sat_t", "replicacoes"]
PARAMS_POR_PROTOCOLO = {
    "pbft": ["pbft_max_future_horizon"],
    "hotstuff": ["hs_view_timeout", "hs_max_future_view_horizon", "hs_voter_encoding"],
    "tendermint": ["tm_propose_timeout", "tm_prevote_timeout", "tm_precommit_timeout", "tm_max_future_horizon",
                   "tm_proposer_signature_size"],
    "pos_casper": ["tx_gas"],
    "posa_parlia": ["tx_gas"],
}


def carregar_entrada(caminho=ENTRADA):
    with open(caminho, encoding="utf-8") as f:
        return yaml.safe_load(f)


def _id(*partes):
    return "-".join(str(p) for p in partes)


def celulas(bateria, entrada=None):
    """Lista de celulas (dict) da bateria 'piloto', 'e1', 'e2' ou 'validacao', em ordem deterministica."""
    e = entrada or carregar_entrada()
    a, b = e["A_fixos"], e["B_regras"]
    out = []
    if bateria == "piloto":
        for proto, n in itertools.product(b["piloto"]["protocolos"], b["piloto"]["n"]):
            out.append({"id": _id("piloto", proto, "n%d" % n), "bateria": "piloto", "protocolo": proto, "n": n,
                        "mult": NIVEIS_DEMANDA_PILOTO, "regime": "poisson", "W": "institucional", "phi": 0.0})
    elif bateria == "e1":
        x = b["E1"]
        for proto, n, mult, regime, w in itertools.product(a["protocolos"], x["n"], x["multiplicador_demanda"],
                                                           x["regimes"], x["W"]):
            out.append({"id": _id("e1", proto, "n%d" % n, "d%d" % mult, regime, w), "bateria": "e1", "protocolo": proto,
                        "n": n, "mult": mult, "regime": regime, "W": w, "phi": 0.0})
    elif bateria == "e2":
        x = b["E2"]
        for proto, phi, regime in itertools.product(a["protocolos"], x["phi"], x["regimes"]):
            out.append({"id": _id("e2", proto, "n%d" % x["n"], "phi%g" % phi, regime), "bateria": "e2",
                        "protocolo": proto, "n": x["n"], "mult": x["multiplicador_demanda"], "regime": regime,
                        "W": x["W"], "phi": phi, "suporta_ataque": proto in ATAQUE_SUPORTADO or phi == 0,
                        "universo": universo_do_sorteio(proto, x["n"]),
                        "f": contagem_de_ataque(phi, x["n"], proto),
                        "phi_efetivo": round(contagem_de_ataque(phi, x["n"], proto) / universo_do_sorteio(proto, x["n"]), 4)})
    elif bateria == "validacao":
        # EMENDA 3: pontos fora da faixa ajustada (n = 256, 400, 800), so os BFT (Casper/Parlia saturam e tem r insuficiente)
        for proto, n, mult in itertools.product(VALIDACAO_PROTOCOLOS, b["pontos_de_validacao_n"], VALIDACAO_MULT):
            out.append({"id": _id("val", proto, "n%d" % n, "d%d" % mult, "poisson", "institucional"), "bateria": "validacao",
                        "protocolo": proto, "n": n, "mult": mult, "regime": "poisson", "W": "institucional", "phi": 0.0})
    elif bateria == "requorum":
        # EMENDA 8: refaz, com o quorum corrigido (q = floor((n+f)/2)+1), TODAS as celulas PBFT/HotStuff com n != 3f+1 (n = 128 e 800) das baterias
        # ja executadas. Cada celula mantem a `bateria` de origem (sementes, replicacoes, T) e ganha id "rq-<id original>".
        for orig in ("e1", "e1t", "validacao", "cv2", "cv2t", "sensibilidade"):
            for c in celulas(orig, e):
                if c["protocolo"] in ("pbft", "hotstuff") and c["n"] % 3 != 1 and c["phi"] == 0:
                    out.append(dict(c, id="rq-" + c["id"]))
    elif bateria == "e1t":
        # EMENDA 6: as 240 celulas do E1, identicas, com fechamento de lote por tempo T = 2 s (entrada: fechamento_bloco.tempo_max_s).
        # MESMAS sementes do E1 (pareamento: a demanda e o mesmo fluxo; so T muda).
        x = b["E1"]
        for proto, n, mult, regime, w in itertools.product(a["protocolos"], x["n"], x["multiplicador_demanda"], x["regimes"], x["W"]):
            out.append({"id": _id("e1t", proto, "n%d" % n, "d%d" % mult, regime, w), "bateria": "e1t", "protocolo": proto,
                        "n": n, "mult": mult, "regime": regime, "W": w, "phi": 0.0,
                        "T": float(a["fechamento_bloco"]["tempo_max_s"])})
    elif bateria == "cv2t":
        # EMENDA 7: os pontos fora da faixa (n = 256, 400, 800) do cv2 com T = 2 s; MESMAS sementes do cv2 (pareado); n <= 128 ja esta no e1t
        for proto, n, mult in itertools.product(VALIDACAO_PROTOCOLOS, b["pontos_de_validacao_n"], CV2_MULT):
            out.append({"id": _id("cv2t", proto, "n%d" % n, "d%d" % mult, "poisson", "institucional"), "bateria": "cv2t", "protocolo": proto,
                        "n": n, "mult": mult, "regime": "poisson", "W": "institucional", "phi": 0.0,
                        "T": float(a["fechamento_bloco"]["tempo_max_s"])})
    elif bateria == "fabric_cmp":
        # EMENDA 5: o simulador com os parametros do orderer do Fabric (configtx: BatchSize 10, BatchTimeout 2 s), PBFT n = 4, com e sem T
        for mult, variante in itertools.product(FABRIC_MULT, ("T2", "T0")):
            out.append({"id": _id("fabcmp", variante, "pbft", "n4", "d%d" % mult), "bateria": "fabric_cmp", "protocolo": "pbft", "n": 4,
                        "mult": mult, "regime": "poisson", "W": "institucional", "phi": 0.0, "variante": variante, "L": FABRIC_L,
                        "T": FABRIC_T if variante == "T2" else None, "t0": FABRIC_T0})
    elif bateria == "reforco":
        # EMENDA 4: as celulas do E1 de Casper e Parlia com r grande (o r do piloto era 91 e 465); sementes novas (base 10 000 000)
        x = b["E1"]
        for proto, n, mult, regime, w in itertools.product(REFORCO_PROTOCOLOS, x["n"], x["multiplicador_demanda"], x["regimes"], x["W"]):
            out.append({"id": _id("ref", proto, "n%d" % n, "d%d" % mult, regime, w), "bateria": "reforco", "protocolo": proto,
                        "n": n, "mult": mult, "regime": regime, "W": w, "phi": 0.0})
    elif bateria == "cv2":
        # EMENDA 4: repete os BFT (Poisson, institucional) em todo n ja medido, com o instrumento que grava L_tx p95 (`-tt.csv`)
        for proto, n, mult in itertools.product(VALIDACAO_PROTOCOLOS, CV2_N, CV2_MULT):
            out.append({"id": _id("cv2", proto, "n%d" % n, "d%d" % mult, "poisson", "institucional"), "bateria": "cv2", "protocolo": proto,
                        "n": n, "mult": mult, "regime": "poisson", "W": "institucional", "phi": 0.0})
    elif bateria == "sensibilidade":
        # EMENDA 4: sensibilidades previstas na entrada (A_fixos) e ainda nao rodadas. T (fechamento por tempo) NAO existe no simulador.
        base = {"bateria": "sensibilidade", "regime": "poisson", "W": "institucional", "phi": 0.0}
        def add(proto, n, mult, variante, phi=0.0, **ov):
            c = dict(base, protocolo=proto, n=n, mult=mult, variante=variante, phi=phi, **ov)
            c["id"] = _id("sens", variante, proto, "n%d" % n, "d%d" % mult, "phi%g" % phi)
            if phi > 0:
                c.update({"universo": universo_do_sorteio(proto, n), "f": contagem_de_ataque(phi, n, proto)})
            out.append(c)
        for n, mult in itertools.product(SENS_N_HS, SENS_MULT):
            add("hotstuff", n, mult, "rot", lider="ROTATING")
            add("hotstuff", n, mult, "agg", assinatura="AGGREGATED")
        for phi in (0.10, 0.30):
            add("hotstuff", 16, 10, "rot", phi=phi, lider="ROTATING")
        for proto, (variante, ov) in itertools.product(VALIDACAO_PROTOCOLOS, SENS_VARIANTES_BFT):
            add(proto, 64, 100 if "L" in ov else 10, variante, **ov)  # L so pesa na saturacao (100 lambda_B); tx_B a 10 lambda_B
    else:
        raise ValueError("bateria desconhecida: " + bateria)
    ids = [c["id"] for c in out]
    assert len(ids) == len(set(ids)), "ids duplicados"
    return out


def contagem_esperada():
    return {"piloto": 20, "e1": 240, "e2": 30, "validacao": 18, "sensibilidade": 26, "cv2": 42, "reforco": 96, "fabric_cmp": 4, "e1t": 240, "cv2t": 18, "requorum": 68}


def exigir(params, chaves, onde):
    faltam = [k for k in chaves if k not in params or params[k] is None]
    if faltam:
        raise KeyError("parametros ausentes (calibrar no piloto) em %s: %s" % (onde, ", ".join(faltam)))


def universo_do_sorteio(proto, n):
    """Validadores do protocolo entre os quais se sorteiam os bizantinos (decisao do humano: phi vale sobre eles).
    Parlia: so os mineradores = max(1, floor((3n+5)/10)) com --n-semantics=nodes (NetworkSizing.nodes); demais: n."""
    if proto == "posa_parlia":
        return max(1, (3 * n + 5) // 10)
    return n


def limite_bft(u):
    return (u - 1) // 3


def contagem_de_ataque(phi, n, proto="pbft"):
    """f = round-half-up(phi * universo). Sem proto, o universo e n (compatibilidade)."""
    return int(phi * universo_do_sorteio(proto, n) + 0.5)



def resolver_params(params, cel):
    """Parametros efetivos da celula: os globais, sobrescritos por `por_n_W["<proto>|<n>|<W>"]` (timeouts por n e enlace) e por
    `duracao_por_protocolo` / `janela_t0_por_protocolo` (duracao e fim do transiente por protocolo)."""
    p = dict(params)
    if "classpath_extra" not in p:  # classpath das dependencias do build (mvn dependency:build-classpath em target/cp.txt)
        cp = RAIZ / "target" / "cp.txt"
        p["classpath_extra"] = cp.read_text().strip() if cp.exists() else "target/dependency/*"
    if cel.get("bateria") == "reforco" and "replicacoes_reforco" in params:
        p["replicacoes"] = params["replicacoes_reforco"]
    if cel.get("bateria") in ("validacao", "cv2", "cv2t") and "replicacoes_validacao" in params:
        p["replicacoes"] = params["replicacoes_validacao"]  # emenda 3: r reduzido nos pontos de validacao (custo ~ n^2)
    chave = "%s|%d|%s" % (cel["protocolo"], cel["n"], cel["W"])
    if cel.get("variante") and chave + "|" + cel["variante"] in params.get("por_n_W", {}):
        chave += "|" + cel["variante"]  # timeouts calibrados por variante (blocos maiores => Tb maior)
    p.update(params.get("por_n_W", {}).get(chave, {}))
    for chave, alvo in (("duracao_por_protocolo", "duracao_s"), ("janela_t0_por_protocolo", "janela_t0_s")):
        if cel["protocolo"] in params.get(chave, {}):
            p[alvo] = params[chave][cel["protocolo"]]
    return p


def comando(cel, params, entrada, saida, java="java"):
    """Linha de comando (lista) do MVPComparison para a celula. Levanta KeyError se faltar parametro calibrado."""
    params = resolver_params(params, cel)
    a = entrada["A_fixos"]
    proto = cel["protocolo"]
    exigir(params, PARAMS_COMUNS + PARAMS_POR_PROTOCOLO[proto], cel["id"])
    if cel["phi"] > 0 and proto not in ATAQUE_SUPORTADO:
        raise ValueError("%s: o MVPComparison nao aplica --attack em %s (protocolos atacaveis: %s)" % (cel["id"], proto, ", ".join(sorted(ATAQUE_SUPORTADO))))
    saida = Path(saida)
    w_mbps = params.get("banda_restrita_mbps", a["banda_no_mbps"]["restrito"]) if cel["W"] == "restrito" \
        else a["banda_no_mbps"]["institucional"]
    L = cel.get("L") or a["fechamento_bloco"]["lote_max_tx"]
    s_tx = cel.get("tx_B") or a["tx_B"]
    sig, ov = a["assinatura_individual_B"], a["overhead_mensagem_B"]
    # sem fallback: se a chave sumir da entrada falha alto (KeyError), nunca volta a =2 em silencio
    argv = [java, *a["hashcode_jvm_baterias"].split(), "-cp", "target/classes" + os.pathsep + params.get("classpath_extra", "target/dependency/*"),
            "jabs.example.MVPComparison",
            "--protocols=" + PROTOCOLO_MVP[proto], "--validators=%d" % cel["n"], "--trials=%d" % params["replicacoes"],
            "--duration=%s" % params["duracao_s"], "--seed=%d" % SEMENTE_BASE[cel["bateria"]],
            "--n-semantics=" + a["semantica_de_n"], "--output=" + str(saida), "--csv-out=" + str(saida / "mvp-results.csv"),
            "--node-bandwidth-mbps=%s" % w_mbps,
            "--load-record=true", "--load-record-t0=%s" % (cel.get("t0") or params["janela_t0_s"])]
    # demanda (ADR-0013): taxa media = multiplicador x lambda_B; regime Poisson ou MMPP-2 de mesma media
    argv += ["--demand-regime=" + cel["regime"], "--demand-rate-tps=%r" % (cel["mult"] * params["lambda_B_tps"]),
             "--demand-batch-max=%d" % L, "--demand-tx-bytes=%d" % s_tx, "--demand-t0=%s" % (cel.get("t0") or params["janela_t0_s"]),
             "--demand-sat-t=%s" % params["sat_t"]]
    if cel.get("T"):  # fechamento de lote por tempo (emenda 5)
        argv += ["--demand-close-time-s=%r" % cel["T"]]
    if cel["regime"] == "mmpp2":
        r = entrada["B_regras"]["razao_pico_media"]
        argv += ["--demand-mmpp-eta=%s" % r["eta"], "--demand-window-s=%r" % (r["W_janela_sobre_P"] * params["periodo_s"]),
                 "--demand-period-s=%s" % params["periodo_s"]]
    if proto == "pbft":
        argv += ["--pbft-max-future-horizon=%s" % params["pbft_max_future_horizon"], "--pbft-leader-policy=" + a["lider"]["pbft"],
                 "--pbft-signature-size=%d" % sig, "--pbft-message-overhead=%d" % ov]
    elif proto == "hotstuff":
        argv += ["--hs-view-timeout=%s" % params["hs_view_timeout"], "--hs-max-future-view-horizon=%s" % params["hs_max_future_view_horizon"],
                 "--hs-batch-size=%d" % L, "--hs-tx-size=%d" % s_tx, "--hs-individual-signature-size=%d" % sig,
                 "--hs-aggregated-signature-size=%d" % a["assinatura_agregada_B"],
                 "--hs-aggregated-share-size=%d" % a["parcela_agregada_B"], "--hs-message-overhead=%d" % ov,
                 "--hs-signature-mode=" + (cel.get("assinatura") or a["assinatura_modo"]["caso_base"]),
                 "--hs-leader-policy=" + (cel.get("lider") or a["lider"]["hotstuff"]),
                 "--hs-voter-encoding=%s" % params["hs_voter_encoding"]]
    elif proto == "tendermint":
        d = a["timeout"]["delta_fracao_da_base"]
        pt, pv, pc = params["tm_propose_timeout"], params["tm_prevote_timeout"], params["tm_precommit_timeout"]
        argv += ["--tm-propose-timeout=%s" % pt, "--tm-propose-delta=%r" % (d * pt), "--tm-prevote-timeout=%s" % pv,
                 "--tm-prevote-delta=%r" % (d * pv), "--tm-precommit-timeout=%s" % pc, "--tm-precommit-delta=%r" % (d * pc),
                 "--tm-batch-size=%d" % L, "--tm-tx-size=%d" % s_tx, "--tm-message-overhead=%d" % ov,
                 "--tm-signature-size=%d" % sig, "--tm-proposer-signature-size=%s" % params["tm_proposer_signature_size"],
                 "--tm-max-future-horizon=%s" % params["tm_max_future_horizon"]]
    else:  # MCO2 (Casper FFG) e AMBIFY (Parlia): gas constante por tx
        argv += ["--demand-tx-gas=%s" % params["tx_gas"]]
    if cel["phi"] > 0:
        f = contagem_de_ataque(cel["phi"], cel["n"], proto)
        argv += ["--attack=EQUIVOCATION", "--byzantine-count=%d" % f]
        if f > limite_bft(universo_do_sorteio(proto, cel["n"])):
            argv += ["--allow-beyond-bft-threshold=true"]  # modo explicito e rotulado (ADR-0015 decisao 3): f acima da faixa BFT do universo
    return argv


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("contagem")
    ls = sub.add_parser("listar")
    ls.add_argument("bateria")
    cm = sub.add_parser("comando")
    cm.add_argument("bateria")
    cm.add_argument("id")
    cm.add_argument("--params", required=True)
    cm.add_argument("--saida", required=True)
    args = ap.parse_args(argv)
    e = carregar_entrada()
    if args.cmd == "contagem":
        for b, esperado in contagem_esperada().items():
            n = len(celulas(b, e))
            print("%s: %d (esperado %d) %s" % (b, n, esperado, "OK" if n == esperado else "DIVERGE"))
            if n != esperado:
                return 1
        return 0
    if args.cmd == "listar":
        for c in celulas(args.bateria, e):
            print(c["id"])
        return 0
    cel = next(c for c in celulas(args.bateria, e) if c["id"] == args.id)
    with open(args.params, encoding="utf-8") as f:
        params = yaml.safe_load(f)
    print(" ".join(comando(cel, params, e, args.saida)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
