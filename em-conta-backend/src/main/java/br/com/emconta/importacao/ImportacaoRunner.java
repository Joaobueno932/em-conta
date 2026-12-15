package br.com.emconta.importacao;

import br.com.emconta.acesso.UsuariosImportados;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Comandos de execução única (perfis {@code importar-gdash}, {@code importar-modelo-comercial} e
 * {@code importar-classificacao-uc}). Executam as
 * migrations, importam, escrevem o relatório e encerram, sem servidor HTTP e sem agendamentos. Simulação é o padrão;
 * gravar só com {@code --emconta.importacao.gravar=true}. No console saem só contagens e o caminho do relatório, nunca
 * dados das planilhas.
 */
@Component
@ConditionalOnExpression("'${emconta.importacao.comando:}' != ''")
class ImportacaoRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ImportacaoRunner.class);

    private final ImportadorGdash gdash;
    private final ModeloComercialLote modelos;
    private final ClassificacaoUcLote classificacoes;
    private final UsuariosImportados usuarios;
    private final ConfigurableApplicationContext contexto;
    private final String comando;
    private final String clientes;
    private final String cobrancas;
    private final String arquivoModelos;
    private final String arquivoClassificacoes;
    private final String saida;
    private final String autor;
    private final boolean gravar;

    ImportacaoRunner(
            ImportadorGdash gdash,
            ModeloComercialLote modelos,
            ClassificacaoUcLote classificacoes,
            UsuariosImportados usuarios,
            ConfigurableApplicationContext contexto,
            @Value("${emconta.importacao.comando}") String comando,
            @Value("${emconta.importacao.clientes:}") String clientes,
            @Value("${emconta.importacao.cobrancas:}") String cobrancas,
            @Value("${emconta.importacao.modelos:}") String arquivoModelos,
            @Value("${emconta.importacao.classificacoes:}") String arquivoClassificacoes,
            @Value("${emconta.importacao.saida:}") String saida,
            @Value("${emconta.importacao.autor:}") String autor,
            @Value("${emconta.importacao.gravar:false}") boolean gravar) {
        this.gdash = gdash;
        this.modelos = modelos;
        this.classificacoes = classificacoes;
        this.usuarios = usuarios;
        this.contexto = contexto;
        this.comando = comando;
        this.clientes = clientes;
        this.cobrancas = cobrancas;
        this.arquivoModelos = arquivoModelos;
        this.arquivoClassificacoes = arquivoClassificacoes;
        this.saida = saida;
        this.autor = autor;
        this.gravar = gravar;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (saida.isBlank()) {
            throw new IllegalStateException(
                    "Informe --emconta.importacao.saida=<pasta FORA do repositório> para o relatório.");
        }
        if (autor.isBlank()) {
            throw new IllegalStateException(
                    "Informe --emconta.importacao.autor=<e-mail de um usuário do sistema> (autor dos registros).");
        }
        long autorId = usuarios.porEmail(autor)
                .orElseThrow(() -> new IllegalStateException(
                        "Nenhum usuário com o e-mail informado em emconta.importacao.autor."));
        log.info("Importação {} em modo {}.", comando, gravar ? "GRAVAÇÃO" : "SIMULAÇÃO (nada será gravado)");
        ImportadorGdash.Execucao execucao = switch (comando) {
            case "gdash" -> {
                if (clientes.isBlank() && cobrancas.isBlank()) {
                    throw new IllegalStateException(
                            "Informe --emconta.importacao.clientes=<xlsx> e/ou --emconta.importacao.cobrancas=<xlsx>.");
                }
                yield gdash.executar(new ImportadorGdash.Opcoes(
                        arquivo(clientes), arquivo(cobrancas), Path.of(saida), autorId, gravar));
            }
            case "modelo-comercial" -> {
                if (arquivoModelos.isBlank()) {
                    throw new IllegalStateException("Informe --emconta.importacao.modelos=<xlsx ou csv>.");
                }
                yield modelos.executar(
                        new ModeloComercialLote.Opcoes(arquivo(arquivoModelos), Path.of(saida), autorId, gravar));
            }
            case "classificacao-uc" -> {
                if (arquivoClassificacoes.isBlank()) {
                    throw new IllegalStateException("Informe --emconta.importacao.classificacoes=<xlsx ou csv>.");
                }
                yield classificacoes.executar(new ClassificacaoUcLote.Opcoes(
                        arquivo(arquivoClassificacoes), Path.of(saida), autorId, gravar));
            }
            default ->
                throw new IllegalStateException(
                        "Comando desconhecido: use gdash, modelo-comercial ou classificacao-uc.");
        };
        execucao.contagens().entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .forEach(e -> log.info("  {} = {}", e.getKey(), e.getValue()));
        log.info("Relatório: {}", execucao.csv().toAbsolutePath());
        log.info("Resumo: {}", execucao.resumo().toAbsolutePath());
        // Comando de execução única: fecha o contexto para a JVM encerrar.
        SpringApplication.exit(contexto);
    }

    private static Path arquivo(String caminho) {
        if (caminho == null || caminho.isBlank()) {
            return null;
        }
        Path p = Path.of(caminho);
        if (!Files.isRegularFile(p)) {
            throw new IllegalStateException("Arquivo não encontrado: " + p.getFileName());
        }
        return p;
    }
}
