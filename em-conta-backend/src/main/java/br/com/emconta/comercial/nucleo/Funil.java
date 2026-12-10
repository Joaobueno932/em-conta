package br.com.emconta.comercial.nucleo;

import br.com.emconta.associados.CatalogoAssociados;
import br.com.emconta.contratos.CatalogoContratos;
import br.com.emconta.contratos.ContratoAssinado;
import br.com.emconta.contratos.ContratoRecusado;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Funil de vendas (M10, decisões provisórias de 06/12/2026). Etapas, motivos de perda e critérios de "não se
 * encaixa" vêm das tabelas ({@code funil_etapa}, {@code funil_motivo_perda}, {@code funil_criterio}). Regras de
 * movimentação: sem retrocesso; Em negociação exige responsável; Pendente assinatura exige um contrato ligado (gerado
 * em Contratos); Associados só pelo evento {@link ContratoAssinado} do contrato ligado (nunca à mão); resultado final
 * não volta. A oportunidade não cria cadastro em Associados; a duplicidade (telefone ou CPF já cadastrados, ou outra
 * oportunidade aberta com o telefone) é recusada sem sobrescrever nada. A proposta fica fora até a DP-02.
 */
@Service
public class Funil {

    public enum Origem {
        WHATSAPP,
        LP,
        INDICACAO,
        /** Importada do GDASH (clientes que ainda não tinham assinado ou que foram perdidos). */
        GDASH
    }

    public static class Falha extends RuntimeException {
        private final HttpStatus status;
        private final String codigo;
        private final String campo;
        private final Map<String, Object> extras;

        Falha(HttpStatus status, String codigo, String campo, String mensagem, Map<String, Object> extras) {
            super(mensagem);
            this.status = status;
            this.codigo = codigo;
            this.campo = campo;
            this.extras = extras;
        }

        public HttpStatus status() {
            return status;
        }

        public String codigo() {
            return codigo;
        }

        public String campo() {
            return campo;
        }

        public Map<String, Object> extras() {
            return extras;
        }
    }

    static Falha campo(String campo, String mensagem) {
        return new Falha(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", campo, mensagem, null);
    }

    static Falha conflito(String codigo, String mensagem) {
        return new Falha(HttpStatus.CONFLICT, codigo, null, mensagem, null);
    }

    public record Etapa(String codigo, String rotulo, int ordem, boolean resultado) {}

    public record Item(long id, String rotulo, String rotuloResumo) {}

    public record Configuracao(List<Etapa> etapas, List<Item> motivosPerda, List<Item> criterios) {}

    public record Tarefa(
            long id, String titulo, String descricao, LocalDate prazo, long responsavelId, Instant concluidaEm) {}

    public record Evento(String tipo, String etapa, String texto, String corpo, Long autorId, Instant ocorridoEm) {}

    public record Oportunidade(
            long id,
            String codigo,
            String nome,
            String telefone,
            String cpfMascarado,
            String email,
            Origem origem,
            Long responsavelId,
            String etapa,
            Instant etapaDesde,
            Long motivoPerdaId,
            Long criterioId,
            String resultadoTexto,
            Instant resultadoEm,
            Long contratoId,
            Long associadoId,
            String pendencia,
            Instant criadoEm,
            long versao,
            List<Tarefa> tarefas,
            List<Evento> eventos) {}

    public record Filtro(
            String busca, List<String> etapas, List<Origem> origens, List<Long> responsaveis, String tarefas) {}

    public record Nova(String nome, String telefone, String cpf, String email, Origem origem, Long responsavelId) {}

    public record Resumo(
            long entradas,
            long convertidas,
            long abertas,
            long perdidas,
            long naoEncaixam,
            long alcancaramNegociacao,
            long alcancaramPendente,
            Map<String, Long> perdas,
            Map<String, Long> naoEncaixa,
            Map<String, Long> porEtapa) {}

    private static final Pattern NAO_DIGITO = Pattern.compile("\\D");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final JdbcClient jdbc;
    private final CatalogoAssociados associados;
    private final CatalogoContratos contratos;
    private final Clock clock;
    private final ZoneId fuso = ZoneId.of("America/Campo_Grande");

    Funil(JdbcClient jdbc, CatalogoAssociados associados, CatalogoContratos contratos, Clock clock) {
        this.jdbc = jdbc;
        this.associados = associados;
        this.contratos = contratos;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ configuração

    @Transactional(readOnly = true)
    public Configuracao configuracao() {
        return new Configuracao(
                jdbc.sql("select codigo, rotulo, ordem, resultado from funil_etapa where ativa order by ordem")
                        .query((rs, n) -> new Etapa(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getBoolean(4)))
                        .list(),
                jdbc.sql("select id, rotulo from funil_motivo_perda where ativo order by ordem")
                        .query((rs, n) -> new Item(rs.getLong(1), rs.getString(2), rs.getString(2)))
                        .list(),
                jdbc.sql("select id, rotulo, rotulo_resumo from funil_criterio where ativo order by ordem")
                        .query((rs, n) -> new Item(rs.getLong(1), rs.getString(2), rs.getString(3)))
                        .list());
    }

    // ------------------------------------------------------------------ criação

    @Transactional
    public long criar(long autor, Nova nova) {
        String nome = nova.nome() == null ? "" : nova.nome().strip();
        if (nome.length() < 3 || nome.length() > 200) {
            throw campo("nome", "Informe o nome (3 a 200 caracteres).");
        }
        String telefone = nova.telefone() == null
                ? ""
                : NAO_DIGITO.matcher(nova.telefone()).replaceAll("");
        if (telefone.length() < 10 || telefone.length() > 13) {
            throw campo("telefone", "Informe o telefone com DDD.");
        }
        String cpf = nova.cpf() == null || nova.cpf().isBlank()
                ? null
                : NAO_DIGITO.matcher(nova.cpf()).replaceAll("");
        if (cpf != null && !cpfValido(cpf)) {
            throw campo("cpf", "Informe um CPF válido.");
        }
        String email = nova.email() == null || nova.email().isBlank()
                ? null
                : nova.email().strip().toLowerCase();
        if (email != null && !EMAIL.matcher(email).matches()) {
            throw campo("email", "Informe um e-mail válido.");
        }
        if (nova.origem() == null) {
            throw campo("origem", "Escolha a origem.");
        }
        duplicidade(telefone, cpf);
        Instant agora = clock.instant();
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.sql("insert into oportunidade (nome, telefone, cpf, email, origem, responsavel_id, etapa, etapa_desde,"
                        + " criado_em, criado_por) values (:nome, :telefone, :cpf, :email, :origem, :responsavel,"
                        + " 'OPORTUNIDADE', :agora, :agora, :autor)")
                .param("nome", nome)
                .param("telefone", telefone)
                .param("cpf", cpf)
                .param("email", email)
                .param("origem", nova.origem().name())
                .param("responsavel", nova.responsavelId())
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .update(chave);
        long id = chave.getKey().longValue();
        evento(id, "ETAPA", "OPORTUNIDADE", "Oportunidade criada", null, autor, agora);
        return id;
    }

    // ------------------------------------------------------------------ importação do GDASH

    /** Etapas em que uma pessoa do GDASH entra no funil (ainda não assinou, ou foi perdida). */
    public enum EtapaImportada {
        OPORTUNIDADE,
        NEGOCIACAO,
        PENDENTE,
        PERDIDO
    }

    public record Importada(
            String gdashId,
            String nome,
            String telefone,
            String cpf,
            String email,
            Long responsavelId,
            EtapaImportada etapa,
            String resultadoTexto,
            Instant resultadoEm) {}

    public enum AcaoImportacao {
        CRIADA,
        ATUALIZADA,
        SEM_MUDANCA
    }

    /**
     * Cria (ou atualiza, pelo id do GDASH) a oportunidade de quem ainda não assinou ou foi perdido. A pendente
     * assinatura fica marcada "importada do GDASH, sem contrato no sistema" e aceita ligar o contrato depois. Depois de
     * a oportunidade andar no funil, a reimportação só atualiza nome, e-mail e responsável. As mesmas recusas de
     * duplicidade da criação manual valem aqui ({@link Falha} com código DUPLICIDADE).
     */
    @Transactional
    public AcaoImportacao importarGdash(long autor, Importada i) {
        String nome = i.nome() == null ? "" : i.nome().strip();
        if (nome.length() < 3) {
            throw campo("nome", "Nome ausente ou curto demais.");
        }
        if (nome.length() > 200) {
            nome = nome.substring(0, 200);
        }
        String telefone =
                i.telefone() == null ? "" : NAO_DIGITO.matcher(i.telefone()).replaceAll("");
        if (telefone.length() > 11 && telefone.startsWith("55")) {
            telefone = telefone.substring(2);
        }
        if (telefone.length() < 10 || telefone.length() > 13) {
            throw campo("telefone", "Sem telefone com DDD: a oportunidade exige telefone.");
        }
        String cpf = i.cpf() == null || i.cpf().isBlank()
                ? null
                : NAO_DIGITO.matcher(i.cpf()).replaceAll("");
        if (cpf != null && !cpfValido(cpf)) {
            cpf = null;
        }
        String email = i.email() == null || i.email().isBlank()
                ? null
                : i.email().strip().toLowerCase();
        if (email != null && (!EMAIL.matcher(email).matches() || email.length() > 254)) {
            email = null;
        }
        String texto = i.resultadoTexto() == null || i.resultadoTexto().isBlank()
                ? null
                : i.resultadoTexto().strip();
        if (texto != null && texto.length() > 500) {
            texto = texto.substring(0, 500);
        }
        Instant agora = clock.instant();
        Optional<Map<String, Object>> existente = jdbc
                .sql("select id, nome, email, responsavel_id, etapa from oportunidade where gdash_id = :g for update")
                .param("g", i.gdashId())
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        if (existente.isPresent()) {
            Map<String, Object> o = existente.get();
            long id = ((Number) o.get("id")).longValue();
            Long responsavelAtual =
                    o.get("responsavel_id") == null ? null : ((Number) o.get("responsavel_id")).longValue();
            if (nome.equals(o.get("nome"))
                    && java.util.Objects.equals(email, o.get("email"))
                    && java.util.Objects.equals(responsavelAtual, i.responsavelId())) {
                return AcaoImportacao.SEM_MUDANCA;
            }
            jdbc.sql("update oportunidade set nome = :nome, email = :email, responsavel_id = :resp, versao = versao + 1"
                            + " where id = :id")
                    .param("nome", nome)
                    .param("email", email)
                    .param("resp", i.responsavelId())
                    .param("id", id)
                    .update();
            evento(id, "NOTA", null, "Atualizada pela reimportação do GDASH", null, autor, agora);
            return AcaoImportacao.ATUALIZADA;
        }
        duplicidade(telefone, cpf);
        String etapa = i.etapa().name();
        boolean resultado = i.etapa() == EtapaImportada.PERDIDO;
        boolean semContrato = i.etapa() == EtapaImportada.PENDENTE;
        String pendencia = semContrato ? "Importada do GDASH, sem contrato no sistema: gere o contrato e ligue" : null;
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.sql("insert into oportunidade (nome, telefone, cpf, email, origem, responsavel_id, etapa, etapa_desde,"
                        + " resultado_texto, resultado_em, pendencia, gdash_id, importada_gdash_em, sem_contrato_gdash,"
                        + " criado_em, criado_por) values (:nome, :telefone, :cpf, :email, 'GDASH', :responsavel, :etapa,"
                        + " :agora, :texto, :resultadoEm, :pendencia, :gdash, :agora, :semContrato, :agora, :autor)")
                .param("nome", nome)
                .param("telefone", telefone)
                .param("cpf", cpf)
                .param("email", email)
                .param("responsavel", i.responsavelId())
                .param("etapa", etapa)
                .param("agora", Timestamp.from(agora))
                .param("texto", texto)
                .param(
                        "resultadoEm",
                        resultado ? Timestamp.from(i.resultadoEm() == null ? agora : i.resultadoEm()) : null)
                .param("pendencia", pendencia)
                .param("gdash", i.gdashId())
                .param("semContrato", semContrato)
                .param("autor", autor)
                .update(chave);
        long id = chave.getKey().longValue();
        evento(
                id,
                "ETAPA",
                etapa,
                resultado ? "Importada do GDASH como perdida" : "Importada do GDASH",
                texto,
                autor,
                agora);
        return AcaoImportacao.CRIADA;
    }

    /** Já é associado (telefone ou CPF) ou já há oportunidade aberta com o telefone: nada é criado nem sobrescrito. */
    private void duplicidade(String telefone, String cpf) {
        Map<String, Object> extras = new LinkedHashMap<>();
        var sugeridos = associados.sugeridosPorTelefone(telefone, 1);
        if (!sugeridos.isEmpty()) {
            extras.put("associadoId", sugeridos.getFirst().id());
            extras.put("nome", sugeridos.getFirst().nome());
            throw new Falha(
                    HttpStatus.CONFLICT,
                    "DUPLICIDADE",
                    "telefone",
                    "Já existe um associado com este telefone. Nada foi criado.",
                    extras);
        }
        if (cpf != null) {
            var porDocumento = associados.porDocumento(cpf);
            if (porDocumento.isPresent()) {
                extras.put("associadoId", porDocumento.get().id());
                extras.put("nome", porDocumento.get().nome());
                throw new Falha(
                        HttpStatus.CONFLICT,
                        "DUPLICIDADE",
                        "cpf",
                        "Já existe um associado com este CPF. Nada foi criado.",
                        extras);
            }
        }
        Optional<Long> aberta = jdbc.sql("select o.id from oportunidade o join funil_etapa e on e.codigo = o.etapa"
                        + " where o.telefone = :t and not e.resultado limit 1")
                .param("t", telefone)
                .query(Long.class)
                .optional();
        if (aberta.isPresent()) {
            extras.put("oportunidadeId", aberta.get());
            throw new Falha(
                    HttpStatus.CONFLICT,
                    "DUPLICIDADE",
                    "telefone",
                    "Já existe uma oportunidade aberta com este telefone. Nada foi criado.",
                    extras);
        }
    }

    private static boolean cpfValido(String cpf) {
        if (cpf.length() != 11 || cpf.chars().distinct().count() == 1) {
            return false;
        }
        for (int t = 9; t < 11; t++) {
            int soma = 0;
            for (int i = 0; i < t; i++) {
                soma += (cpf.charAt(i) - '0') * (t + 1 - i);
            }
            int d = (soma * 10) % 11 % 10;
            if (d != cpf.charAt(t) - '0') {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ movimentação

    private Map<String, Object> travarAberta(long id, long versao) {
        Map<String, Object> o = jdbc
                .sql("select o.*, e.resultado from oportunidade o join funil_etapa e"
                        + " on e.codigo = o.etapa where o.id = :id for update")
                .param("id", id)
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElseThrow(Funil::naoEncontrada);
        if (((Number) o.get("versao")).longValue() != versao) {
            throw conflito("CONFLITO_CONCORRENTE", "A oportunidade mudou. Recarregue e tente de novo.");
        }
        if (Boolean.TRUE.equals(o.get("resultado")) || Integer.valueOf(1).equals(o.get("resultado"))) {
            throw conflito("RESULTADO_FINAL", "Resultado final: a oportunidade não volta ao funil.");
        }
        return o;
    }

    @Transactional
    public void iniciarNegociacao(long autor, long id, long versao, Long responsavelId) {
        Map<String, Object> o = travarAberta(id, versao);
        if (!"OPORTUNIDADE".equals(o.get("etapa"))) {
            throw conflito("ETAPA_INVALIDA", "Só a oportunidade em \"Oportunidades\" inicia a negociação.");
        }
        Long responsavel = responsavelId != null ? responsavelId : (Long) o.get("responsavel_id");
        if (responsavel == null) {
            throw campo("responsavelId", "Escolha o responsável pela negociação.");
        }
        Instant agora = clock.instant();
        jdbc.sql("update oportunidade set etapa = 'NEGOCIACAO', etapa_desde = :agora, responsavel_id = :resp,"
                        + " versao = versao + 1 where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("resp", responsavel)
                .param("id", id)
                .update();
        evento(id, "ETAPA", "NEGOCIACAO", "Negociação iniciada", null, autor, agora);
    }

    /** Liga o contrato gerado em Contratos; a oportunidade passa a Pendente assinatura. */
    @Transactional
    public void ligarContrato(long autor, long id, long versao, long contratoId) {
        Map<String, Object> o = travarAberta(id, versao);
        // A pendente assinatura importada do GDASH não tem contrato no sistema: o contrato é gerado e ligado depois.
        boolean semContratoGdash = "PENDENTE".equals(o.get("etapa"))
                && o.get("contrato_id") == null
                && (Boolean.TRUE.equals(o.get("sem_contrato_gdash"))
                        || Integer.valueOf(1).equals(o.get("sem_contrato_gdash")));
        if (!"NEGOCIACAO".equals(o.get("etapa")) && !semContratoGdash) {
            throw conflito("ETAPA_INVALIDA", "O contrato é ligado à oportunidade em negociação.");
        }
        String situacao = contratos
                .obter(contratoId)
                .orElseThrow(() -> new Falha(
                        HttpStatus.NOT_FOUND,
                        "CONTRATO_NAO_ENCONTRADO",
                        "contratoId",
                        "Contrato não encontrado.",
                        null))
                .situacao();
        if (!List.of("RASCUNHO", "AGUARDANDO", "PARCIAL").contains(situacao)) {
            throw conflito("CONTRATO_ENCERRADO", "Ligue um contrato ainda aguardando assinatura.");
        }
        Instant agora = clock.instant();
        try {
            jdbc.sql("update oportunidade set etapa = 'PENDENTE', etapa_desde = :agora, contrato_id = :c,"
                            + " pendencia = 'Aguardando assinaturas', sem_contrato_gdash = false,"
                            + " versao = versao + 1 where id = :id")
                    .param("agora", Timestamp.from(agora))
                    .param("c", contratoId)
                    .param("id", id)
                    .update();
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw conflito("CONTRATO_JA_LIGADO", "Este contrato já está ligado a outra oportunidade.");
        }
        evento(id, "ETAPA", "PENDENTE", "Contrato ligado · aguardando assinaturas", null, autor, agora);
    }

    @Transactional
    public void marcarPerdido(long autor, long id, long versao, long motivoId, String observacao) {
        travarAberta(id, versao);
        String motivo = jdbc.sql("select rotulo from funil_motivo_perda where id = :m and ativo")
                .param("m", motivoId)
                .query(String.class)
                .optional()
                .orElseThrow(() -> campo("motivoId", "Escolha um dos motivos de perda."));
        String obs = observacao == null || observacao.isBlank() ? null : observacao.strip();
        encerrar(autor, id, "PERDIDO", "motivo_perda_id", motivoId, obs, "Marcado como perdido: " + motivo);
    }

    @Transactional
    public void registrarNaoEncaixa(long autor, long id, long versao, long criterioId, String evidencia) {
        travarAberta(id, versao);
        String criterio = jdbc.sql("select rotulo from funil_criterio where id = :c and ativo")
                .param("c", criterioId)
                .query(String.class)
                .optional()
                .orElseThrow(() -> campo("criterioId", "Escolha um dos critérios."));
        String texto = evidencia == null ? "" : evidencia.strip();
        if (texto.length() < 5 || texto.length() > 500) {
            throw campo("evidencia", "Descreva a evidência (5 a 500 caracteres).");
        }
        encerrar(autor, id, "NAO_ENCAIXA", "criterio_id", criterioId, texto, "Não se encaixa: " + criterio);
    }

    private void encerrar(long autor, long id, String etapa, String coluna, long valor, String texto, String evento) {
        Instant agora = clock.instant();
        jdbc.sql("update oportunidade set etapa = :etapa, etapa_desde = :agora, " + coluna + " = :valor,"
                        + " resultado_texto = :texto, resultado_em = :agora, pendencia = null, versao = versao + 1"
                        + " where id = :id")
                .param("etapa", etapa)
                .param("agora", Timestamp.from(agora))
                .param("valor", valor)
                .param("texto", texto)
                .param("id", id)
                .update();
        evento(id, "ETAPA", etapa, evento, texto, autor, agora);
    }

    // ------------------------------------------------------------------ contrato assinado ou recusado

    /** Conversão automática: o contrato ligado foi assinado por todos. */
    @ApplicationModuleListener
    void contratoAssinado(ContratoAssinado evento) {
        Instant agora = clock.instant();
        int alteradas = jdbc.sql("update oportunidade set etapa = 'ASSOCIADO', etapa_desde = :agora,"
                        + " associado_id = :associado, resultado_em = :agora, resultado_texto = 'Convertida em associado',"
                        + " pendencia = null, versao = versao + 1 where contrato_id = :c and etapa = 'PENDENTE'")
                .param("agora", Timestamp.from(agora))
                .param("associado", evento.associadoId())
                .param("c", evento.contratoId())
                .update();
        if (alteradas > 0) {
            jdbc.sql("select id from oportunidade where contrato_id = :c")
                    .param("c", evento.contratoId())
                    .query(Long.class)
                    .optional()
                    .ifPresent(id -> evento(
                            id,
                            "ETAPA",
                            "ASSOCIADO",
                            "Assinaturas concluídas · convertida em associado",
                            null,
                            null,
                            agora));
        }
    }

    @ApplicationModuleListener
    void contratoRecusado(ContratoRecusado evento) {
        jdbc.sql("update oportunidade set pendencia = 'Contrato recusado: gere outro em Contratos e ligue de novo',"
                        + " contrato_id = null, etapa = 'NEGOCIACAO', etapa_desde = :agora, versao = versao + 1"
                        + " where contrato_id = :c and etapa = 'PENDENTE'")
                .param("agora", Timestamp.from(clock.instant()))
                .param("c", evento.contratoId())
                .update();
    }

    // ------------------------------------------------------------------ tarefas

    @Transactional
    public void criarTarefa(long autor, long id, String titulo, String descricao, LocalDate prazo, long responsavel) {
        oportunidade(id);
        String t = titulo == null ? "" : titulo.strip();
        if (t.isEmpty() || t.length() > 120) {
            throw campo("titulo", "Informe o título (até 120 caracteres).");
        }
        if (prazo == null) {
            throw campo("prazo", "Informe o prazo.");
        }
        Instant agora = clock.instant();
        jdbc.sql(
                        "insert into oportunidade_tarefa (oportunidade_id, titulo, descricao, prazo, responsavel_id, criada_em)"
                                + " values (:o, :t, :d, :p, :r, :agora)")
                .param("o", id)
                .param("t", t)
                .param("d", descricao == null || descricao.isBlank() ? null : descricao.strip())
                .param("p", prazo)
                .param("r", responsavel)
                .param("agora", Timestamp.from(agora))
                .update();
        evento(id, "ATIVIDADE", null, "Tarefa criada: " + t + " · prazo " + prazo, null, autor, agora);
    }

    @Transactional
    public void concluirTarefa(long autor, long id, long tarefaId) {
        int n = jdbc.sql("update oportunidade_tarefa set concluida_em = :agora, concluida_por = :autor"
                        + " where id = :t and oportunidade_id = :o and concluida_em is null")
                .param("agora", Timestamp.from(clock.instant()))
                .param("autor", autor)
                .param("t", tarefaId)
                .param("o", id)
                .update();
        if (n == 0) {
            throw new Falha(HttpStatus.NOT_FOUND, "TAREFA_NAO_ENCONTRADA", null, "Tarefa aberta não encontrada.", null);
        }
    }

    // ------------------------------------------------------------------ consultas

    private static final String SELECT = "select o.* from oportunidade o";

    @Transactional(readOnly = true)
    public List<Oportunidade> listar(Filtro f) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        if (f.etapas() != null && !f.etapas().isEmpty()) {
            condicoes.add("o.etapa in (:etapas)");
            params.put("etapas", f.etapas());
        }
        if (f.origens() != null && !f.origens().isEmpty()) {
            condicoes.add("o.origem in (:origens)");
            params.put("origens", f.origens().stream().map(Enum::name).toList());
        }
        if (f.responsaveis() != null && !f.responsaveis().isEmpty()) {
            condicoes.add("o.responsavel_id in (:resps)");
            params.put("resps", f.responsaveis());
        }
        if ("PENDENTE".equals(f.tarefas()) || "VENCIDA".equals(f.tarefas())) {
            condicoes.add("exists (select 1 from oportunidade_tarefa t where t.oportunidade_id = o.id"
                    + " and t.concluida_em is null" + ("VENCIDA".equals(f.tarefas()) ? " and t.prazo < :hoje" : "")
                    + ")");
            params.put("hoje", LocalDate.now(clock.withZone(fuso)));
        }
        String termo = f.busca() == null ? "" : f.busca().strip();
        if (!termo.isEmpty()) {
            String digitos = NAO_DIGITO.matcher(termo).replaceAll("");
            condicoes.add("(o.nome like :trecho escape '!'" + (digitos.length() >= 4 ? " or o.telefone like :tel" : "")
                    + (termo.toUpperCase().startsWith("OP-") ? " or o.id = :codigo" : "") + ")");
            params.put(
                    "trecho", "%" + termo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
            params.put("tel", "%" + digitos + "%");
            params.put("codigo", digitos.isEmpty() ? -1 : Long.parseLong(digitos));
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        return jdbc
                .sql(SELECT + where + " order by o.etapa_desde desc, o.id desc limit 500")
                .params(params)
                .query((rs, n) -> oportunidade(rs, List.of(), List.of()))
                .list()
                .stream()
                .map(o -> new Oportunidade(
                        o.id(),
                        o.codigo(),
                        o.nome(),
                        o.telefone(),
                        o.cpfMascarado(),
                        o.email(),
                        o.origem(),
                        o.responsavelId(),
                        o.etapa(),
                        o.etapaDesde(),
                        o.motivoPerdaId(),
                        o.criterioId(),
                        o.resultadoTexto(),
                        o.resultadoEm(),
                        o.contratoId(),
                        o.associadoId(),
                        o.pendencia(),
                        o.criadoEm(),
                        o.versao(),
                        tarefas(o.id()),
                        List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Oportunidade oportunidade(long id) {
        return jdbc.sql(SELECT + " where o.id = :id")
                .param("id", id)
                .query((rs, n) -> oportunidade(rs, tarefas(id), eventos(id)))
                .optional()
                .orElseThrow(Funil::naoEncontrada);
    }

    private List<Tarefa> tarefas(long id) {
        return jdbc.sql("select * from oportunidade_tarefa where oportunidade_id = :o order by prazo, id")
                .param("o", id)
                .query((rs, n) -> new Tarefa(
                        rs.getLong("id"),
                        rs.getString("titulo"),
                        rs.getString("descricao"),
                        rs.getObject("prazo", LocalDate.class),
                        rs.getLong("responsavel_id"),
                        rs.getTimestamp("concluida_em") == null
                                ? null
                                : rs.getTimestamp("concluida_em").toInstant()))
                .list();
    }

    private List<Evento> eventos(long id) {
        return jdbc.sql("select * from oportunidade_evento where oportunidade_id = :o order by ocorrido_em, id")
                .param("o", id)
                .query((rs, n) -> new Evento(
                        rs.getString("tipo"),
                        rs.getString("etapa"),
                        rs.getString("texto"),
                        rs.getString("corpo"),
                        rs.getObject("autor_usuario_id", Long.class),
                        rs.getTimestamp("ocorrido_em").toInstant()))
                .list();
    }

    /**
     * Visão geral do período (criadas em [inicio, fim)): entradas, resultado de cada uma, quantas alcançaram a
     * negociação e a assinatura (pelos eventos de etapa), perdas por motivo, não se encaixam por critério e as abertas
     * por etapa.
     */
    @Transactional(readOnly = true)
    public Resumo resumo(Instant inicio, Instant fim, Long responsavelId, Origem origem) {
        StringBuilder where = new StringBuilder(" where o.criado_em >= :inicio and o.criado_em < :fim");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("inicio", Timestamp.from(inicio));
        params.put("fim", Timestamp.from(fim));
        if (responsavelId != null) {
            where.append(" and o.responsavel_id = :resp");
            params.put("resp", responsavelId);
        }
        if (origem != null) {
            where.append(" and o.origem = :origem");
            params.put("origem", origem.name());
        }
        Map<String, Long> porEtapa = new LinkedHashMap<>();
        jdbc.sql("select o.etapa, count(*) from oportunidade o" + where + " group by o.etapa")
                .params(params)
                .query((rs, n) -> porEtapa.put(rs.getString(1), rs.getLong(2)))
                .list();
        long entradas = porEtapa.values().stream().mapToLong(Long::longValue).sum();
        long negociacao = alcancaram(where.toString(), params, List.of("NEGOCIACAO", "PENDENTE", "ASSOCIADO"));
        long pendente = alcancaram(where.toString(), params, List.of("PENDENTE", "ASSOCIADO"));
        Map<String, Long> perdas = new LinkedHashMap<>();
        jdbc.sql("select m.rotulo, (select count(*) from oportunidade o" + where
                        + " and o.motivo_perda_id = m.id) from funil_motivo_perda m where m.ativo order by m.ordem")
                .params(params)
                .query((rs, n) -> perdas.put(rs.getString(1), rs.getLong(2)))
                .list();
        Map<String, Long> naoEncaixa = new LinkedHashMap<>();
        jdbc.sql("select c.rotulo_resumo, (select count(*) from oportunidade o" + where
                        + " and o.criterio_id = c.id) from funil_criterio c where c.ativo order by c.ordem")
                .params(params)
                .query((rs, n) -> naoEncaixa.put(rs.getString(1), rs.getLong(2)))
                .list();
        long abertas = porEtapa.getOrDefault("OPORTUNIDADE", 0L)
                + porEtapa.getOrDefault("NEGOCIACAO", 0L)
                + porEtapa.getOrDefault("PENDENTE", 0L);
        return new Resumo(
                entradas,
                porEtapa.getOrDefault("ASSOCIADO", 0L),
                abertas,
                porEtapa.getOrDefault("PERDIDO", 0L),
                porEtapa.getOrDefault("NAO_ENCAIXA", 0L),
                negociacao,
                pendente,
                perdas,
                naoEncaixa,
                porEtapa);
    }

    private long alcancaram(String where, Map<String, Object> params, List<String> etapas) {
        return jdbc.sql("select count(distinct o.id) from oportunidade o join oportunidade_evento e"
                        + " on e.oportunidade_id = o.id and e.tipo = 'ETAPA' and e.etapa in (:etapas)" + where)
                .params(params)
                .param("etapas", etapas)
                .query(Long.class)
                .single();
    }

    private void evento(long id, String tipo, String etapa, String texto, String corpo, Long autor, Instant agora) {
        jdbc.sql("insert into oportunidade_evento (oportunidade_id, tipo, etapa, texto, corpo, autor_usuario_id,"
                        + " ocorrido_em) values (:o, :tipo, :etapa, :texto, :corpo, :autor, :agora)")
                .param("o", id)
                .param("tipo", tipo)
                .param("etapa", etapa)
                .param("texto", texto)
                .param("corpo", corpo)
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    private static Oportunidade oportunidade(ResultSet rs, List<Tarefa> tarefas, List<Evento> eventos)
            throws SQLException {
        long id = rs.getLong("id");
        String cpf = rs.getString("cpf");
        return new Oportunidade(
                id,
                "OP-%04d".formatted(id),
                rs.getString("nome"),
                rs.getString("telefone"),
                cpf == null ? null : "***." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-**",
                rs.getString("email"),
                Origem.valueOf(rs.getString("origem")),
                rs.getObject("responsavel_id", Long.class),
                rs.getString("etapa"),
                rs.getTimestamp("etapa_desde").toInstant(),
                rs.getObject("motivo_perda_id", Long.class),
                rs.getObject("criterio_id", Long.class),
                rs.getString("resultado_texto"),
                rs.getTimestamp("resultado_em") == null
                        ? null
                        : rs.getTimestamp("resultado_em").toInstant(),
                rs.getObject("contrato_id", Long.class),
                rs.getObject("associado_id", Long.class),
                rs.getString("pendencia"),
                rs.getTimestamp("criado_em").toInstant(),
                rs.getLong("versao"),
                tarefas,
                eventos);
    }

    static Falha naoEncontrada() {
        return new Falha(
                HttpStatus.NOT_FOUND, "OPORTUNIDADE_NAO_ENCONTRADA", null, "Oportunidade não encontrada.", null);
    }
}
