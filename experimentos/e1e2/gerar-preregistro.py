#!/usr/bin/env python3
"""Gera experimentos/e1e2/PREREGISTRO.md (E1 + E2) a partir da entrada, dos YAML, dos parametros calibrados e do estado do git.

Os 8 itens da etapa B do PROTOCOLO-EXPERIMENTAL.md, a divulgacao do que ja foi visto (o piloto), o pino do instrumento (commit e
tree) e a tabela de artefatos com SHA-256. NAO grava o hash (isso e hash-preregistro-e1e2.py gravar, com pre-condicoes).

  gerar-preregistro.py            escreve PREREGISTRO.md (recusa se a arvore tiver mudanca nao commitada fora do proprio pre-registro)
"""
import hashlib
import subprocess
import sys
from pathlib import Path

import yaml

AQUI = Path(__file__).resolve().parent
RAIZ = AQUI.parents[1]
sys.path.insert(0, str(AQUI))
import grade  # noqa: E402

ARTEFATOS = [
    ".experimento/entrada-decisoes-2026-11-22.yaml", ".experimento/piloto.yaml", ".experimento/bateria1.yaml",
    ".experimento/bateria2.yaml", "experimentos/e1e2/parametros-calibrados.yaml", "experimentos/e1e2/grade.py",
    "experimentos/e1e2/executar.py", "experimentos/e1e2/coletar.py", "experimentos/e1e2/checar-integridade.py",
    "experimentos/e1e2/analise_lib.py", "experimentos/e1e2/analisar.py", "experimentos/e1e2/requirements-analise.txt",
    "pom.xml", "src/main/java/jabs/demand/DemandSource.java", "src/main/java/jabs/demand/DemandRecorder.java",
    "src/main/java/jabs/demand/DemandFlags.java", "src/main/java/jabs/example/MVPComparison.java",
    "src/main/java/jabs/log/GarantiaHashCode.java",
]


def sha(p):
    b = Path(p).read_bytes()
    if b"\0" not in b:
        b = b.replace(b"\r\n", b"\n")
    return hashlib.sha256(b).hexdigest()


def git(*a):
    return subprocess.run(["git", "-C", str(RAIZ), *a], capture_output=True, text=True, check=True).stdout.rstrip(chr(10))


def main():
    sujo = [l for l in git("status", "--porcelain").splitlines()
            if not l[3:].startswith((".swarm/", "experimentos/e1e2/PREREGISTRO", "piloto-saidas/"))]
    if sujo:
        sys.exit("RECUSADO: arvore com mudancas nao commitadas (o pino do instrumento tem de ser um commit limpo):\n" + "\n".join(sujo))
    commit = git("rev-parse", "HEAD").strip()
    tree_src = git("rev-parse", "HEAD:src").strip()
    e = grade.carregar_entrada()
    P = yaml.safe_load((AQUI / "parametros-calibrados.yaml").read_text(encoding="utf-8"))
    cont = {b: len(grade.celulas(b, e)) for b in ("piloto", "e1", "e2")}
    r = P["replicacoes"]
    linhas = []
    w = linhas.append
    w("# PRÉ-REGISTRO: E1 (escala e carga) e E2 (ataque) — REDD+/JABS")
    w("")
    w("**ESTADO: rascunho; o hash NÃO foi gravado.** Gerado por `experimentos/e1e2/gerar-preregistro.py` a partir de arquivos já commitados.")
    w("O hash só vale depois do pino. Mudança depois de gravado = emenda datada em arquivo novo; este arquivo é único.")
    w("")
    w("COMMIT_PINADO = %s" % commit)
    w("SRC_TREE = %s" % tree_src)
    w("")
    w("## 0. Divulgação: o que já foi visto antes de fixar a regra (este pré-registro NÃO é cego)")
    w("")
    w("1. **Piloto de 23/11/2026** (fora do plano de bateria; saídas em `experimentos/e1e2/piloto/`): custo, escada de saturação do PBFT n=128, "
      "matriz de 40 células (5 protocolos × n × enlace) em 100·λ_B, e 10 réplicas por célula para Welch e r. Os números do piloto "
      "**calibram parâmetros e não entram em nenhuma conclusão**.")
    w("2. **O que o piloto mostrou e que orienta a expectativa (não o critério):** (a) Θ̂(PBFT, n=128, W institucional) = %.2f tx/s; "
      "(b) o Parlia finaliza poucos blocos em n alto (n=128: 25 blocos em 3000 s) e o Casper fica em ~5–7 tx/s em todo n; "
      "(c) o enlace restrito de 10 Mbps finaliza blocos em todos os protocolos." % P["theta_hat_pbft_n128_institucional_tx_s"])
    w("3. **Custo do hash de identidade:** `-XX:hashCode=2` tornava n ≥ 64 inviável (68 s contra 1,3 s em n=64); por decisão do humano de 23/11/2026 "
      "as baterias usam `-XX:hashCode=3` (determinístico por execução; =2 só na não regressão entre commits). **Limite declarado:** a igualdade "
      "com `=2` foi verificada COM demanda; sem demanda, Casper e Parlia diferem; `BlockHashCode` não é reproduzível entre configurações.")
    w("")
    w("## 1. Métricas e definições operacionais (item 1)")
    w("")
    w("Por corrida (após o corte do transiente): **Tb** (tempo de finalização por bloco, s), **Cb** (tráfego por bloco finalizado, MB; consenso e total), "
      "**Tt** (latência de confirmação da transação = finalização − chegada à fila, inclui a espera na fila), **ConfRate** (tx distintas finalizadas na janela / duração), "
      "**Θ** (= ConfRate somente em corrida SATURADA, senão -1), **U** de enlace (corrida e por bloco) e **C_nó** (bytes enviados por nó atribuíveis ao bloco; "
      "Casper e Parlia: bloco + votos que justificam). `-1` = não medido e nunca é zero. **Descritivos, sem veredito:** L_max ∈ %s s, U_max ∈ %s, MAPE ≤ %s (ADR-0015 Q19-A)."
      % (e["B_regras"]["limiares_descritivos"]["L_max_s"], e["B_regras"]["limiares_descritivos"]["U_max"], e["B_regras"]["limiares_descritivos"]["MAPE_max"]))
    w("")
    w("## 2. Limiares de requisito (item 2)")
    w("")
    w("Nenhum limiar é normativo: L_max, U_max e MAPE são **descritivos** (a grade acima). O critério de saturação é a inclinação de Q(t) na segunda metade "
      "da janela por *batch means* (8 lotes), com `sat_t = %s` calibrado no piloto (0 falsos SATURATED em 130 execuções estáveis; poder 100%% em 221 saturadas, amostra só de BFT)." % P["sat_t"])
    w("")
    w("## 3. Regras de decisão (item 3)")
    w("")
    w("Os pareceres são **mecânicos e rotulados**: nenhuma regra automática produz veredito científico. Seleção de protocolo, interpretação e conclusões são do humano. "
      "A análise reporta efeitos (ω²), comparações com Holm e coberturas; **nada é declarado 'melhor'**.")
    w("")
    w("## 4. Critério de comparação (item 4)")
    w("")
    w("ICs sobrepostos ⇒ nenhuma afirmação de diferença. Comparações par a par: Games-Howell com ajuste de Holm. ANOVA fatorial (até 2ª ordem) sobre Box-Cox com F de HC3; "
      "ART como robustez; ω² como tamanho do efeito. Metamodelo log-log ajustado em n ≤ 128 e **validado fora da faixa** em n ∈ %s (cobertura do IP 95%% e MAPE), sem refitar com esses pontos."
      % e["B_regras"]["pontos_de_validacao_n"])
    w("")
    w("## 5. Matriz de fatores e níveis (item 5)")
    w("")
    w("| Bateria | Células | Fatores |")
    w("|---|---|---|")
    w("| Piloto | %d | protocolo × n ∈ %s (Poisson, W institucional) |" % (cont["piloto"], e["B_regras"]["piloto"]["n"]))
    w("| **E1** | **%d** | protocolo %s × n %s × demanda ×%s λ_B × regime %s × enlace %s |" % (
        cont["e1"], e["A_fixos"]["protocolos"], e["B_regras"]["E1"]["n"], e["B_regras"]["E1"]["multiplicador_demanda"], e["B_regras"]["E1"]["regimes"], e["B_regras"]["E1"]["W"]))
    w("| **E2** | **%d** | protocolo × φ %s × regime %s (n=%d, demanda ×%d, W %s) |" % (
        cont["e2"], e["B_regras"]["E2"]["phi"], e["B_regras"]["E2"]["regimes"], e["B_regras"]["E2"]["n"], e["B_regras"]["E2"]["multiplicador_demanda"], e["B_regras"]["E2"]["W"]))
    w("")
    w("**λ_B = %.6f tx/s** (regra: 100·λ_B = 2,5 × Θ̂(PBFT, n=128, W institucional); **resultado condicional à calibração**). Níveis: λ_B, 10λ_B, 100λ_B. "
      "MMPP-2 de mesma média (η = %s, W_janela/P = %s, P = %s s). Lote L = %d tx, s_tx = %d B (iguais nos 5 protocolos). Banda de nó: %s Mbps (institucional) e %s Mbps (restrito). "
      "Hash dos YAML: ver a tabela de artefatos (§9)." % (
          P["lambda_B_tps"], e["B_regras"]["razao_pico_media"]["eta"], e["B_regras"]["razao_pico_media"]["W_janela_sobre_P"], P["periodo_s"],
          e["A_fixos"]["fechamento_bloco"]["lote_max_tx"], e["A_fixos"]["tx_B"], e["A_fixos"]["banda_no_mbps"]["institucional"], e["A_fixos"]["banda_no_mbps"]["restrito"]))
    w("")
    w("Sementes-base (runSeed = base + n·1000 + trial; pareadas entre células de mesmo n por desenho): %s." % grade.SEMENTE_BASE)
    w("")
    w("## 6. Número de réplicas r (item 6)")
    w("")
    w("**r = %d** por célula (máximo entre protocolos e métricas críticas — latência, Cb, ConfRate — com precisão relativa de 5%%; alerta se > 30: não). "
      "Duração por protocolo: %s s; ≥ 5 períodos de P." % (r, P["duracao_por_protocolo"]))
    w("")
    w("## 7. Corte do transiente (item 7)")
    w("")
    w("Welch **por protocolo** (desvio declarado do plano: as escalas de tempo diferem em ordens de grandeza), em segundos simulados: %s. "
      "**Parlia:** Welch não é confiável (poucos blocos por réplica); mantido 240 s (20%% da duração) como provisório declarado." % P["janela_t0_por_protocolo"])
    w("")
    w("## 8. Ataque bizantino e escolhas estatísticas (item 8)")
    w("")
    w("**EQUIVOCATION** (único ataque do estudo), f = arredonda-meio-para-cima(φ × universo do sorteio): PBFT, HotStuff, Tendermint e Casper sorteiam entre n; "
      "**Parlia entre os mineradores** (n=16 ⇒ 5 validadores: φ=0,10 ⇒ f=1 (φ efetivo 0,2); φ=0,30 ⇒ f=2 (φ efetivo 0,4, **além da faixa BFT**, rotulado com `--allow-beyond-bft-threshold`)). "
      "O líder PODE ser bizantino. **PBFT sem troca de visão:** primário bizantino trava o trial; **'0 blocos' é resultado (deadlock), contado em `-deadlock.csv`**, fora de Tb/Cb/Tt. "
      "Declarado: a equivocação praticamente não tem efeito mensurável em Casper e Parlia (o algoritmo neutraliza o voto duplo por contagem de votante); o Tt sob ataque é censurado à direita.")
    w("")
    w("## 9. Instrumento, limitações declaradas e tabela de artefatos")
    w("")
    w("- **Comando por célula:** `grade.py comando` (JVM `%s`). Ambiente: Windows 11, Java 21.0.8 (HotSpot), Maven 3.9.11; análise: numpy 2.5.5, scipy 1.18.1, statsmodels 0.15.0."
      % e["A_fixos"]["hashcode_jvm_baterias"])
    w("- **Limitações (declaradas, não corrigidas):** (1) Casper e Parlia saturam já em 10·λ_B (capacidade ~6,7 e ≤ 33 tx/s contra 46 e 461 tx/s oferecidos); "
      "(2) Θ do Casper pode sair NOT_MEASURED (finaliza em rajadas por checkpoint); (3) tx de bloco abandonado não volta à fila (`TakenNotConfirmed` declara; Casper de 3% a ~10% do Taken); "
      "(4) a fila é global e não há tráfego de difusão de transações nem fechamento por tempo T; (5) o limiar `sat_t` não é portável entre protocolos e cargas; "
      "(6) o C_nó do Casper não é comparável com o do PBFT/HotStuff e os votos de Casper/Parlia entram no C_nó mas não no C_B; "
      "(7) o ADR-0008 e o ADR-0014 seguem Propostos e não travam o experimento; "
      "(8) a duração por protocolo e o período P = 20 s **não derivam de Welch** (só o fim do transiente e r); os timeouts de HotStuff e Tendermint são "
      "2 × Tb medido por (protocolo, n, enlace) no piloto — operacionalização declarada de 'RTT medido'; "
      "(9) o humano decidiu manter Casper e Parlia no E1 como estão e declarar a limitação nos resultados; "
      "(10) o encadeamento do `analisar.py` com o consolidado das baterias é escrito depois e não altera as regras acima (a biblioteca estatística já está nos artefatos).")
    w("- **Não feito por mim:** nenhum veredito científico; nenhuma aprovação em nome do humano.")
    w("")
    w("### Artefatos (SHA-256)")
    w("")
    w("| Arquivo | SHA-256 |")
    w("|---|---|")
    for a in ARTEFATOS:
        if not (RAIZ / a).exists():
            sys.exit("artefato ausente: " + a)
        w("| `%s` | `%s` |" % (a, sha(RAIZ / a)))
    w("")
    (AQUI / "PREREGISTRO.md").write_text("\n".join(linhas) + "\n", encoding="utf-8")
    print("PREREGISTRO.md escrito (pino %s, %d artefatos)" % (commit[:10], len(ARTEFATOS)))


if __name__ == "__main__":
    main()
