package br.com.emconta;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Base dos testes de API que gravam arquivos: MySQL e MinIO reais (mesma imagem do Docker Compose). As
 * propriedades são as mesmas para todas as subclasses, então elas compartilham um único contexto. Os limites
 * da fatura são menores que os de produção, para os testes de faturas.
 */
public abstract class ArmazenamentoIntegracao extends ApiIntegracao {

    protected static final GenericContainer<?> MINIO = new GenericContainer<>(DockerImageName.parse(
                    "cgr.dev/chainguard/minio@sha256:e70b2b1e74d79457f808710483bd726ff364529ca30736eaa15a6ab547d3a5a7"))
            .withCommand("server", "/data")
            .withEnv("MINIO_ROOT_USER", "teste-minio")
            .withEnv("MINIO_ROOT_PASSWORD", "teste-minio-segredo")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

    protected static final int LIMITE_FATURA_KB = 256;
    protected static final int MAXIMO_PAGINAS_FATURA = 3;

    static {
        MINIO.start();
    }

    @DynamicPropertySource
    static void armazenamento(DynamicPropertyRegistry registro) {
        registro.add(
                "emconta.armazenamento.endpoint", () -> "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000));
        registro.add("emconta.armazenamento.bucket", () -> "arquivos-teste");
        registro.add("emconta.armazenamento.chave-acesso", () -> "teste-minio");
        registro.add("emconta.armazenamento.chave-secreta", () -> "teste-minio-segredo");
        registro.add("emconta.armazenamento.criar-bucket", () -> "true");
        registro.add("emconta.faturamento.faturas.limite-arquivo", () -> LIMITE_FATURA_KB + "KB");
        registro.add("emconta.faturamento.faturas.maximo-paginas", () -> String.valueOf(MAXIMO_PAGINAS_FATURA));
    }
}
