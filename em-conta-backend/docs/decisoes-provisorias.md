# Decisões provisórias

Padrões adotados para seguir com a implementação, **para revisão do João**. Cada linha diz onde a regra está no
código; mudar a decisão é mudar ali (e no teste que a fixa). Datas no fuso de Campo Grande.

## 06/12/2026 — respostas às pendências do M5, M4 e M6

| Módulo | Decisão | Onde |
| --- | --- | --- |
| M5 | Razão social e CNPJ da empresa são obrigatórios. | `Empresas.alterar` |
| M5 | Auditoria unificada: `GET /auditoria` junta segurança, configurações e cadastro de associados, com filtro `tipo` (`SEGURANCA`, `CONFIGURACOES`, `CADASTRO`). Do cadastro sai só o resumo (ação, categoria, associado); os valores alterados ficam no histórico do associado. Do evento de segurança não sai o IP. A paginação navega até os 5.000 registros mais recentes do filtro. | `AuditoriaUnificada`, `FonteAuditoria` e as fontes de cada módulo |
| M5 | Limitação de rateio (RN-RAT-03/04): o parâmetro continua sem valor até a regra ser definida. | `ParametroSistema.INADIMPLENCIA_LIMITACAO_RATEIO_DIAS` |
| M5 | Prazo de descadastro: dias corridos, contados a partir do vencimento da fatura mais antiga em aberto. Nenhum módulo calcula o prazo ainda; a regra vale quando a cobrança (M12) existir. | `ParametroSistema.PRAZO_DESCADASTRO_DIAS` |
| M4 | Resposta média: média dos intervalos entre cada mensagem do cliente recebida depois da primeira atribuição e a próxima mensagem do atendente; mensagens seguidas do cliente contam cada uma; sem resposta até o encerramento, não entra. No período, junta os intervalos de todos os atendimentos (não é média de médias). | `IndicadoresAtendimento` |
| M4 | Respostas rápidas: qualquer atendente (`atendimento:responder`) cria respostas pessoais, que só ele vê e altera; as compartilhadas exigem `atendimento:gerenciar-respostas` (só ADMINISTRADOR). Substitui `respostas-rapidas:cadastrar`, `editar` e `alterar-situacao`. A pessoal de outra pessoa responde 404, inclusive para o administrador. | `RespostasRapidas`, V35 |
| M4 | "Ocupado": escolha manual de presença; não recebe distribuição automática, mas aceita transferência manual. Hoje não há distribuição automática: a situação aparece para a equipe e no Dashboard. | `Atendimentos.definirPresenca`, `ConsultaAtendimento.Presenca`, V35 |
| M4 | Filtro por instituição no Atendimento: não por enquanto. | — |
| M4 | Metas e comissões: ficam para o M13. | — |
| M4 | Tempos em tempo corrido, sem horário comercial. | `IndicadoresAtendimento` |
| M6 | Eventos que notificam: transferência de atendimento, menção em nota, pendência atribuída, contrato assinado ou recusado, importação de fatura com erro. Cobrança vencida entra no M12. Ligados hoje: transferência e menção; os demais entram com os módulos que os publicam. | `TipoNotificacao`, `AvisosDe*` |
| M6 | Preferências por tipo; menção e atribuição são obrigatórias (não desligam). Sem escolha, o tipo está ligado. Desligar não apaga as que já existem. | `Notificacoes`, V35 |
| M11 | Segunda via: a importação em conflito vira a nova versão da fatura da UC e competência; a anterior fica preservada (não vigente) e a nova nasce com a conferência pendente. | `ImportacoesFatura.registrarSegundaVia`, V36 |
| M11 | Conferência separada do processamento: a fatura pendente (segunda via ou manual sem energia compensada) é conferida à parte, com a permissão nova `faturas-concessionaria:conferir` (só ADMINISTRADOR). Não exige outra pessoa. | `FaturasRegistradas.conferir` |
| M11 | Inserção manual só numa UC cadastrada e sem documento anexado; sem energia compensada fica pendente; não cria segunda via (já havendo vigente, 409). | `FaturasRegistradas.inserirManual` |
| M11 | Reprocessar refaz a leitura do original guardado só nas importações em aberto; fatura registrada não é reprocessada. | `ImportacoesFatura.reprocessar` |
| M11 | Lote: até 20 PDFs por envio, tratados um a um no próprio pedido; a UC é localizada pelo campo "Número da UC" e só uma UC com o número vale; sem isso, o arquivo fica "UC não localizada" até ser ligado a uma UC. Só PDF (XML sem formato confirmado). | `LotesFatura` |
| M11 | Cobrança (M12) ainda não existe: na tela, "Gerar cobrança" fica desabilitado e a coluna mostra "Apta a gerar" para a fatura vigente conferida. | `faturas-api.ts` |
| M7 | Regras automáticas: documento obrigatório faltando (PF: identificação com foto e comprovante de endereço; PJ: contrato social e cartão CNPJ), sem meio de contato (nenhum contato ativo, já que todo contato exige telefone ou e-mail) e documento duplicado (o mesmo arquivo em outro associado). Conferidas a cada mudança no cadastro; fecham sozinhas quando deixam de valer. | `PendenciasCadastro` |
| M7 | A automática não se resolve à mão, salvo a de documento duplicado (revisada com motivo, não reabre para o mesmo par). | `PendenciasCadastro.resolver` |
| M7 | Correção de CPF/CNPJ só dentro de pendência aberta de duplicidade ou de cadastro, com `pendencias:tratar` (permissões novas `pendencias:consultar` e `pendencias:tratar`, só ADMINISTRADOR); histórico com o documento mascarado e o motivo. | `PendenciasCadastro.corrigirDocumento` |
| M7 | Responsável atribuído é avisado no sino (aviso obrigatório). Abrir, atribuir e resolver não entram no histórico do associado; a correção do documento entra. | `AvisosDeAssociados` |
| M9 | Assinatura eletrônica pela interface `AssinaturaEletronica`, com o adaptador falso até o provedor ser contratado; o retorno pode ser simulado pela API (homologação). | `AssinaturaFalsa`, `Contratos.simularRetorno` |
| M9 | Ordem sequencial: o associado (e-mail do primeiro contato com e-mail) e depois a Em Conta (quem gerou o contrato). Sem e-mail no associado, não gera. | `Contratos` |
| M9 | Lembrete ao signatário da vez a cada `LEMBRETE_ASSINATURA_HORAS` horas sem assinar, conferido a cada 15 min. | `Contratos.enviarLembretes` |
| M9 | Motivos de cancelamento: os das pranchas e "Outro" com texto obrigatório (5 a 500 caracteres). | `Contratos.MOTIVOS_CANCELAMENTO` |
| M9 | O documento sai da versão disponível do modelo com os dados do cadastro; condições comerciais ficam "—" até a proposta (DP-02) e o consumo da UC, até a fatura ser a fonte. Falha do sistema de assinatura deixa o contrato em rascunho, reenviável. | `Contratos`, `GeracaoDocumentos` |
| M10 | Etapas, motivos de perda e critérios de "não se encaixa" ficam em tabela, com os valores das pranchas; mudanças entram por migração. | `funil_etapa`, `funil_motivo_perda`, `funil_criterio`, V39 |
| M10 | Movimentação só para a frente; Em negociação exige responsável; resultado final não volta. | `Funil` |
| M10 | Pendente assinatura = um contrato gerado em Contratos (para associado já cadastrado) ligado à oportunidade; um contrato por oportunidade. A oportunidade não cria cadastro em Associados. | `Funil.ligarContrato`, `CatalogoContratos` |
| M10 | Conversão em associado no evento `ContratoAssinado` do contrato ligado; recusa (`ContratoRecusado`) volta para Em negociação com pendência. | `Funil.contratoAssinado`, `contratoRecusado` |
| M10 | Duplicidade na criação: telefone de contato de associado, CPF de associado ou telefone de oportunidade aberta; recusa sem criar nada. | `Funil.criar` |
| M10 | "Não se encaixa" exige critério e evidência em texto (5 a 500 caracteres); o anexo da prancha não é guardado. Visão geral por coorte (criadas no período). Permissões novas `funil:consultar` e `funil:editar`, só ADMINISTRADOR. Proposta fora até a DP-02. | `Funil`, `FunilController` |

## 07/12/2026 — M12 (Cobranças + Devex/Solução 360)

| Módulo | Decisão | Onde |
| ------ | ------- | ---- |
| M12 | DP-11: valor = kWh compensado × tarifa × (1 − desconto), só no modelo Associação. Locação, Autoconsumo e Varejo ficam bloqueados ("regra de cálculo não definida para o modelo comercial"). Arredondamento meia para cima, 2 casas. | `EmissaoCobrancas.conferir` |
| M12 | Tarifa = preço unitário com tributos do item "Consumo em kWh" (TUSD + TE numa linha, como no exemplo DANF3E B1), extraída e gravada na fatura (`tarifa_kwh`, até 6 casas). Quando TUSD e TE vêm em duas linhas ("Consumo em kWh TUSD" e "Consumo em kWh TE"), a tarifa é a soma dos dois preços e as quantidades têm de ser iguais (validado só com amostra sintética, ainda sem PDF real nesse formato). Outras repetições ou outro formato viram pendência na conferência. Sem tarifa na fatura (inclusive as já importadas), a geração pede a tarifa, pré-preenchida com a última usada na UC. A tarifa usada e a origem (FATURA/INFORMADA) ficam gravadas na cobrança. Sem parâmetro global. | `LayoutEnergisaMs.precoDoItem`, V40 |
| M12 | Modelo comercial no associado (Associação, Locação, Autoconsumo, Varejo), editado à parte (`PUT /associados/{id}/modelo-comercial`, `associados:editar`) e registrado no histórico. Os existentes ficam sem modelo e a emissão fica bloqueada até alguém informar. | `ModeloComercialAssociado`, V40 |
| M12 | Parâmetros novos sem valor: `COBRANCA_DESCONTO_PERCENTUAL` (0–100, percentual inteiro) e `COBRANCA_DIA_VENCIMENTO` (1–28, dia do mês seguinte à competência). Sem desconto, nenhuma cobrança é calculada; sem dia, a geração pede o vencimento. | `ParametroSistema` |
| M12 | DP-12: pagador exige CEP, logradouro, número, bairro, cidade e UF. Sem isso a emissão é recusada e abre pendência automática `DADOS_PAGADOR` no associado, que fecha sozinha quando o endereço é completado. | `EmissaoCobrancas.emitir`, `PendenciasCadastro` |
| M12 | Uma cobrança ativa por associado, UC e competência (a cancelada libera). Código `COB-AAMM-NNNN`. Só é disponibilizada ao associado depois do registro do boleto (linha digitável); Pix aparece quando o boleto é híbrido (`codigoPix`). | `cobranca`, V41 |
| M12 | Situações da Solução 360: título `BaixadoPorAcordo` → RENEGOCIADA (não conta como recebida); `BaixadoPorPrescricao` → CANCELADA com "baixa por prescrição, sem recebimento"; `Bloqueado`/`BloqueadoPorAcordo` mantêm a situação, marcam "bloqueado na S360" e abrem pendência `REVISAO_COBRANCA` (categoria nova FINANCEIRO, resolvida por uma pessoa); boleto/título baixado → PAGA; parcial → PARCIAL; cancelado → CANCELADA; registro recusado → FALHA; em aberto e registrado → AGUARDANDO ou VENCIDA depois do vencimento. | `ConciliacaoCobrancas` |
| M12 | Juros, multa, desconto e acréscimo pagos vêm dos campos `valorJurosPago`, `valorMultaPago`, `valorDescontoPago` e `valorAcrescimoPago` do boleto; nunca da diferença entre pago e emitido. Juros e multa configurados no convênio, não no título. | `ConciliacaoCobrancas.aplicar` |
| M12 | Sem título duplicado: o `historico` do título leva o código da cobrança; sem resposta na criação, a cobrança fica PROCESSANDO com "emissão incerta"; antes de qualquer nova tentativa, os títulos da pessoa são consultados e o que tiver o código é adotado. Antes de pedir boleto de novo, confere se o título já tem boleto. | `EmissaoCobrancas.enviar` |
| M12 | Pagador: procura antes de criar (PJ por CNPJ em `pessoas-juridicas/consultar`, PF por CPF na API de Pessoas); o id da pessoa fica em `pessoa_s360`. | `EmissaoCobrancas.garantirPagador` |
| M12 | Cancelar e mudar vencimento consultam o boleto antes; com pagamento total ou parcial, recusa (409 `COBRANCA_COM_PAGAMENTO`) e atualiza a cobrança. Novo vencimento só em AGUARDANDO/VENCIDA. | `EmissaoCobrancas.cancelar`, `alterarVencimento` |
| M12 | Retorno principal pela consulta periódica (a cada 10 min, configurável); o webhook da Devex guarda o corpo bruto (idempotente pelo SHA-256), processa depois e só concilia títulos/boletos conhecidos consultando a Solução 360; assinatura plugável e desligada até a Devex definir. | `ConsultaPeriodicaCobrancas`, `WebhookDevex` |
| M12 | Segunda via da fatura de origem: cobrança sem pagamento fica marcada "fatura substituída" (cancelar e emitir de novo é manual); com pagamento, é mantida e abre pendência de revisão. | `EmissaoCobrancas.faturaSubstituida` |
| M12 | Vencida avisa quem gerou a cobrança (notificação nova `COBRANCA_VENCIDA`, desligável). | `AvisosDeFaturamento` |
| M12 | Lote: até 200 UCs por pedido (RN-FAT-15 não dá número), emitidas uma a uma no próprio pedido; o reprocessamento é a nova tentativa de cada cobrança com falha (mesmo identificador). | `EmissaoCobrancas.gerarLote` |
| M12 | Links só Pix (renegociação e avulso); cartão fora do escopo (existe na S360, não exposto). Renegociação guarda os códigos das cobranças de origem e não as altera; juros e multa começam em zero e o ajuste justificado vai na descrição do link. Exige pessoa já vinculada (primeira cobrança). | `LinksPagamento` |
| M12 | Permissões novas `cobrancas:consultar`, `cobrancas:emitir`, `cobrancas:cancelar`, `cobrancas:disponibilizar`, só ADMINISTRADOR. Disponibilizar registra canais no histórico; o envio da mensagem ainda não é feito. | `Permissao`, `EmissaoCobrancas.disponibilizar` |

## 07/12/2026 — M14 (API do cliente)

Decisões do responsável em 07/12/2026: chamados como canal APP do atendimento; convite pelo administrador e
autocadastro; Bucket4j em memória enquanto houver uma instância; conta de pessoa com N contas por associado; termos
com aceite obrigatório; chave do JWT só do ambiente, com rotação; cobranças sem PROCESSANDO, FALHA ou emissão
incerta. As demais, provisórias:

| Módulo | Decisão | Onde |
| ------ | ------- | ---- |
| M14 | Limite de requisições em memória (Bucket4j), por conta (120/min) e por IP (300/min). Com mais de uma réplica, passa para armazenamento compartilhado (Redis ou MySQL) por outra implementação da interface. | `LimiteRequisicoes`, `LimiteRequisicoesMemoria` |
| M14 | Senha do cliente: 10 a 128 caracteres (a interna exige 15). Login, código e autocadastro: 5 tentativas por pessoa/documento e 20 por IP a cada 15 minutos, bloqueio de 15 minutos. | `ContasCliente`, `LimitadorCliente` |
| M14 | Token de acesso de 10 minutos; refresh de 30 dias, rotativo, com revogação da família na reutilização. Código de 6 dígitos por e-mail, 10 minutos, 3 tentativas. Convite de 7 dias. | `PortalProperties` |
| M14 | Código só por e-mail: o WhatsApp exige modelo de autenticação aprovado pela Meta, que não existe (a WABA de teste está bloqueada). No autocadastro, associado só com telefone não recebe código (só convite). | `EnvioCodigoCliente`, `AutocadastroCliente` |
| M14 | Autocadastro de associado PJ dá o papel REPRESENTANTE; de PF, TITULAR com o CPF do associado. Representante convida só MEMBRO e revoga só membros; titular e representantes, só a equipe. | `AutocadastroCliente`, `ConvitesCliente` |
| M14 | Destino mascarado fictício e estável para documento/login inexistente (derivado da chave do JWT), para a resposta não revelar quem é cliente. | `ContasCliente.destinoFicticio` |
| M14 | Termos: sem versão publicada, nenhuma conta é criada e as rotas de dados respondem `TERMOS_PENDENTES`. O texto é publicado pelo administrador (permissão nova `portal:publicar-termos`). | `TermosCliente` |
| M14 | Um chamado em andamento por associado (a conversa APP tem um ciclo aberto); chamados visíveis a todas as pessoas do associado. Resposta da equipe no APP fica ENTREGUE na hora. | `ChamadosApp` |
| M14 | Contratos visíveis: todos menos RASCUNHO, com os eventos ENVIADO, ASSINADO, RECUSADO, CONCLUIDO e CANCELADO. Documentos do cadastro: só os marcados pela equipe como visíveis (padrão: nenhum). | `ContratosCliente`, `ClienteAssociados` |
| M14 | Cobrança paga, renegociada ou cancelada continua na lista, sem linha digitável, Pix e PDF. Faturas: só a versão vigente e conferida. | `FaturamentoCliente` |
| M14 | Pedido de alteração cadastral: nome, nome fantasia, e-mail, telefone e endereço; vira pendência CADASTRO de regra nova `ALTERACAO_CLIENTE`, resolvida com motivo. | `AlteracoesCadastrais` |
| M14 | Trilha da conta registra login, downloads, chamados, pedidos e convites; listagens não são registradas (volume sem valor de auditoria). | `AuditoriaCliente` |
| M14 | Push: só a interface, sem envio nem tabela de dispositivos (desenho em api-cliente.md) até a plataforma do app ser definida. | `NotificacaoPushCliente` |
| M14 | Permissões novas `portal:gerenciar-acessos` e `portal:publicar-termos`, só ADMINISTRADOR. A visibilidade de documento ao cliente usa `associados:enviar-documentos`. | `Permissao`, `SecurityConfiguration` |

## 08/12/2026 — M14, Parte 1 (documentação OpenAPI)

| Módulo | Decisão | Onde |
| ------ | ------- | ---- |
| M14 | As regras de negócio das operações antigas ficam em `openapi/descricoes.yml` (por `operationId`) em vez de espalhadas nos 30 controllers; a anotação continua valendo quando tem `description`. | `OpenApiDocumentacao` |
| M14 | Erros documentados por convenção: 400 em toda operação com entrada, 401/403 nas autenticadas, 404 nas com id no caminho, além dos códigos específicos já declarados. 422 só onde a operação declara. | `OpenApiDocumentacao` |
| M14 | O contrato interno continua em `contract/openapi.json` (o do frontend); os grupos do cliente e dos webhooks ganham arquivos próprios. Os webhooks saem do `@Hidden` e entram no grupo `integracoes`. | `OpenApiContractTests` |
| M14 | Páginas Redoc em `docs/api/`: o `redoc.standalone.js` (Redoc 3.3.0, MIT, com a licença ao lado) versionado uma vez só, sem CDN, e três páginas HTML pequenas que carregam o `<grupo>.json` ao lado. O `npm run verify` do frontend falha se o JSON ou a página estiver desatualizado. As páginas precisam de um servidor HTTP estático: o módulo JavaScript e o `fetch` do JSON não funcionam abrindo o arquivo direto do disco. Atualizar o Redoc é trocar esse arquivo à mão. | `scripts/api-docs.mjs` |
| M14 | A permissão documentada vem das regras que o filtro aplica: `RegrasAutorizacao` grava cada regra no momento em que a `SecurityConfiguration` a registra, e o texto entre parênteses saiu dos resumos. Um teste faz a requisição de cada operação interna com e sem a permissão documentada. | `RegrasAutorizacao`, `PermissoesDocumentadasIntegrationTests` |
| M14 | 409 e 422 documentados um a um nas rotas do cliente (anotações e as regras de estado `TERMOS_PENDENTES`, `ASSOCIADO_NAO_SELECIONADO` e 429) e nas de cobrança e links (`openapi/erros.yml`). Os webhooks não devolvem 409 nem 422. Nas rotas internas antigas, vale a convenção. | `OpenApiDocumentacao` |


## 09/12/2026 — M13 (metas e comissões)

O documento não traz regra de meta nem de comissão. As decisões abaixo são do responsável (09/12/2026); o que ficou sem valor está como parâmetro vazio, que bloqueia o cálculo.

| Módulo | Decisão | Onde |
| ------ | ------- | ---- |
| M13 | Vendedor da comissão: o do cadastro do associado, gravado quando a comissão nasce (prevista). Mudar o cadastro depois não move comissões existentes. Associado sem vendedor não gera comissão e abre a pendência `SEM_VENDEDOR`, fechada sozinha quando a comissão nasce. | `Comissoes`, `PendenciasAssociados` |
| M13 | Base: o principal pago (sem juros, multa e acréscimos) da primeira cobrança **paga** do associado com principal > 0. Canceladas, renegociadas e com falha não contam. Competência: o mês da baixa (ou o primeiro mês aberto depois, se aquele fechou). | `Comissoes` |
| M13 | Percentual: parâmetro único `COMISSAO_PERCENTUAL`, **vazio** até o responsável preencher. Vazio deixa a comissão prevista, com o motivo. O percentual usado fica gravado; alterar o parâmetro não recalcula. Arredondamento: duas casas, metade para cima. | `ParametroSistema`, `Comissoes` |
| M13 | Uma comissão por associado, garantida por chave única no banco (`N:<associado>` fora das descartadas) e pela trava da linha do associado na sincronização; evento repetido, reprocessamento e rotina periódica (15 min) são idempotentes. A estornada continua sendo a comissão do associado. | `V43`, `Comissoes` |
| M13 | Prevista cuja cobrança foi cancelada, renegociada ou falhou antes do pagamento: vira `DESCARTADA` (oculta nas listas, com histórico, sem estorno) e outra cobrança emitida pode originar a prevista. | `Comissoes` |
| M13 | Estorno automático só quando o pagamento-base é desfeito; os demais são manuais, com motivo (5 a 300 caracteres). Apurada → `ESTORNADA`. Aprovada ou paga → o mês fechado não muda: nasce um `AJUSTE` negativo no primeiro mês aberto, ligado à original (um por comissão). | `Comissoes` |
| M13 | Aprovação por mês: aprova as apuradas, menos as do próprio aprovador (precisam de outro administrador). Sem apurada pendente, o mês fecha: comissões e a apuração das metas ficam congeladas (`fechamento_comercial`), e qualquer mudança posterior vira ajuste no mês seguinte. Mês futuro não é aprovado. | `Comissoes`, `MetasComerciais` |
| M13 | Pagamento da comissão: só registro de data e referência, sem integração com folha. | `Comissoes` |
| M13 | "Associado ativado" (provisório até o R2): primeira cobrança emitida com valor > 0. | `IndicadoresComerciais` |
| M13 | Metas da equipe e por pessoa, de qualquer indicador do catálogo (quantidade, reais ou percentual, este até 100). "Por pessoa" é o vendedor atual do associado, o responsável da oportunidade ou do atendimento. "Meta do mês" do Dashboard usa a meta da equipe em "Recebido na 1ª cobrança". | `IndicadoresComerciais`, `MetasComerciais` |
| M13 | Permissões novas `metas:consultar`, `metas:editar`, `comissoes:consultar`, `comissoes:aprovar` (aprovar, estornar, sincronizar) e `comissoes:pagar`, só ADMINISTRADOR. | `Permissao`, `SecurityConfiguration` |


## 10/12/2026 — Importação do GDASH

Regras de ciclo de vida, mapeamento de status, comissão, investidor, indicadores e cobranças em aberto decididas pelo responsável em 10/12/2026 (ver `docs/importacao-gdash.md`). Abaixo, o que é interpretação ou detalhe de implementação ainda não confirmado.

| Módulo | Decisão | Onde |
| ------ | ------- | ---- |
| Associados | "Ativo quando recebe a primeira cobrança" = na **emissão** da primeira cobrança do Em Conta (não no pagamento). A mesma regra vale para o indicador "Associado ativado", que agora também conta o histórico do GDASH (data de criação da cobrança no GDASH, senão o vencimento). | `CicloAssociados`, `EmissaoCobrancas`, `IndicadoresComerciais` |
| Associados | Carga inicial (V44): associados que já têm cobrança do Em Conta com valor > 0 (fora processando, falha e cancelada) ficam Ativos; os demais, Aguardando ativação. `situacao_desde` = última atualização do cadastro. | `V44` |
| Associados | Benemérito: só sem usina vinculada e sem cobrança do Em Conta em aberto. Com o vínculo e a emissão bloqueados, não há rateio nem cobrança e, portanto, nenhuma comissão. | `DadosComerciaisAssociado`, `CicloAssociados` |
| Associados | Locação: ao definir o modelo, as usinas do associado não podem ter outro cliente; ao vincular, a usina locada não aceita outro associado e o associado de locação não entra em usina de outro. Na planilha, usina com locação e mais de um cliente não ganha vínculo (aviso). | `ModeloComercialAssociado`, `CicloAssociados` |
| Associados | Desconto percentual com duas casas, de 0 a 99,99. Vazio usa o parâmetro global `COBRANCA_DESCONTO_PERCENTUAL`. O desconto da cobrança passou a ser decimal. | `DadosComerciaisAssociado`, `EmissaoCobrancas` |
| Importação | Documento repetido na planilha: **todas** as linhas com esse documento vão para o relatório (nenhuma é escolhida). UC repetida: o cliente entra sem a UC. | `ImportadorGdash` |
| Importação | Inativos não ganham vínculo com usina (o vínculo seria vigente). | `ImportadorGdash` |
| Importação | Falha do cadastro ao criar a UC ou definir o modelo recusa a linha inteira (o cliente não entra), porque a transação da linha fica marcada para desfazer. | `ImportacaoGdashCadastro` |
| Importação | Na simulação, vendedores que não existem não são criados; a linha segue sem vendedor e o resumo conta quantos seriam criados. | `ImportadorGdash` |
| Importação | Reimportação acrescenta contatos e tags que faltam, nunca remove; mantém responsáveis, compartilhados e campos personalizados; troca o vendedor pelo da planilha. | `ImportacaoGdashCadastro` |
| Faturamento | Cobranças em aberto do GDASH: baixa manual pela tela (permissão nova `cobrancas-gdash:baixar`; pela matriz de 10/12/2026, Financeiro e Administrador), com data, valor e observação; a reimportação não desfaz a baixa manual. | `CobrancasGdash` |

## 10/12/2026 — Matriz de perfis

Matriz aprovada pelo responsável em 10/12/2026 (ver `docs/seguranca.md`): quatro perfis (Administrador, Financeiro, Vendas, Gestão de créditos), sem o perfil de cobrança; o Financeiro recebeu o que seria dele, sem as comissões. Abaixo, o que é interpretação ou detalhe de implementação.

| Módulo | Decisão | Onde |
| ------ | ------- | ---- |
| Acesso | O Financeiro herda de cobrança e de financeiro tudo o que não é comissão: inclui `pendencias:consultar` (era só do perfil de cobrança), `contratos:consultar`, `metas:consultar`, `instituicoes:consultar`, `usinas:consultar` e `faturas-concessionaria:consultar`. | `Perfil.FINANCEIRO` |
| Acesso | O resultado comercial do Dashboard exige `comissoes:consultar` (mostra comissões e rankings), então fica só com o Administrador. | `MetasComissoesController.resultado` |
| Acesso | A tela "Perfis e permissões" deixou de mostrar os perfis propostos de demonstração: só os quatro perfis reais, com a descrição do dia a dia de cada um. | `PerfisPermissoesPage.vue` |
| Auditoria | Relatório de revisão (`auditoria:consultar-financeiro`) lê as trilhas que já existem: eventos `CANCELADA` e `VENCIMENTO_ALTERADO` da cobrança e `BAIXA_MANUAL` da cobrança do GDASH, só os feitos por pessoa. Período em datas de Campo Grande, inclusive. O valor é o da cobrança (cancelamento e vencimento) ou o da baixa. | `RevisaoFinanceira` |
| Auditoria | A mudança de vencimento não pede motivo; o relatório mostra a data anterior e a nova no lugar do motivo. | `EmissaoCobrancas.alterarVencimento` |
| Auditoria | A tela do relatório fica em Configurações, ao lado de Auditoria; o período padrão vai do dia 1º do mês até hoje. | `RevisaoFinanceiraPage.vue` |

## 11/12/2026 — Vínculo UC → usina por modelo comercial

Regra definida pelo João: na **locação** a UC pode ter várias usinas vigentes, cada uma exclusiva do associado; nos
demais modelos (ou sem modelo), uma usina por vez. Decisões de implementação:

| Tema | Decisão | Onde |
|---|---|---|
| Banco | O índice único por UC (`vinculo_uc_vigente_uk`) virou índice comum; o banco garante só um vínculo vigente por UC **e usina** (`vinculo_uc_usina_vigente_uk`). A cardinalidade por modelo é checada no cadastro, com a linha da UC travada. | `V45`, `VinculosUsina.criar` |
| Vigências | Na locação, a sobreposição de datas é comparada por usina; nos demais modelos, por UC (como antes). | `VinculosUsina.criar` |
| Troca de modelo | Sair da locação com alguma UC em mais de uma usina vigente é recusado (`UC_COM_VARIAS_USINAS`): encerrar antes os vínculos a mais. | `ModeloComercialAssociado.exigirUmaUsinaPorUc` |
| Importador | "Número do Cliente" válido é só dígitos com `. - /` e espaço; números com letras (ex.: `12A34`) também vão para o relatório, sem adivinhar. | `Normalizacao.formatoUc` |
| Importador | A célula "Usina" é separada por `,` `;` `/` `+` e " e " (as mesmas regras do CSV de conferência das 49 usinas). | `Normalizacao.usinas` |

## 11/12/2026 — Feriados e dias úteis (etapa 1 do quadro de inadimplência)

| Tema | Decisão | Onde |
|---|---|---|
| Acesso | A tabela de feriados usa as permissões que já existem em Configurações: `configuracoes:consultar` para ver e `configuracoes:editar` para incluir, alterar e excluir (hoje só o Administrador). Nenhuma permissão nova. | `SecurityConfiguration` |
| Carga de 2027 | Só os feriados confirmados: nacionais de lei, Criação do Estado de MS (11/10) e aniversário de Campo Grande (26/08). Carnaval e Corpus Christi dependem de decreto (ponto facultativo) e ficam para o administrador incluir pela tela. | `V46__feriados.sql` |
| Abrangência | As três abrangências (nacional, MS, Campo Grande) contam igualmente como dia não útil: o calendário é o da empresa, em Campo Grande. | `CalendarioDiasUteis` |
| Data ausente | Data sem feriado cadastrado conta como dia útil (inclusive anos ainda não carregados). | `CalendarioDiasUteis` |
| Justificativa | Incluir, alterar e excluir feriado pedem justificativa de 10 a 500 caracteres, como os parâmetros. | `Feriados` |

## 11/12/2026 — Caso e régua de inadimplência (etapa 2 do quadro)

| Tema | Decisão | Onde |
|---|---|---|
| Cobrança vencida | Em Conta: AGUARDANDO, VENCIDA ou PARCIAL (o que falta pagar) com vencimento antes de hoje. GDASH: VENCIDA ou AGUARDANDO_PAGAMENTO com vencimento antes de hoje. Hoje é a data de Campo Grande. | `Inadimplencia.VENCIDAS` |
| Entrada sem marca | **Regra do João (11/12/2026):** sem marca do GDASH, o caso nunca entra numa coluna de ação (Protestado, Negativado, Cobrança judicial, Em acordo, Prescrito): vai para a coluna de aviso mais avançada que os dias permitem, e o selo "atrasado na régua" aponta a ação que falta. A coluna mostra o que foi feito; o selo, o que falta fazer. Os casos já criados pela regra anterior (entrada sozinha, sem movimento nem ação registrada) são corrigidos pela sincronização, com o movimento no histórico do caso (autor: o sistema). | `Regua.avisoPelosDias`, `Inadimplencia.corrigirEntradasSemMarca` |
| Várias marcas | Vale a coluna da marca mais avançada (cobrança judicial > SCPC > protesto). | `Regua.entrada` |
| Sincronização | Roda a cada 30 min (`emconta.inadimplencia.sincronizacao-intervalo`) e por um botão (`inadimplencia:tratar`); não depende de aviso da conciliação, da baixa manual ou da reimportação. | `SincronizacaoInadimplencia` |
| Voltar para coluna de ação | Aprovada em 11/12/2026. Voltar (inclusive sair de "Em acordo") pede só a justificativa (10 a 500 caracteres), não uma nova ação. Os lembretes das parcelas pendentes param ao sair de "Em acordo". | `Inadimplencia.mover` |
| Retirada | A pendência "retirar protesto/negativação" leva o prazo (5 dias úteis) na descrição; fecha sozinha quando a retirada registrada no caso deixa o associado sem protesto e sem SCPC, ou é resolvida por uma pessoa. As retiradas podem ser registradas no caso já regularizado. | `Inadimplencia.registrarAcao` |
| Motivo do Descadastrar | Aprovada em 11/12/2026. Quem já estava marcado fica com o motivo "Pedido de cancelamento". Se o associado já está marcado (ou inativo), mover para Negativado não troca o motivo. | `V47`, `DadosComerciaisAssociado` |
| Responsável | Qualquer usuário ativo pode ser atribuído ao caso. | `Inadimplencia.atribuir` |
| Fica para as próximas etapas | Anexos de contato e ação, contatos do associado no modal, histórico do caso na linha do tempo do associado, exportação CSV, envio de e-mail e indicadores. (Exportação CSV feita na etapa 4 e e-mail na etapa 5.) | — |

## 14/12/2026 — E-mail de aviso de inadimplência (etapa 5 do quadro)

| Tema | Decisão | Onde |
|---|---|---|
| "SMTP real" | **Aprovada em 14/12/2026.** Decidido por um sinalizador explícito do ambiente (`EMCONTA_INADIMPLENCIA_EMAIL_HABILITADO=true`) somado a um `JavaMailSender` configurado, e não adivinhado pelo nome do host. Desligado por padrão, inclusive com o Mailpit local. | `EmailInadimplencia.disponivel` |
| Modelos | Novo tipo de modelo em Documentos: "Aviso de inadimplência". Usa a versão disponível; o primeiro título vira o assunto; o corpo sai em texto simples. Não vira contrato. Nenhum texto oficial vem pronto: a Em Conta cadastra os modelos. | `V49`, `TextoDocumento`, `Contratos.preparar` |
| Campos | Grupo "Inadimplência" no catálogo: total vencido, vencimento mais antigo, dias em atraso (D+n) e quantidade de cobranças vencidas, além do nome e da tabela de UCs (número da UC). | `CampoDocumento`, `EmailInadimplencia.valores` |
| Destinatário | **Aprovada em 14/12/2026.** Só os e-mails dos contatos ativos do associado, um por envio, escolhido na tela. | `EmailInadimplencia.enviar` |
| Registro | **Regra do João (14/12/2026):** o envio registra um contato com resultado "Aviso enviado" e o tipo igual ao aviso da régua informado no modelo (cobrança diária, protesto, negativação, rescisão ou judicialização). Se o envio falhar, nada é registrado (502). | `EmailInadimplencia.enviar`, `V50` |

## 14/12/2026 — Avisos no sistema da inadimplência (ajuste da etapa 5)

| Tema | Decisão | Onde |
|---|---|---|
| Modelo sem aviso da régua | Os modelos "Aviso de inadimplência" criados antes do ajuste ficam sem aviso e não enviam até alguém informar o aviso (ao renomear). | `ModelosDocumento.renomear`, `EmailInadimplencia.enviar` |
| Sugestão de modelo | Coluna → aviso: Em cobrança → cobrança diária; Aviso de protesto → protesto; Aviso de negativação/rescisão → negativação e rescisão; Aviso de judicialização → judicialização. Nas colunas de ação não há sugestão. | `AVISOS_DA_COLUNA` (frontend) |
| Atrasado na régua | **Aprovada em 14/12/2026.** Avisa só quando a coluna sugerida é de ação (o caso passou do prazo daquela coluna), uma vez por coluna sugerida. | `AvisosInadimplencia` |
| Prazo da retirada | **Regra do João (14/12/2026):** a retirada aberta pela regularização e a aberta pela prescrição têm prazo de 5 dias úteis e geram os mesmos avisos. "A 1 dia útil" é quando falta 1 dia útil ou menos até o prazo. | `AvisosInadimplencia`, `Inadimplencia.mover`, `V50` |

## 14/12/2026 — Indicadores da inadimplência (etapa 6)

| Tema | Decisão | Onde |
|---|---|---|
| Recebido | Pagamento de cobrança vencida de associado com caso aberto no dia do pagamento. Em Conta: valor pago na data de compensação (senão, de baixa). GDASH: baixa manual, senão valor pago, senão total, na data de pagamento. Pagamento parcial conta pelo que foi pago. | `IndicadoresInadimplencia.recebido` |
| Promessa cumprida | "Pagou" registrado ou caso regularizado entre a promessa e o fim do dia prometido. Pendente: a data ainda não passou. | `IndicadoresInadimplencia.promessas` |
| Tempo até regularizar | Média de (encerramento − abertura do caso), em dias corridos. | `IndicadoresInadimplencia.regularizados` |
| Filtros | Carteira e responsável: todos os filtros do quadro. Período: busca, investidor, usina e responsável; a origem vale para o recebido. Foto: só investidor e origem. Cada indicador diz quais filtros aplicou. | `Meta.filtros` |
| Foto diária | Job de hora em hora tira a foto do dia se faltar (um dia parado logo cedo não se perde). A foto zerada também é gravada (dia sem caso). | `FotoCarteira` |
| Cobertura do "Contatar hoje" | Os casos previstos são os das colunas 1 a 6 no momento da foto, em dia útil (mesmo os já contatados naquele momento). | `FotoCarteira`, `IndicadoresInadimplencia.contatos` |
| Passado | Não reconstruído: o valor vencido não tem histórico seguro (a reimportação do GDASH sobrescreve). O recebido é calculado para qualquer período. | `docs/inadimplencia.md` |

| Quem recebe sem responsável | Todos os usuários ativos com `inadimplencia:tratar`. | `AvisosDeInadimplencia` |
| Frequência | A conferência roda com a sincronização (30 min e o botão "Conferir agora"); cada evento avisa uma vez (`inad_aviso`). | `SincronizacaoInadimplencia` |

## 15/12/2026 — Configuração do simulador e tarifa da cobrança (frente 4)

| Tema | Decisão | Onde |
|---|---|---|
| Tarifa da cobrança | **Decisão do João (15/12/2026):** a cobrança usa a tarifa sem tributos da configuração do simulador, pela classificação da UC, e não a tarifa com tributos da fatura. A tarifa da fatura fica só como referência na cobrança. | `EmissaoCobrancas.conferir` |
| Vigência | **Decisão do João (15/12/2026):** cada versão tem "vigente a partir de"; a cobrança usa a vigente na competência e grava qual usou; o simulador, a vigente hoje. Provisório (implementação): "vigente na competência" = valendo no último dia do mês, então um reajuste no meio do mês vale para a competência inteira; empate de data, a de número maior; a versão 1 começa em 08/04/2026 (data das tarifas da planilha), e competência anterior fica impedida. | `ConfiguracoesSimulador.vigenteNaCompetencia` |
| MT | Média tensão usa a tarifa de baixa tensão (`tarifas.baixaTensao`), como B1, B2 e B3; só B4 tem tarifa própria. É a regra do simulador para a parcela compensável; não há outra definida para a cobrança. | `ConfiguracaoSimulador.tarifaBaixaTensao` |
| UC sem classificação | **Decisão do João:** impeditivo para emitir. Preenchimento pela tela da UC, pelo comando em lote `classificacao-uc` ou pela fatura lida (só a vazia; divergência abre pendência). | `EmissaoCobrancas`, `ClassificacaoUcCadastro` |
| Cobranças já emitidas | **Decisão do João:** não são recalculadas; só o relatório de diferença (CSV). | `ConsultaCobrancas.csvDiferencaTarifa` |
| Configuração inicial | **Decisão do João:** começa do zero, com os valores da planilha (versão 1), sem migrar usuários nem propostas do simulador original. | `V53` |
| GDASH | A exportação de clientes do GDASH não tem coluna de classificação (só a lista de opções). A importação lê a coluna se vier ("Classificação", "Classificação tarifária", "Classificação da UC" ou "Classe tarifária"), preenche só a vazia e avisa a divergência sem sobrescrever. | `ImportadorGdash`, `ImportacaoGdashCadastro` |
| Fatura | A conferência da classificação pela fatura lida (`ClassificacoesUc.conferirPelaFatura`) está pronta, mas só é chamada quando o leitor extrair a classificação (frente 3). | `ClassificacoesUc` |
| Comparação com o GDASH | Nas cobranças GDASH de 07 a 12/2026, cerca de 85% a 90% por mês batem em até R$ 0,05 com a tarifa sem tributos B1 (0,9866). As demais têm tarifa implícita diferente (≈1,3098, a com tributos; ≈1,2455; ≈0,7856), o que indica cobranças antigas com outra tarifa ou outra classificação: a 0,8781 domina de 10/2025 a 04/2026, provavelmente a tarifa anterior ao reajuste de 08/04/2026. O relatório detalhado ficou fora do repositório para o time conferir. | — |
