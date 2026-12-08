package br.com.emconta.associados;

import br.com.emconta.associados.cadastro.Documentos;
import br.com.emconta.associados.cadastro.TipoPessoa;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * API pública de leitura do associado para a API do cliente (app/portal). Tudo é filtrado pelo associado do
 * acesso autenticado: um id de UC ou documento de outro associado devolve vazio, igual a um inexistente.
 * Os dados saem completos porque são do próprio cliente; quem chama decide o que mascarar.
 */
@Component
public class ClienteAssociados {

    private final JdbcClient jdbc;
    private final ArmazenamentoObjetos armazenamento;

    ClienteAssociados(JdbcClient jdbc, ArmazenamentoObjetos armazenamento) {
        this.jdbc = jdbc;
        this.armazenamento = armazenamento;
    }

    public record Endereco(
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            String uf) {}

    public record ContatoCadastrado(long id, String nome, String email, String telefone) {}

    public record Dados(
            long id,
            String tipo,
            String nome,
            String nomeFantasia,
            String documentoFormatado,
            Endereco endereco,
            List<ContatoCadastrado> contatos) {}

    public record Uc(long id, String concessionaria, String numero, String denominacao, String endereco) {}

    public record Documento(
            long id,
            String tipo,
            String descricao,
            String nomeArquivo,
            String formato,
            long tamanho,
            Instant enviadoEm) {}

    public record ArquivoDocumento(String nomeArquivo, String formato, long tamanho, String chave) {}

    /** Campos que o cliente pode pedir para alterar (RN-APP-06) e o valor atual de cada um. */
    public enum CampoAlteravel {
        NOME,
        NOME_FANTASIA,
        EMAIL,
        TELEFONE,
        ENDERECO_CEP,
        ENDERECO_LOGRADOURO,
        ENDERECO_NUMERO,
        ENDERECO_COMPLEMENTO,
        ENDERECO_BAIRRO,
        ENDERECO_CIDADE,
        ENDERECO_UF
    }

    @Transactional(readOnly = true)
    public Optional<Dados> dados(long associado) {
        Optional<Dados> base = jdbc.sql("select id, tipo, nome, nome_fantasia, documento, endereco_cep,"
                        + " endereco_logradouro, endereco_numero, endereco_complemento, endereco_bairro, endereco_cidade,"
                        + " endereco_uf from associado where id = :id")
                .param("id", associado)
                .query((rs, n) -> new Dados(
                        rs.getLong("id"),
                        rs.getString("tipo"),
                        rs.getString("nome"),
                        rs.getString("nome_fantasia"),
                        Documentos.formatar(TipoPessoa.valueOf(rs.getString("tipo")), rs.getString("documento")),
                        new Endereco(
                                rs.getString("endereco_cep"),
                                rs.getString("endereco_logradouro"),
                                rs.getString("endereco_numero"),
                                rs.getString("endereco_complemento"),
                                rs.getString("endereco_bairro"),
                                rs.getString("endereco_cidade"),
                                rs.getString("endereco_uf")),
                        List.of()))
                .optional();
        return base.map(d -> new Dados(
                d.id(),
                d.tipo(),
                d.nome(),
                d.nomeFantasia(),
                d.documentoFormatado(),
                d.endereco(),
                contatos(associado)));
    }

    /** Contatos ativos do associado (para exibir e para enviar o código do autocadastro). */
    @Transactional(readOnly = true)
    public List<ContatoCadastrado> contatos(long associado) {
        return jdbc.sql("select id, nome, email, telefone from associado_contato where associado_id = :id"
                        + " and removido_em is null order by id")
                .param("id", associado)
                .query((rs, n) -> new ContatoCadastrado(
                        rs.getLong("id"), rs.getString("nome"), rs.getString("email"), rs.getString("telefone")))
                .list();
    }

    /** Id do associado com este CPF/CNPJ (com ou sem pontuação). */
    @Transactional(readOnly = true)
    public Optional<Long> idPorDocumento(String documento) {
        String normalizado = documento == null ? "" : Documentos.normalizar(documento);
        if (normalizado.isEmpty()) {
            return Optional.empty();
        }
        return jdbc.sql("select id from associado where documento = :documento")
                .param("documento", normalizado.toUpperCase(java.util.Locale.ROOT))
                .query(Long.class)
                .optional();
    }

    /** Tipo (PF ou PJ) e documento canônico (só dígitos/letras) do associado. */
    @Transactional(readOnly = true)
    public Optional<String[]> tipoEDocumento(long associado) {
        return jdbc.sql("select tipo, documento from associado where id = :id")
                .param("id", associado)
                .query((rs, n) -> new String[] {rs.getString(1), rs.getString(2)})
                .optional();
    }

    @Transactional(readOnly = true)
    public List<Uc> ucs(long associado) {
        return jdbc.sql(SELECT_UC + " where associado_id = :a order by numero")
                .param("a", associado)
                .query(ClienteAssociados::uc)
                .list();
    }

    @Transactional(readOnly = true)
    public Optional<Uc> uc(long associado, long ucId) {
        return jdbc.sql(SELECT_UC + " where associado_id = :a and id = :id")
                .param("a", associado)
                .param("id", ucId)
                .query(ClienteAssociados::uc)
                .optional();
    }

    /** Documentos do associado marcados pela equipe como visíveis ao cliente (e não removidos). */
    @Transactional(readOnly = true)
    public List<Documento> documentosVisiveis(long associado) {
        return jdbc.sql(
                        "select id, tipo, descricao, nome_arquivo, formato, tamanho, enviado_em from associado_documento"
                                + " where associado_id = :a and visivel_cliente and removido_em is null order by enviado_em desc, id desc")
                .param("a", associado)
                .query((rs, n) -> new Documento(
                        rs.getLong("id"),
                        rs.getString("tipo"),
                        rs.getString("descricao"),
                        rs.getString("nome_arquivo"),
                        rs.getString("formato"),
                        rs.getLong("tamanho"),
                        rs.getTimestamp("enviado_em").toInstant()))
                .list();
    }

    @Transactional(readOnly = true)
    public Optional<ArquivoDocumento> documentoVisivel(long associado, long documento) {
        return jdbc.sql("select nome_arquivo, formato, tamanho, chave_objeto from associado_documento"
                        + " where id = :id and associado_id = :a and visivel_cliente and removido_em is null")
                .param("id", documento)
                .param("a", associado)
                .query((rs, n) ->
                        new ArquivoDocumento(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getString(4)))
                .optional();
    }

    public Optional<ArmazenamentoObjetos.Objeto> abrir(ArquivoDocumento documento) {
        return armazenamento.abrir(documento.chave(), null);
    }

    /** Valor atual de cada campo alterável (e-mail e telefone: do primeiro contato ativo que os tem). */
    @Transactional(readOnly = true)
    public Map<CampoAlteravel, String> valoresAtuais(long associado) {
        Map<CampoAlteravel, String> valores = new LinkedHashMap<>();
        dados(associado).ifPresent(d -> {
            valores.put(CampoAlteravel.NOME, d.nome());
            valores.put(CampoAlteravel.NOME_FANTASIA, d.nomeFantasia());
            valores.put(
                    CampoAlteravel.EMAIL,
                    d.contatos().stream()
                            .map(ContatoCadastrado::email)
                            .filter(e -> e != null)
                            .findFirst()
                            .orElse(null));
            valores.put(
                    CampoAlteravel.TELEFONE,
                    d.contatos().stream()
                            .map(ContatoCadastrado::telefone)
                            .filter(t -> t != null)
                            .findFirst()
                            .orElse(null));
            Endereco e = d.endereco();
            valores.put(CampoAlteravel.ENDERECO_CEP, e.cep());
            valores.put(CampoAlteravel.ENDERECO_LOGRADOURO, e.logradouro());
            valores.put(CampoAlteravel.ENDERECO_NUMERO, e.numero());
            valores.put(CampoAlteravel.ENDERECO_COMPLEMENTO, e.complemento());
            valores.put(CampoAlteravel.ENDERECO_BAIRRO, e.bairro());
            valores.put(CampoAlteravel.ENDERECO_CIDADE, e.cidade());
            valores.put(CampoAlteravel.ENDERECO_UF, e.uf());
        });
        return valores;
    }

    /**
     * Marca ou desmarca um documento como visível ao cliente. Só a visibilidade muda; o arquivo continua o mesmo.
     *
     * @return se o documento existe, é do associado e não foi removido
     */
    @Transactional
    public boolean definirVisibilidade(long associado, long documento, boolean visivel, long autor, Instant agora) {
        int alterados = jdbc.sql("update associado_documento set visivel_cliente = :v, versao = versao + 1"
                        + " where id = :id and associado_id = :a and removido_em is null")
                .param("v", visivel)
                .param("id", documento)
                .param("a", associado)
                .update();
        if (alterados > 0) {
            jdbc.sql(
                            "insert into historico_cadastro (associado_id, ocorrido_em, autor_usuario_id, acao, categoria,"
                                    + " referencia, alteracoes) values (:a, :agora, :autor, 'DOCUMENTO_VISIBILIDADE_CLIENTE', 'DOCUMENTOS',"
                                    + " :ref, json_array(json_object('campo', 'visivelCliente', 'antes', :antes, 'depois', :depois)))")
                    .param("a", associado)
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .param("ref", "Documento " + documento)
                    .param("antes", visivel ? "não" : "sim")
                    .param("depois", visivel ? "sim" : "não")
                    .update();
        }
        return alterados > 0;
    }

    private static final String SELECT_UC =
            "select id, concessionaria, numero, denominacao, endereco from unidade_consumidora";

    private static Uc uc(ResultSet rs, int n) throws SQLException {
        return new Uc(
                rs.getLong("id"),
                rs.getString("concessionaria"),
                rs.getString("numero"),
                rs.getString("denominacao"),
                rs.getString("endereco"));
    }
}
