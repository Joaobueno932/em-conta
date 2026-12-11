# Metas e comissões (M13)

O documento do projeto não traz regra de meta nem de comissão. As regras abaixo foram decididas pelo
responsável em 09/12/2026 e estão em [decisoes-provisorias.md](decisoes-provisorias.md). O que ficou
sem valor é um parâmetro vazio que bloqueia o cálculo, em vez de um número inventado.

Código: `comercial.nucleo.IndicadoresComerciais`, `MetasComerciais`, `Comissoes` e
`comercial.web.MetasComissoesController`. Tabelas: `V43__metas_comissoes.sql`.

## Indicadores

Catálogo fechado, só com dados que já existem. Cada indicador tem unidade, fórmula, fonte e o
instante do cálculo, e o detalhe lista os registros que compõem o total (RN-BI-01 e RN-BI-05). O mês é
recortado no fuso `America/Campo_Grande`.

| Indicador | Unidade | Fórmula | Pessoa |
| --- | --- | --- | --- |
| Contratos assinados | quantidade | contratos de adesão com todas as assinaturas no mês | vendedor atual do associado |
| Oportunidades convertidas | quantidade | oportunidades que viraram associado no mês | responsável da oportunidade |
| Taxa de conversão | % | convertidas ÷ encerradas no mês × 100 | responsável da oportunidade |
| Associados ativados | quantidade | 1ª cobrança emitida com valor > 0 no mês (provisório até o R2) | vendedor atual |
| Recebido na 1ª cobrança | R$ | principal pago da 1ª cobrança paga de cada associado, pela data da baixa | vendedor atual |
| Valor recebido | R$ | principal pago de todas as cobranças baixadas no mês | vendedor atual |
| Atendimentos encerrados | quantidade | ciclos encerrados no mês | responsável do atendimento |

"Principal pago" é o valor pago menos juros, multa e acréscimos.

## Metas

- Uma meta por alvo (equipe ou pessoa), indicador e mês. Meta em percentual vai até 100.
- No mês aberto, o realizado é calculado na hora da consulta.
- No mês fechado, vale a apuração congelada em `fechamento_comercial.apuracao`, e as metas não podem
  ser criadas, editadas nem excluídas (`409 MES_FECHADO`).
- A "Meta do mês" do Dashboard é a meta da equipe em "Recebido na 1ª cobrança".

## Comissão

O ciclo de vida de uma comissão:

```
           1ª cobrança emitida (valor > 0)
                       │
                       ▼
 sem vendedor ──► pendência SEM_VENDEDOR (nenhuma comissão)
                       │ com vendedor (gravado na comissão)
                       ▼
                   PREVISTA ── cobrança cancelada/renegociada/falha ──► DESCARTADA (oculta)
                       │ 1ª cobrança paga com principal > 0 e percentual definido
                       ▼
                   APURADA ── pagamento desfeito ou estorno manual ──► ESTORNADA
                       │ aprovação do mês (nunca a própria comissão)
                       ▼
                   APROVADA ─► PAGA (data e referência)
                       │ pagamento desfeito ou estorno manual
                       ▼
           AJUSTE negativo APURADO no 1º mês aberto, ligado à original
```

### Regras da comissão

- **Base:** principal pago da primeira cobrança paga do associado.
- **GDASH:** cobranças históricas do GDASH nunca geram comissão. Se a primeira fatura paga do cliente (pela data de
  pagamento, ou da baixa manual) foi do GDASH, o cliente nunca gera comissão; a prevista é descartada com esse
  motivo. Os indicadores contam o histórico do GDASH (filtro e detalhe por origem); as comissões não.
- **Percentual:** o do parâmetro `COMISSAO_PERCENTUAL`, que fica vazio até o responsável preencher.
  - O percentual usado fica gravado na comissão.
  - Alterar o parâmetro depois não recalcula as comissões já apuradas.
- **Valor:** base × percentual ÷ 100, arredondado em 2 casas (metade para cima).
- **Mês:** o mês da baixa ou, se esse mês já fechou, o primeiro mês aberto depois dele.
- **Uma comissão por associado:**
  - garantida pela coluna gerada `unica_chave`, com índice único: `N:<associado>` em toda comissão
    NORMAL fora das descartadas, e `A:<origem>` no ajuste;
  - a sincronização trava a linha do associado;
  - a comissão estornada continua sendo a comissão do associado: nenhuma outra nasce depois dela.
- **Sincronização:**
  - roda a cada pagamento confirmado (`CobrancaPaga`), na rotina periódica
    (`emconta.comissoes.sincronizacao-intervalo`, padrão 15 min) e pelo botão Reprocessar;
  - é idempotente.

### Aprovação e fechamento do mês

- **Aprovar o mês** aprova as comissões apuradas, exceto as do próprio aprovador. Essas continuam
  apuradas, à espera de outro administrador.
- **Fechamento:** quando não sobra nenhuma apurada, o mês fecha.
  - Ficam congeladas as comissões do mês e a apuração das metas.
  - Qualquer mudança posterior vira ajuste no mês aberto seguinte.
- **Estorno manual:**
  - exige motivo;
  - comissão prevista não pode ser estornada;
  - cada comissão tem no máximo um ajuste (`409 JA_ESTORNADA`).

## API

Pela matriz aprovada em 10/12/2026: `metas:consultar` com Administrador, Financeiro e Vendas; `metas:editar` e as
três de comissões (`comissoes:consultar`, `aprovar` e `pagar`), só com o Administrador. O vendedor ver as próprias
comissões depende de `comissoes:consultar-proprias`, ainda pendente ([seguranca.md](seguranca.md)).

| Rota | Permissão |
| --- | --- |
| `GET /api/v1/metas`, `/metas/indicadores`, `/metas/apuracao`, `/metas/apuracao/exportacao`, `/metas/indicadores/{indicador}/detalhe` | `metas:consultar` |
| `POST /api/v1/metas`, `PUT` e `DELETE /api/v1/metas/{id}` | `metas:editar` |
| `GET /api/v1/comissoes`, `/comissoes/{id}`, `/comissoes/resumo`, `/comissoes/exportacao`, `/comercial/resultado` | `comissoes:consultar` |
| `POST /api/v1/comissoes/aprovacao`, `/comissoes/sincronizacao`, `/comissoes/{id}/estorno` | `comissoes:aprovar` |
| `POST /api/v1/comissoes/{id}/pagamento` | `comissoes:pagar` |

As exportações em CSV usam ";" como separador e vírgula decimal, e se protegem contra fórmulas de
planilha, como as de cobranças.
