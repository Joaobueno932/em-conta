package br.com.emconta.usinas.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.usinas.cadastro.ComplementoUsina;
import br.com.emconta.usinas.cadastro.ComplementoUsina.EnergiaMes;
import br.com.emconta.usinas.cadastro.ConsultaUsinas;
import br.com.emconta.usinas.cadastro.DadosFazenda;
import br.com.emconta.usinas.cadastro.DadosUsina;
import br.com.emconta.usinas.cadastro.FonteEstimativa;
import br.com.emconta.usinas.cadastro.HistoricoUsinas;
import br.com.emconta.usinas.cadastro.Instituicao;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * DTOs HTTP de instituições, fazendas, usinas e vínculos. Os limites aqui só barram entradas abusivas; as regras
 * ficam no domínio, com mensagem por campo. Nenhum dado energético medido é exposto: a estimativa mensal é
 * cadastral e sai identificada como tal.
 */
final class UsinasApi {

    private UsinasApi() {}

    private static final int BRUTO = 1000;

    private static final String DESCRICAO_INSTITUICAO_FAZENDA =
            "Instituição (investidor) da fazenda; as usinas dela a herdam. Opcional enquanto houver fazendas sem";
    private static final String DESCRICAO_INSTITUICAO_USINA =
            "Obrigatória sem fazendaId (422 INSTITUICAO_OBRIGATORIA); com fazendaId, 422"
                    + " INSTITUICAO_DEFINIDA_PELA_FAZENDA";

    @Schema(name = "FazendaRequest")
    record FazendaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Size(max = BRUTO) String cidade,
            @Size(max = 10) String uf,
            @Size(max = BRUTO) String observacoes,

            @Schema(description = DESCRICAO_INSTITUICAO_FAZENDA)
            Long instituicaoId,

            @Schema(description = "true para salvar mesmo com aviso NOME_POSSIVEL_DUPLICIDADE")
            Boolean confirmarNomeRepetido) {

        DadosFazenda dados() {
            return new DadosFazenda(nome, cidade, uf, observacoes, instituicaoId);
        }
    }

    @Schema(name = "EdicaoFazendaRequest")
    record EdicaoFazendaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Size(max = BRUTO) String cidade,
            @Size(max = 10) String uf,
            @Size(max = BRUTO) String observacoes,

            @Schema(description = DESCRICAO_INSTITUICAO_FAZENDA + "; trocar exige usinas sem UC vinculada")
            Long instituicaoId,

            Boolean confirmarNomeRepetido) {

        DadosFazenda dados() {
            return new DadosFazenda(nome, cidade, uf, observacoes, instituicaoId);
        }
    }

    @Schema(name = "CoordenadasUsina", description = "Graus decimais (WGS 84), arredondados a 6 casas")
    record CoordenadasDto(
            @Schema(requiredMode = REQUIRED, example = "-20.4697")
            BigDecimal latitude,

            @Schema(requiredMode = REQUIRED, example = "-54.6201")
            BigDecimal longitude) {}

    @Schema(name = "EnergiaMesUsina", description = "Energia estimada de um mês do ano")
    record EnergiaMesDto(
            @Schema(requiredMode = REQUIRED, minimum = "1", maximum = "12")
            Integer mes,

            @Schema(requiredMode = REQUIRED, description = "kWh, de zero em diante, até 3 casas decimais")
            BigDecimal energiaKwh) {}

    @Schema(name = "UsinaRequest")
    record UsinaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            Long fazendaId,

            @Schema(description = DESCRICAO_INSTITUICAO_USINA)
            Long instituicaoId,

            @Size(max = 20) String cep,
            @Size(max = BRUTO) String endereco,
            @Size(max = BRUTO) String cidade,
            @Size(max = 10) String uf,
            @Size(max = BRUTO) String observacoes,

            @Schema(description = "Usuário ativo (GET /api/v1/equipe)")
            Long responsavelId,

            CoordenadasDto coordenadas,

            @Schema(description = "Potência instalada em kWp, até 3 casas decimais")
            BigDecimal potenciaKwp,

            @Size(max = BRUTO) String marcaInversores,
            Integer quantidadeInversores,

            @Schema(description = "Disponível para novos vínculos cadastrais; ausente vale true")
            Boolean recebeNovosClientes,

            @Size(max = 100) List<@Size(max = BRUTO) String> tags,

            @Schema(description = "Estimativa cadastral (não é geração medida); meses ausentes ficam sem valor")
            @Size(max = 12)
            List<EnergiaMesDto> estimativaMensal,

            @Schema(description = "true para salvar mesmo com aviso NOME_POSSIVEL_DUPLICIDADE")
            Boolean confirmarNomeRepetido) {

        DadosUsina dados() {
            return new DadosUsina(nome, fazendaId, cep, endereco, cidade, uf, observacoes, instituicaoId);
        }

        ComplementoUsina complemento() {
            return UsinasApi.complemento(
                    responsavelId,
                    coordenadas,
                    potenciaKwp,
                    marcaInversores,
                    quantidadeInversores,
                    recebeNovosClientes,
                    tags,
                    estimativaMensal);
        }
    }

    @Schema(name = "EdicaoUsinaRequest", description = "Substitui os dados e o complemento inteiros")
    record EdicaoUsinaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            Long fazendaId,

            @Schema(description = DESCRICAO_INSTITUICAO_USINA + "; trocar exige usina sem UC vinculada")
            Long instituicaoId,

            @Size(max = 20) String cep,
            @Size(max = BRUTO) String endereco,
            @Size(max = BRUTO) String cidade,
            @Size(max = 10) String uf,
            @Size(max = BRUTO) String observacoes,
            Long responsavelId,
            CoordenadasDto coordenadas,
            BigDecimal potenciaKwp,
            @Size(max = BRUTO) String marcaInversores,
            Integer quantidadeInversores,
            Boolean recebeNovosClientes,
            @Size(max = 100) List<@Size(max = BRUTO) String> tags,
            @Size(max = 12) List<EnergiaMesDto> estimativaMensal,
            Boolean confirmarNomeRepetido) {

        DadosUsina dados() {
            return new DadosUsina(nome, fazendaId, cep, endereco, cidade, uf, observacoes, instituicaoId);
        }

        ComplementoUsina complemento() {
            return UsinasApi.complemento(
                    responsavelId,
                    coordenadas,
                    potenciaKwp,
                    marcaInversores,
                    quantidadeInversores,
                    recebeNovosClientes,
                    tags,
                    estimativaMensal);
        }
    }

    private static ComplementoUsina complemento(
            Long responsavelId,
            CoordenadasDto coordenadas,
            BigDecimal potenciaKwp,
            String marcaInversores,
            Integer quantidadeInversores,
            Boolean recebeNovosClientes,
            List<String> tags,
            List<EnergiaMesDto> estimativaMensal) {
        return new ComplementoUsina(
                responsavelId,
                coordenadas == null ? null : coordenadas.latitude(),
                coordenadas == null ? null : coordenadas.longitude(),
                potenciaKwp,
                marcaInversores,
                quantidadeInversores,
                recebeNovosClientes,
                tags == null ? List.of() : tags,
                estimativaMensal == null
                        ? List.of()
                        : estimativaMensal.stream()
                                .map(e -> e == null ? null : new EnergiaMes(e.mes(), e.energiaKwh()))
                                .toList());
    }

    @Schema(name = "InstituicaoRequest")
    record InstituicaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome) {}

    @Schema(name = "EdicaoInstituicaoRequest")
    record EdicaoInstituicaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome) {}

    @Schema(name = "SituacaoInstituicaoRequest")
    record SituacaoInstituicaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao) {}

    @Schema(name = "InstituicaoReferencia", description = "Instituição (investidor); inativa continua com o nome")
    record InstituicaoReferenciaResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "INS-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) boolean ativa) {

        static InstituicaoReferenciaResponse de(ConsultaUsinas.ReferenciaInstituicao i) {
            return i == null
                    ? null
                    : new InstituicaoReferenciaResponse(i.id(), Instituicao.codigo(i.id()), i.nome(), i.ativa());
        }
    }

    @Schema(name = "Instituicao")
    record InstituicaoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "INS-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) boolean ativa,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse atualizadoPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "OpcaoInstituicao", description = "Instituição para escolher ou filtrar, sem contagens")
    record OpcaoInstituicaoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) boolean ativa) {}

    @Schema(name = "InstituicaoResumo")
    record InstituicaoResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String codigo,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) boolean ativa,
            @Schema(requiredMode = REQUIRED) long fazendas,

            @Schema(requiredMode = REQUIRED, description = "Usinas das fazendas e usinas sem fazenda da instituição")
            long usinas) {}

    @Schema(name = "PaginaInstituicoes")
    record PaginaInstituicoesResponse(
            @Schema(requiredMode = REQUIRED) List<InstituicaoResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "LocalidadeUsina", description = "UF e cidade de usinas cadastradas")
    record LocalidadeResponse(String uf, String cidade) {}

    @Schema(name = "EstimativaMensalUsina", description = "Estimativa cadastral de geração; não é geração medida")
    record EstimativaMensalResponse(
            @Schema(requiredMode = REQUIRED) FonteEstimativa fonte,

            @Schema(requiredMode = REQUIRED, example = "Lançamento manual")
            String fonteRotulo,

            @Schema(requiredMode = REQUIRED) Instant registradaEm,
            @Schema(requiredMode = REQUIRED) AutorResponse registradaPor,
            @Schema(requiredMode = REQUIRED) List<EnergiaMesDto> meses) {}

    @Schema(name = "NovoVinculoRequest")
    record NovoVinculoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long ucId,

            @Schema(requiredMode = REQUIRED, description = "Início da vigência; não pode ser futuro") @NotNull
            LocalDate inicio) {}

    @Schema(name = "EncerramentoVinculoRequest")
    record EncerramentoVinculoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED, description = "Fim da vigência (≥ início, não futuro)") @NotNull
            LocalDate fim,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String motivo) {}

    @Schema(name = "AutorUsinas", description = "Usuário interno que realizou a operação")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "ReferenciaCadastro", description = "Fazenda ou usina referenciada")
    record ReferenciaResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "USN-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "Fazenda")
    record FazendaResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "FZD-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) String nome,
            String cidade,
            String uf,
            String observacoes,

            @Schema(description = "Ausente: fazenda ainda sem instituição")
            InstituicaoReferenciaResponse instituicao,

            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse atualizadoPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "FazendaResumo")
    record FazendaResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String codigo,
            @Schema(requiredMode = REQUIRED) String nome,
            String cidade,
            String uf,
            InstituicaoReferenciaResponse instituicao,
            @Schema(requiredMode = REQUIRED) long usinas) {}

    @Schema(name = "PaginaFazendas")
    record PaginaFazendasResponse(
            @Schema(requiredMode = REQUIRED) List<FazendaResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "Usina")
    record UsinaResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "USN-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) String nome,
            ReferenciaResponse fazenda,

            @Schema(description = "Instituição efetiva: a da fazenda ou, sem fazenda, a própria")
            InstituicaoReferenciaResponse instituicao,

            @Schema(requiredMode = REQUIRED, description = "true quando a instituição vem da fazenda")
            boolean instituicaoPelaFazenda,

            @Schema(example = "79000-000") String cep,
            String endereco,
            String cidade,
            String uf,
            String observacoes,
            AutorResponse responsavel,
            CoordenadasDto coordenadas,
            BigDecimal potenciaKwp,
            String marcaInversores,
            Integer quantidadeInversores,
            @Schema(requiredMode = REQUIRED) boolean recebeNovosClientes,
            @Schema(requiredMode = REQUIRED) List<String> tags,
            EstimativaMensalResponse estimativaMensal,

            @Schema(requiredMode = REQUIRED, description = "UCs com vínculo cadastral vigente")
            long ucsVinculadas,

            @Schema(requiredMode = REQUIRED, description = "Titulares distintos das UCs vigentes")
            long associadosDistintos,

            @Schema(requiredMode = REQUIRED) long vinculosEncerrados,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse atualizadoPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "UsinaResumo")
    record UsinaResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String codigo,
            @Schema(requiredMode = REQUIRED) String nome,
            String fazendaNome,
            String cidade,
            String uf,
            @Schema(description = "Instituição efetiva") InstituicaoReferenciaResponse instituicao,
            AutorResponse responsavel,
            BigDecimal potenciaKwp,
            String marcaInversores,
            Integer quantidadeInversores,
            @Schema(requiredMode = REQUIRED) boolean recebeNovosClientes,
            @Schema(requiredMode = REQUIRED) long ucsVinculadas,
            @Schema(requiredMode = REQUIRED) long associadosDistintos,
            @Schema(requiredMode = REQUIRED) Instant criadoEm) {}

    @Schema(name = "PaginaUsinas")
    record PaginaUsinasResponse(
            @Schema(requiredMode = REQUIRED) List<UsinaResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "UcDoVinculo", description = "UC e titular, com documento parcialmente mascarado")
    record UcResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String numero,
            @Schema(requiredMode = REQUIRED) String concessionariaNome,
            String denominacao,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) String associadoTipo,
            @Schema(requiredMode = REQUIRED) String associadoDocumentoMascarado) {

        static UcResponse de(ResumoUc uc) {
            return new UcResponse(
                    uc.id(),
                    uc.numero(),
                    uc.concessionariaNome(),
                    uc.denominacao(),
                    uc.associadoId(),
                    uc.associadoNome(),
                    uc.associadoTipo(),
                    uc.associadoDocumentoMascarado());
        }
    }

    @Schema(name = "VinculoUsina", description = "Vínculo cadastral; não representa rateio nem ativação")
    record VinculoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) ReferenciaResponse usina,
            @Schema(requiredMode = REQUIRED) UcResponse uc,
            @Schema(requiredMode = REQUIRED) LocalDate inicio,
            LocalDate fim,
            @Schema(requiredMode = REQUIRED) boolean vigente,
            String motivoEncerramento,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            Instant encerradoEm,
            AutorResponse encerradoPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "PaginaVinculosUsina")
    record PaginaVinculosResponse(
            @Schema(requiredMode = REQUIRED) List<VinculoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "VinculoVigenteResumo")
    record VinculoVigenteResponse(
            @Schema(requiredMode = REQUIRED) long vinculoId,
            @Schema(requiredMode = REQUIRED) ReferenciaResponse usina,
            @Schema(requiredMode = REQUIRED) LocalDate inicio,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor) {}

    @Schema(name = "UcCandidata", description = "UC encontrada para vínculo, com o vínculo vigente se houver")
    record UcCandidataResponse(
            @Schema(requiredMode = REQUIRED) UcResponse uc, VinculoVigenteResponse vinculoVigente) {}

    @Schema(name = "AlteracaoHistoricoUsinas")
    record AlteracaoResponse(
            @Schema(requiredMode = REQUIRED) String campo, String antes, String depois) {

        static AlteracaoResponse de(HistoricoUsinas.Alteracao alteracao) {
            return new AlteracaoResponse(alteracao.campo(), alteracao.antes(), alteracao.depois());
        }
    }

    @Schema(name = "RegistroHistoricoUsinas")
    record RegistroHistoricoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            @Schema(requiredMode = REQUIRED) HistoricoUsinas.Acao acao,
            Long vinculoId,
            String referencia,
            String motivo,
            @Schema(requiredMode = REQUIRED) AutorResponse autor,
            @Schema(requiredMode = REQUIRED) List<AlteracaoResponse> alteracoes) {}

    @Schema(name = "PaginaHistoricoUsinas")
    record PaginaHistoricoResponse(
            @Schema(requiredMode = REQUIRED) List<RegistroHistoricoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}
}
