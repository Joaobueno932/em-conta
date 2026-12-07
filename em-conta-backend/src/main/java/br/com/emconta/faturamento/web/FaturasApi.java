package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.faturamento.faturas.DadosFatura;
import br.com.emconta.faturamento.faturas.Faturas.Origem;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * DTOs HTTP das faturas da concessionária. Os limites aqui só barram entradas abusivas; as regras ficam
 * no domínio, com mensagem por campo. Valores monetários em reais; energia em kWh.
 */
final class FaturasApi {

    private FaturasApi() {}

    @Schema(name = "ConfirmacaoFaturaRequest", description = "Dados conferidos no documento original")
    record ConfirmacaoRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão da importação lida") @NotNull
            Long versao,

            @Schema(requiredMode = REQUIRED, description = "Mês de referência (AAAA-MM)", example = "2026-09")
            @Size(max = 20)
            String competencia,

            @Schema(requiredMode = REQUIRED, description = "Valor da conta da concessionária (R$)")
            BigDecimal valorConta,

            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,

            @Schema(description = "Consumo (kWh); ausente quando não consta no documento")
            BigDecimal consumoKwh,

            @Schema(description = "Energia compensada (kWh); ausente quando não consta (não é zero)")
            BigDecimal energiaCompensadaKwh,

            @Schema(description = "Tarifa (R$/kWh, até 6 casas): preço unitário com tributos do consumo")
            BigDecimal tarifaKwh) {

        DadosFatura dados() {
            return DadosFatura.informados(
                    competencia,
                    valorConta,
                    vencimento,
                    leituraInicio,
                    leituraFim,
                    consumoKwh,
                    energiaCompensadaKwh,
                    tarifaKwh);
        }
    }

    @Schema(name = "IdentificacaoUcRequest", description = "UC como impressa no original da fatura")
    record IdentificacaoUcRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @Size(max = 100)
            String ucImpressa) {}

    @Schema(name = "IdentificacaoUc", description = "UC informada manualmente, por quem e quando")
    record IdentificacaoUcResponse(
            @Schema(requiredMode = REQUIRED) String ucInformada,
            @Schema(requiredMode = REQUIRED) AutorResponse informadaPor,
            @Schema(requiredMode = REQUIRED) Instant informadaEm) {}

    @Schema(name = "DescarteImportacaoRequest")
    record DescarteRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Size(max = 2000) String motivo) {}

    @Schema(name = "AutorFatura")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "UcDaFatura", description = "UC da rota (o documento do titular não é exposto)")
    record UcResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) String numero,
            @Schema(requiredMode = REQUIRED) String concessionariaNome,
            String denominacao) {}

    @Schema(name = "DadosFatura", description = "Campos da fatura; ausente = não identificado (nunca zero)")
    record DadosResponse(
            @Schema(example = "2026-09") String competencia,
            BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh,

            @Schema(description = "Preço unitário com tributos do consumo (R$/kWh); ausente = não identificado")
            BigDecimal tarifaKwh) {

        static DadosResponse de(DadosFatura dados) {
            if (dados == null) {
                return null;
            }
            return new DadosResponse(
                    dados.competencia() == null ? null : dados.competencia().toString(),
                    dados.valorConta(),
                    dados.vencimento(),
                    dados.leituraInicio(),
                    dados.leituraFim(),
                    dados.consumoKwh(),
                    dados.energiaCompensadaKwh(),
                    dados.tarifaKwh());
        }
    }

    @Schema(name = "FaturaConcessionaria", description = "Fatura registrada para a UC e a competência")
    record FaturaResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "FAT-2609-0001")
            String identificador,

            @Schema(requiredMode = REQUIRED) DadosResponse dados,

            @Schema(requiredMode = REQUIRED, description = "Origem de cada campo (campo → origem)")
            Map<String, Origem> origem,

            @Schema(description = "Ausente na inserção manual")
            Long importacaoId,

            @Schema(description = "Ausente na inserção manual")
            String nomeArquivo,

            @Schema(requiredMode = REQUIRED) Instant registradaEm,
            @Schema(requiredMode = REQUIRED) AutorResponse registradaPor,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ARQUIVO", "MANUAL"})
            String origemRegistro,

            @Schema(requiredMode = REQUIRED, description = "1 = primeira via; 2 ou mais = segunda via")
            int versaoDocumento,

            @Schema(requiredMode = REQUIRED, description = "Falso: substituída por uma segunda via")
            boolean vigente,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"PENDENTE", "CONFERIDA"})
            String conferencia,

            Instant conferidaEm,
            AutorResponse conferidaPor,

            @Schema(requiredMode = REQUIRED, description = "Versão do registro, para a conferência")
            long versao) {}

    @Schema(name = "VersaoImportacaoRequest")
    record VersaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao) {}

    @Schema(name = "FaturaManualRequest", description = "Fatura digitada numa UC cadastrada, sem arquivo")
    record ManualRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long ucId,

            @Schema(requiredMode = REQUIRED, example = "2026-09") @Size(max = 20)
            String competencia,

            @Schema(requiredMode = REQUIRED) BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,

            @Schema(description = "Sem ela, a conferência fica pendente (não vira zero)")
            BigDecimal energiaCompensadaKwh,

            @Schema(description = "Tarifa (R$/kWh, até 6 casas); opcional")
            BigDecimal tarifaKwh) {

        DadosFatura dados() {
            return DadosFatura.informados(
                    competencia,
                    valorConta,
                    vencimento,
                    leituraInicio,
                    leituraFim,
                    consumoKwh,
                    energiaCompensadaKwh,
                    tarifaKwh);
        }
    }

    @Schema(name = "ImportacaoFaturaResumo")
    record ImportacaoResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"AGUARDANDO_CONFERENCIA", "EM_CONFLITO", "CONFIRMADA", "DESCARTADA"})
            String situacao,

            @Schema(requiredMode = REQUIRED) String nomeArquivo,
            @Schema(requiredMode = REQUIRED) long tamanho,
            @Schema(requiredMode = REQUIRED) int paginas,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "Conferência pelo campo Número da UC da fatura: ENCONTRADA (corresponde),"
                            + " NAO_ENCONTRADA (traz outra UC) ou NAO_IDENTIFICADA (campo não lido; não registra)",
                    allowableValues = {"ENCONTRADA", "NAO_ENCONTRADA", "NAO_IDENTIFICADA"})
            String ucNoDocumento,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "A UC não foi lida no campo da fatura e foi informada e conferida pelo operador")
            boolean ucInformadaManualmente,

            Long faturaId,
            Long faturaConflitoId,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor) {}

    @Schema(name = "FaturasDaUc")
    record FaturasDaUcResponse(
            @Schema(requiredMode = REQUIRED) UcResponse uc,
            @Schema(requiredMode = REQUIRED) List<FaturaResponse> faturas,
            @Schema(requiredMode = REQUIRED) List<ImportacaoResumoResponse> importacoes) {}

    @Schema(name = "DivergenciaFatura", description = "Campo em que a importação difere da fatura registrada")
    record DivergenciaResponse(
            @Schema(requiredMode = REQUIRED) String campo,

            @Schema(description = "Valor canônico na fatura registrada; ausente = não identificado")
            String existente,

            @Schema(description = "Valor canônico nesta importação; ausente = não identificado")
            String importado) {}

    @Schema(name = "EventoImportacaoFatura")
    record EventoResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {
                        "IMPORTADA",
                        "ARQUIVO_REENVIADO",
                        "UC_IDENTIFICADA_MANUALMENTE",
                        "CONFLITO_DETECTADO",
                        "FATURA_REGISTRADA",
                        "DESCARTADA",
                        "REPROCESSADA",
                        "SEGUNDA_VIA_REGISTRADA"
                    })
            String tipo,

            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse autor) {}

    @Schema(name = "ImportacaoFatura", description = "Importação com o resultado da leitura, para a conferência")
    record ImportacaoResponse(
            @Schema(requiredMode = REQUIRED) ImportacaoResumoResponse resumo,
            @Schema(requiredMode = REQUIRED) long versao,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "ENERGISA_MS_DANF3E: campos extraídos do layout comprovado;"
                            + " LAYOUT_NAO_HOMOLOGADO: nada extraído e a UC não pode ser conferida",
                    allowableValues = {"LAYOUT_NAO_HOMOLOGADO", "ENERGISA_MS_DANF3E"})
            String leitura,

            @Schema(description = "Campo Número da UC como impresso na fatura (ausente quando não lido)")
            String ucDocumento,

            @Schema(description = "Identificação manual da UC (quando o campo não foi lido)")
            IdentificacaoUcResponse identificacaoUc,

            @Schema(requiredMode = REQUIRED) DadosResponse dadosExtraidos,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "Campos não preenchidos por ambiguidade ou formato não reconhecido (campo → motivo)")
            Map<String, String> pendencias,

            @Schema(description = "Dados enviados na última confirmação (registrada ou em conflito)")
            DadosResponse dadosConferidos,

            @Schema(description = "Fatura registrada por esta importação")
            FaturaResponse fatura,

            @Schema(description = "Fatura já registrada para a mesma UC e competência (EM_CONFLITO)")
            FaturaResponse faturaEmConflito,

            @Schema(requiredMode = REQUIRED) List<DivergenciaResponse> divergencias,
            String motivoDescarte,
            Instant encerradoEm,
            AutorResponse encerradoPor,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos) {}

    @Schema(name = "ImportacaoFaturaEnviada")
    record ImportacaoEnviadaResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    description = "true: o mesmo arquivo já estava em aberto nesta UC e nada foi duplicado")
            boolean repetida,

            @Schema(requiredMode = REQUIRED) ImportacaoResponse importacao) {}
}
