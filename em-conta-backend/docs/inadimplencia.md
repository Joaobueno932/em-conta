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

## E-mail de aviso (etapa 5)

O botão "Enviar e-mail" do modal só aparece quando há SMTP real. Para isso, o backend precisa ter um
`JavaMailSender` configurado (`spring.mail.host`) **e** o ambiente precisa declarar
`EMCONTA_INADIMPLENCIA_EMAIL_HABILITADO=true`. Por padrão o envio fica desligado, também com o Mailpit local.
Desligado, `GET /api/v1/inadimplencia/email` responde `disponivel: false`, e a prévia e o envio respondem 409.

**Texto.** O texto vem de um modelo de Documentos do tipo "Aviso de inadimplência", na versão disponível. Esse tipo
não vira contrato: a tela de novo contrato não o oferece, e o backend recusa com `MODELO_NAO_E_CONTRATO`. A montagem
é esta:

- o primeiro título vira o assunto;
- os demais títulos e os parágrafos viram o corpo, em texto simples;
- a tabela de UCs vira uma linha por UC.

**Campos do grupo "Inadimplência".** O modelo pode usar `{{nome}}`, a tabela de UCs e estes campos:

- `{{total_vencido}}`;
- `{{vencimento_mais_antigo}}`;
- `{{dias_atraso}}`;
- `{{cobrancas_vencidas}}`.

**Aviso da régua do modelo.** Ao cadastrar um modelo "Aviso de inadimplência", informa-se qual aviso da régua ele é:
cobrança diária, aviso de protesto, aviso de negativação, aviso de rescisão ou aviso de judicialização. O aviso pode
ser trocado ao renomear o modelo. Um modelo sem aviso informado (criado antes do ajuste de 14/12/2026) não envia até
que alguém informe. No modal, os modelos do aviso que corresponde à coluna do caso vêm primeiro e já escolhidos:

- Em cobrança → cobrança diária;
- Aviso de protesto → aviso de protesto;
- Aviso de negativação/rescisão → aviso de negativação e aviso de rescisão;
- Aviso de judicialização → aviso de judicialização.

**Envio.** O destinatário é escolhido entre os e-mails dos contatos ativos do associado; outro endereço é recusado. A
prévia mostra o assunto e o corpo antes do envio. Um envio bem-sucedido registra um contato no caso: canal e-mail,
tipo igual ao aviso da régua do modelo, resultado "Aviso enviado" e detalhe "E-mail enviado: modelo (versão n)". O contato vale para o
"Contatar hoje". Se o servidor de e-mail falhar, a resposta é 502 e nada é registrado. Endereços e textos não vão
para o log.

**Pendência.** Configurar o SMTP real em homologação e em produção e, depois, ligar
`EMCONTA_INADIMPLENCIA_EMAIL_HABILITADO`. A pendência também está registrada em `docs/seguranca.md`. Até lá, os avisos
continuam registrados como contato (canal e-mail ou outro), sem envio pelo sistema.

## Avisos no sistema (sino)

Os avisos são conferidos a cada sincronização (a cada 30 minutos e no botão "Conferir agora"). Há quatro:

| Aviso | Quando |
|---|---|
| Promessa de pagamento vencida | O lembrete da promessa continua pendente depois da data prometida (sem "Pagou"). |
| Parcela do acordo vencida | O caso está "Em acordo" e a parcela passou do vencimento sem o registro "Pagou". |
| Caso atrasado na régua | O caso ficou atrasado na régua e a coluna sugerida pelos dias é de ação (Protestado, Negativado, Cobrança judicial); um aviso por coluna sugerida. |
| Retirada de protesto/negativação | A 1 dia útil do prazo e de novo quando o prazo vence, enquanto a pendência estiver aberta. Vale para o prazo de 5 dias úteis da regularização; a retirada aberta pela prescrição não tem prazo e não avisa. |

**Destinatário.** O aviso vai ao responsável do caso. Sem responsável, vai a todos os usuários ativos com
`inadimplencia:tratar`.

**Sem repetição.** Cada evento avisa uma vez. A tabela `inad_aviso` tem chave única por caso, tipo e evento (a
promessa, a parcela, a coluna sugerida ou a pendência), e a conferência do dia seguinte não repete.

**Preferências e abertura.** Cada pessoa pode desligar os quatro tipos nas preferências de notificação, na área
"Inadimplência". Clicar na notificação abre o caso no quadro (`/financeiro/inadimplencia?caso=ID`).

## Permissões e auditoria

`inadimplencia:consultar` (GET) e `inadimplencia:tratar` (POST): Financeiro e Administrador. O relatório
`auditoria:consultar-financeiro` inclui retrocessos, exclusões da usina, acordos, retiradas de protesto/negativação e
prescrições.

## API

`GET /api/v1/inadimplencia/quadro`, `GET /api/v1/inadimplencia/exportacao` (CSV),
`GET /api/v1/inadimplencia/casos/{id}`, e os `POST` em
`/casos/{id}/movimento`, `/contatos`, `/acoes`, `/parcelas/{parcelaId}/pagamento` e `/responsavel`.

## Tela (frontend)

Financeiro → Inadimplência (`/financeiro/inadimplencia`, item do submenu só com `inadimplencia:consultar`).

### Quadro

O quadro tem uma coluna por etapa da régua (1 a 9), cada uma com a quantidade e o valor dos casos. Dentro da coluna,
os cartões vêm do mais antigo para o mais novo (D+n decrescente) e mostram:

- o associado, o total vencido e D+n;
- o responsável, o último contato e o próximo lembrete;
- os selos: atrasado na régua (com a coluna sugerida), contatar hoje, promessa vencida, acordo em atraso e marcas.

No topo ficam os totais do filtro: casos abertos, total vencido, contatar hoje e atrasados na régua.

Com `inadimplencia:tratar`, o cartão pode ser arrastado para outra coluna. Ao soltar, abre o mesmo movimento do modal,
já com a coluna de destino: justificativa ao voltar, ação ou parcelas nas colunas de ação, confirmação no Prescrito.
O cartão só muda de coluna depois que o movimento é gravado. Se o movimento for cancelado, o cartão fica na coluna de
origem. Sem a permissão, o cartão não arrasta. O botão "Mover" do modal continua como alternativa pelo teclado.

A busca procura por associado ou UC. Os recortes rápidos são contatar hoje, promessa vencida, atrasado na régua e
acordo em atraso. O painel de filtros tem investidor, usina (a lista completa, da consulta de usinas), responsável (inclusive "sem responsável"), faixa de dias,
faixa de valor, origem (Em Conta ou GDASH) e os recortes. A busca e os filtros ficam na URL.

"Exportar" baixa o CSV (`GET /api/v1/inadimplencia/exportacao`, mesmos filtros, separador `;`). Textos que começam
com `=`, `+`, `-` ou `@` saem com apóstrofo, para não virarem fórmula. "Conferir agora" (`inadimplencia:tratar`) roda a
sincronização sem esperar os 30 minutos.

### Modal do caso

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
