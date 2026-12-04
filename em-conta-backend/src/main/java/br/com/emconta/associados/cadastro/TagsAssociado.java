package br.com.emconta.associados.cadastro;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de tags dos associados e as tags de cada associado (NA-01, AD-01, "Gerenciar Tags"). O nome é
 * único sem diferenciar maiúsculas nem acentos; o catálogo não tem edição nem exclusão.
 */
@Component
public class TagsAssociado {

    public static final int TAMANHO_MAXIMO_NOME = 40;
    static final int TAMANHO_MINIMO_NOME = 2;
    /** Limite técnico por associado; não é regra de negócio. */
    static final int MAXIMO_POR_ASSOCIADO = 20;

    private final JdbcClient jdbc;
    private final Clock clock;

    TagsAssociado(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record Tag(long id, String nome) {}

    @Transactional(readOnly = true)
    public List<Tag> listar() {
        return jdbc.sql("select id, nome from tag_associado order by nome, id")
                .query((rs, linha) -> new Tag(rs.getLong("id"), rs.getString("nome")))
                .list();
    }

    @Transactional
    public Tag criar(long autor, String nome) {
        String limpo = Textos.obrigatorio("nome", nome, TAMANHO_MAXIMO_NOME, "o nome da tag");
        if (limpo.length() < TAMANHO_MINIMO_NOME) {
            throw FalhaCadastro.campoInvalido(
                    "nome", "Informe um nome de " + TAMANHO_MINIMO_NOME + " a " + TAMANHO_MAXIMO_NOME + " caracteres.");
        }
        try {
            jdbc.sql("insert into tag_associado (nome, criado_em, criado_por) values (:nome, :agora, :autor)")
                    .param("nome", limpo)
                    .param("agora", Timestamp.from(clock.instant()))
                    .param("autor", autor)
                    .update();
        } catch (DuplicateKeyException e) {
            throw FalhaCadastro.conflito("TAG_JA_CADASTRADA", "nome", "Já existe uma tag com este nome.");
        }
        return jdbc.sql("select id, nome from tag_associado where nome = :nome")
                .param("nome", limpo)
                .query((rs, linha) -> new Tag(rs.getLong("id"), rs.getString("nome")))
                .single();
    }

    /** Ids sem repetição, todos existentes no catálogo. */
    List<Long> validar(Collection<Long> informados) {
        if (informados == null || informados.isEmpty()) {
            return List.of();
        }
        List<Long> ids = List.copyOf(new LinkedHashSet<>(informados));
        if (ids.size() > MAXIMO_POR_ASSOCIADO) {
            throw FalhaCadastro.campoInvalido("tagIds", "Selecione no máximo " + MAXIMO_POR_ASSOCIADO + " tags.");
        }
        long existentes = jdbc.sql("select count(*) from tag_associado where id in (:ids)")
                .param("ids", ids)
                .query(Long.class)
                .single();
        if (existentes != ids.size()) {
            throw FalhaCadastro.campoInvalido("tagIds", "Tag não encontrada. Recarregue a lista de tags.");
        }
        return ids;
    }

    List<Tag> doAssociado(long associadoId) {
        return jdbc.sql("select t.id, t.nome from associado_tag a join tag_associado t on t.id = a.tag_id"
                        + " where a.associado_id = :associado order by t.nome, t.id")
                .param("associado", associadoId)
                .query((rs, linha) -> new Tag(rs.getLong("id"), rs.getString("nome")))
                .list();
    }

    /** Substitui as tags do associado. */
    void gravar(long associadoId, List<Long> ids) {
        jdbc.sql("delete from associado_tag where associado_id = :associado")
                .param("associado", associadoId)
                .update();
        for (Long id : ids) {
            jdbc.sql("insert into associado_tag (associado_id, tag_id) values (:associado, :tag)")
                    .param("associado", associadoId)
                    .param("tag", id)
                    .update();
        }
    }

    /** Nomes em ordem alfabética, separados por vírgula; nulo sem tags. */
    String paraHistorico(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return null;
        }
        List<String> nomes = jdbc.sql("select nome from tag_associado where id in (:ids) order by nome")
                .param("ids", ids)
                .query(String.class)
                .list();
        return String.join(", ", nomes);
    }
}
