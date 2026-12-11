# Documentos — modelos de documento

Módulo `documentos` (V34). Guarda os modelos de contrato (Termo de Adesão, aditivos, cancelamento) com versões e gera a
prévia em PDF com OpenHTMLtoPDF. **Nenhum texto oficial vem pronto:** a Em Conta cadastra os modelos pela tela de
Documentos. A geração do documento real de um contrato ainda não existe (depende do módulo `contratos`).

## Modelo e versões

- `modelo_documento`: nome único, tipo (`ADESAO`, `ADITIVO`, `CANCELAMENTO`), autor e data da última alteração.
- `modelo_documento_versao`: número sequencial por modelo, conteúdo em JSON (lista de blocos), situação
  `RASCUNHO`, `DISPONIVEL` ou `ANTERIOR`. Colunas geradas com índice único garantem no máximo uma versão disponível e
  um rascunho por modelo.
- Disponibilizar o rascunho torna a versão disponível anterior `ANTERIOR`; o conteúdo das anteriores não muda.
- Editar a versão disponível (`POST …/rascunho`) copia o conteúdo dela para um rascunho novo.
- Edição concorrente: `versao` no corpo; divergência responde 409 `CONFLITO_CONCORRENTE`.

## Conteúdo

Blocos: `TITULO` (texto), `PARAGRAFO` (texto com campos `{{chave}}`) e `UCS` (colunas, uma linha por UC). O catálogo de
campos fica no código (`CampoDocumento`, exposto em `GET /documentos/campos`) com rótulo, origem, grupo e um valor de
exemplo fictício. Um campo fora do catálogo não impede salvar o rascunho, mas impede disponibilizar
(422 `CAMPOS_NAO_RECONHECIDOS`, com a lista em `campos`); um rascunho sem blocos responde 422 `MODELO_VAZIO`.

## Endpoints (`/api/v1/documentos`)

| Endpoint | Permissão | Uso |
| --- | --- | --- |
| `GET /campos` | `documentos:consultar` | catálogo de campos |
| `GET /modelos?busca&tipo&situacao&pagina&tamanho`, `GET /modelos/{id}` | `documentos:consultar` | lista e modelo com as versões |
| `POST /modelos`, `PUT /modelos/{id}` (nome) | `documentos:editar` | criar e renomear |
| `POST`/`PUT /modelos/{id}/rascunho` | `documentos:editar` | abrir e salvar o rascunho |
| `POST /modelos/{id}/disponibilizacao` | `documentos:disponibilizar` | o rascunho vira a versão disponível (nota opcional) |
| `GET /modelos/{id}/versoes/{n}/previa`, `POST /previa` | `documentos:consultar` | PDF com os valores de exemplo do catálogo |

As três permissões são só do ADMINISTRADOR (matriz aprovada em 10/12/2026).

## Pendências de negócio

- Textos oficiais dos modelos (cadastrados pela Em Conta).
- Geração do documento real a partir de Contratos, com os dados do associado, e o envio para assinatura.
