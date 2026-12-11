# Acompanhamento de inadimplência

Quadro do Financeiro com um **caso por associado** que tem cobrança vencida (Em Conta e histórica do GDASH). As
cobranças não são copiadas: total, quantidade e o dia D são lidos de `cobranca` e `cobranca_gdash`. Decisões
provisórias em [decisoes-provisorias.md](decisoes-provisorias.md).

## Régua (dias corridos desde o vencimento mais antigo em aberto, D+n)

| # | Coluna | A partir de | Coluna de ação | Cobrança diária |
|---|---|---|---|---|
| 1 | Em cobrança | D+1 | | sim |
| 2 | Aviso de protesto | D+40 | | sim |
| 3 | Protestado | D+45 | sim (protesto) | sim |
| 4 | Aviso de negativação/rescisão | D+55 | | sim |
| 5 | Negativado e excluído da usina | D+60 | sim (SCPC + exclusão da usina) | sim |
| 6 | Aviso de judicialização | D+150 | | sim |
| 7 | Cobrança judicial | D+180 | sim (ajuizamento) | não |
| 8 | Em acordo | — | sim (acordo com parcelas) | não |
| 9 | Prescrito | 5 anos (1.825 dias) | confirmação | não |

"Atrasado na régua": o caso está numa das colunas 1 a 7 anterior à sugerida pelos dias.

## Entrada e saída automáticas

- A sincronização (a cada 30 min, ou `POST /api/v1/inadimplencia/sincronizacao`) abre o caso de quem passou a ter
  cobrança vencida: na coluna da marca de negativação (SCPC → 5, protesto → 3, cobrança judicial → 7) ou, sem marca,
  na coluna de aviso mais avançada que os dias permitem (ex.: 70 dias → Aviso de negativação; 200 dias → Aviso de
  judicialização). Sem marca, nunca numa coluna de ação: a coluna mostra o que foi feito e o selo "atrasado na
  régua" aponta a ação que falta. Casos antigos que entraram sozinhos numa coluna de ação são corrigidos pela
  sincronização, com registro no histórico. Com o caso aberto — inclusive "Em acordo" — ela só atualiza o D; não cria outro nem
  move.
- Sem cobrança vencida, o caso fica **Regularizado**. Com protesto ou SCPC no associado, abre a pendência
  **retirar protesto/negativação** com prazo de 5 dias úteis (calendário de feriados de Configurações).

## Movimento e registros

- Voltar uma coluna exige justificativa e vai para o relatório de revisão do administrador.
- Avançar para uma coluna de ação exige a ação (data, protocolo, custo, observação), que atualiza as marcas do
  associado. **Negativado** aplica a marca Descadastrar com o motivo **inadimplência** e abre a pendência do rateio
  (referência `INADIMPLENCIA`); a lista de associados filtra pelo motivo (`descadastrar=INADIMPLENCIA|CANCELAMENTO`).
- **Em acordo** registra as parcelas (data e valor) com um lembrete por parcela. Parcela vencida sem o registro
  "pagou" dá o selo e o filtro **acordo em atraso**. As cobranças originais seguem vencidas até a baixa.
- **Prescrito** exige confirmação; com protesto ou SCPC, abre a pendência de retirada (a negativação não pode passar
  de 5 anos).
- Contato: canal, tipo, resultado e observação. Promessa de pagamento cria lembrete; data passada sem pagamento entra
  em **promessa vencida**. Os avisos são registrados, não enviados.
- **Contatar hoje**: só em dia útil, colunas 1 a 6, sem contato registrado no dia.

## Permissões e auditoria

`inadimplencia:consultar` (GET) e `inadimplencia:tratar` (POST): Financeiro e Administrador. O relatório
`auditoria:consultar-financeiro` inclui retrocessos, exclusões da usina, acordos, retiradas de protesto/negativação e
prescrições.

## API

`GET /api/v1/inadimplencia/quadro`, `GET /api/v1/inadimplencia/casos/{id}`, e os `POST` em
`/casos/{id}/movimento`, `/contatos`, `/acoes`, `/parcelas/{parcelaId}/pagamento` e `/responsavel`.

## Tela (frontend)

Financeiro → Inadimplência (`/financeiro/inadimplencia`, item do submenu só com `inadimplencia:consultar`). Por ora é
uma lista dos casos abertos na ordem da régua; o quadro em colunas, os filtros, os totais e a exportação vêm na etapa 4.
O modal do caso mostra os selos (atrasado na régua com a coluna sugerida, contatar hoje, promessa, acordo em atraso,
marcas do GDASH), as cobranças vencidas, as parcelas do acordo com o botão "Pagou", os lembretes e o histórico. Com
`inadimplencia:tratar`, ele também permite:

- registrar um contato:
  - o campo "Quando" (data e hora) vem preenchido com o momento atual;
  - não aceita data futura nem anterior à abertura do caso. O backend também valida, com folga de um minuto
    para o futuro;
  - o "Contatar hoje" e o histórico usam a data informada;
  - o sistema guarda também quando o registro foi feito (`registrado_em`, para a auditoria). O histórico mostra
    "registrado em …" quando o registro veio mais de um minuto depois da data informada;
  - uma promessa de pagamento pede a data prometida;
- registrar uma ação avulsa. Num caso regularizado, só as retiradas de protesto e de negativação;
- mover o caso:
  - voltar na régua pede uma justificativa de 10 a 500 caracteres;
  - avançar para uma coluna de ação pede a data da ação, e para Em acordo também as parcelas;
  - Prescrito pede confirmação;
- atribuir o responsável.
