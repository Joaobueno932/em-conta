package br.com.emconta.contratos;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** API pública do módulo de contratos para outros módulos (hoje: o funil) conferirem um contrato pelo id. */
@Component
public class CatalogoContratos {

    private final JdbcClient jdbc;

    CatalogoContratos(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code situacao}: RASCUNHO, AGUARDANDO, PARCIAL, ASSINADO, RECUSADO ou CANCELADO. */
    public record ResumoContrato(long id, String situacao, long associadoId) {}

    @Transactional(readOnly = true)
    public Optional<ResumoContrato> obter(long id) {
        return jdbc.sql("select id, situacao, associado_id from contrato where id = :id")
                .param("id", id)
                .query((rs, n) -> new ResumoContrato(rs.getLong(1), rs.getString(2), rs.getLong(3)))
                .optional();
    }
}
