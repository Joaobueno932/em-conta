package br.com.emconta.usinas.cadastro;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
 * Demonstração local (2/8): instituições (investidores) e usinas sintéticas, pelo cadastro do sistema. Só com o
 * profile {@code local} e {@code emconta.demo.habilitado=true}; o que já existe pelo nome fica como está.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(20)
class DemoUsinasLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUsinasLocal.class);

    /** Usina → instituição (os nomes são usados também nas planilhas sintéticas da importação). */
    static final Map<String, String> USINAS = new LinkedHashMap<>();

    static {
        USINAS.put("Usina Demo Sol Nascente", "Investidor Demo Aurora");
        USINAS.put("Usina Demo Serra Azul", "Investidor Demo Cerrado");
        USINAS.put("Usina Demo Rio Verde", "Investidor Demo Pantanal");
        USINAS.put("Usina Demo Locação Norte", "Investidor Demo Aurora");
        USINAS.put("Usina Demo Locação Sul", "Investidor Demo Cerrado");
    }

    private final CadastroInstituicoes instituicoes;
    private final CadastroUsinas usinas;
    private final JdbcClient jdbc;
    private final String autorEmail;

    DemoUsinasLocal(
            CadastroInstituicoes instituicoes,
            CadastroUsinas usinas,
            JdbcClient jdbc,
            @Value("${emconta.demo.dominio}") String dominio) {
        this.instituicoes = instituicoes;
        this.usinas = usinas;
        this.jdbc = jdbc;
        this.autorEmail = "admin@" + dominio;
    }

    @Override
    public void run(ApplicationArguments args) {
        long autor = jdbc.sql("select id from usuario where email = :e")
                .param("e", autorEmail)
                .query(Long.class)
                .single();
        int criadas = 0;
        for (var u : USINAS.entrySet()) {
            long instituicao = id("instituicao", u.getValue()).orElseGet(() -> {
                instituicoes.cadastrar(autor, u.getValue());
                return id("instituicao", u.getValue()).orElseThrow();
            });
            if (id("usina", u.getKey()).isEmpty()) {
                usinas.cadastrarUsina(
                        autor,
                        new DadosUsina(
                                u.getKey(),
                                null,
                                "79000000",
                                "Rodovia Demonstração, km 10",
                                "Campo Grande",
                                "MS",
                                "Usina sintética do ambiente local de demonstração.",
                                instituicao),
                        ComplementoUsina.VAZIO,
                        true);
                criadas++;
            }
        }
        log.info("Demonstração local: {} usinas criadas", criadas);
    }

    private Optional<Long> id(String tabela, String nome) {
        return jdbc.sql("select id from " + tabela + " where nome = :n")
                .param("n", nome)
                .query(Long.class)
                .optional();
    }
}
