# Progresso das telas pelo MCP figma

Registro da regra "Cota do MCP" de `docs/fidelidade-figma.md`: o que já foi lido e construído e o
que falta, para a próxima rodada retomar sem repetir chamadas.

## 27/11/2026 — Associados: contratos, pendências e histórico

Cerca de 180 das 200 chamadas do dia foram usadas. As leituras estão no cache local
`design/figma-cache/` (fora do Git), uma por nodeId.

Feito, com as lacunas de backend em `docs/lacunas-backend.md`:

| Seção do protótipo                               | Quadros                       | Onde está                                                                       |
| ------------------------------------------------ | ----------------------------- | ------------------------------------------------------------------------------- |
| 📄 Associados — Contratos                        | CT-01 a CT-09                 | `contratos/ContratosPage.vue`, `contratos/ContratoPage.vue`                     |
| ✍️ Associados — Novo contrato                    | NC-01 a NC-08                 | `contratos/NovoContratoPage.vue`                                                |
| ⚠️ Associados — Pendências cadastrais            | PC-01 a PC-11                 | `pendencias/PendenciasPage.vue`                                                 |
| 🪟 Associados — Pendências: painéis de revisão   | RV-C, RV-D, RV-U, RV-X        | `pendencias/PainelRevisao.vue`                                                  |
| 🪟 Associados — Pendências e histórico: overlays | OV-P01 a OV-P05, OV-H01 a H05 | `shared/components` (popover, chips, período, exportação) e as duas telas       |
| 🕘 Associados — Histórico de alterações          | HA-01 a HA-08, DT-01 a DT-11  | `historico/HistoricoAlteracoesPage.vue`, `historico/PainelDetalheAlteracao.vue` |

Falta, fora das seções pedidas nesta rodada:

- "🪟 Associados — Overlays" (OV-C01 a OV-C13, nó 80:13749): filtros, menu da linha, exportação,
  visualização do documento e cancelamento de Contratos. Os botões que os abririam já estão nas
  telas, sem ação.
- Pares de comparação em `design/evidencias/<módulo>/comparacao` para os quadros do histórico; as
  capturas desta rodada foram conferidas contra as imagens do cache, uma a uma.
