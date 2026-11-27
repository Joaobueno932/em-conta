# Lacunas de backend das telas do protótipo

Telas construídas pelo procedimento de `docs/fidelidade-figma.md` que ainda não têm endpoint. A
interface está completa, com dados de um `*.mock.ts` isolado e a nota "Dados ilustrativos"; nenhum
endpoint foi inventado no código real. Quando o backend existir, troca-se o arquivo de demonstração
por um `*-api.ts` com as mesmas funções e o mock é apagado.

Os nomes de campo abaixo são os que as telas usam hoje (`src/features/associados/contratos`), não um
contrato fechado: servem de ponto de partida para o desenho da API.

`?simular=carregando`, `?simular=erro` e `?simular=falha-envio` na URL forçam os estados de
carregamento, erro e falha de envio enquanto os dados forem simulados (`simulacao.mock.ts`).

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
Cadastrado") é o toast do cadastro de associado, que já tem endpoint: a ficha continua abrindo depois do
cadastro e o texto do toast leva à listagem que ele cita.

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
