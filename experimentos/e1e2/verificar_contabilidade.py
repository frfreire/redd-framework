#!/usr/bin/env python3
"""Verificacao MECANICA da contabilidade de mensagens/bytes do simulador contra as formulas analiticas (item 1.2 da revisao).

Testes, sobre TODAS as replicacoes de uma bateria (corrida + CSV por bloco):
 (A) Conservacao exata de bytes por replicacao: Sent = Recv + DroppedAtDest + Residual - InFlightAtT0 (so pacotes pela rede; autoentrega FORA).
 (B) PBFT, por altura (primeiro no a finalizar; so-consenso, so bytes recebidos pela rede):
        limite superior = (overhead+assinatura) + 2(n-1)(hash+overhead+assinatura)         [tudo que um no recebe por altura]
        limite inferior = 2(q-1)(hash+overhead+assinatura)                                  [q-1 prepares e q-1 commits de OUTROS nos, q = quorum]
     com q = floor((n+f)/2)+1 (quorum corrigido). Violar o inferior = finalizar com menos votos que o quorum exige.
 (C) PBFT, autoentrega por altura: 106 a 212 B de votos proprios (prepare/commit) no primeiro finalizador (excluida de Cb, regra do AGENTS.md).
 (D) Expoente do tráfego total por bloco contra n (ajuste log-log, demanda x10, Poisson, institucional): PBFT/Tendermint ~2, HotStuff ~1.

  verificar_contabilidade.py --raiz resultados-e1e2/e1 --saida X.md [--prefixo e1-]
"""
import argparse
import csv
import sys
from pathlib import Path

import numpy as np

HASH, OVH, SIG = 32, 10, 64          # entrada: hash_B, overhead_mensagem_B, assinatura_individual_B
VOTO = HASH + OVH + SIG              # 106 B
PP = OVH + SIG                       # pre-prepare sem a carga do bloco: 74 B


def rd(p):
    return list(csv.DictReader([l for l in Path(p).read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]))


def f_de(n):
    return (n - 1) // 3


def q_corrigido(n):
    return (n + f_de(n)) // 2 + 1


def q_antigo(n):
    return 2 * f_de(n) + 1


def varrer(raiz, prefixo):
    cons, pb, aut, tot_por_n = [], [], [], {}
    for d in sorted(Path(raiz).glob(prefixo + "*")):
        if not (d / ".ok").exists():
            continue
        for c in sorted(d.glob("*-corrida.csv")):
            pref = c.name[: -len("-corrida.csv")]
            r = rd(c)[0]
            sent, recv, drop, res, inf = (int(r[k]) for k in ("SentTotal_B", "RecvTotal_B", "DroppedAtDest_B", "ResidualBytes_B", "InFlightAtT0_B"))
            cons.append((d.name, pref, sent - (recv + drop + res - inf)))
            if "-pbft-" in d.name:
                n = int(r["n"])
                bl = rd(d / (pref + ".csv"))
                for row in bl[1:-1]:  # sem a 1a e a ultima altura (bordas)
                    t = float(row["TrafficConsensusUntilFinalization"])
                    if t < 0:
                        continue
                    pb.append((d.name, n, t, int(row["Cb_autoentrega_consenso_B"]), int(row["NodeID"]) == int(row["BlockCreator"])))
    return cons, pb


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raiz", required=True)
    ap.add_argument("--prefixo", default="")
    ap.add_argument("--saida", required=True)
    a = ap.parse_args(argv)
    cons, pb = varrer(a.raiz, a.prefixo)
    out = ["# Verificação da contabilidade de mensagens (item 1.2)", "",
           "Raiz: `%s`. Réplicas: %d. Mecânico, sem veredito." % (a.raiz, len(cons)), "",
           "## (A) Conservação de bytes por réplica: Sent = Recv + DroppedAtDest + Residual − InFlightAtT0", ""]
    viol = [c for c in cons if c[2] != 0]
    out += ["- réplicas verificadas: **%d**; violações: **%d** (diferença exata, em bytes)." % (len(cons), len(viol))]
    if viol:
        out += ["- primeiras violações: %s" % viol[:5]]
    out += ["", "## (B) PBFT: bytes de consenso recebidos pelo primeiro nó a finalizar cada altura, contra os limites analíticos", "",
            "Limite superior = %d + 2(n−1)·%d; limite inferior = 2(q−1)·%d (q = quórum). Cada linha é um n; `viol. inf.` = alturas abaixo do limite inferior **com o quórum corrigido** e, entre parênteses, com o quórum antigo 2f+1." % (PP, VOTO, VOTO), "",
            "| n | f | q corrigido | 2f+1 | alturas | dentro [inf., sup.] | viol. sup. | viol. inf. (q corrigido) | viol. inf. (2f+1) | consenso médio (B) | sup. (B) |", "|---|---|---|---|---|---|---|---|---|---|---|"]
    por_n = {}
    for nome, n, t, s, lider in pb:
        por_n.setdefault(n, []).append((t, s, lider))
    for n, v in sorted(por_n.items()):
        sup = PP + 2 * (n - 1) * VOTO
        inf_q, inf_a = 2 * (q_corrigido(n) - 1) * VOTO, 2 * (q_antigo(n) - 1) * VOTO
        ts = np.array([x[0] for x in v])
        out.append("| %d | %d | %d | %d | %d | %.1f%% | %d | %d | %d | %.0f | %d |" % (
            n, f_de(n), q_corrigido(n), q_antigo(n), len(v), 100.0 * np.mean((ts >= inf_q) & (ts <= sup)), int((ts > sup).sum()), int((ts < inf_q).sum()),
            int((ts < inf_a).sum()), ts.mean(), sup))
    dist = {}
    fora = 0
    for nome, n, tt, s, lider in pb:
        k, resto = divmod(s - (PP if lider else 0), VOTO)
        ok = resto == 0 and 0 <= k <= 2
        fora += 0 if ok else 1
        dist[(lider, k)] = dist.get((lider, k), 0) + 1
    out += ["", "## (C) PBFT: autoentrega (pacote que o nó entrega a si mesmo) por altura no primeiro finalizador", "",
            "Esperado (por construção do protocolo): `%d·[é o líder] + %d·k`, com k ∈ {0, 1, 2} = quantos dos votos próprios (prepare, commit) já foram entregues ao próprio nó quando ele finaliza. "
            "O líder também entrega a si mesmo o pré-prepare (%d B sem a carga). Essa parte fica **fora** de Cb (regra do AGENTS.md: só pacote que passou pela rede)." % (PP, VOTO, PP),
            "Alturas verificadas: %d; **fora do conjunto esperado: %d**." % (len(pb), fora), "",
            "| líder | k = 0 | k = 1 | k = 2 |", "|---|---|---|---|"]
    for lid in (False, True):
        out.append("| %s | %d | %d | %d |" % ("sim" if lid else "não", dist.get((lid, 0), 0), dist.get((lid, 1), 0), dist.get((lid, 2), 0)))
    out.append("")
    # (D) expoente do trafego total por bloco contra n (SentTotal / alturas), demanda x10, Poisson, institucional
    out += ["## (D) Expoente do tráfego de rede por bloco contra n (SentTotal por bloco; ×10·λ_B, Poisson, institucional)", "", "| protocolo | n usados | expoente b (log-log) | esperado |", "|---|---|---|---|"]
    esperado = {"pbft": "≈ 2", "tendermint": "≈ 2", "hotstuff": "≈ 1"}
    for proto in ("pbft", "tendermint", "hotstuff"):
        xs, ys = [], []
        for d in sorted(Path(a.raiz).glob("%s%s-n*-d10-poisson-institucional" % (a.prefixo, proto))):
            if not (d / ".ok").exists():
                continue
            vals = []
            for c in sorted(d.glob("*-corrida.csv")):
                pref = c.name[: -len("-corrida.csv")]
                r = rd(c)[0]
                t0 = float(r["WindowStart_s"])
                nb = sum(1 for row in rd(d / (pref + ".csv")) if float(row["Time"]) >= t0)
                if nb:
                    vals.append(int(r["SentTotal_B"]) / nb)
            if vals:
                xs.append(int(d.name.split("-n")[1].split("-")[0]))
                ys.append(float(np.mean(vals)))
        if len(xs) >= 3:
            b = np.polyfit(np.log(xs), np.log(ys), 1)[0]
            out.append("| %s | %s | %.2f | %s |" % (proto, xs, b, esperado[proto]))
    out += ["", "O expoente inclui o termo de disseminação do bloco (linear em n), então fica entre 1 e 2 conforme a razão entre os termos (eq. de decomposição do manuscrito)."]
    Path(a.saida).write_text("\n".join(out) + "\n", encoding="utf-8")
    print("\n".join(out[:12]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
