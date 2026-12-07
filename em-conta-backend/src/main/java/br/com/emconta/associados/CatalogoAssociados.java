package br.com.emconta.associados;

import br.com.emconta.associados.cadastro.Documentos;
import br.com.emconta.associados.cadastro.TipoPessoa;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * API pública do módulo de associados para outros módulos (hoje: atendimento) localizarem associados
 * sem acessar entidades internas. Devolve só o mínimo para identificação (nome, tipo e documento
 * mascarado); contatos e demais dados não saem daqui.
 *
 * <p>Telefone só <em>sugere</em> candidatos: o mesmo número pode estar em vários cadastros e não prova
 * identidade. A escolha é sempre explícita de quem atende.
 */
@Component
public class CatalogoAssociados {

    private static final Pattern NAO_DIGITOS = Pattern.compile("\\D");
    private static final Pattern DOCUMENTO_PARCIAL = Pattern.compile("[0-9A-Z]{3,}");
    private static final String SELECT = "select a.id, a.tipo, a.documento, a.nome from associado a";

    private final JdbcClient jdbc;

    CatalogoAssociados(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ResumoAssociado(long id, String tipo, String nome, String documentoMascarado) {}

    /**
     * Dados do contratante para o documento do contrato (o documento completo, formatado). Só para gerar o
     * contrato; não vai para listas nem logs. Telefone e e-mail são do primeiro contato que os tem.
     */
    public record Contratante(
            long id,
            String tipo,
            String nome,
            String documento,
            String endereco,
            String cep,
            String cidadeUf,
            String telefone,
            String email) {}

    @Transactional(readOnly = true)
    public Optional<Contratante> contratante(long id) {
        return jdbc.sql("select a.id, a.tipo, a.nome, a.documento, a.endereco_cep, a.endereco_logradouro,"
                        + " a.endereco_numero, a.endereco_complemento, a.endereco_bairro, a.endereco_cidade,"
                        + " a.endereco_uf, (select c.telefone from associado_contato c where c.associado_id = a.id"
                        + " and c.removido_em is null and c.telefone is not null order by c.id limit 1) telefone,"
                        + " (select c.email from associado_contato c where c.associado_id = a.id"
                        + " and c.removido_em is null and c.email is not null order by c.id limit 1) email"
                        + " from associado a where a.id = :id")
                .param("id", id)
                .query((rs, n) -> {
                    String tipo = rs.getString("tipo");
                    String doc = rs.getString("documento");
                    String documento = "PF".equals(tipo) && doc.length() == 11
                            ? doc.substring(0, 3) + "." + doc.substring(3, 6) + "." + doc.substring(6, 9) + "-"
                                    + doc.substring(9)
                            : doc.length() == 14
                                    ? doc.substring(0, 2) + "." + doc.substring(2, 5) + "." + doc.substring(5, 8) + "/"
                                            + doc.substring(8, 12) + "-" + doc.substring(12)
                                    : doc;
                    String logradouro = rs.getString("endereco_logradouro");
                    StringBuilder endereco = new StringBuilder();
                    if (logradouro != null) {
                        endereco.append(logradouro);
                        if (rs.getString("endereco_numero") != null) {
                            endereco.append(", ").append(rs.getString("endereco_numero"));
                        }
                        if (rs.getString("endereco_complemento") != null) {
                            endereco.append(" · ").append(rs.getString("endereco_complemento"));
                        }
                        if (rs.getString("endereco_bairro") != null) {
                            endereco.append(" · ").append(rs.getString("endereco_bairro"));
                        }
                    }
                    String cidade = rs.getString("endereco_cidade");
                    String uf = rs.getString("endereco_uf");
                    String cep = rs.getString("endereco_cep");
                    return new Contratante(
                            rs.getLong("id"),
                            tipo,
                            rs.getString("nome"),
                            documento,
                            endereco.isEmpty() ? null : endereco.toString(),
                            cep == null ? null : cep.substring(0, 5) + "-" + cep.substring(5),
                            cidade == null ? null : cidade + (uf == null ? "" : "/" + uf),
                            rs.getString("telefone"),
                            rs.getString("email"));
                })
                .optional();
    }

    /**
     * Dados do pagador da cobrança, com o documento só em dígitos e o endereço em partes. Só para a emissão na
     * Solução 360; não vai para listas nem logs.
     */
    public record Pagador(
            long id,
            boolean pessoaJuridica,
            String nome,
            String documento,
            String email,
            String telefone,
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            String uf) {

        /** DP-12: CEP, logradouro, número, bairro, cidade e UF preenchidos. */
        public boolean enderecoCompleto() {
            return cep != null
                    && logradouro != null
                    && numero != null
                    && bairro != null
                    && cidade != null
                    && uf != null;
        }
    }

    @Transactional(readOnly = true)
    public Optional<Pagador> pagador(long id) {
        return jdbc.sql("select a.id, a.tipo, a.nome, a.documento, a.endereco_cep, a.endereco_logradouro,"
                        + " a.endereco_numero, a.endereco_complemento, a.endereco_bairro, a.endereco_cidade,"
                        + " a.endereco_uf, (select c.telefone from associado_contato c where c.associado_id = a.id"
                        + " and c.removido_em is null and c.telefone is not null order by c.id limit 1) telefone,"
                        + " (select c.email from associado_contato c where c.associado_id = a.id"
                        + " and c.removido_em is null and c.email is not null order by c.id limit 1) email"
                        + " from associado a where a.id = :id")
                .param("id", id)
                .query((rs, n) -> new Pagador(
                        rs.getLong("id"),
                        "PJ".equals(rs.getString("tipo")),
                        rs.getString("nome"),
                        NAO_DIGITOS.matcher(rs.getString("documento")).replaceAll(""),
                        rs.getString("email"),
                        rs.getString("telefone"),
                        rs.getString("endereco_cep"),
                        rs.getString("endereco_logradouro"),
                        rs.getString("endereco_numero"),
                        rs.getString("endereco_complemento"),
                        rs.getString("endereco_bairro"),
                        rs.getString("endereco_cidade"),
                        rs.getString("endereco_uf")))
                .optional();
    }

    /** Modelo comercial; vazio quando não informado (nada é presumido). */
    @Transactional(readOnly = true)
    public Optional<ModeloComercial> modeloComercial(long id) {
        return jdbc.sql("select modelo_comercial from associado where id = :id and modelo_comercial is not null")
                .param("id", id)
                .query((rs, n) -> ModeloComercial.valueOf(rs.getString(1)))
                .optional();
    }

    @Transactional(readOnly = true)
    public Optional<ResumoAssociado> obter(long id) {
        return jdbc.sql(SELECT + " where a.id = :id")
                .param("id", id)
                .query(CatalogoAssociados::resumo)
                .optional();
    }

    @Transactional(readOnly = true)
    public List<ResumoAssociado> porIds(java.util.Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(SELECT + " where a.id in (:ids)")
                .param("ids", ids)
                .query(CatalogoAssociados::resumo)
                .list();
    }

    /** Busca por nome/razão social (trecho) ou CPF/CNPJ (início), limitada a {@code limite}. */
    @Transactional(readOnly = true)
    public List<ResumoAssociado> buscar(String termo, int limite) {
        String limpo = termo == null ? "" : termo.strip();
        if (limpo.length() < 2) {
            return List.of();
        }
        String documento = Documentos.normalizar(limpo);
        boolean porDocumento = DOCUMENTO_PARCIAL.matcher(documento).matches();
        String trecho = "%" + limpo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return jdbc.sql(SELECT + " where a.nome like :trecho escape '!'"
                        + (porDocumento ? " or a.documento like :documento" : "")
                        + " order by a.nome, a.id limit :limite")
                .param("trecho", trecho)
                .param("documento", documento.toUpperCase(Locale.ROOT) + "%")
                .param("limite", limite)
                .query(CatalogoAssociados::resumo)
                .list();
    }

    /** Associado com exatamente este CPF/CNPJ (com ou sem pontuação). */
    @Transactional(readOnly = true)
    public Optional<ResumoAssociado> porDocumento(String documento) {
        String normalizado =
                documento == null ? "" : Documentos.normalizar(documento).toUpperCase(Locale.ROOT);
        if (normalizado.isEmpty()) {
            return Optional.empty();
        }
        return jdbc.sql(SELECT + " where a.documento = :documento")
                .param("documento", normalizado)
                .query(CatalogoAssociados::resumo)
                .optional();
    }

    /**
     * Critério de consulta (projeção só de ids) para outro módulo filtrar pelo nome do associado sem
     * conhecer a tabela: {@code subconsulta} é um SELECT de ids, a ser usado em {@code coluna in (...)}, e
     * {@code parametros} são os seus valores nomeados. O banco resolve a semijunção, então não há corte de
     * resultados nem carga de associados em memória. Só ids saem daqui (nunca documento nem contatos).
     */
    public record CriterioIds(String subconsulta, Map<String, Object> parametros) {}

    /**
     * Associados cujo nome (PF) ou razão social (PJ), ambos no campo {@code nome}, contém o trecho (mínimo
     * de 2 caracteres). O parâmetro nomeado é {@code associadoNome}; quem usa não deve repetir esse nome.
     */
    public Optional<CriterioIds> criterioPorNome(String termo) {
        String limpo = termo == null ? "" : termo.strip();
        if (limpo.length() < 2) {
            return Optional.empty();
        }
        String trecho = "%" + limpo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return Optional.of(new CriterioIds(
                "select a.id from associado a where a.nome like :associadoNome escape '!'",
                Map.of("associadoNome", trecho)));
    }

    /**
     * Associados com algum contato ativo cujo telefone coincide com o número informado (com ou sem o
     * DDI 55). Pode devolver vários; nunca escolhe por quem atende.
     */
    @Transactional(readOnly = true)
    public List<ResumoAssociado> sugeridosPorTelefone(String telefone, int limite) {
        String digitos = telefone == null ? "" : NAO_DIGITOS.matcher(telefone).replaceAll("");
        if (digitos.length() < 10) {
            return List.of();
        }
        String semDdi = digitos.startsWith("55") && digitos.length() >= 12 ? digitos.substring(2) : digitos;
        return jdbc.sql(SELECT + " where exists (select 1 from associado_contato c where c.associado_id = a.id"
                        + " and c.removido_em is null and (c.telefone = :completo or c.telefone = :semDdi))"
                        + " order by a.nome, a.id limit :limite")
                .param("completo", digitos)
                .param("semDdi", semDdi)
                .param("limite", limite)
                .query(CatalogoAssociados::resumo)
                .list();
    }

    private static ResumoAssociado resumo(ResultSet rs, int linha) throws SQLException {
        TipoPessoa tipo = TipoPessoa.valueOf(rs.getString("tipo"));
        return new ResumoAssociado(
                rs.getLong("id"),
                tipo.name(),
                rs.getString("nome"),
                Documentos.mascarar(tipo, rs.getString("documento")));
    }
}
