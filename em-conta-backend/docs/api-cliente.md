# API do cliente (app/portal)

Módulo `portal` (M14; RN-APP-01 a 08). API em `/api/v1/cliente/**`, separada da API interna, para o app
do cliente, seja ele PWA ou nativo: a plataforma ainda não foi definida (RN-APP-07), então a API não
presume nenhuma. As decisões provisórias estão em [decisoes-provisorias.md](decisoes-provisorias.md),
na seção M14. Os contratos ficam no grupo `cliente` do OpenAPI.

## Contas e acessos

- **Conta de pessoa:** cada conta tem nome, e-mail e CPF próprios, e o login é por e-mail ou CPF da
  pessoa. É separada dos usuários internos: não tem perfil interno, e o token do cliente não vale na
  API interna, nem a sessão interna na do cliente.
- **Acesso a associados:** uma pessoa pode acessar vários associados, e um associado pode ter várias
  pessoas.
  - **PF:** só o TITULAR, cujo CPF é o do associado.
  - **PJ:** REPRESENTANTES, que convidam e revogam membros, e MEMBROS.
- **Associado ativo:** com um só acesso, ele já vem no token. Com vários, a pessoa escolhe em
  `POST /api/v1/cliente/auth/associado-ativo` e recebe um token novo.
- **Trilha:** tudo o que a conta faz fica em `cliente_auditoria`, com a pessoa e o associado: login,
  downloads de PDF, chamados, pedidos de alteração e convites. Senha, token, código, documento completo
  e texto de mensagem nunca entram. A equipe consulta a trilha em
  `GET /api/v1/portal/associados/{id}/trilha`.

### Primeiro acesso

| Caminho | Como |
|---|---|
| Convite pela equipe | `POST /api/v1/portal/associados/{id}/convites` (permissão `portal:gerenciar-acessos`), na janela "Acesso ao app" do associado. O link (`/cliente/convite#token=…`) vai por e-mail, vale 7 dias e uma vez. |
| Convite pelo representante | `POST /api/v1/cliente/acessos/convites`: só para MEMBRO. |
| Autocadastro | `POST /auth/autocadastro` com o CPF/CNPJ do associado. O código vai SÓ para o e-mail já cadastrado no associado, e a pessoa nunca informa o destino. A resposta é sempre a mesma, com o destino mascarado, exista o cadastro ou não (para documento inexistente, o destino é fictício e estável). Depois vêm `…/verificacao` (o código) e `…/conclusao` (nome, e-mail, CPF, senha e aceite dos termos). Sem e-mail cadastrado, o acesso só sai por convite. |

Quem já tem conta com o mesmo CPF e e-mail informa a senha dela, e o acesso novo é juntado à conta. CPF
de uma conta com e-mail de outra é conflito (`CONTA_CONFLITANTE`), e a equipe resolve.

### Termos de uso (LGPD)

- **Aceite obrigatório:** o aceite dos termos e da política de privacidade é exigido no primeiro acesso
  e guardado com versão, data e IP.
- **Nova versão:** quando a versão muda, o aceite é pedido de novo. Até lá, as rotas de dados respondem
  403 `TERMOS_PENDENTES`. Só autenticação, termos e "meus dados" funcionam.
- **Publicação:** o texto ainda não existe. O administrador o publica em Configurações > Termos do app
  do cliente (`portal:publicar-termos`). Sem versão publicada, nenhuma conta pode ser criada.

## Autenticação

- **Token de acesso:** JWT HS256 de 10 minutos, no cabeçalho `Authorization: Bearer`. Não há cookie nem
  CSRF.
  - Conteúdo: só o id da conta (`sub`), o associado ativo (`ass`) e o papel (`pap`), sem dado pessoal.
  - Conferência: a cada requisição, conta e acesso são conferidos no banco, então revogação e bloqueio
    valem na hora.
- **Refresh token:**
  - opaco, de 30 dias, e só o hash é guardado;
  - trocado a cada uso (`POST /auth/refresh`);
  - reapresentar um token já trocado revoga a família inteira, ou seja, todas as renovações daquele
    login;
  - `POST /auth/logout` revoga a família;
  - trocar a senha encerra todas as outras sessões.
- **Código de acesso:** 6 dígitos, por e-mail (`POST /auth/codigo` e `…/codigo/verificacao`). Vale 10
  minutos, uma vez e até 3 tentativas. O WhatsApp fica atrás de `EnvioCodigoCliente` até existir um
  modelo de autenticação aprovado pela Meta.
- **Chave do JWT:**
  - vem só do ambiente (`EMCONTA_CLIENTE_JWT_CHAVE`, com pelo menos 32 caracteres) e não tem valor
    padrão: sem ela a aplicação não sobe;
  - o profile `local` e os testes têm uma chave própria de desenvolvimento;
  - **rotação:** a chave atual vai para `EMCONTA_CLIENTE_JWT_CHAVE_ANTERIOR`, a nova entra em
    `EMCONTA_CLIENTE_JWT_CHAVE` e, depois de 10 minutos (validade do token de acesso), a anterior pode
    sair. O cabeçalho `kid` identifica a chave.
- **Limites:**

  | Limite | Valor | Onde fica |
  |---|---|---|
  | Login, código e autocadastro | 5 tentativas por e-mail/CPF/documento e 20 por IP a cada 15 minutos; depois, bloqueio de 15 minutos | `cliente_limite_tentativa`, no MySQL |
  | Requisições | 120 por minuto por conta e 300 por IP | em memória (`LimiteRequisicoes`, Bucket4j) |

  Os dois respondem 429 com `Retry-After`.
- **Erros de login:** a mesma resposta para pessoa inexistente, senha errada ou conta bloqueada
  (`CREDENCIAIS_INVALIDAS`).

## Rotas

Todas filtram pelo associado ativo do token. Um id de outro associado responde 404, igual a um
inexistente; os testes cobrem cliente A contra cliente B em todas as rotas com id.

| Rota | O que devolve |
|---|---|
| `GET /eu` | conta, associados acessíveis e o associado ativo (dados, endereço, contatos, papel) |
| `GET /ucs`, `/ucs/{id}` | UCs |
| `GET /faturas`, `/faturas/{id}/pdf` | faturas da concessionária, só a versão vigente e conferida; o PDF original |
| `GET /cobrancas`, `/cobrancas/{id}`, `/cobrancas/{id}/boleto` | só as disponibilizadas, e nunca em PROCESSANDO, FALHA ou com emissão incerta; linha digitável, código de barras, Pix e PDF só enquanto pagáveis (AGUARDANDO, VENCIDA, PARCIAL) |
| `GET /contratos`, `/contratos/{id}`, `/contratos/{id}/documento` | contratos já enviados (rascunho fica de fora) e histórico pertinente: envio, assinaturas, recusa, conclusão e cancelamento |
| `GET /documentos`, `/documentos/{id}/arquivo` | só os documentos que a equipe marcou como visíveis (`PUT /api/v1/associados/{id}/documentos/{doc}/visibilidade-cliente`) |
| `GET /energia` | consumo e energia compensada por UC e competência, das faturas conferidas, com origem e data; créditos, saldo e geração vêm em `pendentesModuloGeracao` (RN-APP-03) |
| `GET`/`POST /chamados`, `GET /chamados/{id}`, `POST …/mensagens`, `POST …/anexos`, `GET …/anexos/{id}` | chamados; ver abaixo |
| `GET`/`POST /alteracoes-cadastrais` | pedido de alteração; ver abaixo |
| `GET /acessos`, `POST /acessos/convites`, cancelamento, `POST /acessos/{conta}/revogacao` | só para o REPRESENTANTE |

### Chamados (RN-APP-05)

- **Fila:** o chamado é um atendimento do módulo de atendimento com o canal novo APP. Ele entra na
  mesma fila, com as mesmas regras (assumir, transferir, encerrar, notas), já ligado ao associado, e a
  equipe responde pela tela de sempre.
- **Diferenças do WhatsApp:**
  - não há triagem pelo menu nem janela de 24 horas;
  - a resposta da equipe fica ENTREGUE na hora, e o cliente a lê pela API;
  - notas internas nunca aparecem para o cliente.
- **Um chamado por vez:** há no máximo um chamado em andamento por associado (`CHAMADO_EM_ANDAMENTO`).
  Chamado encerrado é somente leitura (`CHAMADO_ENCERRADO`).
- **Anexos:** os formatos e limites são os do atendimento, com assinatura e tamanho conferidos.

### Pedido de alteração cadastral (RN-APP-06)

- **Campos:** nome, nome fantasia, e-mail, telefone e endereço.
- **Sem alteração direta:** nada muda no cadastro. O pedido guarda o valor atual e o pedido de cada
  campo, abre uma pendência CADASTRO (regra `ALTERACAO_CLIENTE`, resolvida por uma pessoa, com motivo)
  e entra na trilha.

## Notificação push

Ainda não existe: há só a interface `portal.NotificacaoPushCliente`, com uma implementação que não
envia nada. O desenho previsto é este:

- **Dispositivos:** uma tabela `cliente_dispositivo` por conta (token do provedor, plataforma, último
  uso, revogação no logout).
- **Envio:** assíncrono, a partir dos eventos já publicados (cobrança disponibilizada, resposta no
  chamado, contrato para assinar).
- **Conteúdo:** só o assunto e a referência; o app busca o resto pela API.

O provedor (FCM, APNs ou Web Push) depende da plataforma do app.

## Logs

Os logs da API do cliente não levam CPF, e-mail, código, token ou o cabeçalho `Authorization`. Os
envios de e-mail registram só o tipo da falha, e o destino aparece só mascarado na trilha. Há um teste
que confere isso num fluxo de login e código.
