> **SUPERADO pela EMENDA 3 (`experimentos/e1e2/PREREGISTRO-emenda-3.md`, 2026-11-24):** as 4 celulas abaixo foram MEDIDAS depois que a regra '0 blocos e resultado' passou a valer ao HotStuff. Mantido como registro historico.

# Celulas do E2 NAO MEDIDAS (declaradas; nunca zero)

e2-hotstuff-n16-phi0.1-{poisson,mmpp2} e e2-hotstuff-n16-phi0.3-{poisson,mmpp2}.

Motivo: HotStuff sob EQUIVOCATION finaliza 0 blocos em 150 s em algum trial (primario/lider bizantino; sem recuperacao no horizonte da corrida)
e o MVPComparison aborta o trial ("HOTSTUFF finalizou 0 blocos ... nao serao registrados como zero"), antes e depois da repeticao autorizada pelo plano
(2 tentativas). Trials concluidos antes do aborto: phi=0,10 poisson 9; phi=0,30 mmpp2 2. A regra "0 blocos e resultado (deadlock)" decidida pelo humano
vale so para o PBFT. Estender a HotStuff/Tendermint/ARQ muda o instrumento depois do congelamento (hash ebc141cb...): exige emenda datada
do pre-registro e decisao do humano. Nada foi substituido nem excluido em silencio.
