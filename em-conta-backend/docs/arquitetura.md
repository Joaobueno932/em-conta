# Arquitetura do backend

## Monólito modular

Uma única aplicação Spring Boot, um único artefato e um único banco. Os domínios são **módulos
lógicos**: cada pacote direto de `br.com.emconta` é um módulo do Spring Modulith, descrito no seu
`package-info.java`.

| Módulo | Responsabilidade | Situação |
|---|---|---|
| `acesso` | autenticação, sessão, usuários, convites, autorização | implementado para usuários internos (ver seguranca.md) |
| `associados` | associados PF/PJ, contatos, unidades consumidoras (UCs) e histórico | implementado (ver associados.md) |
| `usinas` | instituições, fazendas, usinas e vínculos cadastrais UC → usina (R1) | implementado (ver usinas.md) |
| `configuracoes` | dados da empresa, parâmetros do sistema e auditoria das configurações | implementado (ver configuracoes.md) |
| `notificacoes` | notificações no sistema (sino), criadas por ouvintes de eventos de outros módulos, com preferências por tipo | ligados: atendimento transferido e menção em nota |
| `documentos` | modelos de documento com versões e prévia em PDF | implementado sem textos oficiais (ver documentos.md) |
| `atendimento` | atendimento ao cliente | descritor |
| `comercial` | funil de vendas: oportunidades, etapas, resultado, tarefas e visão geral (propostas na DP-02); metas, indicadores e comissões (M13) | implementado (ver funil.md e metas-comissoes.md) |
| `contratos` | contratos gerados do modelo de Documentos, assinatura eletrônica em ordem (adaptador falso), lembretes e cancelamento | implementado (ver contratos.md) |
| `faturamento` | faturamento, pagamentos, inadimplência | faturas da concessionária por UC (ver faturas.md); cobranças, conciliação, links Pix e webhook da Devex (ver cobrancas.md) |
| `conciliacao` | conciliação de pagamentos | descritor |
| `integracoes` | Devex (boleto/Pix, assinatura) e Meta (WhatsApp) | WhatsApp Cloud; Solução 360 por `PagamentosS360` (adaptadores falso e HTTP, ver integracao-devex.md) |
| `portal` | API do cliente (app/portal): contas de pessoa, acesso aos associados, JWT + refresh, convites, autocadastro, termos e as rotas `/api/v1/cliente/**` | implementado (ver api-cliente.md) |
| `sistema` | endpoints técnicos | `GET /api/v1/system/status` |
| `plataforma` | relógio UTC, OpenAPI, Problem Details | implementado |

**Eventos entre módulos.** Um módulo publica um evento público (record no pacote raiz) com o
`ApplicationEventPublisher`, na mesma transação da mudança; quem reage usa `@ApplicationModuleListener` (depois do
commit, em transação própria). O registro JDBC do Spring Modulith (`EVENT_PUBLICATION`) guarda cada entrega até o
ouvinte terminar; o que falhar fica para reenvio. Primeiro uso: `atendimento.AtendimentoTransferido` →
`notificacoes`.

Os demais módulos funcionais têm apenas o descritor: nenhuma entidade, controller ou service foi
criado sem requisito. `associados` depende de `acesso` somente pela API pública
`br.com.emconta.acesso.Autoria` (usuário autenticado e nomes de autores); não lê tabelas do acesso.
`associados` também depende de `integracoes` (`ArmazenamentoObjetos`, para os documentos do associado).
`usinas` depende de `associados` pela API pública `br.com.emconta.associados.UnidadesConsumidoras`
e de `acesso` pela `Autoria`; `associados` não depende de `usinas` (sem ciclo). `faturamento` depende
de `associados` (`UnidadesConsumidoras`), de `acesso` (`Autoria`) e de `integracoes`
(`ArmazenamentoObjetos`, para o PDF original; `PagamentosS360`, para as cobranças), de `associados` também por
`CatalogoAssociados` (pagador, modelo comercial) e `PendenciasAssociados`, e de `configuracoes`
(`ParametrosSistema`); nenhum deles depende de `faturamento`. `notificacoes` ouve `CobrancaVencida`.
`portal` lê os outros módulos só por APIs públicas feitas para o cliente, sempre filtradas pelo associado:
`associados.ClienteAssociados` e `PendenciasAssociados`, `faturamento.FaturamentoCliente`,
`contratos.ContratosCliente`, `atendimento.ChamadosCliente`, além de `CatalogoAssociados` e `acesso.Autoria`;
nenhum módulo depende de `portal`.

### Regras de fronteira

- **API pública de um módulo** = tipos públicos no pacote raiz do módulo
  (ex.: `br.com.emconta.associados.AssociadoConsulta`). Subpacotes (`web`, `internal`, `persistence`
  etc.) são internos e não podem ser usados por outros módulos.
- Classes que não precisam ser públicas ficam package-private (ex.: `SecurityConfiguration`,
  `SystemStatusController`).
- Comunicação entre módulos: chamada a um tipo público do pacote raiz, ou evento de aplicação
  quando o emissor não precisa de resposta.
- Dependências cíclicas entre módulos são proibidas. O `ModularityTests` falha o build se uma
  regra for violada.
- Quando um módulo precisar restringir dependências, use
  `@ApplicationModule(allowedDependencies = {...})` no `package-info.java`.

### Organização interna

Comece simples: `web/` (controllers e DTOs HTTP), classes de domínio e repositórios no próprio
módulo. Portas e adaptadores só onde houver necessidade concreta, tipicamente em `integracoes`
(provedores externos substituíveis). Sem hierarquias genéricas de CRUD ou interfaces com uma única
implementação sem motivo.

## Funções de processo

A mesma imagem roda como:

- **API** (`api`): servidor HTTP, sessão JDBC, segurança web.
- **Worker** (`worker`): sem servidor HTTP. Destino de jobs agendados e consumidores RabbitMQ
  quando forem necessários. Hoje executa só a limpeza horária de contadores de tentativa e
  tokens vencidos (idempotente, também roda na API) e permanece ativo (`spring.main.keep-alive`).
- **Bootstrap** (`bootstrap-admin`): comando que cria o primeiro administrador e encerra.

As migrations rodam na subida de ambos. O Flyway usa lock no banco, então API e worker podem subir
juntos sem conflito (verificado localmente).

## Banco e migrations

- MySQL 8.4 LTS, InnoDB, `utf8mb4` / `utf8mb4_0900_ai_ci` (servidor e tabelas).
- Flyway é o único responsável pelo schema: `spring.jpa.hibernate.ddl-auto=validate` e
  `spring.session.jdbc.initialize-schema=never`.
- `V1__spring_session.sql` cria as tabelas do Spring Session JDBC.
- `V2__acesso_usuarios.sql` cria usuários, perfis, tokens, limites de tentativa e auditoria.
- `V3__associados_ucs.sql` cria associados, contatos, UCs e histórico de cadastro.
- `V4__usinas_fazendas_vinculos.sql` cria fazendas, usinas, vínculos UC → usina e histórico.
- `V19__faturas_concessionaria.sql` cria importações de fatura, faturas da concessionária e eventos.
- `V20__fatura_extracao_energisa.sql` guarda o campo da UC lido na fatura e as pendências de extração.
- `V21__fatura_uc_manual.sql` registra a UC informada manualmente, com autor e instante.
- `V22__associado_complemento.sql` acrescenta ao associado o complemento cadastral (número do cliente,
  origem, concessionária, endereço, dados pessoais de PF e comunicação).
- `V23__associado_equipe.sql` cria a equipe do associado (vendedor, responsáveis, compartilhado com).
- `V24__associado_tags.sql` cria o catálogo de tags e as tags de cada associado.
- `V25__campos_personalizados.sql` cria o catálogo de campos personalizados e os valores por associado.
- `V26__associado_notas.sql` cria as notas da linha do tempo e as menções.
- `V27__associado_documentos.sql` cria os documentos do associado (tipo, formato, SHA-256, chave do objeto e
  remoção lógica).
- `V28__usina_complemento.sql` acrescenta à usina responsável, coordenadas, potência, inversores e "recebe novos
  clientes", e cria as tags e a estimativa de geração mensal (com fonte, autor e instante).
- `V29__instituicoes.sql` cria a instituição, liga a fazenda (e a usina sem fazenda) a ela com o CHECK "fazenda
  ou instituição", a visão `usina_instituicao_efetiva` e a instituição no histórico de usinas.
- `V30__configuracoes.sql` cria a empresa (linha única), os parâmetros do sistema com os valores iniciais da
  especificação e a auditoria das configurações.
- `V31__usuario_conta.sql` acrescenta ao usuário telefone e a referência da foto e cria as preferências pessoais.
- `V32__indicadores_atendimento.sql` cria os índices das consultas dos indicadores do Dashboard.
- `V33__notificacoes.sql` cria as notificações e o registro de publicações de eventos do Spring Modulith
  (`EVENT_PUBLICATION`, esquema v2 do `spring-modulith-events-jdbc`).
- `V34__modelos_documento.sql` cria os modelos de documento e as versões (uma disponível e um rascunho por modelo).
- `V39__funil.sql`: etapas, motivos de perda e critérios do funil em tabela; oportunidades, tarefas e histórico (M10).
- `V38__contratos.sql`: contratos, UCs, signatários em ordem e a trilha de cada contrato (M9).
- `V37__pendencias.sql`: pendências cadastrais (manuais e automáticas) e o tratamento de cada uma (M7).
- `V36__faturas_versoes_lote_manual.sql`: versões da fatura (vigente e segunda via), inserção manual, conferência
  separada, trilha da fatura registrada e a importação em lote com estado por arquivo (M11).
- `V35__presenca_respostas_pessoais_preferencias.sql`: presença "Ocupado", respostas rápidas pessoais (`dono_id`) e
  as preferências de notificação por tipo (decisões provisórias de 06/12/2026, ver decisoes-provisorias.md).
- Convenção: `V<n>__<descricao>.sql`, nunca alterar migration já aplicada.
- Unicidade por índice único: CPF/CNPJ global (`associado_documento_uk`) e UC por concessionária
  (`uc_concessionaria_numero_uk`). Violação concorrente vira 409 com código estável.

## Tempo

- Instantes técnicos (criação, auditoria, expiração) usam `Instant`, gravados e trafegados em UTC:
  JDBC com `connectionTimeZone=UTC`, `hibernate.jdbc.time_zone=UTC`, Jackson em UTC, JVM da imagem em
  UTC e bean `Clock` UTC (injetável e substituível em testes).
- **Datas de negócio** (vencimento, competência, data de leitura) usam `LocalDate`/`YearMonth`, sem
  conversão de fuso. O fuso de referência do negócio, se necessário, deverá ser decidido e
  configurado explicitamente; não foi definido nesta etapa.

## Erros HTTP

Problem Details (RFC 9457, `application/problem+json`):

- Exceções do Spring MVC: `ApiExceptionHandler` (estende `ResponseEntityExceptionHandler`).
- Exceções não tratadas: 500 com mensagem genérica; detalhes só no log do servidor.
- 401/403 da camada de segurança: mesmo formato, escrito pelo `SecurityConfiguration`.
- `server.error.include-message/stacktrace=never`.

## Logs

- Nível `INFO`. Não habilitar `DEBUG`/`TRACE` de `org.springframework.security`,
  `org.springframework.web` ou `org.hibernate.SQL` em produção (podem registrar cabeçalhos,
  parâmetros e valores).
- Nunca registrar senhas, cookies, tokens, CPF/CNPJ ou documentos. Ao registrar exceções de
  infraestrutura, preferir o tipo do erro (ex.: o status de banco registra só a classe da exceção,
  pois a mensagem do driver pode conter host e usuário).
- Não há log de corpo de requisição/resposta nem access log com cabeçalhos.

## OpenAPI

springdoc-openapi gera o documento a partir dos controllers, em três grupos (`interna`, `cliente` e
`integracoes`, em `plataforma.OpenApiDocumentacao`), cada um versionado em `contract/` e conferido em
teste. O customizador completa cada operação:

- **Descrição:** as regras de negócio vêm da anotação ou de `src/main/resources/openapi/descricoes.yml`,
  pelo `operationId`.
- **Permissão:** lida das mesmas regras que o filtro aplica (`acesso.RegrasAutorizacao`, pela interface
  `plataforma.ExigenciasDeAcesso`), em `x-acesso` e `x-permissao`. O `PermissoesDocumentadasIntegrationTests`
  faz a requisição de cada operação com e sem a permissão documentada.
- **`security` do grupo:** `sessaoCookie` (+ `csrf` nos métodos que alteram) na interna, `bearerCliente`
  no cliente e nenhuma nos webhooks.
- **Erros:** 400 com entrada, 401/403 fora das rotas públicas, 404 com id no caminho e os declarados em
  `@ApiResponse`, todos com o corpo `Problema` (Problem Details com `codigo`).
- **Exemplos:** os de `openapi/exemplos.yml`.

Rota nova sem descrição faz o `OpenApiContractTests` falhar. Swagger UI e `/v3/api-docs` só ficam
ativos e liberados no profile `local`. As páginas Redoc estáticas ficam em `docs/api/` (geradas pelo
`npm run api-docs` do frontend).
