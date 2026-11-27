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

Sem prancha nesta seção (estão em "🪟 Associados — Overlays", OV-C01 a OV-C13): filtros, menu de
ações da linha, exportação, visualização do documento e o diálogo de cancelamento.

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
