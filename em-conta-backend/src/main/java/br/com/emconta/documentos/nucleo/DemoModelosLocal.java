package br.com.emconta.documentos.nucleo;

import java.util.List;
import java.util.Map;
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
 * Demonstração local (4/8): um modelo "Aviso de inadimplência" de cada aviso da régua, com versão disponível, em
 * Documentos. Textos de exemplo (não são textos oficiais). Só com o profile {@code local} e
 * {@code emconta.demo.habilitado=true}; modelo já existente pelo nome fica como está.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(40)
class DemoModelosLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoModelosLocal.class);

    private static final Map<ModelosDocumento.TipoAviso, String> TITULOS = Map.of(
            ModelosDocumento.TipoAviso.COBRANCA_DIARIA, "Lembrete de cobrança em aberto",
            ModelosDocumento.TipoAviso.AVISO_PROTESTO, "Aviso de protesto",
            ModelosDocumento.TipoAviso.AVISO_NEGATIVACAO, "Aviso de negativação",
            ModelosDocumento.TipoAviso.AVISO_RESCISAO, "Aviso de rescisão do contrato",
            ModelosDocumento.TipoAviso.AVISO_JUDICIALIZACAO, "Aviso de cobrança judicial");

    private final ModelosDocumento modelos;
    private final JdbcClient jdbc;
    private final String autorEmail;

    DemoModelosLocal(ModelosDocumento modelos, JdbcClient jdbc, @Value("${emconta.demo.dominio}") String dominio) {
        this.modelos = modelos;
        this.jdbc = jdbc;
        this.autorEmail = "admin@" + dominio;
    }

    @Override
    public void run(ApplicationArguments args) {
        long autor = jdbc.sql("select id from usuario where email = :e")
                .param("e", autorEmail)
                .query(Long.class)
                .single();
        int criados = 0;
        for (ModelosDocumento.TipoAviso tipo : ModelosDocumento.TipoAviso.values()) {
            String titulo = TITULOS.get(tipo);
            String nome = "Demo — " + titulo;
            boolean existe = jdbc.sql("select count(*) from modelo_documento where nome = :n")
                            .param("n", nome)
                            .query(Long.class)
                            .single()
                    > 0;
            if (existe) {
                continue;
            }
            ModelosDocumento.Modelo m = modelos.criar(autor, nome, ModelosDocumento.Tipo.AVISO_INADIMPLENCIA, tipo);
            long id = m.resumo().id();
            long versaoRascunho = rascunho(m).versao();
            m = modelos.salvarRascunho(
                    autor,
                    id,
                    versaoRascunho,
                    List.of(
                            new Bloco(Bloco.Tipo.TITULO, titulo + " — {{nome}}", null),
                            new Bloco(
                                    Bloco.Tipo.PARAGRAFO,
                                    "Olá, {{nome}}. Constam {{cobrancas_vencidas}} cobrança(s) em aberto, no total de"
                                            + " {{total_vencido}}, vencida(s) desde {{vencimento_mais_antigo}}"
                                            + " (há {{dias_atraso}} dias).",
                                    null),
                            new Bloco(Bloco.Tipo.PARAGRAFO, "Unidades consumidoras:", null),
                            new Bloco(Bloco.Tipo.UCS, null, List.of("uc_numero")),
                            new Bloco(
                                    Bloco.Tipo.PARAGRAFO,
                                    "Texto de exemplo do ambiente local de demonstração. Não é um texto oficial.",
                                    null)));
            modelos.disponibilizar(autor, id, rascunho(m).versao(), "Modelo de exemplo (demonstração local)");
            criados++;
        }
        log.info("Demonstração local: {} modelos de aviso criados", criados);
    }

    private static ModelosDocumento.Versao rascunho(ModelosDocumento.Modelo m) {
        return m.versoes().stream()
                .filter(v -> v.situacao() == ModelosDocumento.Situacao.RASCUNHO)
                .findFirst()
                .orElseThrow();
    }
}
