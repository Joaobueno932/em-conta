package br.com.emconta.importacao;

import br.com.emconta.associados.ImportacaoAssociados;
import br.com.emconta.associados.ModeloComercial;
import br.com.emconta.importacao.Planilha.Conteudo;
import br.com.emconta.importacao.Planilha.Linha;
import br.com.emconta.importacao.Relatorio.Resultado;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Modelo comercial em lote por planilha (.xlsx ou .csv com ";"): colunas "CPF/CNPJ" e "Modelo" (Associação, Locação,
 * Autoconsumo, Varejo). Passa pelo cadastro: histórico, e locação exige usinas exclusivas. Simulação é o padrão.
 */
@Service
class ModeloComercialLote {

    static final String PLANILHA = "Modelo comercial";

    record Opcoes(Path arquivo, Path saida, long autor, boolean gravar) {}

    private final ImportacaoAssociados associados;
    private final JdbcClient jdbc;
    private final TransactionTemplate transacao;
    private final Clock clock;

    ModeloComercialLote(
            ImportacaoAssociados associados, JdbcClient jdbc, PlatformTransactionManager transacoes, Clock clock) {
        this.associados = associados;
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
                        ? csv(opcoes.arquivo())
                        : Planilha.ler(opcoes.arquivo(), null);
        Set<String> vistos = new HashSet<>();
        for (Linha l : conteudo.linhas()) {
            String documento = Normalizacao.digitos(l.get("CPF/CNPJ", "CNPJ/CPF", "Documento", "CPF", "CNPJ"));
            try {
                if (documento.isEmpty()) {
                    throw new ImportadorGdash.Recusa("CPF/CNPJ vazio");
                }
                if (!vistos.add(documento)) {
                    throw new ImportadorGdash.Recusa("CPF/CNPJ repetido no arquivo (fica a primeira linha)");
                }
                ModeloComercial modelo = modelo(l.get("Modelo", "Modelo comercial"))
                        .orElseThrow(() -> new ImportadorGdash.Recusa(
                                "Modelo vazio ou desconhecido (Associação, Locação, Autoconsumo, Varejo)"));
                long associadoId = associados
                        .associadoPorDocumento(documento)
                        .orElseThrow(() -> new ImportadorGdash.Recusa("CPF/CNPJ sem associado no sistema"));
                Boolean mudou = transacao.execute(status -> {
                    boolean m = associados.definirModeloComercial(opcoes.autor(), associadoId, modelo);
                    if (!opcoes.gravar()) {
                        status.setRollbackOnly();
                    }
                    return m;
                });
                Resultado resultado = Boolean.TRUE.equals(mudou) ? Resultado.ATUALIZADO : Resultado.SEM_MUDANCA;
                relatorio.registrar(PLANILHA, l.numero(), null, resultado, "Modelo " + modelo.rotulo());
                relatorio.contar("modelos." + resultado.name().toLowerCase());
            } catch (ImportadorGdash.Recusa | ImportacaoAssociados.Recusa e) {
                relatorio.registrar(PLANILHA, l.numero(), null, Resultado.RECUSADO, e.getMessage());
                relatorio.contar("modelos.recusados");
            }
        }
        if (opcoes.gravar()) {
            Map<String, Long> contagens = relatorio.contagens();
            transacao.executeWithoutResult(s -> jdbc.sql("insert into importacao_gdash"
                            + " (tipo, modo, autor_usuario_id, iniciada_em, concluida_em, contagens)"
                            + " values ('MODELO_COMERCIAL', 'GRAVACAO', :autor, :inicio, :fim, :contagens)")
                    .param("autor", opcoes.autor())
                    .param("inicio", Timestamp.from(inicio))
                    .param("fim", Timestamp.from(clock.instant()))
                    .param("contagens", ImportadorGdash.json(contagens))
                    .update());
        }
        Files.createDirectories(opcoes.saida());
        String prefixo = "modelo-comercial-"
                + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(inicio.atZone(Normalizacao.FUSO))
                + (opcoes.gravar() ? "-gravacao" : "-simulacao");
        Path csv = opcoes.saida().resolve(prefixo + "-relatorio.csv");
        Path resumo = opcoes.saida().resolve(prefixo + "-resumo.txt");
        relatorio.escreverCsv(csv);
        relatorio.escreverResumo(
                resumo,
                "Modelo comercial em lote — " + (opcoes.gravar() ? "GRAVAÇÃO" : "SIMULAÇÃO (nada foi gravado)") + " — "
                        + inicio);
        return new ImportadorGdash.Execucao(relatorio.contagens(), csv, resumo, relatorio);
    }

    static Optional<ModeloComercial> modelo(String texto) {
        String r = Normalizacao.rotulo(texto);
        for (ModeloComercial m : ModeloComercial.values()) {
            if (r.equals(m.name()) || r.equals(Normalizacao.rotulo(m.rotulo()))) {
                return Optional.of(m);
            }
        }
        return Optional.empty();
    }

    /** CSV com ";" ou ",", cabeçalho na primeira linha. */
    static Conteudo csv(Path arquivo) throws IOException {
        List<String> texto = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
        if (texto.isEmpty()) {
            return new Conteudo(List.of(), List.of());
        }
        String primeira = texto.get(0).replace("﻿", "");
        String separador = primeira.contains(";") ? ";" : ",";
        List<String> cabecalho = new ArrayList<>();
        for (String c : primeira.split(separador, -1)) {
            cabecalho.add(Normalizacao.chave(c.replace("\"", "")));
        }
        List<Linha> linhas = new ArrayList<>();
        for (int i = 1; i < texto.size(); i++) {
            if (texto.get(i).isBlank()) {
                continue;
            }
            String[] campos = texto.get(i).split(separador, -1);
            Map<String, String> valores = new LinkedHashMap<>();
            for (int c = 0; c < Math.min(campos.length, cabecalho.size()); c++) {
                String v = campos[c].replace("\"", "").strip();
                if (!v.isEmpty()) {
                    valores.putIfAbsent(cabecalho.get(c), v);
                }
            }
            linhas.add(new Linha(i + 1, valores));
        }
        return new Conteudo(List.copyOf(cabecalho), linhas);
    }
}
