# Plano de execução E1/E2 sem aprovação manual entre passos

Entrada: `.experimento/entrada-decisoes-2026-11-22.yaml` (sugestões aceitas em bloco pelo humano em 22/11/2026). Nada neste plano pede decisão nova: onde a entrada traz uma **regra**, o passo executa a fórmula; onde traz um **valor**, o passo o usa.

## 0. Autorização prévia (vale pela aceitação deste plano)
**Autorizado, sem perguntar:** criar branches e commits; abrir PRs; registrar rodadas no jsonl; rodar critics de contexto limpo (subagentes) até 3 rodadas por tarefa; instalar `numpy`, `scipy` e `statsmodels` com versões fixadas (autorização C.6 da entrada); corrigir os YAML de `.experimento/`; gravar o hash do pré-registro (passo 5); executar as baterias; reexecutar uma vez célula que falhar.
**NÃO autorizado (o plano não faz sozinho):** mergear PR no `main`; alterar ADR de `Proposto` para `Aceito` além do que a entrada lista; substituir ou excluir célula; afirmar veredito científico (o plano grava só vereditos **mecânicos**, rotulados).
O plano não depende de merge: todo passo parte de uma branch de integração única `exec/e1e2` (ver §1), então PR aberto não bloqueia o seguinte.

## 1. Regras de execução (valem em todos os passos)
- **Um passo por vez**, na ordem abaixo. Um passo só começa quando a **porta** do anterior passou.
- **Branch de integração** `exec/e1e2`, partindo do `main` atual; cada tarefa é um commit (ou série) nela; um PR único e crescente para o `main`.
- **Porta de tarefa de código (loop 2):** `mvn test` completo sem falha **e** mutantes da própria tarefa rodados pelo builder **e** critic de contexto limpo APROVADO em ≤ 3 rodadas **e** não regressão com o registro desligado idêntica byte a byte, com `-XX:hashCode=3 (baterias; =2 so na nao regressao; decisao de 23/11/2026)`, contra o commit anterior.
- **Se o critic rejeitar 3 vezes:** a tarefa vira `PENDENTE_REVISAO_HUMANA` no jsonl, **os passos que dependem dela são pulados e o plano segue com os independentes**; ao final, o relatório lista o que foi pulado. Isso é a única coisa que fica para o humano, e não bloqueia o resto.
- **Falha de teste ou de não regressão:** corrigir, no máximo 3 tentativas; esgotadas, mesmo tratamento acima.
- **Registro:** cada passo grava no jsonl e na memória do ruflo (`namespace decisions`) o que fez, o veredito do critic e o que NÃO foi verificado.
- **Honestidade:** nenhum valor é preenchido sem estar na entrada ou sair de regra da entrada; célula que falhar duas vezes grava `NAO_MEDIDO` (nunca 0 nem substituta).

## 2. Sequência

### Passo 1: registrar a entrada e corrigir os YAML (sem código de simulador)
- Gravar a decisão do humano no jsonl; acrescentar registro de 22/11 no ADR-0015 ("sugestões aceitas") e nos ADRs que a entrada lista (método aceito, valores no pré-registro).
- Corrigir `.experimento/piloto.yaml` (n ∈ {4,16,64,128}, sem perfil sazonal) e `bateria1.yaml`/`bateria2.yaml` (níveis do ADR-0000; remover "sazonal"); os `null` que a entrada **preenche** passam a ter o valor; os que são **regra** ficam `a_calibrar_pelo_piloto`.
- **Porta:** `scripts/enxame/validar-config.py` e um teste que carrega os YAML e confere contagens: E1 = 240 configurações, E2 = 30.

### Passo 2: tarefas de simulador (loop 2), nesta ordem
1. **S4 `PBFT-assinatura-overhead-stx`:** assinatura, overhead e `s_tx` obrigatórios e sem padrão no PBFT (valores da entrada); o PBFT deixa a distribuição do Bitcoin para `s_tx`. Muda a saída do PBFT: nota no ADR-0006 e não regressão com ligado/desligado.
2. **S1 gerador e fila:** `TxGenerator` (Poisson; MMPP-2 como Poisson modulado por 2 estados, estado inicial sorteado da distribuição estacionária) + `PendingQueue` por nó (FIFO, sem limite, com alarme medido) + fechamento por L=100 ou T=2 s, no ponto onde cada protocolo monta o bloco; bloco dimensionado pelas tx na fila. Gerador com RNG próprio. Flags opcionais com ausente = comportamento atual (mesmo padrão da banda uniforme).
3. **S2 Θ e escada de saturação:** contador de tx distintas confirmadas na janela (`ConfRate`, `Theta`, `ThetaStatus`) no `LinkLoadRecorder`; critério "cresce sem limite" por inclinação positiva de Q(t) na segunda metade da janela, com conferência por platô da taxa entre degraus. Escada geométrica a partir de λ_B, parando no primeiro degrau saturado.
4. **S3 C_nó para Casper e Parlia:** estender `SentAttribution` ao bloco por `DataMessage`.
- **Porta:** a de tarefa de código acima, por tarefa. Dependência: S2 depende de S1; S3 e S4 independem de S1.

### Passo 3: orquestração (sem tocar o simulador)
Pacote `experimentos/e1e2/` copiando o padrão das validações já feitas:
- `grade.py` lê os YAML corrigidos e gera as células e o manifesto, com sementes disjuntas das já usadas (como `checar-sementes-*.py`);
- `executar.py` roda em lote paralelo (≤ 8 JVMs), com `--trials` e `--seed` explícitos, `-XX:hashCode=3 (baterias; =2 so na nao regressao; decisao de 23/11/2026)`, **retomada** (pula célula íntegra) e **timeout por célula** = 4× o custo medido no piloto de custo (automático);
- `coletar.py` consolida os CSV de bloco, `-nos` e `-corrida` num CSV só;
- `checar-integridade.py` confere contagem de células, ausência de `-1` onde a métrica deveria existir e igualdade do MD5 entre as duas JVMs.
- **Porta:** teste de unidade da grade (contagens e disjunção de sementes) e uma execução de fumaça de 2 células, integridade OK.

### Passo 4: piloto (calibra tudo que a entrada deixou como regra)
1. **Piloto de custo:** 1 célula por protocolo em n ∈ {4,16,64,128}, W institucional; mede o tempo de parede e fixa o timeout por célula.
2. **Piloto de transiente e r:** `analisar.py` (passo 6) calcula o corte de Welch (maior entre os protocolos) e r (máximo entre as métricas críticas, precisão 5%; alerta se r > 30).
3. **Calibração automática:** λ_B pela regra da entrada; timeouts por `m × RTT` medido (m=2, sobe a 3 se houver timeout sem falha); confirma que W restrito (10 Mbps) ainda finaliza blocos; grava `parametros-calibrados.yaml`.
- **Porta:** `parametros-calibrados.yaml` completo (nenhum `null`), r ≤ 30 ou alerta registrado, W restrito finaliza blocos. Se W restrito não finalizar: **regra automática** sobe para 20 Mbps, depois 50, e registra (a entrada trata 10 Mbps como convenção a confirmar).

### Passo 5: pré-registro (P8) e congelamento
- `gerar-preregistro.py` monta o `PREREGISTRO.md` a partir da entrada e do `parametros-calibrados.yaml` (os oito itens do PROTOCOLO §4 etapa B), com a tabela de artefatos e o pino do commit.
- Congela com o `hash-preregistro-e1e2.py gravar` (mesmo desenho dos anteriores). **Autorizado por este plano**, mas só se: tabela de artefatos conferida sem divergência, árvore limpa, `estado` e `conferir` com rc 0, sementes disjuntas.
- **Porta:** `hash-preregistro-e1e2.py conferir --artefatos` rc 0.

### Passo 6: análise
`analisar.py` com `numpy`/`scipy`/`statsmodels` fixados: Welch, r, ANOVA sobre Box-Cox com HC3, ART, Games-Howell, Holm, ω², metamodelo log-log com validação fora da faixa (cobertura do IP 95% e MAPE), n_max(λ) por inversão, CV1 a CV3 descritivos (grade de L_max e U_max da entrada). Autoteste com dados sintéticos de resposta conhecida antes de tocar os reais.
- **Porta:** autoteste recupera os efeitos plantados; sem dependência fora das três bibliotecas.

### Passo 7: baterias (E2 antes de E1)
1. **E2** (30 células × r): n=16, 10λ_B, regimes Poisson e MMPP-2, φ ∈ {0; 0,10; 0,30}, EQUIVOCATION.
2. **E1** (240 células × r), depois que S1, S2 e S3 estiverem aprovadas.
3. **Pontos de validação** n ∈ {256, 400, 800}, só depois do piloto de custo, fora de qualquer ajuste.
- **Porta por bateria:** `checar-integridade.py` sem divergência; células faltantes só como `NAO_MEDIDO` declarado.

### Passo 8: resultados
`analisar.py` sobre os dados reais → `resultados/e1e2/` com tabelas, fronteira n_max(λ), cobertura e MAPE do metamodelo, e `PARECER-TECNICO.json` por bateria (só fatos, vereditos **mecânicos** rotulados, observações pós-hoc separadas). **Fim do plano.** A aceitação científica dos resultados é do humano e **não bloqueia nem é pré-condição de nenhum passo**.

## 3. O que o plano deixa fora (declarado)
Aplicação Fabric e chaincode; ADR-0008 e ADR-0014; ordem de execução das baterias do PROTOCOLO original (substituída pela do ADR-0000, E2 antes de E1); veredito científico.

## 4. Riscos conhecidos (o plano os trata, mas existem)
- Tempo de parede de E1 (240 células × r × 2 JVMs) é `NAO_MEDIDO` até o piloto de custo; a retomada e o timeout por célula evitam retrabalho, não o tempo.
- Os 3 mutantes de Parlia, NormalEthereum e Snow só têm fiação textual na banda uniforme.
- A regra "100λ_B = 2,5 × Θ do PBFT em n=128" torna a demanda condicional ao piloto; vai declarada nos resultados.
- Subagentes de critic dependem do app da sessão; se ele estiver indisponível o plano para, em vez de pular o critic.
