# Importação do GDASH

Comando do backend que importa os **clientes** (associados ou oportunidades do funil) e as **cobranças**
(históricas, somente leitura) exportados do GDASH, e o comando de **modelo comercial em lote**. Os dois passam
pelos serviços do sistema (validações, histórico, pendências), nunca por SQL direto, e rodam igual em local,
homologação e produção: muda só o banco (`.env` / variáveis `DB_*`).

> **Dados reais ficam fora do repositório.** As planilhas e os relatórios gerados contêm dados pessoais: guarde-os
> numa pasta fora do projeto (ex.: `C:\gdash\`), nunca copie para dentro do repositório, nunca anexe a issues,
> PRs ou logs. Os testes do projeto usam só planilhas sintéticas geradas no próprio teste.

## Como funciona

- **Simulação é o padrão.** Cada linha roda na própria transação e, na simulação, toda transação é desfeita: nada
  fica gravado (nem usuários, nem associados, nem a execução). Na simulação os vendedores que ainda não existem
  não são criados; as linhas seguem sem vendedor e o resumo conta quantos seriam criados.
- **Gravar** só com `--emconta.importacao.gravar=true`. A execução fica registrada em `importacao_gdash` (autor,
  início, fim e contagens).
- **Idempotente** pelo id do GDASH (`GDASH_ID` nos clientes, `Id da cobrança` nas cobranças): rodar de novo
  atualiza o que mudou e marca o resto como "sem mudança"; nunca duplica.
- Todo associado importado fica com `gdash_id`, `importado_gdash_em`, `situacao_gdash` (texto original) e um
  evento **"Importado do GDASH"** no histórico. Oportunidades ficam com origem `GDASH`; cobranças, na tabela
  própria `cobranca_gdash`, com evento de importação.
- **Relatório**: na pasta de saída, `gdash-<data>-<modo>-relatorio.csv` (uma linha por ocorrência: planilha,
  linha, id do GDASH, resultado e motivo) e `...-resumo.txt` (contagens e motivos agrupados). No console saem só
  as contagens e o caminho dos arquivos.

### Ordem sugerida

1. Cadastre antes, pelas telas, as **instituições** (coluna `Investidor`: SEMAPA, ADILSON, FIEMS, VISTA GESTÃO) e
   as **usinas** (coluna `Usina` / `Nome da usina`). O importador **não cria** usina nem instituição: o que não
   existir vai para o relatório e o campo fica vazio.
2. Rode a **simulação** com as duas planilhas e leia o resumo e o CSV.
3. Corrija o que for de cadastro (usinas, instituições) e repita a simulação até o relatório ficar aceitável.
4. Rode a **gravação**.
5. Depois, se for o caso, rode o **modelo comercial em lote**.

## Parâmetros

| Parâmetro | Obrigatório | Descrição |
|-----------|-------------|-----------|
| `--spring.profiles.active=<ambiente>,importar-gdash` | sim | Perfil do comando (sem servidor HTTP e sem agendamentos) |
| `--emconta.importacao.clientes=<arquivo.xlsx>` | um dos dois | Planilha de clientes (aba `Clientes`) |
| `--emconta.importacao.cobrancas=<arquivo.xlsx>` | um dos dois | Planilha de cobranças (aba `Cobranças`) |
| `--emconta.importacao.saida=<pasta>` | sim | Pasta do relatório, **fora do repositório** |
| `--emconta.importacao.autor=<e-mail>` | sim | E-mail de um usuário do sistema: autor dos registros e do histórico |
| `--emconta.importacao.gravar=true` | não | Grava. Sem ele, simulação |

Com as duas planilhas na mesma execução, os clientes entram primeiro e as cobranças se ligam a eles pelo
`Id do cliente`.

## Local

Com o Compose do projeto no ar (`docker compose up -d --wait`, na pasta `infra`) e a imagem `em-conta-backend`
construída. O projeto do Compose se chama `em-conta`, por isso a rede é `em-conta_default` (confira com
`docker network ls`). O banco local precisa estar com todas as migrações aplicadas (suba o backend uma vez antes):

```powershell
# Simulação (padrão)
docker run --rm --network em-conta_default `
  -v "C:\gdash:/dados:ro" -v "C:\gdash\relatorios:/saida" `
  -e SPRING_PROFILES_ACTIVE=local,importar-gdash -e DB_HOST=mysql -e DB_PORT=3306 `
  em-conta-backend `
  --emconta.importacao.clientes="/dados/Clientes.xlsx" `
  --emconta.importacao.cobrancas="/dados/Cobrancas.xlsx" `
  --emconta.importacao.saida=/saida `
  --emconta.importacao.autor=voce@exemplo.com.br

# Gravação: o mesmo comando com
  --emconta.importacao.gravar=true
```

Com JDK local (o jar em `target\`):

```powershell
java -jar target\em-conta-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=local,importar-gdash `
  --emconta.importacao.clientes="C:\gdash\Clientes.xlsx" `
  --emconta.importacao.cobrancas="C:\gdash\Cobrancas.xlsx" `
  --emconta.importacao.saida="C:\gdash\relatorios" `
  --emconta.importacao.autor=voce@exemplo.com.br
```

## Homologação e produção

Mesmo comando, com a imagem do ambiente e as variáveis do banco do ambiente (as do `.env` do servidor), **sem** o
perfil `local`:

```bash
docker run --rm --env-file .env \
  -v /caminho/seguro/gdash:/dados:ro -v /caminho/seguro/gdash/relatorios:/saida \
  -e SPRING_PROFILES_ACTIVE=importar-gdash \
  <imagem-do-backend> \
  --emconta.importacao.clientes=/dados/Clientes.xlsx \
  --emconta.importacao.cobrancas=/dados/Cobrancas.xlsx \
  --emconta.importacao.saida=/saida \
  --emconta.importacao.autor=pessoa@exemplo.com.br
```

Rode a simulação no ambiente antes de gravar (o resultado depende das usinas e instituições cadastradas lá). Faça
backup do banco antes da gravação em produção. Ao terminar, apague as planilhas e os relatórios do servidor.

## Modelo comercial em lote

Planilha `.xlsx` (primeira aba) ou `.csv` com `;` ou `,`, com as colunas `CPF/CNPJ` e `Modelo` (`Associação`,
`Locação`, `Autoconsumo`, `Varejo`). Passa pelo cadastro (histórico; locação exige que as usinas do associado não
tenham outro cliente). Documento repetido no arquivo, sem associado ou com modelo desconhecido vai para o relatório.

```powershell
docker run --rm --network em-conta_default `
  -v "C:\gdash:/dados:ro" -v "C:\gdash\relatorios:/saida" `
  -e SPRING_PROFILES_ACTIVE=local,importar-modelo-comercial -e DB_HOST=mysql -e DB_PORT=3306 `
  em-conta-backend `
  --emconta.importacao.modelos="/dados/modelos.csv" `
  --emconta.importacao.saida=/saida `
  --emconta.importacao.autor=voce@exemplo.com.br
# + --emconta.importacao.gravar=true para gravar
```

## Classificação tarifária das UCs

A exportação de clientes do GDASH não traz a classificação tarifária, e a cobrança não é emitida para UC sem ela.
Planilha `.xlsx` (primeira aba) ou `.csv` com `;` ou `,`, com as colunas `Número da UC` e `Classificação` (`B1`,
`B2`, `B3`, `B4` ou `MT`; aceita o código seguido da descrição, como "B1 — Residencial", e "Média tensão").
Simula por padrão; grava com `gravar=true`. Cada alteração entra no histórico do associado. UC desconhecida,
repetida no arquivo ou com classificação inválida vai para o relatório (`classificacao-uc-*`). Contadores:
`classificacoes.atualizado`, `classificacoes.sem_mudanca`, `classificacoes.recusadas`.

```powershell
docker run --rm --network em-conta_default `
  -v "C:\gdash:/dados:ro" -v "C:\gdash\relatorios:/saida" `
  -e SPRING_PROFILES_ACTIVE=local,importar-classificacao-uc -e DB_HOST=mysql -e DB_PORT=3306 `
  em-conta-backend `
  --emconta.importacao.classificacoes="/dados/classificacoes.csv" `
  --emconta.importacao.saida=/saida `
  --emconta.importacao.autor=voce@exemplo.com.br
# + --emconta.importacao.gravar=true para gravar
```

Se a importação do GDASH trouxer uma coluna de classificação (`Classificação`, `Classificação tarifária`,
`Classificação da UC` ou `Classe tarifária`), ela preenche só a UC vazia; diferente da cadastrada vira aviso e não
sobrescreve. Na tela, Cobranças › Gerar em lote tem o filtro "Só UCs sem classificação tarifária".

## Mapeamento

### STATUS DO CLIENTE (decisão de 10/12/2026)

| GDASH | Sistema |
|-------|---------|
| ATIVO | Associado **Ativo** |
| COMPENSAÇÃO DE CRÉDITOS | **Ativo** + tag "Compensação de créditos" (status original guardado) |
| DESCADASTRAR | **Ativo** + marca "Descadastrar" (abre pendência do rateio; sai quando o associado fica Inativo) |
| CADASTRADO, CADASTRAR NO RATEIO | **Aguardando ativação** |
| LOCAÇÃO | **Ativo** com modelo comercial Locação |
| BENEMÉRITO | **Benemérito**: nunca cobrado, sem rateio (UC não é vinculada à usina), sem comissão |
| INATIVO, UC INATIVA | **Inativo** (UC não é vinculada à usina) |
| EM NEGOCIAÇÃO | Oportunidade na etapa Negociação |
| LP NOVO | Oportunidade na etapa Oportunidade |
| PENDENTE ASSINATURA | Oportunidade "Pendente assinatura", marcada "importado do GDASH, sem contrato no sistema"; o contrato pode ser gerado e ligado depois |
| PERDIDO | Oportunidade perdida, com o motivo de "Motivo do Cancelamento/Perda" |
| GERADORA | Não importado (relatório: ignorado) |
| vazio ou outro | Relatório (recusado) |

### Clientes

| Coluna | Destino / regra |
|--------|-----------------|
| GDASH_ID | `associado.gdash_id` / `oportunidade.gdash_id` (chave da idempotência) |
| CNPJ/CPF | Só dígitos, validado; PF/PJ pelo tamanho. Inválido, repetido na planilha (todas as linhas) ou já cadastrado em associado não importado → relatório |
| Nome/Razão Social | Nome |
| Email, E-mails secundários, Telefone | Contatos (e-mail ou telefone inválido é descartado com aviso). Na reimportação só acrescenta, nunca remove |
| Número do Cliente | Número da UC (ENERGISA MS). UC repetida na planilha ou de outro associado → relatório, cliente sem a UC. Sem adivinhar: número que não seja só dígitos com `. - /` e espaço (ex.: `RRX`) ou várias UCs na célula (separadas por `*`, `;`, `,`, `\|`, quebra de linha ou " e ") → relatório, cliente sem a UC |
| Nº da Instalação, Consumo médio (kWh), Ligação | Campos da UC |
| Usina | Vínculo da UC com a usina pelo nome (sem acento/maiúscula). Inexistente ou com nome repetido no sistema → relatório. Início do vínculo: data de ativação, senão assinatura, senão captação. Várias usinas na célula (separadas por `,` `;` `/` `+` ou " e "): **LOCAÇÃO** vincula a UC a todas; a usina que já tiver outro associado vai para o relatório e só ela fica sem vínculo. **Outro status**: nenhum vínculo, relatório "Várias usinas: informar a UC de cada usina" |
| Investidor | `associado.instituicao_id` pelo nome; inexistente → relatório, campo vazio |
| Desconto Percentual (%) | `associado.desconto_percentual` (usado no cálculo do M12; vazio usa o parâmetro global) |
| FINANCEIRO, DATA DE NEGATIVAÇÃO | Marcas de negativação (SCPC, PROTESTO, COBRANÇA JUDICIAL) e data, com histórico |
| Rua, Nº da residência, Complemento, Bairro, CEP, Cidade | Endereço. Cidade "Nome, UF, Brasil". CEP com 8 dígitos; outro tamanho (inclusive 7) **não é corrigido**: aviso no relatório, CEP vazio. Endereço incompleto abre a pendência DP-12 |
| Data de Nascimento, Gênero, Estado Civil, Nacionalidade, Naturalidade | Dados pessoais (só PF). "CNPJ" nesses campos é ignorado |
| (Cliente CNPJ) Nome / CPF Representante legal | `representante_nome` / `representante_cpf` (CPF inválido → aviso) |
| Data de Captação, Data de assinatura, Data de Ativação | `captado_em`, `assinado_em`, `ativado_em` |
| Origem do Contato | Prospecção ativa/passiva → Prospecção comercial; Indicação… → Indicação; LP… → LP NOVO; o resto → Outro. Texto original em `origem_detalhe` |
| Motivo do Cancelamento/Perda, Assinatura do Cancelamento | `motivo_saida`, `saida_assinada_em` (e o motivo da oportunidade perdida) |
| Responsável ("Nome - email") | Vendedor: usuário pelo e-mail; se não existe, é criado **CONVIDADO, sem senha, sem perfil e sem convite enviado** (pode ser convidado depois pela tela de usuários). Vazio ou "Em Conta" → sem vendedor + pendência "sem vendedor" |
| RM Responsável | Conferência do nome do responsável; divergência → aviso (o vendedor fica pelo e-mail) |
| Tags | Tags do associado (criadas se não existem) |
| Email para cadastro na concessionária | Só referência (`email_concessionaria`); nunca usado para envio |
| Valor Fatura Locação | Informativo (`valor_fatura_locacao`); **não** define o modelo comercial |
| Aditivo | Registrado no evento de importação do histórico |
| Senha para desbloqueio de faturas | **Ignorada** (não importada; registrado no resumo) |
| Status, Enviar Email, Negócio | Não usados |

### Cobranças

| Coluna | Destino / regra |
|--------|-----------------|
| Id da cobrança | `cobranca_gdash.gdash_id` (chave) |
| Id do cliente | Associado importado com esse GDASH_ID; sem associado → relatório |
| Instalações → Instalações (novo número) → Número do cliente | UC do associado (pelo número da UC ou nº da instalação, ignorando pontuação); sem UC → aviso, cobrança sem UC |
| Mes de referência | Competência |
| Status | Pago → Paga; Vencido → Vencida; Aguardando pagamento → Aguardando pagamento |
| Datas de vencimento e pagamento, código de barras, valores (total, pago, multas/juros, desconto, fatura da concessionária, outros valores SPE), consumo compensado, nome da usina, empresa, id da transação, URL, datas de criação e atualização | Campos da cobrança histórica |
| Comissão | Ignorada (cobrança do GDASH nunca gera comissão) |

Mais de uma cobrança do mesmo cliente no mesmo mês é aceita (a chave é o id) e listada no relatório como INFO.

## Depois da importação

- **Cobranças em aberto do GDASH** (vencidas ou aguardando pagamento) continuam históricas. O financeiro acompanha
  pela tela Financeiro → Cobranças do GDASH (filtros e exportação) e registra a **baixa manual** quando o
  pagamento for confirmado (permissão `cobrancas-gdash:baixar`, do Financeiro e do Administrador; a baixa entra no relatório de revisão do
  administrador). A reimportação atualiza
  os dados, mas não desfaz a baixa manual; se a planilha disser "não paga" para uma cobrança baixada
  manualmente, a baixa prevalece e o caso aparece no relatório.
- **Mudanças na reimportação** (14/12/2026): quando a reimportação muda o **vencimento**, o **valor total**, o
  **valor pago** ou a **situação** de uma cobrança histórica:
  - cada mudança vira um evento `ALTERACAO_IMPORTADA` da própria cobrança (`cobranca_gdash_evento`, V52). O evento
    guarda o campo, o valor anterior, o novo e a data da importação, e aparece na trilha da cobrança na tela;
  - o relatório da importação lista cada mudança com o resultado `MUDANCA` ("Vencimento: 2026-03-10 → 2026-03-15"),
    no CSV e no resumo, com as contagens `cobrancas.mudancas.<campo>`;
  - a simulação também lista as mudanças, sem gravar nada;
  - os indicadores de inadimplência não mudam.
- O sistema **não emite** nova cobrança para a mesma UC e competência de uma cobrança do GDASH.
- **Comissão**: paga só na primeira fatura paga do cliente, pela data de pagamento. Se a primeira fatura paga foi
  do GDASH, o cliente nunca gera comissão.
- **Ativação**: o associado passa de "Aguardando ativação" para "Ativo" na primeira cobrança emitida pelo
  Em Conta. Os indicadores contam o histórico do GDASH (filtro por origem); as comissões não.
- Os vendedores criados aparecem em Usuários como convidados sem perfil: conceda o perfil e reenvie o convite
  quando a pessoa for usar o sistema.

## Problemas comuns

| Sintoma | Causa |
|---------|-------|
| "Informe --emconta.importacao.saida" / "autor" | Parâmetro obrigatório ausente |
| "Nenhum usuário com o e-mail informado" | O autor precisa ser um usuário existente |
| Muitas linhas "Usina não cadastrada" | Cadastre as usinas com o mesmo nome do GDASH e rode de novo |
| Linha "Erro inesperado: <tipo>" | Falha não prevista; só o tipo vai para o relatório (a mensagem pode ter dados da linha). Rode de novo com a linha isolada e abra um chamado sem anexar dados reais |
