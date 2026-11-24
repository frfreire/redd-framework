# EMENDA 3 ao pré-registro E1/E2 — 2026-11-24

Pré-registro original: `PREREGISTRO.md` SHA-256 `ebc141cb5adceb67fff85e5be3a00d5c8a0cbd8312f8956640385958a4c6853f`; emenda 1: `e19f3209a60475ee393e57ae2d1928ab1709b2bb80012b64f7e199651480f6c3`; emenda 2: `76dba594bb1cfd17892a2ce5c41ebc1515db06ebfdebe6e80bff9c4cbfcb050e`. **Nenhum dos três foi alterado.** Esta emenda é arquivo novo, com hash próprio. Decisão do humano (pedido de 2026-11-24): medir o HotStuff com φ > 0 no E2 e executar a sequência pendente (validação n = 256/400/800, análise do E2, ART/Games-Howell/Holm, critic do passo 6).

## 1. HotStuff com φ > 0 no E2: a regra "0 blocos é resultado (deadlock)" passa a valer também ao HotStuff

- **O que acontecia:** 4 células `e2-hotstuff-n16-phi{0,1; 0,3}-{poisson,mmpp2}` abortavam no 9º trial (seed 6016008): 0 blocos em 150 s sob EQUIVOCATION, e o `MVPComparison` falhava alto. Estavam declaradas NÃO MEDIDAS.
- **Causa (mecanismo, não defeito de código):** o pré-registro fixa líder `STABLE` no HotStuff. A troca de visão por timeout avança a visão, mas o líder continua o mesmo; com o líder sorteado entre os f bizantinos e equivocando, a altura 1 nunca finaliza. É o mesmo mecanismo do PBFT, onde o humano já decidiu que "0 blocos é resultado".
- **Mudança (instrumento):** `MVPComparison.deadlockEhResultado` = PBFT ou HotStuff. Com ataque ativo e 0 blocos, o trial é contado como travado (`-travado.flag`, `-deadlock.csv`), fora de Tb, Cb e Tt, nunca zero. Sem ataque o 0 blocos continua a falhar alto. Tendermint e ARQ **não** mudaram (não abortaram). Teste: `MVPComparisonAtaqueNovosProtocolosTest.hotStuffComLiderBizantinoTravaEIstoEResultado` (semente 6000000, trial 8 trava). `checar-integridade.py` passa a exigir `-deadlock.csv` também no HotStuff com φ > 0.
- **Medição:** as 4 células foram executadas do zero (29 réplicas, mesmas sementes, mesmos parâmetros do `parametros-calibrados.yaml`), commit `17ec4b1b`. Resultado mecânico: trials medidos/travados **25/4** (φ = 0,10) e **21/8** (φ = 0,30), idêntico ao PBFT (as mesmas sementes sorteiam os mesmos bizantinos; ≈ f/n). Os diretórios abortados antigos e o manifesto anterior foram **arquivados** em `resultados-e1e2/e2-hotstuff-phi-abortadas-v0/` (nada apagado). `nao_suportadas.txt` do E2 ficou vazio.
- **Leitura obrigatória:** o travamento é artefato do modelo (líder fixo sem rotação), **não** robustez do HotStuff real, que roda rotação de líder. Igual ao PBFT.

## 2. Bateria de validação (passo 7.3): definição

O pré-registro previa os pontos n ∈ {256, 400, 800} "fora de qualquer ajuste" sem definir células. Definição (a grade é `grade.celulas("validacao")`, 18 células):

| item | valor |
|---|---|
| protocolos | PBFT, Tendermint, HotStuff (Casper e Parlia ficam de fora: saturam em 10·λ_B, r insuficiente, Parlia com n alto finaliza ~25 blocos) |
| n | 256, 400, 800 |
| demanda | 10·λ_B e 100·λ_B (Poisson, enlace institucional) |
| duração, λ_B, L, s_tx, líder | os do `parametros-calibrados.yaml` (150 s; 4,6111 tx/s; 100; 512 B; STABLE) |
| semente-base | 7 000 000 (faixa de validação já reservada) |
| **r** | **10** (não 29): o custo medido de 1 trial é de 2 a 7 min nos n altos (PBFT n=256 ×10λ_B: 410 s); a validação compara **médias por célula** com o IP 95% do metamodelo, não estima diferenças pequenas |
| timeouts de HotStuff e Tendermint | 2 × Tb medido (regra da calibração), em 1 trial a 100·λ_B com timeouts de 20 s: HotStuff 3,4011 / 6,4367 / 18,7804 s; Tendermint 1,5314 / 2,3053 / 4,4295 s (n = 256 / 400 / 800). Arquivo novo `parametros-validacao-emenda3.yaml` (o `parametros-calibrados.yaml` não foi tocado) |
| corte do transiente | o da emenda 2 por protocolo |

O r da validação é **menor que o do plano**; o alerta "precisão relativa de 5%" não foi verificado nos pontos de validação.

## 3. Análise: o que foi acrescentado (`analisar_completo.py`)

ART com Holm entre termos, Games-Howell entre protocolos (e entre φ dentro de cada protocolo no E2) com Holm sobre os pares, metamodelo log-log por protocolo ajustado no E1 e validado nos pontos acima (cobertura do IP 95% e MAPE contra `MAPE_max` = 0,10), n_max(λ) por inversão e a grade descritiva de limiares. Rótulo de n_max: só "validado" se o MAPE estiver dentro do limiar **e** o n_max cair dentro da faixa de n coberta (ajuste + validação).

**Critic de contexto limpo (passo 6): APROVADO_COM_RESSALVAS.** Corrigido: Holm com NaN (p indefinido não vira número), Games-Howell com variâncias nulas, rótulo do ω² (é sobre a variância total, não o parcial), `n_max_validado` restrito à faixa; testes novos (Games-Howell contra Welch com k = 2, ANOVA desbalanceada contra o tipo III do statsmodels, ART com interação). **Declarado, não corrigido** (também escrito no relatório): sementes comuns entre células (as réplicas não são independentes entre protocolos; não verificado se os fluxos aleatórios são distintos); réplicas travadas fora dos testes (viés de sobrevivência; contagem no relatório); Games-Howell agrupa todas as células; Holm por cima de Games-Howell é correção dupla; ConfRate mistura janelas (BFT recalculado, Casper/Parlia do registro); CV1a e a fronteira em U_max **não** foram implementados; o CV2 usa a média de Tb por célula como substituto de L_tx p95; `dataset()` não tem teste de ponta a ponta.

## 4. Resultado da validação (mecânico)

18/18 células, integridade OK. O metamodelo log-log de Tb (ajuste no E1) **não validou** fora da faixa: MAPE 0,65 (PBFT), 0,64 (Tendermint), 0,83 (HotStuff) contra `MAPE_max` = 0,10; cobertura do IP 95% 0,33 / 0,33 / 0,00 com 6 pontos por protocolo. Portanto o n_max(λ) **não é estimativa validada** (extrapolação). O ajuste usa uma lei de potência única sobre uma curva com joelho de saturação; nenhum outro metamodelo foi tentado (não pré-registrado).

## 5. Divulgação

Réplicas sem nenhum bloco após o corte do transiente ficam fora da análise e são contadas à parte (E2: 11, todas Tendermint φ = 0,30, fora da faixa BFT). Nenhuma célula do E1 foi refeita. Os resultados do E1 e do E2 já publicados no parecer mecânico anterior continuam valendo, exceto o rótulo do ω² ("parcial" → "sobre a variância total"), que não muda nenhum número.

### Arquivos

| Arquivo | SHA-256 |
|---|---|
| `experimentos/e1e2/parametros-validacao-emenda3.yaml` | `57231fe1ee476b0f9fb5b75352725923d2f5810990ea59351c5adb00a2e2de09` |
| `experimentos/e1e2/grade.py` | `24b3cf4fa7ce490aebdd24e6e1566670faa48a3cb81c8e5a14eded5b0250b09a` |
| `experimentos/e1e2/analise_lib.py` | `a1df19ff10fed63503b3e9b11294aa8ab6f7f3e9a295976058401fec5e70ab12` |
| `experimentos/e1e2/analisar.py` | `61349336bfcca4f064fc01138d40a79d66fc51d5ecfd38d348f1b27811409c5b` |
| `experimentos/e1e2/analisar_completo.py` | `f53c8f560664ef8d2b21c28283eb9069736a936f7676f88ac28cdf17704b5d42` |
| `experimentos/e1e2/test_analisar_completo.py` | `4f0005448c3bc99d7284326ce90cdefee0dc0ea0778fa1827fc3c23d49cf04f4` |
| `experimentos/e1e2/test_analise.py` | `06fcef20a2de562655bd327982cbfcf1f66438219c73f9e276eaaab602ae53fc` |
| `src/main/java/jabs/example/MVPComparison.java` | `1a421e045b45f59570427e084d40bc7e503052cad2f94d5370645002163c5718` |
