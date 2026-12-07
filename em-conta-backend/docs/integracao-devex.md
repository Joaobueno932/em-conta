# Integração Devex — Solução 360

Mapa da integração com a Solução 360 (Devex), usada para cobranças (boleto híbrido e Pix) desde o M12. O que
está marcado **a confirmar** segue a melhor leitura do que a Devex informou e precisa ser conferido na
homologação. A assinatura eletrônica continua fora daqui (`AssinaturaEletronica`, adaptador falso).

## Adaptadores

`PagamentosS360` (API pública de `integracoes`) tem dois adaptadores, escolhidos por `emconta.s360.provedor`:

| Provedor | Classe | Uso |
| --- | --- | --- |
| `FALSO` (padrão) | `Solucao360Falsa` | Em memória; nada sai da máquina. Registro do boleto assíncrono (conclui na consulta seguinte). Métodos de simulação para testes: `baixarTotal`, `baixarParcial`, `situacaoDoTitulo`, `proximoTituloSemResposta`, `proximoRegistroRecusado`, `indisponivel`. |
| `REAL` | `Solucao360Http` | `java.net.http`; não sobe sem a configuração obrigatória (a mensagem lista os nomes, nunca os valores). |

Comportamento do adaptador real:

- Login em `POST /api/v2/security/tokens` (cabeçalho `tenant`, corpo `{email, phoneNumber, password}`); token em
  memória. Diante de 401: renova em `POST /api/v2/security/tokens/refresh` (`{token, refreshToken}`) ou, sem
  renovação válida, entra de novo; repete a chamada uma vez.
- Toda chamada leva `Authorization: Bearer` e `tenant`.
- Envelope v1 `{isSuccess, notifications, message, data}` com `isSuccess = false` e erros v2 (4xx com `title` e
  `errors`) viram `FalhaS360` RECUSADA com as notificações.
- Conexão 5 s, resposta 20 s (configuráveis). Leitura (GET) repete uma vez em rede/5xx; escrita nunca repete —
  sem resposta é INCERTA e quem chama confere antes de tentar de novo.
- Logs: método, rota (sem a consulta, que pode ter CPF/CNPJ) e status. Nunca corpo, token, senha ou documento.

## Rotas usadas

| Uso | Rota | Observação |
| --- | --- | --- |
| Localizar PJ | `GET /api/v1/pessoas/pessoas-juridicas/consultar?cnpj=` | parâmetro **a confirmar** |
| Localizar PF | `GET /api/v1/pessoas/pessoas-fisicas/consultar?cpf=` | rota e parâmetro **a confirmar** |
| Criar PF | `POST /api/v1/pessoas/pessoas-fisicas/simplificado` | corpo `{nome, cpf, email, telefone}` **a confirmar** |
| Criar PJ | `POST /api/v1/pessoas/pessoas-juridicas` | corpo `{razaoSocial, nomeFantasia, cnpj, email, telefone}` **a confirmar** |
| Endereço | `POST /api/v1/pessoas/pessoas-enderecos` | corpo **a confirmar** |
| Título | `POST /api/v2/fin/titulos/avulso/outros` → `{id}` | corpo informado; ids numéricos vão como número, demais como texto (**a confirmar**) |
| Título | `GET /api/v1/financas/titulos/{id}` | campo `boleto` (id ou `{id}`, **a confirmar**) |
| Títulos da pessoa | `GET /api/v1/financas/titulos/pessoa/{codigo}` | recuperação da emissão incerta pelo `historico` |
| Boleto | `POST /api/v1/financas/boletos/criar` `{titulosIds, registrar: true}` | só envelope; registro assíncrono |
| Boleto | `GET /api/v1/financas/boletos/{id}` | inclui `valorJurosPago`, `valorMultaPago`, `valorDescontoPago`, `valorAcrescimoPago` |
| PDF | `GET /api/v1/financas/boletos/{id}/pdf` | |
| Cancelar boleto | `POST /api/v1/financas/boletos/cancelar` `{boletosIds}` | |
| Cancelar título | `POST /api/v1/financas/titulos/cancelar` | corpo `{titulosIds}` **a confirmar** |
| Vencimento | `POST /api/v1/financas/titulos/alterar-vencimento` | corpo `{tituloId, novaDataVencimento}` **a confirmar** |
| Link Pix | `POST /api/v1/financas/links-pagamento/pix` → `pixCopiaCola, pixTxId, linkValidoAte` | corpo **a confirmar** |
| Situação do Pix | `GET /api/v1/financas/links-pagamento/consultar-status-pix/{guid}` | valores **a confirmar** |

Exemplo de corpo do título (montado a partir dos campos informados; valores fictícios):

```json
{
  "empresaId": 1, "unidadeNegocioId": 2, "pessoaId": 77, "tipoTituloId": 3, "servicoFinanceiroId": 4,
  "formaPagamentoId": 5, "contaCorrenteId": 6, "convenioCobrancaId": 7, "dataVencimento": "2026-11-10",
  "historico": "COB-2610-0001 · Em Conta · competência 2026-10",
  "itens": [{ "produtoId": 8, "unidadeId": 9, "centroId": 10, "quantidade": 1, "valorUnitario": 254.93,
              "contaContabilId": 11, "contaOrcamentariaId": 12 }]
}
```

Existem também `/api/v1/financas/links-pagamento/cartao`, `/checkout/cartao` e `/maxipago` (cartão). **Fora do
escopo atual**: não há adaptador nem tela; as telas mostram o cartão como "fora do escopo atual".

## Códigos

- SituacaoBoleto: 0 EmAberto, 1 Baixado, 2 Cancelado, 3 BaixadoParcial, −1 PendenteGeracao.
- SituacaoTitulo: 0 EmAberto, 1 Baixado, 2 Cancelado, 3 BaixadoPorAcordo, 4 BaixadoParcialmente,
  102 BaixadoPorPrescricao, −2 BloqueadoPorAcordo, −1 Bloqueado.
- StatusCNAB: 0 NaoRemetido, 2 Registrado, 4 Baixado, 5 RegistradoOnline, 6 Cancelado, 7 SolicitadoRegistro,
  8 RegistroRecusado, 9 SolicitadoCancelamento, 10 CancelamentoRecusado, −1 PendenteGeracao.

O mapeamento para a situação da cobrança está em [cobrancas.md](cobrancas.md).

## Webhook

`POST /api/v1/integracoes/devex/webhook` (AppTrigger configurado pela Devex): público só nessa rota e método,
sem CSRF, fora do contrato OpenAPI. O corpo bruto (até 1 MB) é gravado em `webhook_devex` antes do 200;
repetido (mesmo SHA-256) não duplica. O processamento é assíncrono: procura ids de título ou boleto conhecidos
(`tituloId`, `boletoId`, `id` em `titulo`/`boleto`/`data`/raiz) e concilia consultando a Solução 360 — o
payload não é tratado como verdade. Sem id conhecido: IGNORADO; falha: FALHA. Eventos em
`GET /api/v1/integracoes/devex/eventos` e reprocessamento em `POST .../eventos/{id}/reprocessamento`
(`cobrancas:emitir`). A assinatura passa por `ValidadorAssinaturaDevex`, desligado (`Desligado`) até o esquema
ser definido.

O retorno principal é a consulta periódica (`emconta.cobrancas.consulta-intervalo`, padrão 10 min).

## Configuração

Variáveis de ambiente (ou arquivo local ignorado pelo Git), nunca no repositório: `S360_PROVEDOR`, `S360_URL`,
`S360_TENANT`, `S360_EMAIL`, `S360_TELEFONE`, `S360_SENHA`, `S360_EMPRESA_ID`, `S360_UNIDADE_NEGOCIO_ID`,
`S360_TIPO_TITULO_ID`, `S360_SERVICO_FINANCEIRO_ID`, `S360_FORMA_PAGAMENTO_ID`, `S360_CONTA_CORRENTE_ID`,
`S360_CONVENIO_COBRANCA_ID`, `S360_PRODUTO_ID`, `S360_UNIDADE_ID`, `S360_CENTRO_ID`, `S360_CONTA_CONTABIL_ID`,
`S360_CONTA_ORCAMENTARIA_ID`, `S360_TIMEOUT_CONEXAO`, `S360_TIMEOUT_RESPOSTA`, `COBRANCAS_CONSULTA_INTERVALO`.

## Pendências com a Devex

- Tenant, usuário de serviço e URL de homologação.
- Ids de empresa, unidade de negócio, tipo de título, serviço financeiro, forma de pagamento, conta corrente,
  convênio, produto, unidade, centro, conta contábil e orçamentária (e se são números ou GUIDs).
- Se o boleto sempre traz Pix (híbrido) ou depende do convênio.
- Eventos, payload e assinatura do webhook.
- Se juros, multa e desconto ficam no convênio (decisão provisória) ou no título.
- Corpos das rotas marcadas "a confirmar" e o formato do campo `boleto` do título.

## Testes

- `Solucao360HttpTests`: servidor HTTP controlado — tenant e Bearer, campos do título, renovação diante de 401,
  envelope recusado e erro v2, escrita sem resposta (incerta, sem repetir), leitura repetida uma vez, valores
  pagos do boleto, configuração ausente sem vazar valores.
- `CobrancasIntegrationTests`: fluxo completo com o adaptador falso (ver [cobrancas.md](cobrancas.md)).
