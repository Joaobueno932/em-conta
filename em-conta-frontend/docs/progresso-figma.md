# Progresso das telas pelo MCP figma

Registro da regra "Cota do MCP" de `docs/fidelidade-figma.md`: o que já foi lido e construído e o
que falta, para a próxima rodada retomar sem repetir chamadas.

## 27/11/2026 — Associados: contratos, pendências, histórico e overlays

Cerca de 190 das 200 chamadas do dia foram usadas; a rodada parou aqui pela regra da cota. As
leituras estão no cache local `design/figma-cache/` (fora do Git), uma por nodeId; `0-1.md` tem a
árvore da página inteira, com os nodeIds de todos os quadros, inclusive os de Usinas.

Feito, com as lacunas de backend em `docs/lacunas-backend.md`:

| Seção do protótipo                               | Quadros                       | Onde está                                                                                       |
| ------------------------------------------------ | ----------------------------- | ----------------------------------------------------------------------------------------------- |
| 📄 Associados — Contratos                        | CT-01 a CT-09                 | `contratos/ContratosPage.vue`, `contratos/ContratoPage.vue`                                     |
| ✍️ Associados — Novo contrato                    | NC-01 a NC-08                 | `contratos/NovoContratoPage.vue`                                                                |
| ⚠️ Associados — Pendências cadastrais            | PC-01 a PC-11                 | `pendencias/PendenciasPage.vue`                                                                 |
| 🪟 Associados — Pendências: painéis de revisão   | RV-C, RV-D, RV-U, RV-X        | `pendencias/PainelRevisao.vue`                                                                  |
| 🪟 Associados — Pendências e histórico: overlays | OV-P01 a OV-P05, OV-H01 a H05 | `shared/components` (popover, chips, período, exportação) e as duas telas                       |
| 🕘 Associados — Histórico de alterações          | HA-01 a HA-08, DT-01 a DT-11  | `historico/HistoricoAlteracoesPage.vue`, `historico/PainelDetalheAlteracao.vue`                 |
| 🪟 Associados — Overlays (contratos)             | OV-C01 a OV-C13               | `contratos/MenuContrato.vue`, `contratos/Janela*.vue`, `shared/components/AvisosFlutuantes.vue` |

## 30/11/2026 — overlays de associados e módulo Usinas

Cerca de 25 das 200 chamadas do dia: `create_session`, 23 `get_design_context` e um
`download_assets` (o spinner branco, que o Figma exporta vazio). Nenhum `get_screenshot` nem
`get_metadata`: as referências visuais são os PNGs recortados de `design/figma-export/` por
`scripts/figma_render.py`, e os textos completos (toasts cortados no quadro) saem do próprio PDF. As
leituras estão em `design/figma-cache/<nodeId>.md` (resumos; os retornos grandes, inteiros).

| Seção do protótipo             | Quadros                                     | Onde está                                                                                                                 |
| ------------------------------ | ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| 🪟 Associados — Overlays       | OV-A01 a OV-A11, OV-C13                     | `AssociadosPage.vue`, `MenuAssociado.vue`, `importacao/`, `NovoAssociadoPage.vue`, `shared/components/JanelaDescarte.vue` |
| ⚡ Usinas — Listagem           | UL-01 a UL-05                               | `usinas/UsinasPage.vue`, `JanelaNovaUsina.vue`, `MenuUsina.vue`                                                           |
| ⚡ Usinas — Detalhe da usina   | UV-01 a UV-03, UU-01 a UU-04, UI-01 a UI-05 | `usinas/UsinaPage.vue`, `VisaoGeralUsina.vue`, `UsinaUcsAba.vue`, `InformacoesUsina.vue`                                  |
| 🪟 Usinas — Overlays e painéis | OV-U01 a OV-U14                             | os mesmos arquivos, `JanelaVincularUc.vue`, `PainelUc.vue`, `CampoFazenda.vue`, `CampoCidadeUf.vue`                       |

Quadros lidos só pelo PNG e pelo texto do PDF, sem `get_design_context` próprio, por repetirem
componentes já lidos: OV-A02 (dica do botão de filtros), OV-A09/OV-A10 (mesma janela de exportação de
OV-C09/OV-C10), UL-02 a UL-05, UV-02, UV-03, UU-02 a UU-04, UI-03 a UI-05, OV-U02, OV-U04, OV-U11,
OV-U13 e OV-U14. Capturas em `design/evidencias/associados-overlays/` e `design/evidencias/usinas/`.

## 30/11/2026 (segunda rodada) — listagem de associados, fundação, Sessão, Painel e Faturas

Cerca de 33 chamadas nesta rodada (58 no dia): `create_session`, um `get_variable_defs` e 31
`get_design_context`. Nenhum `get_screenshot` nem `get_metadata` (a árvore está em `0-1.md`). As
leituras ficaram em `design/figma-cache/<nodeId>.md`; textos completos e cores que o MCP não devolve
(linha destacada, rodapé esmaecido, toasts cortados) saíram do PDF da seção.

| Seção do protótipo                           | Quadros                                     | Onde está                                                                                                         |
| -------------------------------------------- | ------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| 👥 Associados — Visão geral e listagem       | AS-01 a AS-12                               | `associados/VisaoGeralAssociadosPage.vue`, `associados/AssociadosPage.vue`                                        |
| Fundação (tokens, lateral, barra, arabesco)  | 2:282 (variáveis), 2:283, 2:440, 2:435      | `app/tokens.css`, `app/AreaAutenticadaLayout.vue`, `shared/components/MarcaEmConta.vue`, `inicio/EmBrevePage.vue` |
| 🔐 Sessão — Entrar e sessão expirada         | LG-01 a LG-06                               | `auth/LayoutSessao.vue`, `auth/LoginPage.vue`                                                                     |
| 🔐 Sessão — Esqueceu a senha                 | ES-01 a ES-06                               | `auth/RecuperarSenhaPage.vue`                                                                                     |
| 🔐 Sessão — Nova Senha                       | NS-01 a NS-07                               | `auth/DefinicaoSenhaPage.vue`                                                                                     |
| 🏠 Painel                                    | Dashboard — Visão geral (2:282)             | `inicio/InicioPage.vue`, `inicio/painel.mock.ts`                                                                  |
| 🧾 Financeiro — Faturas                      | FA-01 a FA-08                               | `financeiro/faturas/FaturasPage.vue`, `faturas.mock.ts`, `shared/components/AbasSegmento.vue`                     |
| 🧾 Financeiro — Detalhe da fatura            | FE-01 a FE-04                               | `financeiro/faturas/FaturaPage.vue`                                                                               |
| 🪟 Financeiro — Faturas: importação e modais | IM-01 a IM-07, MN-01 a MN-03, OF-01 a OF-04 | `JanelaImportacaoFaturas.vue`, `LinhaArquivo.vue`, `JanelaInsercaoManual.vue`, `MenuFatura.vue`                   |
| 📝 Financeiro — Faturas: notas               | 4 notas (texto do PDF)                      | regras aplicadas em `faturas.mock.ts` e registradas em `docs/lacunas-backend.md`                                  |

Quadros lidos só pelo PNG e pelo texto do PDF, por repetirem componentes já lidos: AS-03 a AS-08,
LG-03, ES-02, ES-03, ES-05, NS-02, NS-04, NS-07, FA-02 a FA-04, FA-06 a FA-08, IM-02, IM-04 a IM-07,
MN-02, MN-03, OF-01, OF-02 e OF-04. Capturas em `design/evidencias/associados-listagem/`,
`design/evidencias/sessao-figma/`, `design/evidencias/painel/` e `design/evidencias/financeiro-faturas/`.

## 30/11 a 02/12/2026 (terceira rodada) — Cobranças, Funil de vendas e Documentos

28 chamadas `get_design_context` nesta rodada (a contagem começou em 58 no dia; nenhuma
`get_screenshot`/`get_metadata`). Leituras em `design/figma-cache/<nodeId>.md`. Os quadros de cada
seção foram recortados do PDF (`scripts/figma_render.py`); os textos completos e as variações saíram
do PDF da seção. FV-05 e FV-06 não estão no PDF exportado: o estado vazio veio do MCP (949:71163) e o
restante repete FV-03.

| Seção do protótipo                           | Quadros                         | Lidos pelo MCP                                   | Onde está                                                                                                                                                                     | O que falta no backend                                                                                      |
| -------------------------------------------- | ------------------------------- | ------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| 💰 Financeiro — Cobranças                    | FN-01 a FN-06, FD-01 a FD-04    | FN-01 (115:24396), FD-01 (115:27781)             | `financeiro/cobrancas/CobrancasPage.vue`, `CobrancaPage.vue`, `cobrancas.mock.ts`                                                                                             | listagem por período, indicadores, detalhe, pagamentos e conciliação, histórico, meios e integração S360    |
| 💰 Financeiro — Gerar cobrança               | GC-01 a GC-08                   | GC-01, GC-03, GC-05, GC-07, ProcessStep e avisos | `financeiro/cobrancas/GerarCobrancaPage.vue`                                                                                                                                  | conferência de duplicidade, base de cálculo, impeditivos, emissão assíncrona e retorno de boleto e Pix      |
| 💰 Financeiro — Gerar cobrança em lote       | GL-01 a GL-06                   | — (componentes de FN e GC)                       | `financeiro/cobrancas/GerarLotePage.vue`, `lote.mock.ts`                                                                                                                      | seleção por competência, aptidão por item (RN-FAT-03), lote assíncrono e reprocessamento só das falhas      |
| 💰 Financeiro — Geração em lote              | GL-01 a GL-06 (versão anterior) | —                                                | substituída pela seção "Gerar cobrança em lote" (mesmo fluxo, quadros mais novos)                                                                                             | o mesmo da linha acima                                                                                      |
| 🔗 Financeiro — Links de pagamento           | LK-01 a LK-03, LD-01, LD-02     | LK-01 (117:28526), LD-01 (117:30334)             | `financeiro/cobrancas/LinksPage.vue`, `LinkPage.vue`, `links.mock.ts`                                                                                                         | links da Solução 360 (criação, situação, pagamento, URL), indicadores e compartilhamento                    |
| 🤝 Financeiro — Renegociação de débitos      | RN-01 a RN-11                   | RN-01 (118:30070)                                | `financeiro/cobrancas/RenegociacaoPage.vue`, `JanelaAjusteJuros.vue`                                                                                                          | associados com débitos vencidos, juros e multa (DP-11), criação do link e renegociação ativa                |
| 🪟 Financeiro — Overlays                     | OV-F01 a OV-F19                 | OV-F01, OV-F03, OV-F04, OV-F10, OV-F11, OV-F13   | `DefinicaoIndicadores.vue`, `MenuCobranca.vue`, `JanelaPdfsLote.vue`, `JanelaDisponibilizar.vue`, `JanelaCriarLink.vue`, `JanelaPreviaLink.vue`, `JanelaCompartilharLink.vue` | exportação, PDFs em lote (.zip), disponibilização por e-mail/WhatsApp, ajuste de juros com justificativa    |
| 📈 Funil de vendas — Visão geral             | FV-01 a FV-06                   | FV-01 (178:34732), estado vazio de FV-05         | `funil/VisaoGeralFunilPage.vue`, `funil.mock.ts`                                                                                                                              | coorte por período, funil por etapa alcançada, motivos de perda e critérios, filtros por responsável/origem |
| 🗂️ Funil de vendas — Oportunidades           | OP-01 a OP-11                   | OP-01 (179:35322)                                | `funil/OportunidadesPage.vue`, `CardOportunidade.vue`                                                                                                                         | oportunidades, etapas e regras de movimentação, tarefas, busca por telefone e paginação por coluna          |
| 🪟 Funil de vendas — Painéis de detalhe      | DO-01 a DO-09                   | DO-02 (181:40582)                                | `funil/PainelOportunidade.vue`                                                                                                                                                | qualificação (RN-CRM-03), proposta (RN-SIM), checklist PF, contrato e assinaturas, histórico e conversas    |
| 🪟 Funil de vendas — Overlays                | OV-V01 a OV-V15                 | — (janelas, menus e campos já lidos)             | `funil/JanelaNovaOportunidade.vue`, `JanelasEtapa.vue`, `CardOportunidade.vue`                                                                                                | duplicidade por telefone, atribuição, geração de contrato pelo modelo, perda, não se encaixa com evidência  |
| 📄 Documentos — Listagem de modelos          | DC-01 a DC-07                   | DC-01 (231:46134)                                | `documentos/DocumentosPage.vue`, `documentos.mock.ts`                                                                                                                         | modelos, versões (disponível, rascunho, anteriores), filtros e permissão de edição                          |
| ✍️ Documentos — Editor Docs                  | DE-01 a DE-08                   | cabeçalho (232:48085) e barra (232:48134)        | `documentos/EditorModeloPage.vue`, `FolhaModelo.vue`                                                                                                                          | conteúdo do modelo com campos dinâmicos, salvar rascunho, disponibilizar versão, catálogo de campos         |
| 👁️ Documentos — Prévia                       | PV-01 a PV-04                   | —                                                | `documentos/PreviaModeloPage.vue`                                                                                                                                             | renderização com dados de uma pessoa, cenários e verificação de campos                                      |
| 🪟 Documentos — Modais, painéis e integração | OD-01 a OD-12, SM-01 a SM-03    | —                                                | `documentos/JanelasModelo.vue`, `EditorModeloPage.vue`; SM no Funil (OV-V05) e no Novo contrato                                                                               | modelos com versão disponível para Contratos e Funil; geração do contrato preservando a versão              |

Integrações desta rodada:

- Faturas: "Gerar cobrança Em Conta" (OF-03) abre o assistente de Cobranças com a fatura escolhida e a
  cobrança gerada volta vinculada à fatura (FA-07); "Gerar cobranças (n)" abre o lote com as UCs das
  faturas aptas. A coluna "Cobrança Em Conta" e "Ver cobrança" levam ao detalhe da cobrança.
- Lateral e Painel: Cobranças, Links de renegociação, Funil (Visão geral e Oportunidades) e Documentos
  saíram da página "Em breve"; "Últimas faturas" e "faturas vencidas" do Painel levam a Cobranças.
- Documentos ↔ contratos: as pranchas SM-01 a SM-03 e o rodapé de DC-01 mostram que Contratos e
  Oportunidades usam a versão disponível do modelo. O "Novo contrato" de Associados passou a listar os
  modelos de Documentos (`modelosInternos()`), com a versão disponível de cada um; o "Gerar contrato"
  do Funil (OV-V05) escolhe entre os modelos com versão disponível.

Divergências justificadas:

- FD-01 e LD-01: o espaçador de 100 px da composição é um engano do quadro; ficou com 6 px.
- Indicadores e contagens: calculados a partir do mock (FN-01 soma as cobranças do período; LK-01 soma
  os links), não os números fixos do quadro. O Funil usa as contagens do quadro mais os cards da
  demonstração; com filtro de responsável ou origem, só a amostra de cards (os ilustrativos não têm
  esses dados).
- GL: as UCs de Maria Eduarda e Rafael já têm cobrança 09/2026 em FN-01, então o lote as exclui como
  "já emitidas" (o quadro as emite). A falha "tempo esgotado" cai na UC 6***5530.
- GC-03 mostra "e-mail não informado" para a Patrícia e OV-F07 mostra o e-mail dela: vale GC-03 (sem
  e-mail, só o WhatsApp aparece em OV-F07).
- SM-01 e SM-02 não têm tela própria: a escolha do modelo e a conferência estão no OV-V05 do Funil e na
  etapa "Modelo" do Novo contrato.
- O toggle de OV-F13 só tem o asset desligado; ligá-lo leva ao assistente de renegociação.

Estados simulados por URL: `?simular=falha-emissao` (GC-08), `endereco-ausente` (GC-04), `falha-link`
(RN-08), `baixa-apos-busca` (RN-11), `falha-salvar` (DE-07), `somente-leitura` (DC-06), `vazio` (DC-05)
e `carregando` nas listas.

Pendente: O&M, Créditos, Automações, Integrações, Ajuda e notificações levam à página "Em breve". A
tela de Fazendas não tem prancha e segue com o visual anterior.

## 02/12/2026 (quarta rodada) — Atendimento, Configurações, notificações, ajuda, tema e perfis

Cerca de 52 chamadas nesta rodada (sessão nova do dia): `create_session`, um `get_metadata` (a árvore
de `0-1.md` foi refeita; a antiga ficou em `0-1-2711.md`), 5 `get_variable_defs` (modo Escuro) e 45
`get_design_context`. Nenhum `get_screenshot`. Os quadros vieram recortados dos PDFs; as seções e os
quadros mais novos que o export de 25/11 (os overlays do Dashboard, a seção "-1", o CF-XX e a
Justificativa) foram lidos só pelo MCP e pelo texto do PDF quando havia.

| Seção do protótipo                                                       | Quadros                                                    | Lidos pelo MCP                                                                                        | Onde está                                                                                                                             | O que falta no backend                                                                                                     |
| ------------------------------------------------------------------------ | ---------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| 🎧 Atendimento — Conversas                                               | AT-01 a AT-20, menu, popovers e modais                     | composer (18:2534), painel (18:2561), documentos (775:72650/65/71), 777:64222, 764:71713              | `atendimento/ConversaAtendimento.vue`, `PainelAssociado.vue`, `FilaAtendimento.vue`, `JanelaDocumentoAssociado.vue`                   | situação do associado, documentos do associado, gravação de áudio, respostas pessoais e compartilhadas, presença "Ocupado" |
| 🗂️ Atendimento — Histórico e Mensagens em Massa                          | HG-01 a HG-07, MM-01, MM-02, Frame 42 e 4 modais           | MM-01 (19:4633), Selecionar (832:66393), Histórico de envios (838:66800)                              | `atendimento/HistoricoGeralPage.vue`, `AtendimentoDetalhePage.vue`, `massa/MensagemEmMassaPage.vue`, `massa/JanelasMassa.vue`         | envio em massa pelo WhatsApp (destinatários, modelo aprovado, fila de envio) e histórico de envios                         |
| 🗂️ Atendimento — Overlays (variação "-1")                                | MM-OV-01, 4 exportações, 4 "Exportação pronta", 4 popovers | 997:72463, 997:72477, 997:72532, 1006:72589, 1019:72660                                               | `atendimento/dashboard/JanelaExportarDashboard.vue`, `FiltroMarcacao.vue`, toast em `MensagemEmMassaPage.vue`                         | exportação dos indicadores (.pdf, .xlsx, .csv)                                                                             |
| 📊 Atendimento — Dashboard                                               | DA-01 a DA-04                                              | as quatro abas inteiras (21:3365, 21:4143, 21:4863, 21:5564)                                          | `atendimento/dashboard/DashboardAtendimentoPage.vue`, `dashboard.mock.ts`, `GraficoLinha.vue`, `BarrasVolume.vue`, `ListaRanking.vue` | indicadores ao vivo e históricos, equipe em tempo real, metas e comissões de vendas                                        |
| ⚙️ Configurações                                                         | CF-01 a CF-13                                              | Empresa (241:53616), Preferências (241:55207), Parâmetros (241:55665), Auditoria (241:56055), Atalhos | `configuracoes/EmpresaPage.vue`, `PreferenciasNotificacoesPage.vue`, `ParametrosPage.vue`, `AuditoriaPage.vue`, `AtalhosPage.vue`     | dados da empresa, preferências por usuário, parâmetros com auditoria, log administrativo, telefone e foto na conta         |
| CF-XX (Proposta) · Perfis e Permissões                                   | 603:62081 (quadro único)                                   | 603:62136                                                                                             | `configuracoes/PerfisPermissoesPage.vue`, `permissoes.ts`; GET `/v1/perfis` real                                                      | perfis configuráveis (criar, editar, excluir) e a matriz por perfil (RN-POR-03)                                            |
| 🪟 Configurações, notificações e conta — Overlays                        | NT-01 a NT-09, ST-01 a ST-18, UM-01 a UM-05                | painel (243:54350), menu (243:55041), submenu Tema (243:55115), 5× variáveis no Escuro                | `notificacoes/PainelNotificacoes.vue`, `app/AreaAutenticadaLayout.vue`, `app/tema.ts`, janelas das seções                             | notificações por usuário (lista, lida, destino, registro indisponível)                                                     |
| Proposta de Fluxo · Notificações - Overlays                              | REV-NT-01, REV-NT-04, REV-NT-10                            | REV-NT-10 (639:62299)                                                                                 | `notificacoes/PainelNotificacoes.vue` (comportamento das abas após "Marcar todas")                                                    | o mesmo das notificações                                                                                                   |
| Justificativa da proposta · Ajuda e notificações · Aguardando supervisor | 646:62394 (texto)                                          | — (texto do PDF)                                                                                      | seguida no painel de notificações; limites registrados abaixo                                                                         | —                                                                                                                          |
| ❓ Ajuda — Central e artigos                                             | HP-01 a HP-06                                              | início (242:53406), artigo (242:54991)                                                                | `ajuda/AjudaPage.vue`, `AjudaArtigoPage.vue`, `ajuda.mock.ts`, `JanelaSuporte.vue` (ST-18)                                            | conteúdo da ajuda e canal oficial de suporte                                                                               |
| 🌗 Tema — Demonstração                                                   | TM-01 a TM-06                                              | variáveis do modo Escuro (TM-01, TM-03, TM-06, NT-09)                                                 | `app/tokens.css` (`[data-tema='escuro']`, `.tema-claro-fixo`), `app/tema.ts`, `vite.config.ts`                                        | preferência de tema por usuário (hoje fica no navegador)                                                                   |
| 📝 Configurações, notificações, ajuda e tema — Notas                     | 4 notas (texto do PDF)                                     | —                                                                                                     | regras aplicadas nas telas acima (ver "Regras das Notas")                                                                             | —                                                                                                                          |

Regras das Notas aplicadas:

- Menu do usuário com Minha conta, Preferências, Tema, Configurações, Ajuda e Sair; o sino abre as
  notificações; abrir uma notificação marca como lida e leva ao registro; "Pagamento confirmado"
  mostra o registro indisponível; "Marcar todas como lidas" zera o contador.
- Tema por variáveis (Claro/Escuro e "Usar tema do sistema", este de verdade pelo
  `prefers-color-scheme`); o papel dos documentos fica claro (TM-04).
- Perfil de acesso somente leitura para o próprio usuário; preferências só valem para avisos
  pessoais e os obrigatórios não desligam; ler notificação não resolve pendência; parâmetros só os
  documentados, com justificativa e para operações futuras; auditoria separada do histórico de
  Associados; autorização sempre validada no servidor (RN-POR-01).

Perfis e permissões, integração com o sistema real: a seção fica em Configurações com
`meta.permissao: 'usuarios:consultar'` (a mesma exigida por GET `/v1/perfis`), conferida pelos guardas
de `src/app/guards.ts`. "Ver permissões" do perfil do sistema lista as permissões do backend por área,
as telas que cada uma libera (lidas de `meta.permissao` das rotas) e se a sessão atual a tem. Os seis
perfis do quadro ficam como "Proposta", com a matriz do ST-06 para Comercial. "Novo Perfil" fica
desabilitado com o motivo: o backend só tem o perfil Administrador (enum) e a matriz está em validação.
Empresa, Parâmetros e Auditoria não têm permissão própria e ficam com `usuarios:consultar`.

Divergências justificadas:

- AT-13 a AT-18: o quadro abre as mensagens rápidas num painel lateral com abas Pessoais e
  Compartilhadas. Ficou o seletor sobre o campo (busca, teclado, prévia e conferência do rascunho já
  testados), porque a API não separa respostas pessoais das compartilhadas.
- AT-02/AT-05: o selo "Ativo" do associado não vem da API (no lugar, tipo e documento); o e-mail sai do
  cadastro do associado. "Simulador de proposta" abre as Oportunidades do Funil numa aba nova. O
  avatar abre e fecha os dados do associado (o quadro não tem outro controle para isso); o "X" de
  fechar a conversa saiu. O microfone aparece desativado: o navegador não grava áudio num formato que
  o envio aceita.
- "Gerenciar Etiquetas" também troca o setor do ciclo: o quadro não tem outro lugar para isso.
  Etiquetas a 7 px entre si na horizontal (8 px no quadro, que passa 1 px do painel).
- Fila: a linha do setor e "Em triagem" continuam sob o nome (estado real da triagem); a presença
  segue a lista nativa com Automático, Disponível e Ausente ("Ocupado" do 691:76545 não existe na API).
- HG-02: o período segue em dois campos com "Filtrar" (o servidor valida o intervalo). As colunas
  Associado e Setor saíram, como no quadro; o setor continua como filtro.
- Dashboard: os quadros repetem números com pequenas diferenças entre as abas (ranking de valor,
  "49,3%" e "50,7% da meta"); vale um conjunto só, o do DA-01, e "Falta para a meta" mostra 50,7%. Os
  títulos das exportações de Ao vivo, Dados históricos e Comercial seguem o da Visão geral (só esse
  modal foi lido).
- Sino: o ícone do quadro já traz o ponto (as Notas dizem que ele não muda); a contagem vai no rótulo
  acessível e no painel.
- Tema escuro: os "-suave" de info e alerta e as cores fixas não têm modo Escuro no arquivo e seguem o
  critério do erro-suave escuro. Os ícones SVG do Figma têm cor fixa: no escuro passam por inversão com
  o mesmo matiz (os brancos e o papel dos documentos ficam como estão). Para isso os ícones de
  `src/shared/assets/figma/` saem como arquivos com nome no build (sem data URI).
- Configurações: CF-02/CF-03 (telefone com validação) e a foto não existem no cadastro de acesso; a
  Minha conta segue editando só o nome. Ícones do menu interno seguem os traços já usados nas seções.
- ST-18 termina com "Fechar" (o quadro reaproveita "Continuar editando").

Estados simulados por URL desta rodada: `?simular=vazio`, `carregando` e `erro` no painel de
notificações (NT-05, NT-06, NT-07) e `erro` na Ajuda (HP-06).

Capturas em `design/evidencias/atendimento/`, `design/evidencias/configuracoes/` e
`design/evidencias/tema/`.

## 02/12/2026 (quinta rodada) — Associados: página do associado, cadastro e overlays

As duas seções que tinham ficado na versão da primeira rodada (feita por imagem) foram refeitas pelo
MCP. 37 chamadas nesta rodada: `create_session` e 36 `get_design_context` (cerca de 88 de 200 no dia,
somando a quarta rodada). Nenhum `get_screenshot`. Os quadros vieram recortados dos PDFs; os nós mais
novos que o export de 25/11 (AD-20, AD-21, AD-22, Exportar UCs, Exportação pronta, Selecionar
Responsáveis, Compartilhar com, os três modais de campos personalizados, Gerenciar Tags e o popover
875:81727) saem em branco no PDF e foram conferidos pela imagem e pelos valores do MCP.

| Seção do protótipo                            | Quadros                                           | Lidos pelo MCP                                                                                                                                                                                                                                                                                                                                                  | Onde está                                                                                                                                                                                                                                          | O que falta no backend                                                                                                                                                                                                  |
| --------------------------------------------- | ------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 🧾 Associados — Detalhes e cadastro           | AD-01 a AD-24, NA-01 a NA-05 (PF e PJ), ED-01     | AD-01 (75:7784 e os painéis 100:21757, 100:22138, 100:22180, 100:22231, 100:22284, 100:22302), AD-02 (167:34770, 167:34787, 167:34833, 167:35255), AD-03 (75:9058), AD-04 (75:9501), AD-07 (101:23728), AD-08 (101:24637), AD-09 (101:25399), histórico (105:24136, 105:24351, 105:24982), AD-20 (183:42055), AD-21 (762:71062), formulário (77:9048, 96:20955) | `AssociadoPage.vue`, `detalhe/` (Visão geral, situações, abas de Faturas, Cobranças, Contratos e Pendências, janelas), `DadosCadastraisAba.vue`, `UcsAba.vue`, `HistoricoAba.vue`, `NovoAssociadoPage.vue`, `EditarAssociadoPage.vue`, `cadastro/` | situação do cliente e contratual, equipe, tags, origem, endereço, datas, comunicação, campos personalizados, dados complementares das UCs, faturas e cobranças do associado, linha do tempo e atendimentos do associado |
| 🪟 Associados — Página do associado: overlays | OV-D01 a OV-D13, 11 modais, 3 popovers e 2 toasts | 102:23838, 102:23860, 102:24031, 102:24181, 102:24238, 924:72957, 930:73013, 859:79724, 859:79792, 859:79965, 875:73431, 875:73520, 875:81727                                                                                                                                                                                                                   | `detalhe/MenuMaisAcoes.vue`, `detalhe/JanelasAssociado.vue`, `UcsAba.vue` (filtros e exportação), `cadastro/JanelaSelecionarUsuarios.vue`, `JanelaCampoPersonalizado.vue`, `JanelaGerenciarCampos.vue`                                             | vínculos de geradora, negócio, produto e UC; atividades, chamados, cobrança avulsa, captura automática, envio de proposta, exportação de UCs, catálogo de campos personalizados e de tags                               |

Componentes compartilhados novos em `src/shared/components`: `CaixaLateral`, `ItemCaixaLateral`,
`BotaoAdicionar`, `LinhaInterruptor`, `AvatarIniciais`, `ItemAnexo`, `ItemFatura`, `CampoBuscaJanela`,
`AbasPagina` e `CampoSistema` (campo somente leitura com cadeado). Estendidos: `CampoEntrada` (data,
área de texto, ícone, somente leitura), `CampoEscolhaFiltro` (data, variante de formulário, opção
vazia), `ListaDados`, `SeloContorno` (tom alerta), `CaixaConfirmacao`, `CabecalhoPagina` (variante
cadastro) e `PopoverFiltros` (título).

Dados: nome, tipo, documento e contatos do associado, UCs, histórico de alterações e vínculos com usina
vêm da API. O restante sai de `*.mock.ts` isolados (`detalhe/associado-demo.mock.ts`,
`ucs-demo.mock.ts`, `financeiro-demo.mock.ts`, `linha-do-tempo.mock.ts`, `cadastro/cadastro-demo.mock.ts`
e `contratos/contratos.mock.ts`), com o complemento das pranchas para Agropecuária Aurora, Larissa
Moreira Santos e Fernando Almeida; os demais associados mostram "—". O cadastro e a edição gravam pela
API o que ela aceita (nome, documento, tipo e contatos: o principal com telefone, e-mail e o
representante legal, em PJ, como nome; e o "Financeiro" com o e-mail do financeiro); o resto do
formulário fica no complemento demonstrativo.
`?simular=salvando` mostra o NA-04.

Divergências justificadas:

- AD-01: a caixa "Unidades consumidoras" mostra as três primeiras UCs da lista da API (o quadro escolhe
  Sede, Silo 1 e Ordenha); a razão social é o nome cadastrado ("Agropecuária Aurora", sem "Ltda."). O
  endereço da sede quebra a linha em vez de ser cortado.
- AD-05 e filtros (AD-10, AD-13 a AD-19): o rótulo "Linha do tempo" conta os 13 eventos da
  demonstração (o quadro diz 12 e lista 13). O AD-14 mostra também a nota incluída no AD-11. "Carregar
  eventos anteriores" só aparece quando há eventos para carregar (12 por página).
- AD-08: os indicadores de captura ficaram um pouco mais altos que no quadro.
- AD-20: o espaçador de 100 px antes do aviso de conversão ficou com os 8 px do respiro dele, como no
  FD-01.
- NA-01/NA-02: o formulário abre em PF e sem equipe preenchida (o quadro mostra PJ com responsáveis).
  "Campos personalizados" mostra os campos ativos do catálogo para preencher (o quadro só tem os
  links). Não há campo de nome fantasia no quadro; a edição preserva o que a API tiver.
- NA-03: os erros aparecem conforme o que falta no envio (o quadro mostra todos de uma vez).
- Overlays: os valores de exemplo dos quadros não vêm pré-preenchidos; a primeira opção dos vínculos já
  vem escolhida. "Exportar UCs" desabilita "Resultados da busca e dos filtros atuais" sem filtro
  aplicado. "Compartilhar com" e "Selecionar Responsáveis" listam a equipe demonstrativa (Pedro Costa
  selecionado, como no AD-01). O título de "Editar campo personalizado" (875:81761, sem texto no
  export) segue o de criar. O microfone do compositor fica desativado, como no Atendimento.
- OV-D11/OV-D12: o texto do toast quebra em duas linhas em vez de ser cortado com reticências.

Armadilhas desta rodada: o CSS global de `src/app/estilos.css` aplica peso 600 a `label` e `legend` e
estilos a `.campo`, `.cartao`, `.grade`, `.acoes` e `button`; os componentes novos usam classes próprias
e `box-sizing: border-box`. A área autenticada rola dentro de `.conteudo`, não da janela: a troca de
rota volta esse contêiner ao topo (`AreaAutenticadaLayout.vue`).

Pares referência | implementação em `design/evidencias/associados-detalhe/` (telas) e
`design/evidencias/associados-detalhe/overlays/` (overlays e janelas). Sem par: "Exportação pronta",
"Editar campo personalizado" e o menu do campo (875:81727), cujos PNGs do export saíram em branco e
cujo retorno do MCP não trouxe imagem.

## Revisão final — todas as seções da página "Telas"

Situação de cada uma das 46 seções e dos 2 quadros soltos da página (árvore de 02/12/2026). "Feita":
todos os quadros têm tela, com as divergências registradas nas rodadas. "Parcial": parte dos quadros
ficou de fora ou só existe a versão anterior ao MCP. "Sem prancha": módulos da lateral que não têm
seção no arquivo.

| Seção ou quadro                                                          | Situação    | Observação                                                                                                                                                                   |
| ------------------------------------------------------------------------ | ----------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 🏠 Painel                                                                | feita       | segunda rodada                                                                                                                                                               |
| 🔐 Sessão — Entrar e sessão expirada                                     | feita       | segunda rodada                                                                                                                                                               |
| 🔐 Sessão — Esqueceu a senha                                             | feita       | segunda rodada                                                                                                                                                               |
| 🔐 Sessão — Nova Senha                                                   | feita       | segunda rodada                                                                                                                                                               |
| 👥 Associados — Visão geral e listagem                                   | feita       | segunda rodada                                                                                                                                                               |
| 🧾 Associados — Detalhes e cadastro                                      | feita       | quinta rodada; complemento do associado demonstrativo                                                                                                                        |
| 🪟 Associados — Página do associado: overlays                            | feita       | quinta rodada; vínculos, atividades, chamados e campos personalizados demonstrativos                                                                                         |
| 🪟 Associados — Overlays                                                 | feita       | primeira e segunda rodadas (OV-A, OV-C)                                                                                                                                      |
| 📄 Associados — Contratos                                                | feita       | 27/11                                                                                                                                                                        |
| ✍️ Associados — Novo contrato                                            | feita       | 27/11; modelos vindos de Documentos                                                                                                                                          |
| ⚠️ Associados — Pendências cadastrais                                    | feita       | 27/11                                                                                                                                                                        |
| 🪟 Associados — Pendências: painéis de revisão                           | feita       | 27/11                                                                                                                                                                        |
| 🕘 Associados — Histórico de alterações                                  | feita       | 27/11                                                                                                                                                                        |
| 🪟 Associados — Pendências e histórico: overlays                         | feita       | 27/11                                                                                                                                                                        |
| 🎧 Atendimento — Conversas                                               | parcial     | AT-13 a AT-18 com o seletor sobre o campo, não o painel lateral                                                                                                              |
| 🗂️ Atendimento — Histórico e Mensagens em Massa                          | feita       | quarta rodada; período do HG-02 em dois campos                                                                                                                               |
| 🗂️ Atendimento — Overlays                                                | feita       | quarta rodada                                                                                                                                                                |
| 📊 Atendimento — Dashboard                                               | feita       | quarta rodada                                                                                                                                                                |
| 💰 Financeiro — Cobranças                                                | feita       | terceira rodada                                                                                                                                                              |
| 💰 Financeiro — Gerar cobrança                                           | feita       | terceira rodada                                                                                                                                                              |
| 💰 Financeiro — Gerar cobrança em lote                                   | feita       | terceira rodada                                                                                                                                                              |
| 💰 Financeiro — Geração em lote                                          | feita       | versão anterior do lote, coberta pela seção acima                                                                                                                            |
| 🔗 Financeiro — Links de pagamento                                       | feita       | terceira rodada                                                                                                                                                              |
| 🤝 Financeiro — Renegociação de débitos                                  | feita       | terceira rodada                                                                                                                                                              |
| 🪟 Financeiro — Overlays                                                 | feita       | terceira rodada                                                                                                                                                              |
| 🧾 Financeiro — Faturas                                                  | feita       | segunda rodada                                                                                                                                                               |
| 🧾 Financeiro — Detalhe da fatura                                        | feita       | segunda rodada                                                                                                                                                               |
| 🪟 Financeiro — Faturas: importação e modais                             | feita       | segunda rodada                                                                                                                                                               |
| 📝 Financeiro — Faturas: notas                                           | feita       | regras aplicadas                                                                                                                                                             |
| 📈 Funil de vendas — Visão geral                                         | feita       | terceira rodada                                                                                                                                                              |
| 🗂️ Funil de vendas — Oportunidades                                       | feita       | terceira rodada                                                                                                                                                              |
| 🪟 Funil de vendas — Painéis de detalhe                                  | feita       | terceira rodada                                                                                                                                                              |
| 🪟 Funil de vendas — Overlays                                            | feita       | terceira rodada                                                                                                                                                              |
| ⚡ Usinas — Listagem                                                     | feita       | 30/11                                                                                                                                                                        |
| ⚡ Usinas — Detalhe da usina                                             | feita       | 30/11                                                                                                                                                                        |
| 🪟 Usinas — Overlays e painéis                                           | feita       | 30/11                                                                                                                                                                        |
| 📄 Documentos — Listagem de modelos                                      | feita       | terceira rodada                                                                                                                                                              |
| ✍️ Documentos — Editor Docs                                              | feita       | terceira rodada                                                                                                                                                              |
| 👁️ Documentos — Prévia                                                   | feita       | terceira rodada                                                                                                                                                              |
| 🪟 Documentos — Modais, painéis e integração                             | feita       | terceira rodada                                                                                                                                                              |
| ⚙️ Configurações                                                         | parcial     | CF-02/CF-03 (telefone) e a foto da conta não existem no cadastro de acesso                                                                                                   |
| CF-XX (Proposta) · Perfis e Permissões                                   | feita       | perfis reais do backend e os propostos; criar e editar perfil aguardam backend                                                                                               |
| 🪟 Configurações, notificações e conta — Overlays                        | parcial     | NT, UM, ST-06, ST-08 a ST-10, ST-12, ST-15, ST-16 e ST-18 feitos; ST-05, ST-07 e os toasts de convite seguem as telas de Usuários anteriores; ST-11 sem a edição de telefone |
| Proposta de Fluxo · Notificações - Overlays                              | feita       | comportamento REV-NT no painel                                                                                                                                               |
| Justificativa da proposta · Ajuda e notificações · Aguardando supervisor | feita       | proposta seguida; aguarda validação do supervisor                                                                                                                            |
| ❓ Ajuda — Central e artigos                                             | feita       | conteúdo demonstrativo                                                                                                                                                       |
| 🌗 Tema — Demonstração                                                   | feita       | tema real por tokens, com "Usar tema do sistema"                                                                                                                             |
| 📝 Configurações, notificações, ajuda e tema — Notas                     | feita       | regras aplicadas                                                                                                                                                             |
| O&M                                                                      | sem prancha | item da lateral leva ao "Em breve"                                                                                                                                           |
| Gestão de Créditos                                                       | sem prancha | item da lateral leva ao "Em breve"                                                                                                                                           |
| Automações                                                               | sem prancha | item da lateral leva ao "Em breve"                                                                                                                                           |
| Integrações                                                              | sem prancha | item da lateral e o atalho do CF-13 levam ao "Em breve"                                                                                                                      |
| Fazendas (cadastro em Usinas)                                            | sem prancha | segue com o visual anterior                                                                                                                                                  |
