# Fazendas, usinas e vínculos cadastrais

Entrega de US-CLI-03 (cadastrar e manter usinas e fazendas), US-CLI-04 (vincular usina às UCs do
associado) e extensão de US-CLI-05 (histórico de vínculos). Fontes: especificação funcional v1.3
(RN-CLI-04, 05, 06, 08, 10; RN-CON-11), decisões do responsável em 29/10/2026 e o protótipo no Figma
(*Em Conta — Protótipo*, seções "Usinas — Listagem", "Usinas — Detalhe da usina" e "Usinas —
Overlays e painéis").

**Vínculo cadastral não representa rateio, ativação energética, disponibilidade de energia nem
aptidão de faturamento (RN-CLI-06).**

## Modelo (decisões de 29/10/2026)

| Tema | Regra | Fonte |
|---|---|---|
| Fazenda × usina | Fazenda é cadastro próprio; uma fazenda tem várias usinas; a usina aponta opcionalmente para uma fazenda | Decisão do responsável (US-CLI-03 + Figma OV-U06) |
| Identificador | Gerado pelo sistema: `FZD-0001`, `USN-0001` (derivado do id) | Figma OV-U06/UI-01 |
| Campos | Usina: nome (obrigatório); fazenda, CEP, endereço, cidade, UF, observações (opcionais). Fazenda: nome (obrigatório); cidade, UF, observações | Decisão do responsável (DP-01 pendente) |
| Nome repetido | Não é único. Nome igual sem acentos/caixa gera 409 `NOME_POSSIVEL_DUPLICIDADE` com os parecidos; o usuário confirma para salvar | RN-CLI-04, Figma OV-U08, decisão do responsável |
| Cardinalidade | Uma UC tem no máximo **uma** usina vigente; uma usina tem várias UCs | Decisão do responsável, Figma OV-U11 |
| Associado × usina | Derivado das UCs vinculadas (sem tabela própria) | Decisão do responsável |
| Vigência | Datas de negócio `[inicio, fim)`. Início informado, retroativo permitido, nunca futuro. Vigências da mesma UC não se sobrepõem (novo início ≥ último fim) | Decisão do responsável, RN-CLI-10 |
| Encerramento | Data (≥ início, não futura) e motivo obrigatório (5 a 500 caracteres). Trocar de usina = encerrar e vincular de novo; corrigir lançamento = encerrar com motivo. Nada é apagado | Decisão do responsável |
| Exclusão | Não há exclusão de fazenda, usina ou vínculo | RN-CLI-08 |

Fora desta entrega: exportação e desativação de usina.

## Instituição (regra confirmada em 04/12/2026)

A instituição é o investidor e pertence à **fazenda** (RN-CLI-07). Uma instituição tem várias fazendas; cada
fazenda pertence a uma só, sem fazenda compartilhada. Toda usina de uma fazenda pertence à instituição dela; a
usina sem fazenda tem vínculo direto com a instituição.

| Tema | Regra |
|---|---|
| Modelo | `fazenda.instituicao_id` e, só na usina sem fazenda, `usina.instituicao_id`. Nada é copiado |
| Fazenda **ou** instituição na usina | `CHECK (fazenda_id IS NULL OR instituicao_id IS NULL)`, aplicado pelo MySQL 8.4 (desde 8.0.16; erro 3819), e conferido no serviço: `instituicaoId` com `fazendaId` → 422 `INSTITUICAO_DEFINIDA_PELA_FAZENDA` |
| Usina sem fazenda | Precisa de instituição: criar ou editar sem `fazendaId` e sem `instituicaoId` → 422 `INSTITUICAO_OBRIGATORIA` (regra da API desde 05/12/2026). Usinas antigas sem nenhuma das duas continuam sendo lidas e listadas; a primeira edição pede uma delas. Nada foi migrado |
| Instituição efetiva | A da fazenda ou, sem fazenda, a própria. Uma visão (`usina_instituicao_efetiva`) é a única fonte das leituras: listagem, filtro `instituicaoId` de `GET /usinas` e contagens da instituição |
| Preenchimento | As colunas nascem anuláveis (fazendas e usinas anteriores não têm instituição). Definir a primeira instituição é livre. `GET /fazendas?semInstituicao=true` acha as que faltam |
| Troca | Compara a instituição **efetiva** antes e depois, não a mudança de fazenda. Trocar ou retirar a instituição da fazenda só quando nenhuma usina dela tem UC vinculada, vigente ou encerrada; na usina, mover para fazenda de outra instituição ou trocar a instituição direta segue a mesma regra. Senão, 409 `TROCA_DE_INSTITUICAO_BLOQUEADA`. Mover entre fazendas da mesma instituição, ou da fazenda de X para "sem fazenda" com X direta (e o inverso), é livre mesmo com UC vinculada. Retirar a instituição de usina sem fazenda não é possível (422 `INSTITUICAO_OBRIGATORIA`). Faturas, cobranças e contratos chegam à usina pelos vínculos de UC, então o bloqueio pelos vínculos os cobre; cobranças e contratos ainda não existem |
| Histórico | Troca da fazenda: registro na fazenda e em cada usina dela ("Instituição herdada da fazenda …"). Troca da usina: registro na usina, com a instituição efetiva antes e depois, pelo nome |
| Inativação | Só sem fazenda nem usina sem fazenda ligada (409 `INSTITUICAO_EM_USO`, com as quantidades). Fazendas e usinas ainda não têm situação, então qualquer uma ligada bloqueia. Inativa não pode ser escolhida; o nome continua no histórico |
| Nome | Único sem acentos e caixa (409 `INSTITUICAO_JA_CADASTRADA`); código `INS-0001` |

Concorrência: a troca trava as linhas das usinas afetadas e conta os vínculos com `FOR SHARE` (estado atual);
a criação de vínculo trava a usina depois da UC. Quem liga fazenda ou usina a uma instituição a lê com trava
compartilhada, e a inativação com trava exclusiva: as duas operações não se cruzam.

Migration futura, depois do preenchimento: `fazenda.instituicao_id NOT NULL` e, na usina, exatamente uma das
duas (`fazenda_id IS NOT NULL OR instituicao_id IS NOT NULL`). Ver `docs/lacunas-backend.md` do frontend.

**Opções para seletores e filtros.** `GET /api/v1/instituicoes/opcoes` devolve só `id`, `nome` e `ativa`, ordenado
por nome: por padrão as ativas (para escolher); com `incluirInativas=true`, também as inativas (para filtrar
registros que ainda as usam). Liberado a quem tem `usinas:consultar`, `usinas:cadastrar` ou `usinas:editar`
(fazendas usam as mesmas permissões), sem conceder `instituicoes:consultar`, que segue só com o administrador.

## Complemento cadastral da usina

Opcional (DP-01), gravado em `usina` (V28) e nas tabelas `usina_tag` e `usina_estimativa_mensal`. O `PUT`
substitui o complemento inteiro.

| Campo | Regra |
|---|---|
| Responsável interno | Usuário ativo (`GET /api/v1/equipe`); quem já era responsável continua aceito depois de desativado |
| Coordenadas | Latitude (−90 a 90) e longitude (−180 a 180) juntas, em graus decimais, arredondadas a 6 casas |
| Potência | kWp, maior que zero, até 3 casas decimais |
| Inversores | Marca (até 60) e quantidade (1 a 100 000) |
| Recebe novos clientes | Sim por padrão. Disponibilidade cadastral para novos vínculos, não disponibilidade energética apurada |
| Tags | Livres, até 20 por usina e 40 caracteres cada, sem repetir (sem acentos e caixa) |
| Estimativa mensal | kWh por mês do ano (1 a 12), de zero em diante, até 3 casas. É **estimativa cadastral, não geração medida** (decisão de 02/12/2026): guarda a fonte (`LANCAMENTO_MANUAL`, a única até o módulo de geração), o autor e o instante. Reenviar a mesma estimativa não muda autor nem instante |

Filtros novos: `cidade` (sem acentos e caixa), `responsavelId`, `instituicaoId` e `ucsVinculadas` (`COM`,
`SEM`) em `GET /usinas`; `GET /usinas/localidades` devolve as UFs e cidades distintas. Os vínculos da usina
aceitam `busca` (número da UC, titular ou início do CPF/CNPJ), `concessionaria` (código) e `inicioDesde`,
resolvidos no servidor: a busca passa pela API pública `UnidadesConsumidoras.filtrar` sobre as UCs dos vínculos
da usina. O aviso de nome parecido traz cidade e UF; a UC candidata traz quem registrou o vínculo vigente e
quando.

## Propriedade e fronteiras

- O módulo `usinas` é o dono de fazendas, usinas e vínculos.
- `usinas` → `associados` apenas pela API pública `UnidadesConsumidoras` (consulta de UCs e
  titulares, com documento mascarado, e trava da linha da UC). `usinas` → `acesso` pela `Autoria`.
  `associados` não depende de `usinas`: a ficha do associado consulta os vínculos pela rota
  `GET /api/v1/associados/{id}/vinculos-usina`, implementada no módulo de usinas.
- O vínculo guarda `associado_id` (titular da UC no vínculo). A titularidade da UC é imutável (não
  há transferência), então a cópia não diverge; ela permite contar associados distintos e listar
  vínculos por associado sem ler tabelas do módulo de associados.

## Concorrência

- Edição de fazenda e usina com versão otimista: versão antiga → 409 `CONFLITO_CONCORRENTE`.
- Vínculo: a linha da UC é travada primeiro (`SELECT ... FOR UPDATE OF u`, pela API pública), o que
  serializa criações e encerramentos da mesma UC; os vínculos da UC são então lidos com trava (estado
  atual, não o instantâneo da transação) para as checagens de vigente e sobreposição.
- No banco, `uc_vigente` (coluna gerada: `uc_id` só quando `fim` é nulo) tem índice único: no
  máximo um vínculo vigente por UC mesmo que alguma checagem falhe.
- Uma primeira versão travava só o intervalo do índice dos vínculos; com inserções simultâneas isso
  gerou deadlock no MySQL (coberto por teste). A trava da linha da UC eliminou o problema.

## Histórico

`historico_usinas` (somente inclusão) registra cadastro e alteração de fazenda e usina, criação e
encerramento de vínculo, e cadastro, edição, inativação e reativação de instituição: autor, instante UTC,
ação, referência (código e nome; para vínculos, UC, concessionária e titular), motivo do encerramento e campos
alterados. CEP e endereço registram só que mudaram; responsável e instituição entram pelo nome; tags e
estimativa, como texto ("Jan 1200 kWh; Fev 1100 kWh"). O histórico da fazenda inclui o das usinas dela. A ficha do associado mostra a lista de vínculos (vigentes e encerrados) com datas, motivo e
autores.

## Erros (Problem Details, campo `codigo`)

| Código | HTTP | Quando |
|---|---|---|
| `DADOS_INVALIDOS` | 400 | Campo ausente ou inválido (`campos`: campo → mensagem) |
| `VIGENCIA_INVALIDA` | 400 | Início futuro, fim antes do início ou futuro, sobreposição de vigência |
| `NOME_POSSIVEL_DUPLICIDADE` | 409 | Nome parecido; `existentes` lista os cadastros; reenviar com `confirmarNomeRepetido` |
| `UC_VINCULADA_A_OUTRA_USINA` | 409 | UC já tem vínculo vigente com outra usina (com `usinaAtual*` e `vigenteDesde`) |
| `VINCULO_JA_EXISTE` | 409 | UC já vinculada a esta usina |
| `UC_JA_VINCULADA` | 409 | Criação simultânea perdeu a corrida |
| `VINCULO_JA_ENCERRADO`, `CONFLITO_CONCORRENTE` | 409 | Encerramento repetido ou versão antiga |
| `TROCA_DE_INSTITUICAO_BLOQUEADA` | 409 | Troca de instituição com UC vinculada (vigente ou encerrada) à usina ou às usinas da fazenda |
| `INSTITUICAO_EM_USO` | 409 | Inativar instituição com fazenda ou usina ligada (`fazendas`, `usinasSemFazenda`) |
| `INSTITUICAO_JA_CADASTRADA` | 409 | Instituição com o mesmo nome |
| `INSTITUICAO_DEFINIDA_PELA_FAZENDA` | 422 | `instituicaoId` numa usina com `fazendaId` |
| `INSTITUICAO_OBRIGATORIA` | 422 | Usina sem `fazendaId` e sem `instituicaoId` (criação ou edição) |
| `USINA_NAO_ENCONTRADA`, `FAZENDA_NAO_ENCONTRADA`, `INSTITUICAO_NAO_ENCONTRADA`, `UC_NAO_ENCONTRADA`, `VINCULO_NAO_ENCONTRADO`, `ASSOCIADO_NAO_ENCONTRADO` | 404 | Recurso inexistente |
| `ACESSO_NEGADO` | 403 | Sem a permissão da rota |

Permissões por rota: [seguranca.md](seguranca.md#autorização).

## Pendências

- DP-01: campos obrigatórios definitivos de usina e fazenda; DP-05: distinção entre vínculo
  cadastral, previsão de alocação e rateio efetivo (nada disso foi implementado além do cadastral).
- Fuso de referência do negócio: "hoje" usa provisoriamente `America/Campo_Grande`
  (`emconta.negocio.fuso`).
- Seletor de fazenda no formulário de usina: busca e paginação no servidor (20 por página), a fazenda
  selecionada continua visível fora dos resultados; não há limite de quantidade de fazendas.
- Desativação de usina/fazenda e seu efeito sobre vínculos vigentes: sem regra; não implementado. Quando
  existir, a inativação de instituição passa a olhar só fazendas e usinas ativas.
- Instituição obrigatória (migration futura, depois do preenchimento) e o bloqueio da troca por cobranças e
  contratos, que entram quando esses módulos existirem.
- Situação operacional da UC (DP-08/DP-18), transferência de titularidade e múltiplos vínculos
  simultâneos: sem regra; bloqueados.
