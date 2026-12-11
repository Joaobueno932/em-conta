# Associados, contatos e unidades consumidoras

Primeira entrega do domínio 04 (Clientes, UCs e usinas), histórias US-CLI-01, 02, 05, 07 e 08.
Fontes: especificação funcional v1.3 (07/10/2026, RN-CLI-01 a 11), decisões registradas com o
responsável em 28/10/2026 e o protótipo no Figma (*Em Conta — Protótipo*, página Telas).

## Regras adotadas

| Regra | Fonte |
|---|---|
| Associado é PF ou PJ (tipo explícito, não editável) e tem vários contatos e UCs | RN-CLI-01 |
| CPF/CNPJ único no sistema após normalização; duplicidade bloqueada, sem sobrescrita, com o cadastro existente indicado | RN-CLI-02, decisão do responsável |
| Número da UC único **por concessionária** (`UNIQUE (concessionaria, numero)`) | RN-CLI-03, decisão do responsável em 28/10/2026 |
| Sem exclusão física de associado e UC; contato removido é marcado (`removido_em`) | RN-CLI-08 |
| Uma organização (Em Conta), sem multitenancy | Decisão do responsável |
| Cadastro concluído não significa contrato assinado nem cliente ativo | Decisão do responsável |

### Campos (mínimo técnico provisório, DP-01 pendente)

Aprovado pelo responsável em 28/10/2026 como **provisório** enquanto DP-01 não é definido:

- **PF**: nome completo e CPF (obrigatórios).
- **PJ**: razão social e CNPJ (obrigatórios); nome fantasia (opcional).
- **Contato**: nome e ao menos um meio (e-mail ou telefone). Sem contato principal (não previsto) e
  sem unicidade de e-mail ou telefone (a mesma pessoa pode atender vários associados).
- **UC**: concessionária e número (obrigatórios); denominação e endereço da UC (opcionais).

Fora destes campos (aparecem no Figma, mas dependem de DP-08 ou de outros módulos): usina como vínculo
inicial do formulário, situação e datas do cliente (captação, assinatura, ativação), último acesso ao
portal, importação e exportação.

### Complemento cadastral (opcional enquanto DP-01 não sai)

Decisão do responsável em 02/12/2026: os campos complementares do protótipo (NA-01 a NA-05, ED-01, AD-01 e
AD-07) são gravados como **opcionais** até o DP-01 definir os obrigatórios.

| Campo | Regra |
|---|---|
| Número do cliente | Texto até 30, sem unicidade |
| Origem do contato | Lista fixa das pranchas: Prospecção comercial, WhatsApp, LP NOVO, Indicação, mais **Outro** |
| Concessionária | A da sede (hoje só Energisa MS) |
| Endereço | CEP com 8 dígitos (aceita ponto e hífen), logradouro, número, complemento, bairro, cidade, UF válida |
| Dados pessoais (só PF) | Nascimento (entre 1900 e hoje), gênero, estado civil, nacionalidade (listas das pranchas) e naturalidade. Enviar para PJ é recusado |
| Comunicação | Relatório por e-mail, relatório por WhatsApp e acesso ao portal: só registram a escolha |

O `PUT` substitui o complemento inteiro: campo ausente fica vazio.

### Equipe, tags e campos personalizados

- **Equipe Em Conta**: um vendedor, os responsáveis e os usuários com quem o cadastro é compartilhado. Só
  registra a atribuição; não muda quem vê o cadastro (DP-16). Novos membros precisam estar ativos; quem já
  estava no mesmo papel continua aceito depois de desativado. `GET /api/v1/equipe` lista os usuários ativos
  com nome e perfis, sem e-mail. A listagem traz os responsáveis e filtra por `responsavelId`.
- **Tags**: catálogo compartilhado, nome único sem diferenciar caixa e acentos, criado a partir do
  formulário. O protótipo não tem edição nem exclusão de tags.
- **Campos personalizados**: tipos texto curto (até 200), data (AAAA-MM-DD) e sim/não (SIM/NAO), com
  descrição e obrigatoriedade. Campo ativo e obrigatório precisa de valor no cadastro e na edição. Desativar
  tira do formulário e preserva os valores (a edição não os apaga). **Excluir é lógico** (decisão de
  02/12/2026): o campo sai do catálogo e da ficha, os valores ficam no banco e o nome pode ser reusado. O
  tipo só muda enquanto nenhum associado tem valor no campo.
- Mudar só equipe, tags ou valores também gera nova versão do associado e um registro no histórico.

### Notas da linha do tempo

Notas do compositor da aba Histórico (AD-05, AD-10): até 2000 caracteres, quebras de linha mantidas, com
menções a usuários ativos. Somente inclusão. A notificação da menção depende do módulo de notificações.

### Documentos do associado

Documentos e anexos do cadastro (AD-01, AT-11/AT-12, NC-04, RV-D), em `/api/v1/associados/{id}/documentos`.
Decisões do responsável: formatos e limite em 02/12/2026, lista de tipos em 04/12/2026.

| Regra | Valor |
|---|---|
| Tipos (lista fixa das pranchas) | `IDENTIFICACAO`, `COMPROVANTE_ENDERECO`, `CONTRATO_SOCIAL`, `CARTAO_CNPJ`, `PROCURACAO`, `CONTA_ENERGIA`, `COMPROVANTE_TITULARIDADE_UC` e `OUTRO` |
| Descrição | Opcional, até 120 caracteres |
| UC | Opcional, só em `CONTA_ENERGIA` e `COMPROVANTE_TITULARIDADE_UC`; precisa ser do mesmo associado |
| Formatos e limite | PDF, JPG ou PNG até 10 MB por arquivo. O formato é conferido pelos primeiros bytes; a extensão precisa corresponder a ele |
| Nome do arquivo | Sem diretórios, caracteres de controle ou reservados, até 120; serve só para exibir e baixar |

- O arquivo vai para o armazenamento de objetos (`ArmazenamentoObjetos`, de `integracoes`) com a chave
  `associados-documentos/<associado>/<uuid>`, nunca derivada do nome, e o SHA-256 fica no registro. Se o registro
  falhar, o objeto é removido.
- O conteúdo sai em streaming com o tipo conferido no envio, `X-Content-Type-Options: nosniff`, CSP restritiva,
  `Cache-Control: private, no-store` e `Content-Disposition` com o nome higienizado (`inline`, ou `attachment`
  com `?download=true`).
- **Remoção lógica** (exige `versao`): o documento sai da lista, e o registro e o arquivo continuam guardados.
- Envio e remoção entram no histórico do associado (`DOCUMENTO_ENVIADO`, `DOCUMENTO_REMOVIDO`, categoria
  `DOCUMENTOS`) com o rótulo do tipo, sem o nome do arquivo.
- Sem armazenamento configurado, o envio responde 503 e nada é gravado.

### CPF e CNPJ

- **Validação estrutural** pelo módulo 11. CNPJ segue o formato alfanumérico da Receita Federal
  (IN RFB 2.229/2024, vigente desde julho de 2026): 12 posições `0-9`/`A-Z` e 2 dígitos
  verificadores numéricos, convertendo cada caractere pelo código ASCII menos 48 e pesos 2 a 9.
  Conferido com o exemplo oficial do manual de cálculo do DV (Receita Federal/Serpro):
  `12.ABC.345/01DE-35`. CNPJs numéricos continuam válidos. Sem consulta externa obrigatória.
- **Forma canônica** (gravada e usada na unicidade): sem pontuação, letras maiúsculas.
- **Máscara de apresentação**: `000.000.000-00` e `00.000.000/0000-00` (também alfanumérico), só
  na exibição. A digitação aceita colar com ou sem pontuação.
- **Unicidade**: índice único `associado_documento_uk` com collation binária.
- **Listagem e histórico**: documento parcialmente mascarado (`529.***.***-25`,
  `11.222.***/0001-81`).

### Número da UC

Texto, sem tamanho fixo nem algoritmo de validação (não documentados pela concessionária). A
normalização só remove espaços das pontas e põe letras em maiúsculas; zeros à esquerda são
preservados. Aceita letras, dígitos, ponto, hífen e barra (até 30). Concessionária e número não
são editáveis e não há transferência de titularidade.

## Concorrência

- Toda edição envia a `versao` lida. Versão diferente da atual ou gravação concorrente
  (`@Version`) resultam em 409 `CONFLITO_CONCORRENTE`, sem sobrescrever nada.
- Cadastros simultâneos do mesmo documento ou da mesma UC: o índice único aceita um; os demais
  recebem 409 `DOCUMENTO_JA_CADASTRADO` / `UC_JA_CADASTRADA`, sem mensagem do banco.
- Inclusão de contato e de UC trava o associado (`SELECT ... FOR UPDATE`) sem mudar sua versão.

## Histórico

`historico_cadastro` (somente inclusão) registra cadastro e edição do associado, inclusão, edição
e remoção de contatos, cadastro e edição de UCs, envio e remoção de documentos: autor (id do usuário, nome resolvido pela API
pública do módulo de acesso, inclusive de usuários desativados), instante UTC, ação, categoria,
referência (nome do contato ou número da UC) e os campos alterados. Documento, e-mail e telefone são
gravados mascarados; endereços e dados pessoais (nascimento, gênero, estado civil, nacionalidade,
naturalidade) registram só que mudaram. Equipe e tags entram pelos nomes; campos personalizados como
`campoPersonalizado:<nome>`. Nenhum corpo de requisição é copiado. Não há motivo obrigatório: nenhuma
regra o exige para as operações desta entrega.

**Histórico geral** (HA-01 a HA-08, DT-01 a DT-11): `GET /api/v1/historico` consulta os mesmos registros entre
associados, somente leitura. Filtros: `busca` (nome, razão social, nome fantasia ou início do CPF/CNPJ com ao menos
3 caracteres), `categoria`, `acao` (repetível), `associadoId`, `autorId`, `desde` e `ate` (instantes UTC; a
tela converte o dia local), `ordem` (`RECENTES` ou `ANTIGOS`), `pagina` e `tamanho` (máximo 100). Cada item traz
o código do evento (`EVT-000123`) e o associado (id, nome e tipo). `GET /api/v1/historico/{id}` devolve um
registro. Ainda não existem a origem (automática, integração, importação), a categoria de contratos, a ligação
com pendências e a exportação.

## Erros (Problem Details, campo `codigo`)

| Código | HTTP | Quando |
|---|---|---|
| `DADOS_INVALIDOS` | 400 | Campo ausente ou inválido; `campos` traz campo → mensagem (ex.: `contatos[1].email`) |
| `DOCUMENTO_INVALIDO` | 400 | CPF/CNPJ fora das regras oficiais |
| `DOCUMENTO_JA_CADASTRADO` | 409 | Documento já existe; `associadoExistenteId` quando localizado |
| `UC_JA_CADASTRADA` | 409 | Mesmo número na mesma concessionária |
| `CONFLITO_CONCORRENTE` | 409 | Versão desatualizada |
| `TAG_JA_CADASTRADA` | 409 | Tag com o mesmo nome (sem diferenciar caixa e acentos) |
| `CAMPO_JA_CADASTRADO` | 409 | Campo personalizado com o mesmo nome entre os não excluídos |
| `CAMPO_COM_VALORES` | 409 | Troca de tipo de um campo que já tem valores |
| `CAMPO_NAO_ENCONTRADO` | 404 | Campo personalizado inexistente ou excluído |
| `ARQUIVO_INVALIDO` | 400 | Arquivo vazio, fora de PDF/JPG/PNG ou com extensão diferente do conteúdo |
| `ARQUIVO_MUITO_GRANDE` | 413 | Arquivo acima de 10 MB |
| `DOCUMENTO_NAO_ENCONTRADO` | 404 | Documento inexistente, removido ou de outro associado |
| `ARQUIVO_NAO_ENCONTRADO` | 404 | Registro existe, mas o objeto não está no armazenamento |
| `REGISTRO_NAO_ENCONTRADO` | 404 | Registro inexistente no histórico geral |
| `ARMAZENAMENTO_NAO_CONFIGURADO` / `ARMAZENAMENTO_INDISPONIVEL` | 503 | Envio sem armazenamento de objetos |
| `ASSOCIADO_NAO_ENCONTRADO`, `UC_NAO_ENCONTRADA`, `CONTATO_NAO_ENCONTRADO` | 404 | Recurso inexistente ou de outro associado |
| `NAO_AUTENTICADO` / `SESSAO_EXPIRADA` / `SESSAO_ENCERRADA` | 401 | Sem sessão válida |
| `ACESSO_NEGADO` | 403 | Sem a permissão da rota |

Permissões por rota: [seguranca.md](seguranca.md#autorização).

## Pendências e decisões necessárias

- **DP-01**: campos obrigatórios definitivos de PF/PJ, contatos, UC e documentação (o complemento cadastral
  está gravado como opcional).
- **DP-08 / DP-18**: situação cadastral do cliente, etapa comercial, situação contratual e situação
  operacional por UC. Nenhum gatilho automático ("Ativo após 1ª fatura" etc.) foi implementado.
- ~~**DP-16**: matriz de permissões por departamento.~~ Aprovada em 10/12/2026 — ver [seguranca.md](seguranca.md#matriz-de-perfis-aprovada-em-10122026).
- Formato oficial do número da UC por concessionária e lista de concessionárias além da Energisa MS.
- Transferência de titularidade da UC. (O vínculo com usina foi entregue: ver
  [usinas.md](usinas.md).)
- Figma OV-D05 ("Vincular unidade consumidora") seleciona UCs existentes "sem associado"; esta
  entrega exige que toda UC pertença a um associado, então a UC é cadastrada a partir da ficha.
- Pendências cadastrais (US-CLI-06), importação e exportação (inclusive a do histórico geral).
- Documentos: o termo de adesão vem com Contratos; o anexo de uma nota da linha do tempo precisa ligar o
  documento à nota; DOCX (citado no painel de anexos do protótipo) não é aceito.

## Pendências cadastrais (M7, V37)

Decisões provisórias de 06/12/2026 (ver decisoes-provisorias.md). `PendenciasCadastro`, no próprio módulo:

- **Abertura manual** (`POST /api/v1/pendencias`): associado, categoria (`DOCUMENTACAO`, `CADASTRO`, `CONTATO`,
  `UC`, `DUPLICIDADE`), descrição e responsável opcional.
- **Regras automáticas**, conferidas na mesma transação de cada mudança no cadastro (cadastro, contatos e
  documentos) e, para a carga inicial, em `POST /api/v1/pendencias/verificacao`:
  - `DOCUMENTO_OBRIGATORIO`: PF sem identificação com foto ou comprovante de endereço; PJ sem contrato social ou
    cartão CNPJ (uma pendência por documento);
  - `SEM_MEIO_DE_CONTATO`: nenhum contato ativo (todo contato já exige telefone ou e-mail);
  - `DOCUMENTO_DUPLICADO`: o mesmo arquivo (SHA-256) entre os documentos ativos de outro associado (uma pendência
    em cada lado do par).
  A automática fecha sozinha quando a regra deixa de valer (autor nulo = sistema) e não se resolve à mão
  (`PENDENCIA_AUTOMATICA`), salvo a de documento duplicado, que é revisada com motivo e não reabre para o mesmo par.
- **Atribuição** (`POST …/{id}/atribuicao`): troca o responsável; o novo é avisado no sino (`PENDENCIA_ATRIBUIDA`,
  obrigatório).
- **Resolução** (`POST …/{id}/resolucao`): com motivo, para a manual e a de documento duplicado.
- **Correção de CPF/CNPJ** (`POST …/{id}/correcao-documento`): só dentro de uma pendência aberta de duplicidade ou
  de cadastro, com `pendencias:tratar`. Confere o documento e a unicidade, grava no histórico do associado
  (`ASSOCIADO_ALTERADO`, documento mascarado antes e depois, motivo na referência) e resolve a pendência. O cadastro
  continua sem editar o documento fora daqui.
- Lista (`GET /api/v1/pendencias`) com situação, busca (associado ou descrição), categoria, responsável, associado,
  período de identificação, ordem e as contagens das abertas; detalhe (`GET …/{id}`) com o tratamento e, na
  duplicidade, os dois cadastros com o documento mascarado.

