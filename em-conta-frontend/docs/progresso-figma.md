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

## 30/11/2026 — overlays de associados e módulo Usinas

Cerca de 25 das 200 chamadas do dia: `create_session`, 23 `get_design_context` e um
`download_assets` (o spinner branco, que o Figma exporta vazio). Nenhum `get_screenshot` nem
`get_metadata`: as referências visuais são os PNGs recortados de `design/figma-export/` por
`scripts/figma_render.py`, e os textos completos (toasts cortados no quadro) saem do próprio PDF. As
leituras estão em `design/figma-cache/<nodeId>.md` (resumos; os retornos grandes, inteiros).

| Seção do protótipo             | Quadros                                     | Onde está                                                                                                                 |
| ------------------------------ | ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| 🪟 Associados — Overlays       | OV-A01 a OV-A11, OV-C13                     | `AssociadosPage.vue`, `MenuAssociado.vue`, `importacao/`, `NovoAssociadoPage.vue`, `shared/components/JanelaDescarte.vue` |
| ⚡ Usinas — Listagem           | UL-01 a UL-05                               | `usinas/UsinasPage.vue`, `JanelaNovaUsina.vue`, `MenuUsina.vue`                                                           |
| ⚡ Usinas — Detalhe da usina   | UV-01 a UV-03, UU-01 a UU-04, UI-01 a UI-05 | `usinas/UsinaPage.vue`, `VisaoGeralUsina.vue`, `UsinaUcsAba.vue`, `InformacoesUsina.vue`                                  |
| 🪟 Usinas — Overlays e painéis | OV-U01 a OV-U14                             | os mesmos arquivos, `JanelaVincularUc.vue`, `PainelUc.vue`, `CampoFazenda.vue`, `CampoCidadeUf.vue`                       |

Quadros lidos só pelo PNG e pelo texto do PDF, sem `get_design_context` próprio, por repetirem
componentes já lidos: OV-A02 (dica do botão de filtros), OV-A09/OV-A10 (mesma janela de exportação de
OV-C09/OV-C10), UL-02 a UL-05, UV-02, UV-03, UU-02 a UU-04, UI-03 a UI-05, OV-U02, OV-U04, OV-U11,
OV-U13 e OV-U14. Capturas em `design/evidencias/associados-overlays/` e `design/evidencias/usinas/`.

Pendente para a próxima rodada: a listagem de associados (AS-01 a AS-12) ainda é a da rodada de 25/11
— só a barra e o menu da linha seguem AS-02; as colunas de usina, situação, pendências e responsável
dependem do backend. A tela de Fazendas não tem prancha e segue com o visual anterior.
