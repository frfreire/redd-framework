# Uso de ferramentas de inteligência artificial neste trabalho (item 6.7)

Este documento descreve, com base nos registros do repositório, como ferramentas de IA generativa foram usadas, para que os autores decidam sobre a declaração no manuscrito.

## Ferramenta e papel

- **Assistente de código (Claude Code, da Anthropic; modelos da família Claude)**, operado pelo autor correspondente em sessões interativas no próprio repositório.
- Uso declarado em duas frentes: **(1) desenvolvimento do código** (extensões do simulador em Java, scripts Python de orquestração, análise e figuras, testes) e
  **(2) condução dos experimentos** (montar a grade de células, lançar e monitorar as baterias, coletar, conferir integridade, gerar pareceres mecânicos,
  redigir as emendas do pré-registro e as respostas a revisão técnica).
- O assistente **não** gerou dados: todos os números vêm da execução do simulador (sementes fixas, reprodutível); as análises são scripts versionados.

## Como o trabalho foi organizado (registro auditável)

Ciclos *construtor → crítico → humano* ("Gauntlet Loop"): um agente constrói, **um segundo agente de contexto limpo critica** (só leitura), e **decisões de escolha metodológica
são humanas**. O registro está em `.ia/rodadas/*.jsonl` (uma linha por rodada: papel, veredito, critério, nota):

| Registro | Linhas | Observação |
|---|---|---|
| `loop1-chaincode.jsonl` | 22 | chaincode da aplicação REDD+ |
| `loop2-jabs-codigo.jsonl` | ~395 | simulador, instrumentos, pré-registro, baterias e análise |
| `loop3-resultado-decisao.jsonl` | 36 | decisões de resultado |

Contagem por papel/veredito nos três arquivos (extraída com `python experimentos/e1e2/contar_rodadas.py`): construtor **ENTREGUE** 154; crítico **REJEITADO_COM_GAP** 95 e **APROVADO** 39;
**DEFEITO_ENCONTRADO** 4; decisões humanas **DECISAO_HUMANA_ACEITA** 50 e pendências de revisão humana 66.
Os críticos barraram a entrega em 95 rodadas (gaps de cobertura de teste, falta de falha alta, contabilidade de bytes, etc.) e **defeitos próprios do assistente foram encontrados e corrigidos**
durante o estudo (por exemplo: leitura da coluna errada do CSV por bloco no corte do transiente, emenda 2; COMMIT equivocado do PBFT que drenava a fila de demanda, emenda 1;
ids duplicados na carga do Fabric, emenda 4; denominador do ConfRate, revisão técnica). Esses episódios estão nas emendas.

## O que foi decidido por humanos (não delegado)

Escolha dos protocolos e dos fatores; aceitação de ADRs; valores de limiares (descritivos); rótulos de "NÃO MEDIDO" em vez de zero; regra "0 blocos é resultado (deadlock)" no PBFT e HotStuff;
uso de `-XX:hashCode=3` nas baterias; manter Casper e Parlia com a limitação declarada; refazer o E1 com T; **merge em `main`** (sempre manual). O **veredito científico** não foi dado pelo assistente:
os pareceres são mecânicos.

## Limites e riscos conhecidos do uso de IA

- Código e testes escritos por IA podem conter erros sistemáticos; mitigações: críticos independentes, testes de mutação manual, verificação cruzada com oráculos fechados
  (por exemplo, bytes de consenso por altura do PBFT = `(n−1)(overhead+assinatura) + 2n(n−1)(hash+overhead+assinatura)`), e conferência dos dados (`checar-integridade.py`).
- Parte dos defeitos só foi achada por **revisão humana externa** (quórum 2f+1 insuficiente em n = 3f+2, janelas do transiente, ± como desvio em vez de IC).
- A autoria dos commits é do autor; apenas parte dos commits traz o *trailer* `Co-Authored-By` do assistente (o uso é mais amplo que o rastreado nos *trailers*; o registro canônico é `.ia/rodadas/`).

## Sugestão de declaração para o manuscrito (a confirmar pelos autores)

> *Declaração sobre o uso de IA generativa.* Durante o desenvolvimento do artefato computacional, os autores usaram um assistente de código baseado em modelo de linguagem (Claude Code, Anthropic)
> para escrever e revisar código (extensões do simulador JABS, scripts de orquestração, análise estatística e geração de figuras), para executar e monitorar as baterias de simulação e para redigir rascunhos
> dos documentos técnicos do pré-registro. Todas as decisões metodológicas, a interpretação dos resultados e o texto do manuscrito são de responsabilidade dos autores, que revisaram e validaram o conteúdo.
> Os dados são produzidos exclusivamente pela execução do simulador com sementes fixas e podem ser reproduzidos com os scripts e dados disponibilizados no repositório. O registro dos ciclos de construção e crítica
> está em `.ia/rodadas/` no repositório.

**Avaliação.** Recomenda-se incluir a declaração: o uso foi substantivo (código, execução e documentação técnica), e muitos periódicos exigem a divulgação de IA generativa quando usada além de revisão de linguagem.
