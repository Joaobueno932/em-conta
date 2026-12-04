package br.com.emconta.usinas.cadastro;

import br.com.emconta.usinas.cadastro.ComplementoUsina.EnergiaMes;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Tags e estimativa de geração mensal da usina. As tags são livres, até {@value #MAXIMO_TAGS} por usina, sem
 * repetir a mesma (sem acentos e caixa). A estimativa é cadastral, não geração medida: cada mês do ano (1 a 12)
 * tem a energia em kWh, a fonte, o autor e o instante do lançamento. Gravar a mesma estimativa não muda autor
 * nem instante; mudar qualquer mês registra o conjunto de novo.
 */
@Component
public class ComplementoUsinas {

    public static final int MAXIMO_TAGS = 20;
    public static final int TAMANHO_MAXIMO_TAG = 40;
    private static final BigDecimal ENERGIA_MAXIMA = new BigDecimal("99999999999.999");
    private static final String[] MESES = {
        "Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez"
    };

    private final JdbcClient jdbc;

    ComplementoUsinas(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Estimativa(
            FonteEstimativa fonte, Instant registradaEm, long registradaPor, SortedMap<Integer, BigDecimal> meses) {}

    /** Tags limpas e sem repetição, na ordem informada; a chave é o nome sem acentos e caixa. */
    static Map<String, String> validarTags(List<String> tags) {
        Map<String, String> porChave = new LinkedHashMap<>();
        for (String tag : tags == null ? List.<String>of() : tags) {
            String nome = Campos.opcional("tags", tag, TAMANHO_MAXIMO_TAG);
            if (nome != null) {
                porChave.putIfAbsent(Campos.chaveNome(nome), nome);
            }
        }
        if (porChave.size() > MAXIMO_TAGS) {
            throw FalhaUsinas.campoInvalido("tags", "Use no máximo " + MAXIMO_TAGS + " tags.");
        }
        return porChave;
    }

    /** Meses de 1 a 12 sem repetição, energia de zero em diante com até 3 casas decimais. */
    static SortedMap<Integer, BigDecimal> validarEstimativa(List<EnergiaMes> meses) {
        SortedMap<Integer, BigDecimal> porMes = new TreeMap<>();
        for (EnergiaMes item : meses == null ? List.<EnergiaMes>of() : meses) {
            Integer mes = item == null ? null : item.mes();
            if (mes == null || mes < 1 || mes > 12 || porMes.containsKey(mes)) {
                throw FalhaUsinas.campoInvalido(
                        "estimativaMensal", "Informe cada mês uma vez só, de 1 (janeiro) a 12 (dezembro).");
            }
            BigDecimal energia = item.energiaKwh();
            if (energia == null) {
                continue;
            }
            if (energia.signum() < 0 || energia.compareTo(ENERGIA_MAXIMA) > 0) {
                throw FalhaUsinas.campoInvalido(
                        "estimativaMensal." + mes, "Informe a energia estimada em kWh, de zero em diante.");
            }
            if (energia.stripTrailingZeros().scale() > 3) {
                throw FalhaUsinas.campoInvalido("estimativaMensal." + mes, "Use no máximo 3 casas decimais.");
            }
            porMes.put(mes, energia.setScale(3, RoundingMode.UNNECESSARY));
        }
        return porMes;
    }

    public List<String> tags(long usinaId) {
        return jdbc.sql("select nome from usina_tag where usina_id = :usina order by nome, chave")
                .param("usina", usinaId)
                .query(String.class)
                .list();
    }

    void gravarTags(long usinaId, Map<String, String> tags) {
        jdbc.sql("delete from usina_tag where usina_id = :usina")
                .param("usina", usinaId)
                .update();
        tags.forEach((chave, nome) -> jdbc.sql(
                        "insert into usina_tag (usina_id, chave, nome) values (:usina, :chave," + " :nome)")
                .param("usina", usinaId)
                .param("chave", chave)
                .param("nome", nome)
                .update());
    }

    public Optional<Estimativa> estimativa(long usinaId) {
        List<Linha> linhas = jdbc.sql("select mes, energia_kwh, fonte, registrado_em, registrado_por"
                        + " from usina_estimativa_mensal where usina_id = :usina order by mes")
                .param("usina", usinaId)
                .query((rs, n) -> new Linha(
                        rs.getInt("mes"),
                        rs.getBigDecimal("energia_kwh"),
                        FonteEstimativa.valueOf(rs.getString("fonte")),
                        rs.getTimestamp("registrado_em").toInstant(),
                        rs.getLong("registrado_por")))
                .list();
        if (linhas.isEmpty()) {
            return Optional.empty();
        }
        SortedMap<Integer, BigDecimal> meses = new TreeMap<>();
        linhas.forEach(l -> meses.put(l.mes(), l.energia()));
        Linha primeira = linhas.getFirst();
        return Optional.of(new Estimativa(
                primeira.fonte(),
                primeira.registradaEm(),
                primeira.registradaPor(),
                Collections.unmodifiableSortedMap(meses)));
    }

    private record Linha(
            int mes, BigDecimal energia, FonteEstimativa fonte, Instant registradaEm, long registradaPor) {}

    /** Substitui a estimativa por lançamento manual; igual à atual, nada muda. */
    void gravarEstimativa(long usinaId, SortedMap<Integer, BigDecimal> meses, long autor, Instant agora) {
        SortedMap<Integer, BigDecimal> atual =
                estimativa(usinaId).map(Estimativa::meses).orElse(new TreeMap<>());
        if (iguais(atual, meses)) {
            return;
        }
        jdbc.sql("delete from usina_estimativa_mensal where usina_id = :usina")
                .param("usina", usinaId)
                .update();
        meses.forEach((mes, energia) -> jdbc.sql("insert into usina_estimativa_mensal (usina_id, mes, energia_kwh,"
                        + " fonte, registrado_em, registrado_por) values (:usina, :mes, :energia, :fonte, :agora,"
                        + " :autor)")
                .param("usina", usinaId)
                .param("mes", mes)
                .param("energia", energia)
                .param("fonte", FonteEstimativa.LANCAMENTO_MANUAL.name())
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .update());
    }

    static boolean iguais(SortedMap<Integer, BigDecimal> a, SortedMap<Integer, BigDecimal> b) {
        if (!a.keySet().equals(b.keySet())) {
            return false;
        }
        return a.entrySet().stream().allMatch(e -> e.getValue().compareTo(b.get(e.getKey())) == 0);
    }

    /** Texto do histórico: "Jan 1200 kWh; Fev 1100 kWh"; sem meses, nulo. */
    static String paraHistorico(SortedMap<Integer, BigDecimal> meses) {
        if (meses.isEmpty()) {
            return null;
        }
        List<String> partes = new ArrayList<>();
        meses.forEach((mes, energia) ->
                partes.add(MESES[mes - 1] + " " + energia.stripTrailingZeros().toPlainString() + " kWh"));
        return String.join("; ", partes);
    }

    static String paraHistorico(Map<String, String> tags) {
        List<String> nomes = new ArrayList<>(tags.values());
        nomes.sort(String.CASE_INSENSITIVE_ORDER);
        return nomes.isEmpty() ? null : String.join(", ", nomes);
    }
}
