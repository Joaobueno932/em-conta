# Progresso das telas pelo MCP figma

Registro da regra "Cota do MCP" de `docs/fidelidade-figma.md`: o que já foi lido e construído e o
que falta, para a próxima rodada retomar sem repetir chamadas.

## 27/11/2026 — Associados: contratos, pendências, histórico e overlays

Cerca de 190 das 200 chamadas do dia foram usadas; a rodada parou aqui pela regra da cota. As
leituras estão no cache local `design/figma-cache/` (fora do Git), uma por nodeId; `0-1.md` tem a
árvore da página inteira, com os nodeIds de todos os quadros, inclusive os de Usinas.

Feito, com as lacunas de backend em `docs/lacunas-backend.md`:

| Seção do protótipo                               | Quadros                       | Onde está                                                                                       |
| ------------------------------------------------ | ----------------------------- | ----------------------------------------------------------------------------------------------- |
| 📄 Associados — Contratos                        | CT-01 a CT-09                 | `contratos/ContratosPage.vue`, `contratos/ContratoPage.vue`                                     |
| ✍️ Associados — Novo contrato                    | NC-01 a NC-08                 | `contratos/NovoContratoPage.vue`                                                                |
| ⚠️ Associados — Pendências cadastrais            | PC-01 a PC-11                 | `pendencias/PendenciasPage.vue`                                                                 |
| 🪟 Associados — Pendências: painéis de revisão   | RV-C, RV-D, RV-U, RV-X        | `pendencias/PainelRevisao.vue`                                                                  |
| 🪟 Associados — Pendências e histórico: overlays | OV-P01 a OV-P05, OV-H01 a H05 | `shared/components` (popover, chips, período, exportação) e as duas telas                       |
| 🕘 Associados — Histórico de alterações          | HA-01 a HA-08, DT-01 a DT-11  | `historico/HistoricoAlteracoesPage.vue`, `historico/PainelDetalheAlteracao.vue`                 |
| 🪟 Associados — Overlays (contratos)             | OV-C01 a OV-C13               | `contratos/MenuContrato.vue`, `contratos/Janela*.vue`, `shared/components/AvisosFlutuantes.vue` |

Os quadros OV-A01 a OV-A11 da mesma seção (filtros, importação e exportação de associados) não
fizeram parte desta rodada.

## Próxima rodada — Usinas (não iniciada)

Pedida em 27/11, mas a cota do dia acabou antes. `src/features/usinas` continua como estava. Há
quadros renderizados do PDF de 25/11 no scratchpad da sessão 08cda18d (`figma/quadros/⚡ Usinas — …`
e `🪟 Usinas — Overlays e painéis`), úteis como referência visual sem gastar cota; as medidas vêm do
MCP.

| Seção                            | Quadros (nodeId)                                                                                                                                                                                                                                                        |
| -------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| ⚡ Usinas — Listagem (199:41694) | UL-01 199:41695 · UL-02 199:42200 · UL-03 199:42578 · UL-04 199:42909 · UL-05 199:43314                                                                                                                                                                                 |
| ⚡ Usinas — Detalhe (199:43850)  | UV-01 199:43851 · UV-02 199:44343 · UV-03 199:44835 · UU-01 199:45232 · UU-02 199:45756 · UU-03 199:46107 · UU-04 199:46641 · UI-01 199:46990 · UI-02 199:47359 · UI-03 199:47784 · UI-04 199:48215 · UI-05 199:48644                                                   |
| 🪟 Usinas — Overlays (200:45556) | OV-U01 200:45557 · OV-U02 200:45611 · OV-U03 200:45617 · OV-U04 200:45653 · OV-U05 200:45699 · OV-U06 200:45723 · OV-U07 200:45822 · OV-U08 200:45925 · OV-U09 200:46027 · OV-U10 200:46095 · OV-U11 200:46149 · OV-U12 200:46197 · OV-U13 200:46249 · OV-U14 200:46273 |

Plano de chamadas (cerca de 25): `get_design_context` no conteúdo de UL-01, UV-01, UU-01, UI-01 e
UI-02 (os demais quadros de cada tela são estados: busca vazia, carregando, validação, falha, salvo,
lidos só nos nós que mudam); nos overlays, no nó do popover ou da janela (o mesmo componente de
OV-P01, OV-H04 e RV já está em `shared/components`), sem `get_metadata`, porque `0-1.md` já tem a
árvore.
