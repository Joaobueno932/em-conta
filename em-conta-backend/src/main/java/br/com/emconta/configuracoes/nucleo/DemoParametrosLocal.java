package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.configuracoes.ParametroSistema;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Demonstração local (3/8): parâmetros de teste (desconto padrão 20%, dia de vencimento 10, comissão 12%), pela
 * alteração auditada do sistema. Só com o profile {@code local} e {@code emconta.demo.habilitado=true}; parâmetro
 * já com o valor de teste fica como está.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(30)
class DemoParametrosLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoParametrosLocal.class);

    private static final Map<ParametroSistema, Integer> VALORES = Map.of(
            ParametroSistema.COBRANCA_DESCONTO_PERCENTUAL, 20,
            ParametroSistema.COBRANCA_DIA_VENCIMENTO, 10,
            ParametroSistema.COMISSAO_PERCENTUAL, 12);

    private final Parametros parametros;
    private final JdbcClient jdbc;
    private final String autorEmail;

    DemoParametrosLocal(Parametros parametros, JdbcClient jdbc, @Value("${emconta.demo.dominio}") String dominio) {
        this.parametros = parametros;
        this.jdbc = jdbc;
        this.autorEmail = "admin@" + dominio;
    }

    @Override
    public void run(ApplicationArguments args) {
        long autor = jdbc.sql("select id from usuario where email = :e")
                .param("e", autorEmail)
                .query(Long.class)
                .single();
        int alterados = 0;
        for (var v : VALORES.entrySet()) {
            Parametros.Vigente atual = parametros.obter(v.getKey());
            if (!Objects.equals(atual.valor(), v.getValue())) {
                parametros.alterar(
                        autor,
                        v.getKey(),
                        atual.versao(),
                        v.getValue(),
                        "Valor de teste do ambiente local de demonstração.");
                alterados++;
            }
        }
        log.info("Demonstração local: {} parâmetros ajustados", alterados);
    }
}
