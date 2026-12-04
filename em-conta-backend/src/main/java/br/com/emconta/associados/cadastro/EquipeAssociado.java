package br.com.emconta.associados.cadastro;

import br.com.emconta.acesso.Autoria;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Equipe Em Conta do associado: um vendedor, os responsáveis e com quem o cadastro é compartilhado (NA-01,
 * AD-01). Só registra a atribuição. Usuários novos na equipe precisam estar ativos; quem já estava no
 * mesmo papel continua aceito depois de desativado, para a edição de outros campos não falhar.
 */
@Component
public class EquipeAssociado {

    /** Limite técnico por papel; não é regra de negócio. */
    static final int MAXIMO_POR_PAPEL = 20;

    private final JdbcClient jdbc;
    private final Autoria autoria;

    EquipeAssociado(JdbcClient jdbc, Autoria autoria) {
        this.jdbc = jdbc;
        this.autoria = autoria;
    }

    public enum Papel {
        VENDEDOR,
        RESPONSAVEL,
        COMPARTILHADO
    }

    /** Ids dos usuários por papel; listas sem repetição, na ordem informada. */
    public record Equipe(Long vendedorId, List<Long> responsaveisIds, List<Long> compartilhadoComIds) {

        public static final Equipe VAZIA = new Equipe(null, List.of(), List.of());

        public Equipe {
            responsaveisIds = semRepeticao(responsaveisIds);
            compartilhadoComIds = semRepeticao(compartilhadoComIds);
        }

        public Set<Long> todos() {
            Set<Long> ids = new HashSet<>(responsaveisIds);
            ids.addAll(compartilhadoComIds);
            if (vendedorId != null) {
                ids.add(vendedorId);
            }
            return ids;
        }

        /** Mesmas pessoas nos mesmos papéis, sem considerar a ordem. */
        boolean mesmaComposicao(Equipe outra) {
            return Objects.equals(vendedorId, outra.vendedorId)
                    && Set.copyOf(responsaveisIds).equals(Set.copyOf(outra.responsaveisIds))
                    && Set.copyOf(compartilhadoComIds).equals(Set.copyOf(outra.compartilhadoComIds));
        }

        private static List<Long> semRepeticao(List<Long> ids) {
            return ids == null ? List.of() : List.copyOf(new LinkedHashSet<>(ids));
        }
    }

    Equipe doAssociado(long associadoId) {
        return deAssociados(List.of(associadoId)).getOrDefault(associadoId, Equipe.VAZIA);
    }

    /** Equipes de vários associados numa consulta (listagem); associados sem equipe ficam fora do mapa. */
    public Map<Long, Equipe> deAssociados(Collection<Long> associadoIds) {
        if (associadoIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> vendedores = new HashMap<>();
        Map<Long, List<Long>> responsaveis = new HashMap<>();
        Map<Long, List<Long>> compartilhados = new HashMap<>();
        jdbc.sql("select associado_id, papel, usuario_id from associado_equipe where associado_id in (:ids)"
                        + " order by associado_id, papel, usuario_id")
                .param("ids", associadoIds)
                .query(rs -> {
                    long associado = rs.getLong("associado_id");
                    long usuario = rs.getLong("usuario_id");
                    switch (Papel.valueOf(rs.getString("papel"))) {
                        case VENDEDOR -> vendedores.put(associado, usuario);
                        case RESPONSAVEL ->
                            responsaveis
                                    .computeIfAbsent(associado, chave -> new ArrayList<>())
                                    .add(usuario);
                        case COMPARTILHADO ->
                            compartilhados
                                    .computeIfAbsent(associado, chave -> new ArrayList<>())
                                    .add(usuario);
                    }
                });
        Set<Long> comEquipe = new HashSet<>(vendedores.keySet());
        comEquipe.addAll(responsaveis.keySet());
        comEquipe.addAll(compartilhados.keySet());
        Map<Long, Equipe> equipes = new HashMap<>();
        for (Long id : comEquipe) {
            equipes.put(
                    id,
                    new Equipe(
                            vendedores.get(id),
                            responsaveis.getOrDefault(id, List.of()),
                            compartilhados.getOrDefault(id, List.of())));
        }
        return equipes;
    }

    /** Confere limites e situação dos usuários contra a equipe atual ({@link Equipe#VAZIA} no cadastro). */
    Equipe validar(Equipe informada, Equipe atual) {
        Equipe equipe = informada == null ? Equipe.VAZIA : informada;
        if (equipe.responsaveisIds().size() > MAXIMO_POR_PAPEL) {
            throw FalhaCadastro.campoInvalido(
                    "responsaveisIds", "Selecione no máximo " + MAXIMO_POR_PAPEL + " responsáveis.");
        }
        if (equipe.compartilhadoComIds().size() > MAXIMO_POR_PAPEL) {
            throw FalhaCadastro.campoInvalido(
                    "compartilhadoComIds", "Selecione no máximo " + MAXIMO_POR_PAPEL + " usuários.");
        }
        Set<Long> ativos = autoria.ativos(equipe.todos());
        conferir("vendedorId", lista(equipe.vendedorId()), ativos, lista(atual.vendedorId()));
        conferir("responsaveisIds", equipe.responsaveisIds(), ativos, atual.responsaveisIds());
        conferir("compartilhadoComIds", equipe.compartilhadoComIds(), ativos, atual.compartilhadoComIds());
        return equipe;
    }

    private static List<Long> lista(Long id) {
        return id == null ? List.of() : List.of(id);
    }

    private static void conferir(String campo, List<Long> ids, Set<Long> ativos, List<Long> jaNoPapel) {
        for (Long id : ids) {
            if (!ativos.contains(id) && !jaNoPapel.contains(id)) {
                throw FalhaCadastro.campoInvalido(campo, "Selecione usuários ativos da equipe.");
            }
        }
    }

    /** Substitui a equipe do associado. */
    void gravar(long associadoId, Equipe equipe) {
        jdbc.sql("delete from associado_equipe where associado_id = :associado")
                .param("associado", associadoId)
                .update();
        if (equipe.vendedorId() != null) {
            inserir(associadoId, Papel.VENDEDOR, equipe.vendedorId());
        }
        equipe.responsaveisIds().forEach(id -> inserir(associadoId, Papel.RESPONSAVEL, id));
        equipe.compartilhadoComIds().forEach(id -> inserir(associadoId, Papel.COMPARTILHADO, id));
    }

    private void inserir(long associadoId, Papel papel, long usuarioId) {
        jdbc.sql("insert into associado_equipe (associado_id, papel, usuario_id) values (:associado, :papel, :usuario)")
                .param("associado", associadoId)
                .param("papel", papel.name())
                .param("usuario", usuarioId)
                .update();
    }

    /** Nomes da equipe como o histórico os mostra (em ordem alfabética, separados por vírgula). */
    Map<String, String> paraHistorico(Equipe equipe) {
        Map<Long, String> nomes = autoria.nomes(equipe.todos());
        Map<String, String> valores = new LinkedHashMap<>();
        valores.put("vendedor", equipe.vendedorId() == null ? null : nome(equipe.vendedorId(), nomes));
        valores.put("responsaveis", nomes(equipe.responsaveisIds(), nomes));
        valores.put("compartilhadoCom", nomes(equipe.compartilhadoComIds(), nomes));
        return valores;
    }

    private static String nomes(List<Long> ids, Map<Long, String> nomes) {
        return ids.isEmpty()
                ? null
                : String.join(
                        ", ", ids.stream().map(id -> nome(id, nomes)).sorted().toList());
    }

    private static String nome(long id, Map<Long, String> nomes) {
        return nomes.getOrDefault(id, "Usuário #" + id);
    }
}
