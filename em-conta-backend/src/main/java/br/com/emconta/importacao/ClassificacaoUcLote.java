package br.com.emconta.importacao;

import br.com.emconta.associados.ClassificacoesUc;
import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import br.com.emconta.importacao.Planilha.Conteudo;
import br.com.emconta.importacao.Planilha.Linha;
import br.com.emconta.importacao.Relatorio.Resultado;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Classificação tarifária das UCs em lote por planilha (.xlsx ou .csv com ";"): colunas "Número da UC" e
 * "Classificação" (B1, B2, B3, B4 ou MT). Grava a informada mesmo que a UC já tenha outra, com histórico. Simulação é o
 * padrão: confere tudo e desfaz.
 */
@Service
class ClassificacaoUcLote {

    static final String PLANILHA = "Classificação da UC";

    record Opcoes(Path arquivo, Path saida, long autor, boolean gravar) {}

    private final UnidadesConsumidoras ucs;
    private final ClassificacoesUc classificacoes;
    private final JdbcClient jdbc;
    private final TransactionTemplate transacao;
    private final Clock clock;

    ClassificacaoUcLote(
            UnidadesConsumidoras ucs,
            ClassificacoesUc classificacoes,
            JdbcClient jdbc,
            PlatformTransactionManager transacoes,
            Clock clock) {
        this.ucs = ucs;
        this.classificacoes = classificacoes;
        this.jdbc = jdbc;
        this.transacao = new TransactionTemplate(transacoes);
        this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    ImportadorGdash.Execucao executar(Opcoes opcoes) throws IOException {
        Instant inicio = clock.instant();
        Relatorio relatorio = new Relatorio();
        Conteudo conteudo =
                opcoes.arquivo().getFileName().toString().toLowerCase().endsWith(".csv")
                        ? ModeloComercialLote.csv(opcoes.arquivo())
                        : Planilha.ler(opcoes.arquivo(), null);
        Set<String> vistas = new HashSet<>();
        for (Linha l : conteudo.linhas()) {
            String numero = l.get("Número da UC", "UC", "Número do Cliente", "Unidade consumidora");
            try {
                if (numero == null || numero.isBlank()) {
                    throw new ImportadorGdash.Recusa("Número da UC vazio");
                }
                if (!vistas.add(Normalizacao.chaveUc(numero))) {
                    throw new ImportadorGdash.Recusa("UC repetida no arquivo (fica a primeira linha)");
                }
                ClassificacaoTarifaria classificacao = ClassificacaoTarifaria.ler(
                                l.get("Classificação", "Classificação tarifária", "Classe"))
                        .orElseThrow(() -> new ImportadorGdash.Recusa(
                                "Classificação vazia ou desconhecida (B1, B2, B3, B4 ou MT)"));
                List<ResumoUc> encontradas = ucs.porNumero(numero);
                if (encontradas.isEmpty()) {
                    throw new ImportadorGdash.Recusa("UC não cadastrada no sistema");
                }
                if (encontradas.size() > 1) {
                    throw new ImportadorGdash.Recusa(
                            "Número de UC em mais de uma concessionária: informe na tela da UC");
                }
                long ucId = encontradas.getFirst().id();
                Boolean mudou = transacao.execute(status -> {
                    boolean m = classificacoes.definir(opcoes.autor(), ucId, classificacao);
                    if (!opcoes.gravar()) {
                        status.setRollbackOnly();
                    }
                    return m;
                });
                Resultado resultado = Boolean.TRUE.equals(mudou) ? Resultado.ATUALIZADO : Resultado.SEM_MUDANCA;
                relatorio.registrar(PLANILHA, l.numero(), null, resultado, "Classificação " + classificacao.name());
                relatorio.contar("classificacoes." + resultado.name().toLowerCase());
            } catch (ImportadorGdash.Recusa e) {
                relatorio.registrar(PLANILHA, l.numero(), null, Resultado.RECUSADO, e.getMessage());
                relatorio.contar("classificacoes.recusadas");
            }
        }
        if (opcoes.gravar()) {
            Map<String, Long> contagens = relatorio.contagens();
            transacao.executeWithoutResult(s -> jdbc.sql("insert into importacao_gdash"
                            + " (tipo, modo, autor_usuario_id, iniciada_em, concluida_em, contagens)"
                            + " values ('CLASSIFICACAO_UC', 'GRAVACAO', :autor, :inicio, :fim, :contagens)")
                    .param("autor", opcoes.autor())
                    .param("inicio", Timestamp.from(inicio))
                    .param("fim", Timestamp.from(clock.instant()))
                    .param("contagens", ImportadorGdash.json(contagens))
                    .update());
        }
        Files.createDirectories(opcoes.saida());
        String prefixo = "classificacao-uc-"
                + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(inicio.atZone(Normalizacao.FUSO))
                + (opcoes.gravar() ? "-gravacao" : "-simulacao");
        Path csv = opcoes.saida().resolve(prefixo + "-relatorio.csv");
        Path resumo = opcoes.saida().resolve(prefixo + "-resumo.txt");
        relatorio.escreverCsv(csv);
        relatorio.escreverResumo(
                resumo,
                "Classificação da UC em lote — " + (opcoes.gravar() ? "GRAVAÇÃO" : "SIMULAÇÃO (nada foi gravado)")
                        + " — " + inicio);
        return new ImportadorGdash.Execucao(relatorio.contagens(), csv, resumo, relatorio);
    }
}
