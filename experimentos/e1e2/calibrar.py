#!/usr/bin/env python3
"""Calibracao do piloto (plano-execucao-e1e2.md, passo 4): le a escada de saturacao do PBFT (n=128, W institucional) e a matriz do
piloto e escreve `parametros-calibrados.yaml`. Sem numero embutido de pesquisa: as REGRAS vem da entrada; aqui so se aplicam.

  lambda_B = 2,5 * Theta_hat(PBFT, n=128, W institucional) / 100      (B_regras.lambda_B; Theta_hat = mediana do ConfRate dos degraus
                                                                      saturados que formam o platô, |desvio| <= 5%)
  timeout base(proto, n, W) = m * Tb(proto, n, W)                    (m = 2, entrada; Tb medido no piloto a 100 lambda_B com timeouts
                                                                      generosos; HotStuff: view_timeout; Tendermint: propose, prevote e
                                                                      precommit; delta = 0,5 * base vem do grade.py)
  Valores PROVISORIOS (declarados no arquivo): duracao, fim do transiente, sat_t e r, ate o analisar.py (passo 6) calcular Welch e r.
"""
import argparse
import json
import statistics
import sys
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import grade  # noqa: E402


def theta_hat(escada, tolerancia=0.05):
    """Mediana do ConfRate dos degraus SATURATED que formam um platô (todos a <= tolerancia da mediana). None se nao ha platô."""
    taxas = [float(r["demanda"]["ConfRate_tx_per_s"]) for r in escada if r.get("demanda", {}).get("ThetaStatus") == "SATURATED"]
    if len(taxas) < 2:
        return None
    med = statistics.median(taxas)
    plato = [x for x in taxas if abs(x - med) <= tolerancia * med]
    return statistics.median(plato) if len(plato) >= 2 else None


def calibrar(escada, matriz, entrada, m=2, provisorios=None):
    th = theta_hat(escada)
    if th is None:
        raise SystemExit("sem platô de saturacao na escada: ampliar as taxas")
    regra = entrada["B_regras"]["lambda_B"]["regra"]
    assert "2.5" in regra and "theta_hat(pbft" in regra, "regra de lambda_B mudou: " + regra
    lam = 2.5 * th / 100.0
    tb = {(r["proto"], r["n"], r["W"]): r["Tb"] for r in matriz if "Tb" in r and r.get("rc") == 0}
    por = {}
    for (proto, n, w), v in sorted(tb.items()):
        base = round(m * v, 4)
        if proto == "hotstuff":
            por["%s|%d|%s" % (proto, n, w)] = {"hs_view_timeout": base}
        elif proto == "tendermint":
            por["%s|%d|%s" % (proto, n, w)] = {"tm_propose_timeout": base, "tm_prevote_timeout": base, "tm_precommit_timeout": base}
    out = {
        "_origem": "gerado por experimentos/e1e2/calibrar.py a partir do piloto; nenhum valor foi escolhido a mao",
        "theta_hat_pbft_n128_institucional_tx_s": round(th, 4),
        "lambda_B_tps": round(lam, 6),
        "m_timeout": m,
        "por_n_W": por,
        "banda_restrita_mbps": entrada["A_fixos"]["banda_no_mbps"]["restrito"],
        "periodo_s": 20,
        "sat_t": 6,
        "replicacoes": 10,
        "pbft_max_future_horizon": 1000,
        "hs_max_future_view_horizon": 1000,
        "hs_voter_encoding": "BITMAP",
        "tm_max_future_horizon": 1000,
        "tm_proposer_signature_size": entrada["A_fixos"]["assinatura_individual_B"],
        "tx_gas": 21000,
    }
    out.update(provisorios or {})
    return out


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--escada", required=True, help="resultado-pbft-n128-institucional.json da escada")
    ap.add_argument("--matriz", required=True, help="matriz.json do piloto")
    ap.add_argument("--saida", required=True)
    ap.add_argument("--duracao", required=True, help="JSON: duracao_s por protocolo (PROVISORIO)")
    ap.add_argument("--t0", required=True, help="JSON: janela_t0_s por protocolo (PROVISORIO)")
    a = ap.parse_args(argv)
    entrada = grade.carregar_entrada()
    prov = {"duracao_por_protocolo": json.loads(a.duracao), "janela_t0_por_protocolo": json.loads(a.t0), "duracao_s": 150,
            "janela_t0_s": 30, "_provisorios": ["duracao_*", "janela_t0_*", "sat_t", "replicacoes", "periodo_s"],
            "_provisorios_ate": "analisar.py (Welch, r) e calibracao de sat_t contra falso positivo de fila estavel"}
    res = calibrar(json.load(open(a.escada)), json.load(open(a.matriz)), entrada, provisorios=prov)
    Path(a.saida).write_text(yaml.safe_dump(res, sort_keys=False, allow_unicode=True), encoding="utf-8")
    print("lambda_B = %.4f tx/s (Theta_hat = %.2f); %d entradas por_n_W" % (res["lambda_B_tps"], res["theta_hat_pbft_n128_institucional_tx_s"], len(res["por_n_W"])))
    return 0


if __name__ == "__main__":
    sys.exit(main())
