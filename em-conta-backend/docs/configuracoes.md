# Configurações

Módulo `configuracoes`: dados da empresa, parâmetros do sistema (US-POR-05) e a auditoria dessas alterações
(US-POR-04). "Minha conta" (telefone, foto e tema do próprio usuário) fica no módulo `acesso`.

## Rotas

| Rota | Permissão | Uso |
|---|---|---|
| `GET /api/v1/empresa` | `configuracoes:consultar` | dados da empresa (uma linha; nasce vazia) |
| `PUT /api/v1/empresa` | `configuracoes:editar` | substitui os dados; exige `versao`; justificativa opcional |
| `GET /api/v1/parametros` | `configuracoes:consultar` | parâmetros do catálogo com o valor vigente |
| `PUT /api/v1/parametros/{chave}` | `configuracoes:editar` | altera o valor; exige `versao` e justificativa (10 a 500 caracteres) |
| `GET /api/v1/parametros/{chave}/historico` | `configuracoes:consultar` | alterações do parâmetro, da mais recente |
| `GET /api/v1/feriados?ano=` | `configuracoes:consultar` | feriados vigentes do ano |
| `POST /api/v1/feriados` | `configuracoes:editar` | inclui; justificativa (10 a 500 caracteres); 409 `FERIADO_JA_CADASTRADO` |
| `PUT /api/v1/feriados/{id}` | `configuracoes:editar` | altera data, nome ou abrangência; exige `versao` e justificativa |
| `POST /api/v1/feriados/{id}/exclusao` | `configuracoes:editar` | exclui (só marca a linha); exige `versao` e justificativa |
| `GET /api/v1/auditoria` | `auditoria:consultar` | auditoria unificada, somente leitura; filtros `tipo`, `area`, `autorId`, `desde`, `ate` (`[desde, ate)`), paginada |
| `GET`/`PATCH /api/v1/usuarios/eu` | sessão válida | dados da própria conta; `PATCH` altera só o telefone |
| `PUT`/`GET`/`DELETE /api/v1/usuarios/eu/foto` | sessão válida | foto JPG ou PNG até 2 MB, no armazenamento de objetos |
| `GET`/`PUT /api/v1/usuarios/eu/preferencias` | sessão válida | tema (`CLARO`, `ESCURO`, `SISTEMA`) |

As permissões novas foram dadas só ao perfil Administrador (decisão B3).

## Parâmetros

O catálogo fica no código (`ParametroSistema`): título, descrição, unidade, limites, origem e alcance. O banco
guarda só o valor vigente (`parametro_sistema`). Os valores iniciais vêm da Especificação funcional v1.3:

| Chave | Valor inicial | Unidade | Origem no documento |
|---|---|---|---|
| `LEMBRETE_ASSINATURA_HORAS` | 24 | horas | RN-CON-06: "Após 24 horas sem assinatura, registrar e encaminhar lembrete" |
| `INADIMPLENCIA_DESCADASTRAMENTO_DIAS` | 60 | dias | RN-SAI-01 e RN-SAI-04: "inadimplência superior a 60 dias" segue a régua e o descadastramento |
| `PRAZO_DESCADASTRO_DIAS` | 90 | dias | RN-SAI-06: "prazo de até 90 dias para descadastro"; contagem em dias corridos a partir do vencimento da fatura mais antiga em aberto (decisão provisória de 06/12/2026) |
| `INADIMPLENCIA_LIMITACAO_RATEIO_DIAS` | sem valor | dias | RN-RAT-03 e RN-RAT-04: "critérios parametrizados de inadimplência", "conforme parâmetro definido"; o documento não dá valor |

Parâmetro sem valor aparece como pendente e a tela pede que o administrador o preencha; depois de preenchido,
não volta a vazio. `ParametrosSistema.valor(...)` devolve vazio enquanto isso: quem usar o parâmetro não deve
supor um padrão. Nenhum módulo usa os parâmetros ainda (contratos, cobrança e rateio não existem).

## Feriados e dias úteis

Tela Configurações › Feriados. Dia útil é de segunda a sexta, fora os feriados vigentes da tabela `feriado`
(abrangência nacional, MS ou Campo Grande; todas contam como dia não útil). Uma data sem feriado cadastrado conta
como útil: o calendário não supõe feriados que não estão na tabela. Um feriado vigente por data; a exclusão só marca
a linha. Incluir, alterar e excluir vão para a auditoria (área `FERIADOS`).

API pública do módulo: `CalendarioDiasUteis` (`diaUtil`, `somarDiasUteis`, `diasUteisEntre`), usada pela
inadimplência ("Contatar hoje" e prazos em dias úteis, como os 5 dias para retirar protesto ou negativação).

Carga inicial (V46), 2027: os feriados nacionais de lei (01/01, Sexta-feira Santa em 26/03, 21/04, 01/05, 07/09,
12/10, 02/11, 15/11, 20/11 e 25/12), a Criação do Estado de MS (11/10) e o aniversário de Campo Grande (26/08).
Carnaval e Corpus Christi dependem de decreto (ponto facultativo) e não entram na carga: o administrador inclui
pela tela quando o decreto sair. Os anos seguintes também são cadastrados pela tela.

## Auditoria

`auditoria_configuracao`, somente inclusão: instante, autor (nulo = sistema), área (`EMPRESA`, `PARAMETROS`),
ação (`VALOR_INICIAL`, `ALTERACAO`), referência (`EMPRESA` ou a chave do parâmetro), campo, antes, depois e
justificativa. A empresa gera um registro por campo alterado; sem justificativa, fica "Edição dos dados da
empresa.". Os valores iniciais dos parâmetros entram como `VALOR_INICIAL`, pelo sistema, citando a regra.

`GET /auditoria` é a auditoria unificada (decisão provisória de 06/12/2026, ver decisoes-provisorias.md): junta
esta tabela, a `auditoria_seguranca` (módulo `acesso`, sem o IP) e o resumo do `historico_cadastro` (módulo
`associados`, sem os valores alterados). Cada módulo publica uma `FonteAuditoria` (contrato em
`plataforma.auditoria`); `AuditoriaUnificada` junta as escolhidas pela data. `tipo` escolhe a fonte; `area`
`EMPRESA` ou `PARAMETROS` sem `tipo` implica `CONFIGURACOES`. A paginação navega até os 5.000 registros mais
recentes do filtro; o total continua exato.

Razão social e CNPJ são obrigatórios na gravação da empresa (decisão provisória de 06/12/2026).

## Minha conta

Telefone com DDD (10 ou 11 dígitos, gravado só com os dígitos; vazio remove). A foto é reconhecida pelo conteúdo
(JPG ou PNG), vai para o armazenamento de objetos (`usuarios/{id}/{uuid}`) e só então a referência é trocada; a
anterior é apagada depois, e uma falha no banco apaga a nova. Sem armazenamento configurado: 503
`ARMAZENAMENTO_NAO_CONFIGURADO`. O tema fica em `usuario_preferencia` (chave `TEMA`); o navegador aplica na hora e
grava na conta.

## Erros

| Código | HTTP | Quando |
|---|---|---|
| `DADOS_INVALIDOS` | 400 | campo inválido (`campos`), justificativa curta, valor fora dos limites, CNPJ com dígito errado |
| `CONFLITO_CONCORRENTE` | 409 | versão antiga da empresa ou do parâmetro |
| `FOTO_GRANDE_DEMAIS` | 413 | foto acima de 2 MB |
| `ARMAZENAMENTO_NAO_CONFIGURADO`, `ARMAZENAMENTO_INDISPONIVEL` | 503 | foto sem armazenamento |
