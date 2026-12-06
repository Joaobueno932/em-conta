package br.com.emconta.configuracoes;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valor vigente de um parâmetro, para os módulos que o usam. Vazio quando o administrador ainda não definiu
 * (o documento não deu valor): quem consulta decide não agir em vez de supor um padrão.
 */
@Component
public class ParametrosSistema {

    private final JdbcClient jdbc;

    ParametrosSistema(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Optional<Integer> valor(ParametroSistema parametro) {
        return jdbc.sql("select valor from parametro_sistema where chave = :chave and valor is not null")
                .param("chave", parametro.name())
                .query(Integer.class)
                .optional();
    }
}
