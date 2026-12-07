package br.com.emconta.associados.cadastro;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.NotaRegistrada;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notas da linha do tempo do associado (AD-05, AD-10), com menções a usuários ativos da equipe. Somente
 * inclusão. O texto mantém as quebras de linha; outros caracteres de controle são descartados. Com menções, publica
 * {@link NotaRegistrada} (as notificações avisam quem foi mencionado).
 */
@Service
public class NotasAssociado {

    public static final int TAMANHO_MAXIMO_TEXTO = 2000;
    /** Limite técnico; não é regra de negócio. */
    static final int MAXIMO_MENCOES = 20;

    private static final Pattern CONTROLE_EXCETO_QUEBRA = Pattern.compile("[\\p{Cntrl}&&[^\\n]]");
    private static final Pattern LINHAS_EM_BRANCO = Pattern.compile("\\n{3,}");

    private final JdbcClient jdbc;
    private final AssociadoRepository associados;
    private final Autoria autoria;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    NotasAssociado(
            JdbcClient jdbc,
            AssociadoRepository associados,
            Autoria autoria,
            Clock clock,
            ApplicationEventPublisher eventos) {
        this.jdbc = jdbc;
        this.associados = associados;
        this.autoria = autoria;
        this.clock = clock;
        this.eventos = eventos;
    }

    public record Nota(long id, String texto, long autorId, Instant criadoEm, List<Long> mencoes) {}

    @Transactional
    public Nota registrar(long autor, long associadoId, String texto, List<Long> mencoes) {
        if (!associados.existsById(associadoId)) {
            throw CadastroAssociados.associadoNaoEncontrado();
        }
        String limpo = limpar(texto);
        if (limpo == null) {
            throw FalhaCadastro.campoInvalido("texto", "Escreva a nota.");
        }
        if (limpo.length() > TAMANHO_MAXIMO_TEXTO) {
            throw FalhaCadastro.campoInvalido("texto", "Use no máximo " + TAMANHO_MAXIMO_TEXTO + " caracteres.");
        }
        List<Long> mencionados = mencoes == null ? List.of() : List.copyOf(new LinkedHashSet<>(mencoes));
        if (mencionados.size() > MAXIMO_MENCOES) {
            throw FalhaCadastro.campoInvalido("mencoes", "Mencione no máximo " + MAXIMO_MENCOES + " pessoas.");
        }
        if (!autoria.ativos(mencionados).containsAll(mencionados)) {
            throw FalhaCadastro.campoInvalido("mencoes", "Mencione só usuários ativos da equipe.");
        }
        Instant agora = clock.instant();
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.sql("insert into associado_nota (associado_id, texto, autor_usuario_id, criado_em)"
                        + " values (:associado, :texto, :autor, :agora)")
                .param("associado", associadoId)
                .param("texto", limpo)
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .update(chave);
        long id = chave.getKey().longValue();
        for (Long usuario : mencionados) {
            jdbc.sql("insert into associado_nota_mencao (nota_id, usuario_id) values (:nota, :usuario)")
                    .param("nota", id)
                    .param("usuario", usuario)
                    .update();
        }
        List<Long> avisar = mencionados.stream().filter(u -> u != autor).toList();
        if (!avisar.isEmpty()) {
            String nome = jdbc.sql("select nome from associado where id = :id")
                    .param("id", associadoId)
                    .query(String.class)
                    .single();
            eventos.publishEvent(new NotaRegistrada(id, associadoId, nome, autor, avisar));
        }
        return new Nota(id, limpo, autor, agora, mencionados);
    }

    /** Página de notas, da mais recente para a mais antiga. */
    @Transactional(readOnly = true)
    public Page<Nota> listar(long associadoId, int pagina, int tamanho) {
        if (!associados.existsById(associadoId)) {
            throw CadastroAssociados.associadoNaoEncontrado();
        }
        long total = jdbc.sql("select count(*) from associado_nota where associado_id = :associado")
                .param("associado", associadoId)
                .query(Long.class)
                .single();
        List<Nota> semMencoes = jdbc.sql("select id, texto, autor_usuario_id, criado_em from associado_nota"
                        + " where associado_id = :associado order by criado_em desc, id desc"
                        + " limit :limite offset :deslocamento")
                .param("associado", associadoId)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query((rs, linha) -> new Nota(
                        rs.getLong("id"),
                        rs.getString("texto"),
                        rs.getLong("autor_usuario_id"),
                        rs.getTimestamp("criado_em").toInstant(),
                        List.of()))
                .list();
        Map<Long, List<Long>> mencoes = new HashMap<>();
        if (!semMencoes.isEmpty()) {
            jdbc.sql("select nota_id, usuario_id from associado_nota_mencao where nota_id in (:notas)"
                            + " order by nota_id, usuario_id")
                    .param("notas", semMencoes.stream().map(Nota::id).toList())
                    .query(rs -> {
                        mencoes.computeIfAbsent(rs.getLong("nota_id"), k -> new ArrayList<>())
                                .add(rs.getLong("usuario_id"));
                    });
        }
        List<Nota> notas = semMencoes.stream()
                .map(n ->
                        new Nota(n.id(), n.texto(), n.autorId(), n.criadoEm(), mencoes.getOrDefault(n.id(), List.of())))
                .toList();
        return new PageImpl<>(notas, PageRequest.of(pagina, tamanho), total);
    }

    /** Usuários citados nas notas (autor e menções), para resolver nomes de uma vez. */
    public static Set<Long> usuarios(List<Nota> notas) {
        Set<Long> ids = new LinkedHashSet<>();
        notas.forEach(n -> {
            ids.add(n.autorId());
            ids.addAll(n.mencoes());
        });
        return ids;
    }

    private static String limpar(String texto) {
        if (texto == null) {
            return null;
        }
        String normalizado = Normalizer.normalize(texto, Normalizer.Form.NFC).replace("\r\n", "\n");
        String semControle = CONTROLE_EXCETO_QUEBRA.matcher(normalizado).replaceAll(" ");
        String limpo = LINHAS_EM_BRANCO.matcher(semControle).replaceAll("\n\n").strip();
        return limpo.isEmpty() ? null : limpo;
    }
}
