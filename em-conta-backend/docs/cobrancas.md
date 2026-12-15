# Cobranças Em Conta (M12)

A cobrança é o título Em Conta de uma UC numa competência. Nasce de uma fatura da concessionária vigente e
conferida, é emitida na Solução 360 (Devex; ver [integracao-devex.md](integracao-devex.md)) e só é
disponibilizada ao associado depois do registro do boleto. Decisões provisórias em
[decisoes-provisorias.md](decisoes-provisorias.md) (07/12/2026).

## Cálculo (DP-11)

Só no modelo comercial **Associação**:

```
valor = energia compensada (kWh) × tarifa (R$/kWh) × (1 − desconto/100)   (2 casas, meia para cima)
```

- **Energia compensada**: da fatura.
- **Tarifa**: a tarifa **sem tributos** da configuração do simulador vigente na competência (a versão valendo no
  último dia do mês; ver a vigência em configuracoes.md)
  ([configuracoes.md](configuracoes.md#simulador)), pela classificação tarifária da UC: B4 usa
  `tarifas.baixaTensaoB4`; B1, B2, B3 e MT usam `tarifas.baixaTensao`. A cobrança grava a tarifa, a origem
  `SIMULADOR`, a classificação e a versão da configuração. A tarifa com tributos da fatura (`tarifa_kwh`) fica
  só como referência (`tarifaFaturaKwh`). Não há mais tarifa informada na geração. Exemplo: 109 kWh × 0,9866 ×
  (1 − 20%) = R$ 86,03.
- **Classificação da UC**: B1, B2, B3, B4 ou MT (`unidade_consumidora.classificacao_tarifaria`). Sem ela, a
  emissão fica impeditiva. Preenchimento: na tela da UC, pelo comando em lote `classificacao-uc`
  ([importacao-gdash.md](importacao-gdash.md#classificacao-tarifaria-das-ucs)) ou pela fatura lida (só preenche a
  vazia; divergência abre pendência `CLASSIFICACAO_DIVERGENTE` e não sobrescreve).
- **Cobranças antigas**: as emitidas com a tarifa da fatura ou informada (`FATURA`/`INFORMADA`) não mudam.
  `GET /api/v1/cobrancas/diferencas-tarifa/exportacao` (cobrancas:consultar) devolve o CSV com o valor emitido,
  o valor pela tarifa do simulador vigente na competência de cada uma, a versão usada e a diferença de cada uma que não está cancelada.
- **Desconto**: o do associado (`desconto_percentual`, duas casas, editável em
  `PUT /api/v1/associados/{id}/dados-comerciais` e importado do GDASH); vazio usa o parâmetro
  `COBRANCA_DESCONTO_PERCENTUAL` (sem valor inicial).
- **Bloqueios**: associado benemérito não recebe cobrança; UC e competência já cobradas no GDASH também não
  (as cobranças históricas do GDASH ficam em `/api/v1/cobrancas-gdash`, ver
  [importacao-gdash.md](importacao-gdash.md)).
- **Ativação**: a primeira cobrança emitida passa o associado de "Aguardando ativação" para "Ativo".
- **Modelo comercial**: no associado (`PUT /api/v1/associados/{id}/modelo-comercial`). Locação, Autoconsumo e
  Varejo: "regra de cálculo não definida para o modelo comercial".

## Aptidão (GC e lote)

`GET /api/v1/cobrancas/contexto?ucId&competencia[&vencimento]` devolve a base e a aptidão:

| Aptidão | Quando |
| --- | --- |
| `EMITIDA` | já existe cobrança ativa da UC e competência |
| `IMPEDITIVA` | fatura ausente ou com conferência pendente, sem energia compensada, sem modelo ou modelo sem regra, UC sem classificação tarifária, sem configuração do simulador vigente na competência, sem desconto configurado, sem vencimento, vencimento no passado, endereço do pagador incompleto (DP-12) |
| `ALERTA` | (sem caso nesta etapa) |
| `APTA` | o restante |

Vencimento sugerido: dia `COBRANCA_DIA_VENCIMENTO` do mês seguinte à competência (editável).

## Emissão

1. Gera a cobrança `PROCESSANDO` (código `COB-AAMM-NNNN`), com a base de cálculo no histórico.
2. Pagador: `pessoa_s360` ou procura na Solução 360 (PJ por CNPJ, PF por CPF) e cria só se não achar.
3. Título com o código da cobrança no `historico`. Sem resposta: "emissão incerta"; a próxima tentativa (manual
   ou consulta periódica) procura os títulos da pessoa e adota o que tiver o código.
4. Boleto: adota o que o título já tiver; só pede (`registrar: true`) se nada foi pedido.
5. Consulta do boleto: registrado (linha digitável) → `AGUARDANDO`.

Recusa da Solução 360 → `FALHA` com o motivo; "Tentar novamente" reaproveita a mesma cobrança (registro
recusado pede um boleto novo para o mesmo título). Indisponível: fica `PROCESSANDO` e a consulta periódica
continua.

## Situações

| Em Conta | Origem na Solução 360 |
| --- | --- |
| `PROCESSANDO` | sem boleto registrado (ou emissão incerta) |
| `AGUARDANDO` | boleto em aberto e registrado, antes do vencimento |
| `VENCIDA` | boleto em aberto depois do vencimento (avisa quem gerou: `COBRANCA_VENCIDA`) |
| `PARCIAL` | boleto `BaixadoParcial` ou título `BaixadoParcialmente` |
| `PAGA` | boleto ou título `Baixado` (evento `CobrancaPaga`) |
| `RENEGOCIADA` | título `BaixadoPorAcordo`; não conta como recebida |
| `CANCELADA` | cancelada aqui, boleto/título cancelado na S360 ou `BaixadoPorPrescricao` ("baixa por prescrição, sem recebimento") |
| `FALHA` | recusa na emissão ou `RegistroRecusado` |

Título `Bloqueado`/`BloqueadoPorAcordo`: a situação não muda; marca "bloqueado na S360" e abre pendência
`REVISAO_COBRANCA` (categoria FINANCEIRO). Valores pagos vêm discriminados do boleto (juros, multa, desconto,
acréscimo).

## Manutenção

- `POST /cobrancas/{id}/cancelamento` (`cobrancas:cancelar`) e `POST /cobrancas/{id}/vencimento`: antes,
  consultam o boleto; com pagamento total ou parcial, 409 `COBRANCA_COM_PAGAMENTO` e a cobrança é atualizada.
- `POST /cobrancas/{id}/disponibilizacao` (`cobrancas:disponibilizar`): só com boleto registrado; registra os
  canais no histórico (o envio da mensagem ainda não existe).
- Segunda via da fatura de origem (`FaturaSubstituida`): sem pagamento, marca "fatura substituída"; com
  pagamento, mantém e abre pendência de revisão.

## Rotas

| Rota | Permissão |
| --- | --- |
| `GET /api/v1/cobrancas`, `/exportacao` (CSV), `/{id}`, `/{id}/pdf` | `cobrancas:consultar` |
| `GET /api/v1/cobrancas/contexto`, `/lotes/ucs`; `POST /cobrancas`, `/lotes/conferencia`, `/lotes`, `/{id}/nova-tentativa` | `cobrancas:emitir` |
| `POST /api/v1/cobrancas/{id}/cancelamento`, `/{id}/vencimento` | `cobrancas:cancelar` |
| `POST /api/v1/cobrancas/{id}/disponibilizacao` | `cobrancas:disponibilizar` |
| `GET /api/v1/links`, `/links/{id}`, `/renegociacoes/associados`, `/renegociacoes/associados/{id}/debitos` | `cobrancas:consultar` |
| `POST /api/v1/links`; `GET/POST /api/v1/integracoes/devex/eventos…` | `cobrancas:emitir` |
| `POST /api/v1/integracoes/devex/webhook` | público (só esta rota) |

## Tabelas (V40, V41)

`fatura_concessionaria.tarifa_kwh`, `associado.modelo_comercial`, `pessoa_s360`, `cobranca` (única ativa por
associado, UC e competência via coluna gerada), `cobranca_evento`, `webhook_devex`, `link_pagamento`.

## Testes

`CobrancasIntegrationTests` (MySQL, adaptador falso): emissão e conciliação com juros e multa discriminados,
duplicidade, PDF e CSV; mapeamento de acordo, prescrição e bloqueio sem duplicar pendência (item 2); emissão
incerta adotando o título pelo código, sem título nem boleto a mais (item 3); recusa de cancelar e de mudar o
vencimento com pagamento parcial ou total (item 7); impeditivos (modelo, tarifa, DP-12 com pendência); webhook
idempotente e reprocessável; segunda via; permissões.
