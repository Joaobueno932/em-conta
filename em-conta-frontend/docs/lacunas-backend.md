# Lacunas de backend das telas do protótipo

Telas construídas pelo procedimento de `docs/fidelidade-figma.md` que ainda não têm endpoint. A
interface está completa, com dados de um `*.mock.ts` isolado e a nota "Dados ilustrativos"; nenhum
endpoint foi inventado no código real. Quando o backend existir, troca-se o arquivo de demonstração
por um `*-api.ts` com as mesmas funções e o mock é apagado.

Os nomes de campo abaixo são os que as telas usam hoje (`src/features/associados/contratos`), não um
contrato fechado: servem de ponto de partida para o desenho da API.

`?simular=carregando`, `?simular=erro` e `?simular=falha-envio` na URL forçam os estados de
carregamento, erro e falha de envio enquanto os dados forem simulados (`simulacao.mock.ts`).

## Associados — Visão geral e listagem (`AssociadosPage.vue`, `VisaoGeralAssociadosPage.vue`)

A listagem e a visão geral leem a API (`GET /api/v1/associados`). As colunas e os indicadores que o
resumo do associado ainda não traz aparecem com "—", sem dado inventado.

| Quadro                                                      | nodeId                             | Endpoint necessário                                               | Campos                                                                                                                                                                                                                    |
| ----------------------------------------------------------- | ---------------------------------- | ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| AS-02 a AS-12 · colunas da listagem                         | 74:4453, 74:7611, 74:7961, 74:8439 | os campos ao lado no item de `GET /api/v1/associados`             | `usinaVinculo` (nome da usina do vínculo vigente; "—" sem vínculo), `situacaoCliente` (ATIVO, AGUARDANDO_ATIVACAO, EM_CONTRATACAO, INATIVO), `pendencias` (rótulo: "2 documentos", "Cadastro incompleto"…), `responsavel` |
| AS-04 a AS-07 · filtros aplicados                           | 74:5580, 866:66693, 866:67716      | parâmetros `situacao` e `pendencias` na listagem                  | os mesmos de OV-A01                                                                                                                                                                                                       |
| AS-01 · indicadores                                         | 75:7499                            | `GET /api/v1/associados/indicadores`                              | `total`, `pf`, `pj`, `inativos`, `ativos`, `aguardandoAtivacao`, `emContratacao`, `comPendencias`. Hoje total, PF e PJ saem de três consultas da listagem (`tamanho=1`) e os da situação ficam em "—"                     |
| AS-01 · associados recentes                                 | 75:7551                            | a listagem com `ordenacao=CADASTRO_RECENTE&tamanho=5` (já existe) | falta só `situacaoCliente`                                                                                                                                                                                                |
| AS-01 · precisa de atenção, pendências e histórico recentes | 75:7645, 75:7685, 75:7734          | os mesmos de Pendências, Contratos e Histórico (abaixo)           | "aguardando ativação" depende de `situacaoCliente`; o rótulo da pendência ("2 documentos") precisa de um resumo por pendência, hoje é a categoria                                                                         |

AS-12 ("Associado criado"): depois do cadastro a listagem abre pela ordem de cadastro, com o novo
associado destacado no topo (`?ordenacao=CADASTRO_RECENTE&destaque=<id>`). O texto do toast segue
OV-C13; o de AS-12 ("… foi incluída em “Em contratação”") depende da situação do cliente.

## Associados — Contratos (`contratos/contratos.mock.ts`)

| Quadro                              | nodeId                                          | Endpoint necessário                                                   | Campos                                                                                                                                                                                                                                                                                                                                   |
| ----------------------------------- | ----------------------------------------------- | --------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| CT-01 a CT-05 · lista, abas e busca | 78:9713, 78:10282, 78:10829, 78:11408, 78:11895 | `GET /api/v1/contratos?situacao=&busca=&ordem=&pagina=&tamanho=`      | itens: `id`, `documento`, `associado` (nome e id), `situacao` (ASSINADO, AGUARDANDO, PARCIAL, RECUSADO, CANCELADO), `assinaturas`, `signatarios`, `criadoEm`, `concluidoEm`; `totalItens`, `totalPaginas`; `contagens` (todos, assinados, aguardando, recusados)                                                                         |
| CT-06 · solicitação cancelada       | 78:12278                                        | `POST /api/v1/contratos/{id}/cancelamento` (motivo)                   | devolve o contrato com `situacao = CANCELADO`; a mensagem cita o Termo de Adesão vigente do associado, se houver                                                                                                                                                                                                                         |
| CT-07 a CT-09 · detalhe             | 78:12855, 78:13307, 78:13769                    | `GET /api/v1/contratos/{id}`                                          | além da lista: `criadoPor`, `modelo` e `versao`, `link` de assinatura (nulo quando não há), `signatarios[]` (`nome`, `papel`, `assinadoEm`), `eventos[]` (`tipo`: GERADO, ENVIADO, VISUALIZADO, ASSINADO, CONCLUIDO; `titulo`, `detalhe`, `em`), `ucs[]` (`nome`, `numero` mascarado, `situacao`: EM_CONTRATACAO, CONTRATADA, FATURANDO) |
| CT-08 · evidências                  | 78:13751                                        | `GET /api/v1/contratos/{id}/documento-assinado` e `/trilha-auditoria` | arquivos PDF retornados pelo sistema externo de assinatura                                                                                                                                                                                                                                                                               |

### Overlays de contratos ("🪟 Associados — Overlays", OV-C01 a OV-C13)

| Quadro                                  | nodeId                       | Endpoint necessário                                                                                      | Campos                                                                                                                                                 |
| --------------------------------------- | ---------------------------- | -------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| OV-C01 · filtros                        | 81:13922                     | parâmetros `situacao` (lista), `documento` (lista de tipos) e `de`/`ate` (criação) na lista de contratos | tipos de documento disponíveis (Termo de Adesão, Aditivo de UC, Termo de Cancelamento)                                                                 |
| OV-C02 a OV-C04 · menu da linha         | 81:13976, 81:14016, 81:14047 | os do detalhe (abaixo) a partir da linha                                                                 | o link de assinatura precisa vir no detalhe; na lista só a situação decide quais ações aparecem                                                        |
| OV-C05 · signatários                    | 81:14079                     | `GET /api/v1/contratos/{id}/signatarios` ou o detalhe                                                    | por signatário: nome, papel, e-mail mascarado, data e hora da assinatura conforme o último retorno do sistema de assinatura                            |
| OV-C06 e OV-C06b · visualizar documento | 81:14137, 82:14143           | `GET /api/v1/contratos/{id}/documento` (PDF gerado ou assinado)                                          | páginas do documento; CPF ou CNPJ mascarado do associado; data de geração e de conclusão                                                               |
| OV-C07 e OV-C08 · cancelar solicitação  | 81:14187, 81:14240           | `POST /api/v1/contratos/{id}/cancelamento` (`motivo`, `observacao`)                                      | lista de motivos (a tela usa uma provisória: só "Dados do documento incorretos" está no quadro); se o associado tem Termo de Adesão assinado e vigente |
| OV-C09 e OV-C10 · exportar              | 81:14276, 81:14322           | `POST /api/v1/contratos/exportacao` (formato, escopo, filtros) e o download                              | total de contratos e total com a busca e os filtros atuais                                                                                             |
| OV-C11 e OV-C12 · toasts                | 81:14345, 81:14357           | `GET /api/v1/contratos/{id}/documento-assinado` para o download real                                     | nenhum: hoje só avisam                                                                                                                                 |

O cancelamento guarda motivo e observação só no mock (`contratos.mock.ts`). "Copiar link
(indisponível)" também aparece nos contratos cancelados, que não têm quadro de menu. OV-C13 ("Associado
Cadastrado") é o toast do cadastro de associado, que já tem endpoint: como no quadro, o cadastro
volta para a listagem e mostra o toast.

### Overlays de associados ("🪟 Associados — Overlays", OV-A01 a OV-A11)

A listagem continua na API (`GET /api/v1/associados`); só o que a API não tem ficou demonstrativo
(`importacao/importacao.mock.ts`) ou desabilitado.

| Quadro                           | nodeId                                           | Endpoint necessário                                                                                                                                                                                                                      | Campos                                                                                                                                                                                                                                                     |
| -------------------------------- | ------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| OV-A01 e OV-A02 · filtros e dica | 80:13750, 80:13812                               | parâmetros `situacao` (lista), `responsavelId` e `pendencias` (com, sem) em `GET /api/v1/associados`; `GET /api/v1/responsaveis` para o campo                                                                                            | no resumo do associado: `situacaoCliente` (ATIVO, AGUARDANDO_ATIVACAO, EM_CONTRATACAO, INATIVO), `responsavel`, `pendencias`. Hoje os três grupos ficam desabilitados                                                                                      |
| OV-A03 · menu da linha           | 80:13818                                         | `GET /api/v1/contratos?associadoId=` e o assistente de contrato aberto com o associado escolhido                                                                                                                                         | hoje "Novo contrato" abre o assistente demonstrativo e "Ver contratos" busca o nome na lista demonstrativa                                                                                                                                                 |
| OV-A04 a OV-A08 · importar       | 80:13849, 80:13886, 80:13924, 80:13960, 80:14042 | `POST /api/v1/associados/importacoes` (arquivo .csv ou .xlsx até 5 MB), `GET /api/v1/associados/importacoes/{id}` (progresso e prévia), `POST /api/v1/associados/importacoes/{id}/confirmacao` e os downloads do modelo e dos relatórios | progresso (`linhasVerificadas`, `registros`); prévia (`validos`, `erros`, `duplicidades`, `ocorrencias[]`: `linha`, `descricao`, `tipo` ERRO ou DUPLICIDADE); resultado (`importados`, `naoImportados`, `duplicidades`); situação inicial "Em contratação" |
| OV-A09 e OV-A10 · exportar       | 80:14083, 80:14129                               | `POST /api/v1/associados/exportacao` (formato, escopo, busca e filtros) e o download                                                                                                                                                     | os totais já vêm da listagem (`totalItens` sem e com filtros)                                                                                                                                                                                              |
| OV-A11 · descartar cadastro      | 80:14152                                         | nenhum                                                                                                                                                                                                                                   | —                                                                                                                                                                                                                                                          |

No navegador, a importação confere só a extensão e o tamanho do arquivo; contagem, ocorrências e
resultado são os do protótipo, e nenhum cadastro é criado. O spinner branco do botão "Validando…" é
exportado pelo Figma como um gradiente vazio (também invisível no PDF da seção), então o botão sai
só com o texto.

## Associados — Novo contrato (`contratos/novo-contrato.mock.ts`)

| Quadro                           | nodeId                       | Endpoint necessário                                                     | Campos                                                                                                                               |
| -------------------------------- | ---------------------------- | ----------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| NC-01 · associado e UCs          | 79:12285                     | `GET /api/v1/contratos/candidatos?busca=`                               | associado (`id`, `nome`, `tipo`, documento mascarado, cliente desde, situação), `ucs[]` com `situacao` e se já têm contrato assinado |
| NC-02 · modelo interno           | 79:12683                     | `GET /api/v1/modelos-documento`                                         | `valor`, `titulo`, `versao`, `descricao`; sugestão conforme o associado já ter Termo de Adesão assinado                              |
| NC-03 · condições                | 79:13078                     | `GET /api/v1/propostas-comerciais/{id}`                                 | usina (vínculo cadastral), desconto, número da proposta, vigência, responsável                                                       |
| NC-04 · documentos e signatários | 79:13479                     | `GET /api/v1/associados/{id}/documentos` e signatários padrão do modelo | checklist (`rotulo`, `concluido`), `signatarios[]` (`nome`, `papel`, e-mail mascarado)                                               |
| NC-05 · prévia                   | 79:13913                     | `POST /api/v1/contratos/previa`                                         | documento gerado (PDF ou HTML) e número de páginas                                                                                   |
| NC-06 a NC-08 · envio            | 79:14318, 79:14708, 79:15131 | `POST /api/v1/contratos` (associado, UCs, modelo, versão, signatários)  | devolve o contrato `AGUARDANDO`, `enviadoEm` e o link de assinatura; falha do sistema externo mantém o rascunho                      |

"Adicionar signatário" (NC-04) fica desabilitado: a prancha não mostra como incluir um signatário.

## Associados — Pendências cadastrais (`pendencias/pendencias.mock.ts`)

| Quadro                                         | nodeId              | Endpoint necessário                                                                                                     | Campos                                                                                                                                                                                                                                                   |
| ---------------------------------------------- | ------------------- | ----------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| PC-01 a PC-11 · lista, abas, filtros e estados | 86:14243 a 86:19597 | `GET /api/v1/pendencias?situacao=abertas\|resolvidas&busca=&categoria=&responsavel=&associado=&ordem=&pagina=&tamanho=` | itens: `id`, associado (`id`, `nome`, `tipo`), `descricao`, `categoria` (DOCUMENTACAO, CADASTRO, CONTATO, UC, DUPLICIDADE), `responsavel`, `identificadaEm`, `resolvidaEm`, `resolvidaPor`; `contagens` (abertas, associados distintos, documentos, UCs) |
| PC-08 · pendência resolvida                    | 86:17920            | resultado das ações abaixo                                                                                              | a pendência resolvida vai para as resolvidas e gera um registro no histórico de alterações                                                                                                                                                               |

## Associados — Pendências: painéis de revisão (`pendencias/revisao.mock.ts`)

| Quadro                             | nodeId              | Endpoint necessário                                                                                | Campos                                                                                                                                                                                                                          |
| ---------------------------------- | ------------------- | -------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| RV-C1 a RV-C6 · contato e cadastro | 89:19793 a 89:20190 | `GET /api/v1/pendencias/{id}` e `POST /api/v1/pendencias/{id}/correcao`                            | resumo (documento mascarado, registro afetado, como foi identificada), `historico[]` do tratamento; correção: campo e valor. Pode reaproveitar `PUT /associados/{id}/contatos/{contatoId}` quando a pendência apontar o contato |
| RV-D1 a RV-D6 · documento          | 89:20214 a 89:20683 | `POST /api/v1/pendencias/{id}/arquivo` (multipart), `POST .../conferencia`, `POST .../complemento` | documento solicitado (`titulo`, `descricao`, situação SOLICITADO, RECEBIDO, CONFERIDO, COMPLEMENTO), arquivo (`nome`, `tamanho`, quem enviou, quando, endereço da prévia), justificativa do complemento                         |
| RV-U1 e RV-U2 · UC                 | 89:20784, 89:20883  | `PUT /api/v1/associados/{id}/ucs/{ucId}` (já existe) ligado à pendência                            | UCs do associado com a afetada marcada; distribuidora, endereço da instalação e CEP                                                                                                                                             |
| RV-X1 a RV-X3 · duplicidade        | 89:20988 a 89:21146 | `GET /api/v1/pendencias/{id}/conflito` e `POST .../correcao-cpf`                                   | os dois cadastros (nome, CPF mascarado, origem e data do cadastro, situação, quantidade de UCs); CPF correto e motivo. Nada é mesclado                                                                                          |

O arquivo enviado em RV-D fica só no navegador (endereço local para "Abrir prévia"). A zona de envio
diz "PDF, JPG ou PNG — até 10 MB": no quadro ela repete o texto padrão do componente (".csv ou .xlsx —
até 5 MB"), que contradiz a nota logo abaixo. `?simular=falha-revisao` força a falha de RV-C5.

## Associados — Pendências e histórico: overlays (`pendencias/PendenciasPage.vue`, `historico/HistoricoAlteracoesPage.vue`)

| Quadro                                | nodeId             | Endpoint necessário                                                                                     | Campos                                                                                                                              |
| ------------------------------------- | ------------------ | ------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| OV-P01 · filtros de pendências        | 90:20402           | parâmetros `associado`, `categoria`, `responsavel`, `de` e `ate` (identificação) na lista de pendências | lista de associados com pendência e de responsáveis para os campos de escolha                                                       |
| OV-P03 · ações da linha               | 90:20474           | nenhum novo: abre a revisão, o histórico filtrado pelo associado e a busca do cadastro                  | `associado.id` na pendência, para "Ver cadastro" abrir a ficha em vez da busca por nome                                             |
| OV-P04 e OV-P05 · exportar pendências | 90:20496, 90:20566 | `POST /api/v1/pendencias/exportacao` (formato, situação, escopo, filtros) e o download do arquivo       | totais por situação com e sem os filtros atuais; nome do arquivo e quantidade de registros gerados                                  |
| OV-H01 a OV-H03 · filtros e período   | 90:20589, 90:20663 | parâmetros `associado`, `autor`, `categoria`, `acao`, `origem`, `de` e `ate` no histórico geral         | listas de associados e de autores (usuários e sistemas) para os campos de escolha; o período usa o fuso de Campo Grande (UTC−04:00) |
| OV-H04 e OV-H05 · exportar histórico  | 90:20716, 90:20767 | `POST /api/v1/historico/exportacao` (formato, escopo, filtros) e o download do arquivo                  | total com os filtros atuais e total autorizado ao perfil; o arquivo não leva conteúdo de documentos, CPF completo nem credenciais   |

O protótipo não gera arquivo: "Exportar" leva à janela "Exportação pronta" com a mensagem de
download demonstrativo. O "Período de identificação" de OV-P01 não tem valor padrão nesta tela
("Todo o período"): o quadro mostra 01/10/2026 – 19/10/2026, mas aplicar esse período por padrão
esconderia parte das 31 resolvidas que PC-02 mostra.

## Associados — Histórico de alterações (`historico/historico.mock.ts`)

O backend guarda o histórico de cada associado (`GET /api/v1/associados/{id}/historico`, categorias
Cadastro, Contatos e Unidades consumidoras). A tela geral precisa de uma consulta entre associados e
de campos que esse endpoint não tem.

| Quadro                                      | nodeId              | Endpoint necessário                                                                                                    | Campos                                                                                                                                                                                                                                                                                                                                                                                        |
| ------------------------------------------- | ------------------- | ---------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| HA-01 a HA-08 · lista, categorias e estados | 87:17722 a 87:21140 | `GET /api/v1/historico?busca=&categoria=&associado=&autor=&acao=&origem=&de=&ate=&ordem=&pagina=&tamanho=`             | itens: `id`, `evento` (código EVT-…), `em` (data e hora com fuso), associado (`id`, `nome`, `tipo`), `titulo` e `complemento` da alteração, `categoria` (CADASTRO, CONTATOS, UCS, CONTRATOS, DOCUMENTOS), `autor` e se é pessoa ou sistema, `origem` (MANUAL, AUTOMATICA, INTEGRACAO, IMPORTACAO), `acao` (CRIACAO, ALTERACAO, SUBSTITUICAO, RESOLUCAO, MUDANCA_SITUACAO), `pendencia` ligada |
| HA-07 · após correção de pendência          | 87:20509            | resolver uma pendência grava dois registros: a alteração (DT-10) e a resolução (DT-09), ligados entre si e à pendência | `pendencia` nos dois registros; a lista aceita `?pendencia=` para destacar os registros dela                                                                                                                                                                                                                                                                                                  |
| DT-01 a DT-11 · detalhes da alteração       | 90:20788 a 90:21544 | `GET /api/v1/historico/{id}`                                                                                           | `registroAfetado`, autor detalhado ("Sistema (regra de ativação)"), ação detalhada, `campos[]` (`campo`, `antes`, `depois`, `alterado`), `dadosIniciais[]` nas criações, `motivo`, `referencia` (tipo, texto e destino: documento, contrato, cadastro, outro evento, importação), `aviso` (tom e texto). Telefones e CPFs já mascarados                                                       |

Os 20 registros que aparecem nos quadros estão no mock na mesma ordem; os demais completam os 146 do
período com "Associado ilustrativo H…". Divergências do próprio protótipo: HA-02 (Contatos) mostra 4
registros, mas a página 2 de HA-08 traz um quinto da categoria ("E-mail de contato alterado", Hospital
Vida), que aparece no filtro; e o avatar de Carlos Eduardo Ramos usa "CR", não as iniciais das duas
primeiras palavras, o que o mock mantém. O dia das pranchas (19/10/2026) é o "hoje" da demonstração
(`HOJE_DEMO` em `simulacao.mock.ts`): o período padrão termina nele e os registros gravados na
demonstração usam esse dia com a hora atual.

## Painel (`inicio/painel.mock.ts`)

O quadro "Dashboard — Visão geral" (2:282) já marca os números como "Dados ilustrativos"; a tela usa
os mesmos, num mock isolado. As conversas e a contagem "sem resposta" vêm da fila real do
Atendimento; "contratos para assinatura" vem do mock de Contratos.

| Bloco                                     | nodeId | Endpoint necessário                                  | Campos                                                                                                                                            |
| ----------------------------------------- | ------ | ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| KPIs (faturado, recebido, ativos, atraso) | 2:477  | `GET /api/v1/painel/indicadores?competencia=AAAA-MM` | `faturado`, `recebido`, `clientesAtivos`, `emAtraso` e a variação de cada um sobre o mês anterior; competências disponíveis para o seletor        |
| Faturamento e recebimentos                | 2:504  | `GET /api/v1/painel/serie?meses=6`                   | por mês: `faturado`, `recebido`. Hoje o gráfico é o vetor exportado do quadro                                                                     |
| Precisa de atenção · faturas vencidas     | 2:577  | o mesmo dos KPIs                                     | `faturasVencidas` (quantidade e total)                                                                                                            |
| Últimas faturas                           | 2:613  | `GET /api/v1/cobrancas?ordem=-vencimento&tamanho=4`  | `cliente`, `referencia`, `vencimento`, `valor`, `situacao` (PAGO, PENDENTE, VENCIDA); "Ver todas" e o menu levam à página "Em breve" de Cobranças |
| Atendimento · prévia                      | 2:673  | `ultimaMensagem` (texto curto) no resumo da fila     | hoje a segunda linha mostra a situação da conversa                                                                                                |

## Usinas (`usinas/usinas-complemento.mock.ts`)

A listagem, o detalhe, os vínculos e o histórico já vêm da API. O que as pranchas mostram e a API não
guarda fica no complemento demonstrativo, em memória e por usina: começa vazio (as telas mostram "—")
e é preenchido no cadastro ou na aba Informações. Nenhum valor é inventado para usinas reais.

| Quadro                               | nodeId                                     | Endpoint necessário                                                                                         | Campos                                                                                                                                                                                 |
| ------------------------------------ | ------------------------------------------ | ----------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| UL-01, UV-01, UI-01 · dados da usina | 199:41695, 199:43851, 199:46990            | campos novos em `Usina`/`UsinaResumo` e em `UsinaRequest`                                                   | `responsavel` (usuário interno), `tags`, `coordenadas`, `instituicao`, `potenciaKwp`, `marcaInversores`, `quantidadeInversores`, `recebeNovosClientes`, `estimativasMensais[12]` (kWh) |
| OV-U01, OV-U02 · filtros             | 200:45557, 200:45611                       | parâmetros `cidade`, `responsavelId` e `comUcs` (com, sem) em `GET /api/v1/usinas`; UFs e cidades distintas | hoje só UF filtra; cidade, responsável e UCs vinculadas ficam desabilitados                                                                                                            |
| OV-U04, OV-U14 · exportar            | 200:45653, 200:46273                       | `POST /api/v1/usinas/exportacao` e `POST /api/v1/usinas/{id}/vinculos/exportacao` (formato, escopo)         | o toast avisa que o arquivo é demonstrativo                                                                                                                                            |
| OV-U08 · possível duplicidade        | 200:45925                                  | `existentes[]` do erro `NOME_POSSIVEL_DUPLICIDADE` com `cidade` e `uf`                                      | hoje o aviso mostra nome e identificador                                                                                                                                               |
| UU-01 a UU-04 · UCs da usina         | 199:45232, 199:45756, 199:46107, 199:46641 | `GET /api/v1/usinas/{id}/vinculos` com `busca`, `concessionaria`, `inicioDesde` e os dados da UC            | situação da UC (faturando, contratada, vínculo cadastral), novo nº, endereço, tipo, modalidade, conexão, média de consumo, desconto, início do contrato, economia, vencimento, saldo   |
| OV-U03 · filtros de UCs              | 200:45617                                  | os parâmetros acima                                                                                         | cidade da UC fica desabilitada; busca, concessionária e período filtram no navegador sobre até 100 vínculos                                                                            |
| OV-U09 a OV-U11 · vincular UC        | 200:46027, 200:46095, 200:46149            | `UcCandidata` com cidade da UC, autor do vínculo vigente e a situação do associado                          | a conferência mostra o associado sem "aguardando 1ª fatura"; o conflito mostra a data sem o autor                                                                                      |

O encerramento de vínculo existe na API e não tem quadro: fica no fim do painel da UC (OV-U12). Os
números de UC aparecem como a API devolve (o protótipo os mascara).
