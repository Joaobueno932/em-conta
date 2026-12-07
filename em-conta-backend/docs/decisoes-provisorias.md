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
