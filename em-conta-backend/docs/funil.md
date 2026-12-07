# Funil de vendas (M10, V39)

Decisões provisórias de 06/12/2026 (ver decisoes-provisorias.md). Módulo `comercial`.

## Configuração em tabela

`GET /api/v1/funil/configuracao` devolve o que está nas tabelas, com os valores das pranchas:

- `funil_etapa`: Oportunidades, Em negociação, Pendente assinatura e os resultados finais Associados, Perdido e Não
  se encaixa;
- `funil_motivo_perda`: "Economia considerada insuficiente", "Sem retorno do contato", "Desistiu antes da
  assinatura", "Optou por outra empresa";
- `funil_criterio` (rótulo do formulário e rótulo do resumo): consumo médio mínimo de 155 kWh, sem benefício social
  na conta, concessionária/região atendida, sem geração/injeção incompatível.

Motivos e critérios novos entram por migração (não há tela de manutenção); desativar é `ativo = false`.

## Oportunidade

`POST /api/v1/oportunidades` (nome, telefone com DDD, CPF, e-mail, origem WHATSAPP/LP/INDICACAO, responsável). Não
cria cadastro em Associados. **Duplicidade** (409 `DUPLICIDADE`, nada criado nem sobrescrito): telefone de um contato
ativo de associado, CPF de um associado ou telefone de outra oportunidade aberta; a resposta traz `associadoId` e
`nome` ou `oportunidadeId`.

## Movimentação

Só para a frente; resultado final não volta (`RESULTADO_FINAL`). Toda mudança leva `versao` (`CONFLITO_CONCORRENTE`).

| De | Para | Como |
| --- | --- | --- |
| Oportunidades | Em negociação | `POST …/{id}/negociacao`, exige responsável |
| Em negociação | Pendente assinatura | `POST …/{id}/contrato` com um contrato **gerado em Contratos** ainda aguardando assinatura; um contrato liga a uma só oportunidade |
| Pendente assinatura | Associados | só pelo evento `ContratoAssinado` do contrato ligado; grava o `associadoId` |
| Pendente assinatura | Em negociação | evento `ContratoRecusado`: o contrato é desligado e fica a pendência "Contrato recusado" |
| aberta | Perdido | `POST …/{id}/perda` com o motivo da tabela e observação opcional |
| aberta | Não se encaixa | `POST …/{id}/nao-encaixa` com o critério da tabela e a evidência (5 a 500 caracteres) |

O contrato precisa de um associado cadastrado (M9): a oportunidade liga um contrato já gerado em vez de criar o
cadastro (decisão pendente: cadastro a partir da oportunidade).

## Tarefas, histórico e visão geral

Tarefas com título, prazo e responsável (`…/tarefas`, `…/tarefas/{id}/conclusao`); filtro `tarefas=PENDENTE|VENCIDA`
na lista. O histórico (`oportunidade_evento`) registra cada etapa alcançada, com autoria.
`GET /api/v1/funil/resumo?inicio&fim[&responsavelId][&origem]` conta as oportunidades **criadas** no período
(coorte): resultado de cada uma, quantas alcançaram a negociação e a assinatura (pelos eventos de etapa), perdas por
motivo, não se encaixam por critério e abertas por etapa.

## Permissões

`funil:consultar` (lista, detalhe, resumo, configuração) e `funil:editar` (criar, mover, ligar contrato, resultado,
tarefas). Só o ADMINISTRADOR.

## Fora por enquanto

- Proposta comercial (DP-02) e qualificação automática pelos critérios (depende da fatura).
- UCs informadas na oportunidade e a conversa de origem no Atendimento.
- Regra de nova negociação para quem já é associado.
