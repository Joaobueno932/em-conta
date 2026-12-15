package br.com.emconta.associados.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.associados.MotivoDescadastrar;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.associados.cadastro.AcaoHistorico;
import br.com.emconta.associados.cadastro.AcaoHistorico.CategoriaHistorico;
import br.com.emconta.associados.cadastro.CadastroAssociados.Atribuicoes;
import br.com.emconta.associados.cadastro.CamposPersonalizados;
import br.com.emconta.associados.cadastro.Complemento;
import br.com.emconta.associados.cadastro.Concessionaria;
import br.com.emconta.associados.cadastro.ConsultaAssociados;
import br.com.emconta.associados.cadastro.Contato;
import br.com.emconta.associados.cadastro.DadosComerciaisAssociado;
import br.com.emconta.associados.cadastro.DadosContato;
import br.com.emconta.associados.cadastro.Documentos;
import br.com.emconta.associados.cadastro.DocumentosAssociado;
import br.com.emconta.associados.cadastro.EquipeAssociado.Equipe;
import br.com.emconta.associados.cadastro.EstadoCivil;
import br.com.emconta.associados.cadastro.Genero;
import br.com.emconta.associados.cadastro.HistoricoCadastro;
import br.com.emconta.associados.cadastro.Nacionalidade;
import br.com.emconta.associados.cadastro.OrigemContato;
import br.com.emconta.associados.cadastro.TagsAssociado;
import br.com.emconta.associados.cadastro.TipoDocumento;
import br.com.emconta.associados.cadastro.TipoPessoa;
import br.com.emconta.associados.cadastro.UnidadeConsumidora;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * DTOs HTTP do cadastro de associados. Os limites de tamanho aqui só barram entradas abusivas; as
 * regras (documento, formatos, obrigatoriedade) são aplicadas no domínio, com mensagem por campo.
 */
final class AssociadosApi {

    private AssociadosApi() {}

    /** Limite generoso para texto bruto: a validação real de tamanho acontece no domínio. */
    private static final int BRUTO = 1000;

    @Schema(name = "ContatoRequest")
    record ContatoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Size(max = BRUTO) String email,
            @Size(max = BRUTO) String telefone) {

        DadosContato dados() {
            return new DadosContato(nome, email, telefone);
        }
    }

    @Schema(name = "EnderecoAssociado", description = "Endereço da sede (PJ) ou residencial (PF)")
    record EnderecoDto(
            @Schema(description = "Na resposta, só os 8 dígitos") @Size(max = BRUTO)
            String cep,

            @Size(max = BRUTO) String logradouro,
            @Size(max = BRUTO) String numero,
            @Size(max = BRUTO) String complemento,
            @Size(max = BRUTO) String bairro,
            @Size(max = BRUTO) String cidade,
            @Schema(example = "MS") @Size(max = BRUTO) String uf) {

        Complemento.Endereco dominio() {
            return new Complemento.Endereco(cep, logradouro, numero, complemento, bairro, cidade, uf);
        }

        static EnderecoDto de(Complemento.Endereco e) {
            return new EnderecoDto(
                    e.cep(), e.logradouro(), e.numero(), e.complemento(), e.bairro(), e.cidade(), e.uf());
        }
    }

    @Schema(name = "DadosPessoaisAssociado", description = "Somente PF; fora da listagem e do histórico com valores")
    record DadosPessoaisDto(
            LocalDate nascimento,
            Genero genero,
            EstadoCivil estadoCivil,
            Nacionalidade nacionalidade,
            @Size(max = BRUTO) String naturalidade) {

        Complemento.DadosPessoais dominio() {
            return new Complemento.DadosPessoais(nascimento, genero, estadoCivil, nacionalidade, naturalidade);
        }

        static DadosPessoaisDto de(Complemento.DadosPessoais p) {
            return p == null
                    ? null
                    : new DadosPessoaisDto(
                            p.nascimento(), p.genero(), p.estadoCivil(), p.nacionalidade(), p.naturalidade());
        }
    }

    @Schema(name = "ComunicacaoAssociado", description = "Preferências de comunicação (só a escolha registrada)")
    record ComunicacaoDto(
            @Schema(requiredMode = REQUIRED) boolean relatorioEmail,
            @Schema(requiredMode = REQUIRED) boolean relatorioWhatsapp,
            @Schema(requiredMode = REQUIRED) boolean acessoPortal) {

        Complemento.Comunicacao dominio() {
            return new Complemento.Comunicacao(relatorioEmail, relatorioWhatsapp, acessoPortal);
        }

        static ComunicacaoDto de(Complemento.Comunicacao c) {
            return new ComunicacaoDto(c.relatorioEmail(), c.relatorioWhatsapp(), c.acessoPortal());
        }
    }

    /** Complemento cadastral comum ao cadastro e à edição; ausente equivale a vazio. */
    private static Complemento complemento(
            String numeroCliente,
            OrigemContato origem,
            Concessionaria concessionaria,
            EnderecoDto endereco,
            DadosPessoaisDto dadosPessoais,
            ComunicacaoDto comunicacao) {
        return new Complemento(
                numeroCliente,
                origem,
                concessionaria,
                endereco == null ? null : endereco.dominio(),
                dadosPessoais == null ? null : dadosPessoais.dominio(),
                comunicacao == null ? null : comunicacao.dominio());
    }

    @Schema(name = "NovoAssociadoRequest")
    record NovoAssociadoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull TipoPessoa tipo,

            @Schema(requiredMode = REQUIRED, description = "CPF ou CNPJ, com ou sem pontuação") @NotNull @Size(max = 40)
            String documento,

            @Schema(requiredMode = REQUIRED, description = "Nome completo (PF) ou razão social (PJ)")
            @NotNull
            @Size(max = BRUTO)
            String nome,

            @Schema(description = "Somente PJ") @Size(max = BRUTO)
            String nomeFantasia,

            @Size(max = 50) List<@Valid @NotNull ContatoRequest> contatos,
            @Size(max = BRUTO) String numeroCliente,
            OrigemContato origem,
            @Schema(description = "Concessionária da sede") Concessionaria concessionaria,
            @Valid EnderecoDto endereco,
            @Valid DadosPessoaisDto dadosPessoais,
            @Valid ComunicacaoDto comunicacao,

            @Schema(description = "Usuário ativo (GET /equipe)")
            Long vendedorId,

            @Size(max = 50) List<@NotNull Long> responsaveisIds,
            @Size(max = 50) List<@NotNull Long> compartilhadoComIds,

            @Schema(description = "Tags do catálogo (GET /associados/tags)") @Size(max = 50)
            List<@NotNull Long> tagIds,

            @Schema(description = "Valores dos campos personalizados ativos") @Size(max = 100)
            List<@Valid @NotNull ValorCampoRequest> camposPersonalizados) {

        Complemento complemento() {
            return AssociadosApi.complemento(
                    numeroCliente, origem, concessionaria, endereco, dadosPessoais, comunicacao);
        }

        Atribuicoes atribuicoes() {
            return AssociadosApi.atribuicoes(
                    vendedorId, responsaveisIds, compartilhadoComIds, tagIds, camposPersonalizados);
        }
    }

    @Schema(name = "ValorCampoPersonalizadoRequest")
    record ValorCampoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long campoId,

            @Schema(description = "Texto, data AAAA-MM-DD ou SIM/NAO, conforme o tipo; vazio limpa") @Size(max = BRUTO)
            String valor) {}

    private static Atribuicoes atribuicoes(
            Long vendedorId,
            List<Long> responsaveisIds,
            List<Long> compartilhadoComIds,
            List<Long> tagIds,
            List<ValorCampoRequest> camposPersonalizados) {
        Map<Long, String> valores = new LinkedHashMap<>();
        if (camposPersonalizados != null) {
            camposPersonalizados.forEach(c -> valores.put(c.campoId(), c.valor()));
        }
        return new Atribuicoes(new Equipe(vendedorId, responsaveisIds, compartilhadoComIds), tagIds, valores);
    }

    @Schema(
            name = "EdicaoAssociadoRequest",
            description = "Substitui os dados e o complemento: campo ausente fica vazio")
    record EdicaoAssociadoRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão lida na consulta") @NotNull
            Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Size(max = BRUTO) String nomeFantasia,
            @Size(max = BRUTO) String numeroCliente,
            OrigemContato origem,
            @Schema(description = "Concessionária da sede") Concessionaria concessionaria,
            @Valid EnderecoDto endereco,
            @Valid DadosPessoaisDto dadosPessoais,
            @Valid ComunicacaoDto comunicacao,

            @Schema(description = "Usuário ativo (GET /equipe)")
            Long vendedorId,

            @Size(max = 50) List<@NotNull Long> responsaveisIds,
            @Size(max = 50) List<@NotNull Long> compartilhadoComIds,

            @Schema(description = "Tags do catálogo (GET /associados/tags)") @Size(max = 50)
            List<@NotNull Long> tagIds,

            @Schema(description = "Valores dos campos personalizados ativos; os de campos inativos não mudam")
            @Size(max = 100)
            List<@Valid @NotNull ValorCampoRequest> camposPersonalizados) {

        Complemento complemento() {
            return AssociadosApi.complemento(
                    numeroCliente, origem, concessionaria, endereco, dadosPessoais, comunicacao);
        }

        Atribuicoes atribuicoes() {
            return AssociadosApi.atribuicoes(
                    vendedorId, responsaveisIds, compartilhadoComIds, tagIds, camposPersonalizados);
        }
    }

    @Schema(name = "UsuarioReferencia", description = "Usuário interno citado no cadastro (equipe, menções)")
    record UsuarioReferenciaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "NovaNotaRequest")
    record NovaNotaRequest(
            @Schema(requiredMode = REQUIRED, description = "Até 2000 caracteres; quebras de linha mantidas")
            @NotNull
            @Size(max = 4000)
            String texto,

            @Schema(description = "Usuários ativos mencionados (GET /equipe)") @Size(max = 50)
            List<@NotNull Long> mencoes) {}

    @Schema(name = "NotaAssociado")
    record NotaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String texto,
            @Schema(requiredMode = REQUIRED) UsuarioReferenciaResponse autor,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) List<UsuarioReferenciaResponse> mencoes) {}

    @Schema(name = "PaginaNotas")
    record PaginaNotasResponse(
            @Schema(requiredMode = REQUIRED) List<NotaResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "TagAssociado")
    record TagResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {

        static TagResponse de(TagsAssociado.Tag tag) {
            return new TagResponse(tag.id(), tag.nome());
        }
    }

    @Schema(name = "NovaTagRequest")
    record NovaTagRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome) {}

    @Schema(name = "DocumentoAssociado", description = "Arquivo do cadastro (removidos não aparecem)")
    record DocumentoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) TipoDocumento tipo,
            @Schema(requiredMode = REQUIRED) String tipoRotulo,
            String descricao,

            @Schema(description = "Só na conta de energia e no comprovante de titularidade")
            Long ucId,

            String ucNumero,

            @Schema(requiredMode = REQUIRED, description = "Nome higienizado")
            String nomeArquivo,

            @Schema(requiredMode = REQUIRED) DocumentosAssociado.Formato formato,

            @Schema(requiredMode = REQUIRED, description = "Bytes")
            long tamanho,

            @Schema(requiredMode = REQUIRED) Instant enviadoEm,
            @Schema(requiredMode = REQUIRED) UsuarioReferenciaResponse enviadoPor,

            @Schema(requiredMode = REQUIRED, description = "Enviar de volta na remoção")
            long versao,

            @Schema(description = "Visível ao cliente no app/portal (marcado pela equipe)")
            Boolean visivelCliente) {}

    @Schema(name = "VisibilidadeClienteRequest")
    record VisibilidadeClienteRequest(
            @Schema(requiredMode = REQUIRED) boolean visivel) {}

    @Schema(name = "AssociadoReferencia")
    record AssociadoReferenciaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) TipoPessoa tipo) {}

    @Schema(name = "RegistroHistoricoGeral", description = "Registro do histórico com o associado a que se refere")
    record RegistroHistoricoGeralResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "EVT-000123")
            String evento,

            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            @Schema(requiredMode = REQUIRED) AssociadoReferenciaResponse associado,
            @Schema(requiredMode = REQUIRED) AcaoHistorico acao,
            @Schema(requiredMode = REQUIRED) CategoriaHistorico categoria,
            Long ucId,
            Long contatoId,

            @Schema(description = "Contato, UC ou tipo de documento afetados")
            String referencia,

            @Schema(requiredMode = REQUIRED) AutorResponse autor,
            @Schema(requiredMode = REQUIRED) List<AlteracaoResponse> alteracoes) {}

    @Schema(name = "PaginaHistoricoGeral")
    record PaginaHistoricoGeralResponse(
            @Schema(requiredMode = REQUIRED) List<RegistroHistoricoGeralResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "CampoPersonalizado", description = "Campo do catálogo (excluídos não aparecem)")
    record CampoPersonalizadoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) CamposPersonalizados.Tipo tipo,
            String descricao,
            @Schema(requiredMode = REQUIRED) boolean obrigatorio,
            @Schema(requiredMode = REQUIRED) boolean ativo,
            @Schema(requiredMode = REQUIRED) int ordem,
            @Schema(requiredMode = REQUIRED) long versao) {

        static CampoPersonalizadoResponse de(CamposPersonalizados.Campo c) {
            return new CampoPersonalizadoResponse(
                    c.id(), c.nome(), c.tipo(), c.descricao(), c.obrigatorio(), c.ativo(), c.ordem(), c.versao());
        }
    }

    @Schema(name = "CampoPersonalizadoRequest")
    record CampoPersonalizadoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Schema(requiredMode = REQUIRED) @NotNull CamposPersonalizados.Tipo tipo,
            @Size(max = BRUTO) String descricao,

            @Schema(description = "Ausente: não obrigatório")
            Boolean obrigatorio) {

        CamposPersonalizados.DadosCampo dados() {
            return new CamposPersonalizados.DadosCampo(nome, tipo, descricao, Boolean.TRUE.equals(obrigatorio));
        }
    }

    @Schema(name = "EdicaoCampoPersonalizadoRequest", description = "O tipo só muda enquanto não há valores")
    record EdicaoCampoPersonalizadoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Schema(requiredMode = REQUIRED) @NotNull CamposPersonalizados.Tipo tipo,
            @Size(max = BRUTO) String descricao,

            @Schema(description = "Ausente: não obrigatório")
            Boolean obrigatorio) {

        CamposPersonalizados.DadosCampo dados() {
            return new CamposPersonalizados.DadosCampo(nome, tipo, descricao, Boolean.TRUE.equals(obrigatorio));
        }
    }

    @Schema(name = "ValorCampoPersonalizado", description = "Valor do associado num campo não excluído")
    record ValorCampoResponse(
            @Schema(requiredMode = REQUIRED) long campoId,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) CamposPersonalizados.Tipo tipo,

            @Schema(requiredMode = REQUIRED, description = "Campo inativo: o valor fica, mas sai do formulário")
            boolean ativo,

            @Schema(requiredMode = REQUIRED, description = "Texto, data AAAA-MM-DD ou SIM/NAO")
            String valor) {

        static ValorCampoResponse de(CamposPersonalizados.Valor v) {
            return new ValorCampoResponse(v.campoId(), v.nome(), v.tipo(), v.ativo(), v.valor());
        }
    }

    @Schema(name = "EdicaoContatoRequest")
    record EdicaoContatoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = BRUTO)
            String nome,

            @Size(max = BRUTO) String email,
            @Size(max = BRUTO) String telefone) {}

    @Schema(name = "VersaoRequest")
    record VersaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao) {}

    @Schema(name = "NovaUcRequest")
    record NovaUcRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Concessionaria concessionaria,

            @Schema(requiredMode = REQUIRED, description = "Número da UC na concessionária, como texto")
            @NotNull
            @Size(max = 100)
            String numero,

            @Size(max = BRUTO) String denominacao,
            @Size(max = BRUTO) String endereco,

            @Schema(description = "B1 a B4 ou MT; vazia impede a emissão da cobrança")
            ClassificacaoTarifaria classificacaoTarifaria) {}

    @Schema(name = "EdicaoUcRequest")
    record EdicaoUcRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Size(max = BRUTO) String denominacao,
            @Size(max = BRUTO) String endereco,

            @Schema(description = "B1 a B4 ou MT; vazia impede a emissão da cobrança")
            ClassificacaoTarifaria classificacaoTarifaria) {}

    @Schema(name = "Autor", description = "Usuário interno que realizou a operação")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "Contato")
    record ContatoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            String email,
            @Schema(description = "Somente dígitos") String telefone,
            @Schema(requiredMode = REQUIRED) long versao) {

        static ContatoResponse de(Contato contato) {
            return new ContatoResponse(
                    contato.getId(), contato.getNome(), contato.getEmail(), contato.getTelefone(), contato.getVersao());
        }
    }

    @Schema(name = "Associado", description = "Ficha cadastral completa, para usuários com associados:consultar")
    record AssociadoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) TipoPessoa tipo,

            @Schema(requiredMode = REQUIRED, description = "Documento formatado")
            String documento,

            @Schema(requiredMode = REQUIRED) String nome,
            String nomeFantasia,
            @Schema(requiredMode = REQUIRED) List<ContatoResponse> contatos,
            @Schema(requiredMode = REQUIRED) long quantidadeUcs,
            String numeroCliente,
            OrigemContato origem,
            Concessionaria concessionaria,
            @Schema(requiredMode = REQUIRED) EnderecoDto endereco,

            @Schema(description = "Somente PF; nulo para PJ")
            DadosPessoaisDto dadosPessoais,

            @Schema(requiredMode = REQUIRED) ComunicacaoDto comunicacao,
            UsuarioReferenciaResponse vendedor,
            @Schema(requiredMode = REQUIRED) List<UsuarioReferenciaResponse> responsaveis,
            @Schema(requiredMode = REQUIRED) List<UsuarioReferenciaResponse> compartilhadoCom,
            @Schema(requiredMode = REQUIRED) List<TagResponse> tags,
            @Schema(requiredMode = REQUIRED) List<ValorCampoResponse> camposPersonalizados,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse atualizadoPor,

            @Schema(requiredMode = REQUIRED, description = "Enviar de volta nas edições")
            long versao,

            @Schema(description = "Ausente: não informado (a cobrança fica bloqueada até informar)")
            br.com.emconta.associados.ModeloComercial modeloComercial,

            @Schema(requiredMode = REQUIRED, description = "Situação, dados comerciais e o que veio do GDASH")
            DadosComerciaisResponse comercial) {}

    @Schema(name = "OrigemGdashAssociado", description = "Dados que vieram do GDASH; só referência")
    record OrigemGdashResponse(
            @Schema(requiredMode = REQUIRED) String gdashId,
            Instant importadoEm,

            @Schema(description = "STATUS DO CLIENTE original no GDASH")
            String situacaoGdash,

            @Schema(description = "E-mail do GDASH para cadastro na concessionária; nunca recebe envio")
            String emailConcessionaria,

            @Schema(description = "Valor Fatura Locação do GDASH (informativo)")
            java.math.BigDecimal valorFaturaLocacao) {

        static OrigemGdashResponse de(DadosComerciaisAssociado.OrigemGdash o) {
            return o == null
                    ? null
                    : new OrigemGdashResponse(
                            o.gdashId(),
                            o.importadoEm(),
                            o.situacaoGdash(),
                            o.emailConcessionaria(),
                            o.valorFaturaLocacao());
        }
    }

    @Schema(name = "DadosComerciaisAssociado")
    record DadosComerciaisResponse(
            @Schema(requiredMode = REQUIRED) SituacaoAssociado situacao,
            Instant situacaoDesde,

            @Schema(description = "Desconto do associado (%); ausente: vale o parâmetro geral da cobrança")
            java.math.BigDecimal descontoPercentual,

            @Schema(description = "Investidor (instituição) do associado")
            Long instituicaoId,

            String instituicaoNome,
            @Schema(requiredMode = REQUIRED) List<MarcaNegativacao> negativacao,
            LocalDate negativadoEm,

            @Schema(requiredMode = REQUIRED, description = "Sai da usina: o rateio precisa descadastrar")
            boolean descadastrar,

            @Schema(description = "Por que está marcado \"Descadastrar\" (cancelamento ou inadimplência)")
            MotivoDescadastrar motivoDescadastrar,

            String motivoSaida,
            LocalDate saidaAssinadaEm,
            String representanteNome,

            @Schema(description = "CPF do representante legal (PJ), mascarado")
            String representanteCpf,

            LocalDate captadoEm,
            LocalDate assinadoEm,
            LocalDate ativadoEm,

            @Schema(description = "Origem do contato por extenso (parceiro, convênio...)")
            String origemDetalhe,

            OrigemGdashResponse gdash) {

        static DadosComerciaisResponse de(DadosComerciaisAssociado.Dados d) {
            return new DadosComerciaisResponse(
                    d.situacao(),
                    d.situacaoDesde(),
                    d.descontoPercentual(),
                    d.instituicaoId(),
                    d.instituicaoNome(),
                    d.negativacao(),
                    d.negativadoEm(),
                    d.descadastrar(),
                    d.motivoDescadastrar(),
                    d.motivoSaida(),
                    d.saidaAssinadaEm(),
                    d.representanteNome(),
                    d.representanteCpf() == null ? null : Documentos.mascarar(TipoPessoa.PF, d.representanteCpf()),
                    d.captadoEm(),
                    d.assinadoEm(),
                    d.ativadoEm(),
                    d.origemDetalhe(),
                    OrigemGdashResponse.de(d.gdash()));
        }
    }

    @Schema(name = "SituacaoAssociadoRequest", description = "Troca manual da situação do associado")
    record SituacaoRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão da ficha lida") @NotNull
            Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull SituacaoAssociado situacao) {}

    @Schema(name = "DadosComerciaisRequest", description = "Desconto, investidor, negativação e marca Descadastrar")
    record DadosComerciaisRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão da ficha lida") @NotNull
            Long versao,

            @Schema(description = "0 a 99,99; nulo: usar o parâmetro geral da cobrança")
            java.math.BigDecimal descontoPercentual,

            Long instituicaoId,
            @Size(max = 3) List<MarcaNegativacao> negativacao,
            LocalDate negativadoEm,
            boolean descadastrar) {}

    @Schema(name = "ModeloComercialRequest", description = "Modelo comercial do associado; nulo limpa")
    record ModeloComercialRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão da ficha lida")
            @jakarta.validation.constraints.NotNull
            Long versao,

            br.com.emconta.associados.ModeloComercial modelo) {}

    @Schema(name = "AssociadoResumo", description = "Linha da listagem; documento parcialmente mascarado")
    record AssociadoResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) TipoPessoa tipo,

            @Schema(requiredMode = REQUIRED, example = "123.***.***-00")
            String documentoMascarado,

            @Schema(requiredMode = REQUIRED) String nome,
            String nomeFantasia,
            @Schema(requiredMode = REQUIRED) long quantidadeUcs,
            @Schema(requiredMode = REQUIRED) List<UsuarioReferenciaResponse> responsaveis,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) SituacaoAssociado situacao,
            Long instituicaoId,
            String instituicaoNome,

            @Schema(requiredMode = REQUIRED, description = "Tem marca de negativação")
            boolean negativado,

            @Schema(requiredMode = REQUIRED) boolean descadastrar,

            @Schema(description = "Por que está marcado \"Descadastrar\" (cancelamento ou inadimplência)")
            MotivoDescadastrar motivoDescadastrar,

            @Schema(requiredMode = REQUIRED, description = "Importado do GDASH")
            boolean gdash) {

        static AssociadoResumoResponse de(
                ConsultaAssociados.Resumo resumo, List<UsuarioReferenciaResponse> responsaveis) {
            return new AssociadoResumoResponse(
                    resumo.id(),
                    resumo.tipo(),
                    Documentos.mascarar(resumo.tipo(), resumo.documento()),
                    resumo.nome(),
                    resumo.nomeFantasia(),
                    resumo.quantidadeUcs(),
                    responsaveis,
                    resumo.criadoEm(),
                    resumo.situacao(),
                    resumo.instituicaoId(),
                    resumo.instituicaoNome(),
                    resumo.negativado(),
                    resumo.descadastrar(),
                    resumo.motivoDescadastrar(),
                    resumo.gdash());
        }
    }

    @Schema(name = "PaginaAssociados")
    record PaginaAssociadosResponse(
            @Schema(requiredMode = REQUIRED) List<AssociadoResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {

        static PaginaAssociadosResponse de(
                Page<ConsultaAssociados.Resumo> page,
                Function<ConsultaAssociados.Resumo, List<UsuarioReferenciaResponse>> responsaveis) {
            return new PaginaAssociadosResponse(
                    page.getContent().stream()
                            .map(resumo -> AssociadoResumoResponse.de(resumo, responsaveis.apply(resumo)))
                            .toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    @Schema(name = "UnidadeConsumidora")
    record UcResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) Concessionaria concessionaria,

            @Schema(requiredMode = REQUIRED, example = "Energisa MS")
            String concessionariaNome,

            @Schema(requiredMode = REQUIRED, example = "0012345678")
            String numero,

            String denominacao,
            String endereco,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) long versao,

            @Schema(description = "Nº da instalação na concessionária")
            String numeroInstalacao,

            java.math.BigDecimal consumoMedioKwh,

            @Schema(description = "Tipo de ligação (monofásica, bifásica, trifásica...)")
            String tipoLigacao,

            @Schema(description = "B1 a B4 ou MT; vazia impede a emissão da cobrança")
            ClassificacaoTarifaria classificacaoTarifaria) {

        static UcResponse de(UnidadeConsumidora uc) {
            return new UcResponse(
                    uc.getId(),
                    uc.getAssociadoId(),
                    uc.getConcessionaria(),
                    uc.getConcessionaria().nome(),
                    uc.getNumero(),
                    uc.getDenominacao(),
                    uc.getEndereco(),
                    uc.getCriadoEm(),
                    uc.getAtualizadoEm(),
                    uc.getVersao(),
                    uc.getNumeroInstalacao(),
                    uc.getConsumoMedioKwh(),
                    uc.getTipoLigacao(),
                    uc.getClassificacaoTarifaria());
        }
    }

    @Schema(name = "AlteracaoHistorico", description = "Valores nulos: vazio ou não exibido (dado pessoal)")
    record AlteracaoResponse(
            @Schema(requiredMode = REQUIRED) String campo, String antes, String depois) {

        static AlteracaoResponse de(HistoricoCadastro.Alteracao alteracao) {
            return new AlteracaoResponse(alteracao.campo(), alteracao.antes(), alteracao.depois());
        }
    }

    @Schema(name = "RegistroHistorico")
    record RegistroHistoricoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            @Schema(requiredMode = REQUIRED) AcaoHistorico acao,
            @Schema(requiredMode = REQUIRED) CategoriaHistorico categoria,
            Long ucId,
            Long contatoId,
            @Schema(description = "Contato ou UC afetados") String referencia,
            @Schema(requiredMode = REQUIRED) AutorResponse autor,
            @Schema(requiredMode = REQUIRED) List<AlteracaoResponse> alteracoes) {}

    @Schema(name = "PaginaHistorico")
    record PaginaHistoricoResponse(
            @Schema(requiredMode = REQUIRED) List<RegistroHistoricoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}
}
