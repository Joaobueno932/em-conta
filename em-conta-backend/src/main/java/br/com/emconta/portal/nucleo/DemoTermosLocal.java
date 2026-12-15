package br.com.emconta.portal.nucleo;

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
 * Demonstração local (5/8): um texto de exemplo dos termos de uso do app, publicado como primeira versão se ainda não
 * houver termos. Só com o profile {@code local} e {@code emconta.demo.habilitado=true}.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(50)
class DemoTermosLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoTermosLocal.class);

    private static final String TEXTO = """
            TERMOS DE USO — TEXTO DE EXEMPLO (AMBIENTE LOCAL DE DEMONSTRAÇÃO)

            Este texto existe só para testar o aceite dos termos no app e no portal do cliente. Não é o texto
            oficial da Em Conta e não tem valor jurídico.

            1. O app mostra os documentos, as faturas e as cobranças do associado.
            2. O acesso é pessoal; cada pessoa usa o próprio e-mail e senha.
            3. Os dados pessoais são tratados conforme a política de privacidade (texto de exemplo).
            """;

    private final TermosCliente termos;
    private final JdbcClient jdbc;
    private final String autorEmail;

    DemoTermosLocal(TermosCliente termos, JdbcClient jdbc, @Value("${emconta.demo.dominio}") String dominio) {
        this.termos = termos;
        this.jdbc = jdbc;
        this.autorEmail = "admin@" + dominio;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean existe = jdbc.sql("select count(*) from cliente_termos")
                        .query(Long.class)
                        .single()
                > 0;
        if (existe) {
            return;
        }
        long autor = jdbc.sql("select id from usuario where email = :e")
                .param("e", autorEmail)
                .query(Long.class)
                .single();
        int versao = termos.publicar(autor, TEXTO);
        log.info("Demonstração local: termos de uso de exemplo publicados (versão {})", versao);
    }
}
