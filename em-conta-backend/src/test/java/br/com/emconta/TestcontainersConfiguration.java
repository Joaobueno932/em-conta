package br.com.emconta;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * MySQL e Mailpit reais, nas mesmas versões do Docker Compose local.
 *
 * <p>O MySQL é um só para a JVM de testes, e cada contexto Spring ganha um banco próprio e vazio nele. Antes, cada
 * contexto (cada combinação distinta de {@code @SpringBootTest}, profile e propriedades) subia o próprio container,
 * e o cache de contextos do Spring mantém todos vivos até o fim da suíte: no meio do verify havia 9 MySQL de ~450
 * MB cada na VM do Docker (8 GB), e o contexto seguinte a ser criado ({@code OpenApiContractTests}, o único com
 * propriedades próprias naquele ponto) esgotava o tempo de conexão com o container novo. O Mailpit (~9 MB)
 * continua por contexto, porque os testes de e-mail leem a caixa inteira.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** Um contexto abre um pool Hikari (10 conexões) e os contextos ficam em cache: folga sobre o padrão de 151. */
    private static final MySQLContainer MYSQL = new MySQLContainer(DockerImageName.parse("mysql:8.4.13"))
            .withCommand(
                    "--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci", "--max-connections=500");

    private static final AtomicInteger BANCOS = new AtomicInteger();

    public static final String URL_PUBLICA = "http://localhost:5173";

    /** Chave do JWT da API do cliente nos testes (fora dos testes e do profile local, só pelo ambiente). */
    public static final String CHAVE_JWT_CLIENTE = "chave-de-teste-do-jwt-do-cliente-com-32-ou-mais";

    /**
     * O container compartilhado, iniciado na primeira chamada. De propósito não é bean: o Spring Boot para todo bean
     * {@code Startable} quando o contexto fecha (mesmo com {@code destroyMethod = ""}), e o primeiro contexto a
     * fechar derrubaria o banco dos outros. Ninguém o para; o Ryuk do Testcontainers o remove quando a JVM termina.
     */
    public static synchronized MySQLContainer mysql() {
        MYSQL.start();
        return MYSQL;
    }

    /** Banco novo e vazio para este contexto; o Flyway do contexto o migra do zero, como num container novo. */
    @Bean
    DynamicPropertyRegistrar bancoDoContexto() throws SQLException {
        MySQLContainer mysqlContainer = mysql();
        String banco = "contexto_" + BANCOS.incrementAndGet();
        String raiz =
                mysqlContainer.getJdbcUrl().replaceFirst("/" + mysqlContainer.getDatabaseName() + "(\\?|$)", "/$1");
        try (Connection root = DriverManager.getConnection(raiz, "root", mysqlContainer.getPassword());
                Statement sql = root.createStatement()) {
            sql.execute("create database " + banco + " character set utf8mb4 collate utf8mb4_0900_ai_ci");
            sql.execute("grant all on " + banco + ".* to '" + mysqlContainer.getUsername() + "'@'%'");
        }
        String url = raiz.replaceFirst("/(\\?|$)", "/" + banco + "$1");
        return registry -> {
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", mysqlContainer::getUsername);
            registry.add("spring.datasource.password", mysqlContainer::getPassword);
        };
    }

    @Bean
    GenericContainer<?> mailpitContainer() {
        return new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.31.6")).withExposedPorts(1025, 8025);
    }

    /**
     * SMTP apontando para o Mailpit do teste. Declarado como bean porque a autoconfiguração de e-mail
     * decide pela existência de {@code spring.mail.host} antes de propriedades dinâmicas existirem.
     */
    @Bean
    JavaMailSender mailSender(GenericContainer<?> mailpitContainer) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(mailpitContainer.getHost());
        sender.setPort(mailpitContainer.getMappedPort(1025));
        return sender;
    }

    /** Permissões parciais para usuários de teste registrados (ver {@link PermissoesControladas}). */
    @Bean
    PermissoesControladas permissoesControladas() {
        return new PermissoesControladas();
    }

    @Bean
    DynamicPropertyRegistrar mailpitProperties(GenericContainer<?> mailpitContainer) {
        return registry -> {
            registry.add(
                    "mailpit.api",
                    () -> "http://" + mailpitContainer.getHost() + ":" + mailpitContainer.getMappedPort(8025));
            registry.add("emconta.acesso.url-publica", () -> URL_PUBLICA);
            registry.add("emconta.cliente.jwt-chave", () -> CHAVE_JWT_CLIENTE);
        };
    }
}
