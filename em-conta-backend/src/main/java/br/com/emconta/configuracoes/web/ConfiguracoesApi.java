package br.com.emconta.configuracoes.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;

/** DTOs HTTP de empresa, parâmetros e auditoria. */
final class ConfiguracoesApi {

    private ConfiguracoesApi() {}

    @Schema(name = "AutorConfiguracao", description = "Usuário que fez a alteração")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "Empresa", description = "Dados da empresa; campos vazios ainda não foram preenchidos")
    record EmpresaResponse(
            String razaoSocial,
            String nomeFantasia,
            @Schema(description = "Só dígitos") String cnpj,
            String email,
            @Schema(description = "Só dígitos, com DDD") String telefone,
            String endereco,
            String cidade,
            String uf,
            @Schema(description = "Só dígitos") String cep,
            Instant atualizadoEm,
            AutorResponse atualizadoPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "EmpresaRequest", description = "Substitui os dados inteiros; campos ausentes ficam vazios")
    record EmpresaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            String razaoSocial,
            String nomeFantasia,

            @Schema(description = "Com ou sem pontuação; dígitos verificadores conferidos")
            String cnpj,

            String email,
            String telefone,
            String endereco,
            String cidade,
            String uf,
            String cep,

            @Schema(description = "Opcional; sem ela, a auditoria registra \"Edição dos dados da empresa.\"")
            String justificativa) {}

    @Schema(name = "ParametroSistema")
    record ParametroResponse(
            @Schema(requiredMode = REQUIRED, example = "LEMBRETE_ASSINATURA_HORAS")
            String chave,

            @Schema(requiredMode = REQUIRED) String titulo,
            @Schema(requiredMode = REQUIRED) String descricao,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"HORAS", "DIAS", "PERCENTUAL", "DIA_DO_MES"})
            String unidade,

            @Schema(description = "Ausente: o documento não definiu; o administrador precisa preencher")
            Integer valor,

            @Schema(requiredMode = REQUIRED) int minimo,
            @Schema(requiredMode = REQUIRED) int maximo,

            @Schema(requiredMode = REQUIRED, description = "Regra da especificação de onde veio")
            String origem,

            @Schema(requiredMode = REQUIRED, description = "O que a alteração afeta")
            String alcance,

            Instant atualizadoEm,

            @Schema(description = "Ausente: valor inicial da especificação (sistema)")
            AutorResponse atualizadoPor,

            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "AlteracaoParametroRequest")
    record AlteracaoParametroRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) Integer valor,

            @Schema(requiredMode = REQUIRED, description = "Obrigatória, de 10 a 500 caracteres")
            String justificativa) {}

    @Schema(
            name = "RegistroAuditoria",
            description = "Registro da auditoria unificada; autor ausente = sistema. O id é único dentro do tipo")
    record RegistroAuditoriaResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"SEGURANCA", "CONFIGURACOES", "CADASTRO"})
            String tipo,

            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            AutorResponse autor,

            @Schema(
                    requiredMode = REQUIRED,
                    description =
                            "CONFIGURACOES: EMPRESA, PARAMETROS, FERIADOS ou SIMULADOR; CADASTRO: a categoria do histórico (CADASTRO,"
                                    + " CONTATOS, UNIDADES_CONSUMIDORAS, DOCUMENTOS); SEGURANCA: SEGURANCA")
            String area,

            @Schema(
                    requiredMode = REQUIRED,
                    description =
                            "CONFIGURACOES: VALOR_INICIAL ou ALTERACAO; SEGURANCA: o tipo do evento (LOGIN_FALHA…);"
                                    + " CADASTRO: a ação do histórico (ASSOCIADO_ALTERADO…)")
            String acao,

            @Schema(
                    description = "CONFIGURACOES: EMPRESA ou a chave do parâmetro; SEGURANCA: USUARIO:{id} do alvo;"
                            + " CADASTRO: ASSOCIADO:{id}")
            String referencia,

            @Schema(description = "Título do parâmetro, nome do usuário alvo ou nome do associado")
            String referenciaRotulo,

            String campo,
            String antes,
            String depois,

            @Schema(description = "Obrigatória nas configurações")
            String justificativa,

            @Schema(description = "Detalhes do evento de segurança ou referência do item do cadastro")
            String detalhes) {}

    @Schema(name = "PaginaAuditoria")
    record PaginaAuditoriaResponse(
            @Schema(requiredMode = REQUIRED) List<RegistroAuditoriaResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}
}
