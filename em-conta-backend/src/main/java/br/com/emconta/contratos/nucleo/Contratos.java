package br.com.emconta.contratos.nucleo;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.CatalogoAssociados;
import br.com.emconta.associados.CatalogoAssociados.Contratante;
import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.configuracoes.EmpresaContratada;
import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.configuracoes.ParametrosSistema;
import br.com.emconta.contratos.ContratoAssinado;
import br.com.emconta.contratos.ContratoRecusado;
import br.com.emconta.contratos.assinatura.AssinaturaEletronica;
import br.com.emconta.documentos.GeracaoDocumentos;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Contratos (M9, decisões provisórias de 06/12/2026).
 *
 * <ul>
 *   <li><b>Geração</b>: o documento sai da versão disponível do modelo escolhido (Documentos) com os dados do
 *       associado, das UCs e da empresa; condições comerciais (desconto, valor previsto, vencimento e proposta)
 *       ficam "—" até a proposta existir (DP-02). O PDF é guardado e a versão do modelo fica no contrato.
 *   <li><b>Assinatura</b>: ordem sequencial — o associado primeiro, depois a Em Conta (quem envia). Só o
 *       signatário da vez recebe o pedido; quando ele assina, o próximo recebe. Todos assinados: ASSINADO e o evento
 *       {@link ContratoAssinado}. Uma recusa: RECUSADO e {@link ContratoRecusado}. Falha no envio mantém o contrato
 *       em RASCUNHO, para reenviar.
 *   <li><b>Lembretes</b>: o signatário da vez sem assinar há {@code LEMBRETE_ASSINATURA_HORAS} horas (desde o envio
 *       ou o último lembrete) recebe um lembrete; parâmetro sem valor, nenhum lembrete.
 *   <li><b>Cancelamento</b>: enquanto não concluído, com um dos motivos das pranchas ou "Outro" com texto.
 * </ul>
 */
@Service
public class Contratos {

    private static final Logger log = LoggerFactory.getLogger(Contratos.class);

    public enum Situacao {
        RASCUNHO,
        AGUARDANDO,
        PARCIAL,
        ASSINADO,
        RECUSADO,
        CANCELADO
    }

    /** Motivos das pranchas (OV-C07) e "Outro", que exige a observação. */
    public static final List<String> MOTIVOS_CANCELAMENTO = List.of(
            "Dados do documento incorretos",
            "Signatário incorreto",
            "Documento enviado em duplicidade",
            "Associado desistiu da adesão",
            "Outro");

    public record Resultado(String codigo, String mensagem) {}

    private final JdbcClient jdbc;
    private final CatalogoAssociados associados;
    private final UnidadesConsumidoras ucs;
    private final GeracaoDocumentos geracao;
    private final EmpresaContratada empresa;
    private final ParametrosSistema parametros;
    private final ArmazenamentoObjetos armazenamento;
    private final AssinaturaEletronica assinatura;
    private final Autoria autoria;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final TransactionTemplate transacao;

    Contratos(
            JdbcClient jdbc,
            CatalogoAssociados associados,
            UnidadesConsumidoras ucs,
            GeracaoDocumentos geracao,
            EmpresaContratada empresa,
            ParametrosSistema parametros,
            ArmazenamentoObjetos armazenamento,
            AssinaturaEletronica assinatura,
            Autoria autoria,
            ApplicationEventPublisher eventos,
            Clock clock,
            PlatformTransactionManager transacoes) {
        this.jdbc = jdbc;
        this.associados = associados;
        this.ucs = ucs;
        this.geracao = geracao;
        this.empresa = empresa;
        this.parametros = parametros;
        this.armazenamento = armazenamento;
        this.assinatura = assinatura;
        this.autoria = autoria;
        this.eventos = eventos;
        this.clock = clock;
        this.transacao = new TransactionTemplate(transacoes);
    }

    // ------------------------------------------------------------------ geração

    private record Preparado(
            Contratante contratante,
            List<ResumoUc> ucs,
            GeracaoDocumentos.Modelo modelo,
            Autoria.UsuarioContato emConta) {}

    private Preparado preparar(long ator, long associadoId, List<Long> ucIds, long modeloId) {
        Contratante contratante = associados
                .contratante(associadoId)
                .orElseThrow(
                        () -> FalhaContrato.naoEncontrado("ASSOCIADO_NAO_ENCONTRADO", "Associado não encontrado."));
        if (ucIds == null || ucIds.isEmpty()) {
            throw FalhaContrato.campoInvalido("ucIds", "Escolha ao menos uma UC do associado.");
        }
        List<ResumoUc> escolhidas = ucs.porIds(new LinkedHashSet<>(ucIds)).stream()
                .filter(u -> u.associadoId() == associadoId)
                .toList();
        if (escolhidas.size() != new LinkedHashSet<>(ucIds).size()) {
            throw FalhaContrato.campoInvalido("ucIds", "Escolha só UCs deste associado.");
        }
        GeracaoDocumentos.Modelo modelo = geracao.disponivel(modeloId)
                .orElseThrow(() -> FalhaContrato.regra(
                        "MODELO_SEM_VERSAO_DISPONIVEL", "O modelo escolhido não tem versão disponível em Documentos."));
        if (modelo.tipo() == GeracaoDocumentos.Tipo.AVISO_INADIMPLENCIA) {
            throw FalhaContrato.regra(
                    "MODELO_NAO_E_CONTRATO", "O modelo escolhido é um aviso de inadimplência, não um contrato.");
        }
        if (contratante.email() == null) {
            throw FalhaContrato.regra(
                    "ASSOCIADO_SEM_EMAIL",
                    "O associado não tem e-mail num contato. A assinatura eletrônica precisa de um e-mail.");
        }
        Autoria.UsuarioContato emConta = autoria.contato(ator).orElseThrow();
        return new Preparado(contratante, escolhidas, modelo, emConta);
    }

    private Map<String, String> valores(Preparado p, String numero) {
        Contratante c = p.contratante();
        EmpresaContratada.Dados e = empresa.dados();
        Map<String, String> v = new LinkedHashMap<>();
        v.put("nome", c.nome());
        v.put("documento", c.documento());
        v.put("telefone", c.telefone() == null ? "—" : c.telefone());
        v.put("email", c.email() == null ? "—" : c.email());
        v.put("representante", "—");
        v.put("endereco", c.endereco() == null ? "—" : c.endereco());
        v.put("cep", c.cep() == null ? "—" : c.cep());
        v.put("cidade", c.cidadeUf() == null ? "—" : c.cidadeUf());
        v.put("contratada", e.razaoSocial() == null ? "—" : e.razaoSocial());
        v.put("cnpj_contratada", e.cnpj() == null ? "—" : e.cnpj());
        v.put("contrato_numero", numero);
        return v;
    }

    private static List<Map<String, String>> linhasUc(List<ResumoUc> ucs) {
        List<Map<String, String>> linhas = new ArrayList<>();
        for (ResumoUc u : ucs) {
            Map<String, String> l = new LinkedHashMap<>();
            l.put("uc_numero", u.numero());
            l.put("uc_endereco", u.endereco() == null ? "—" : u.endereco());
            l.put("uc_consumo", "—");
            linhas.add(l);
        }
        return linhas;
    }

    /** "CT-AAAA-NNNN": ano de criação e id. */
    public static String numero(long id, Instant criadoEm) {
        return "CT-%d-%04d"
                .formatted(criadoEm.atZone(ZoneId.of("America/Campo_Grande")).getYear(), id);
    }

    /** Prévia com os dados reais (NC-05), sem gravar nada. */
    public byte[] previa(long ator, long associadoId, List<Long> ucIds, long modeloId) {
        Preparado p = preparar(ator, associadoId, ucIds, modeloId);
        return geracao.gerar(modeloId, p.modelo().nome(), valores(p, "(prévia)"), linhasUc(p.ucs()))
                .pdf();
    }

    /**
     * Gera o contrato, guarda o PDF e o envia ao primeiro signatário (o associado). Se o sistema de assinatura
     * falhar, o contrato fica em RASCUNHO (devolve o código da falha).
     */
    public long criar(long ator, long associadoId, List<Long> ucIds, long modeloId) {
        Preparado p = preparar(ator, associadoId, ucIds, modeloId);
        Instant agora = clock.instant();
        String chave = "contratos/" + associadoId + "/" + UUID.randomUUID();
        Long id = transacao.execute(status -> {
            GeneratedKeyHolder k = new GeneratedKeyHolder();
            jdbc.sql("insert into contrato (associado_id, tipo, modelo_id, modelo_nome, modelo_versao, situacao,"
                            + " documento_chave, documento_tamanho, criado_em, criado_por) values (:associado, :tipo,"
                            + " :modelo, :nome, :versao, 'RASCUNHO', :chave, 0, :agora, :ator)")
                    .param("associado", associadoId)
                    .param("tipo", p.modelo().tipo().name())
                    .param("modelo", p.modelo().id())
                    .param("nome", p.modelo().nome())
                    .param("versao", p.modelo().versao())
                    .param("chave", chave)
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .update(k);
            long novo = k.getKey().longValue();
            byte[] pdf = geracao.gerar(modeloId, p.modelo().nome(), valores(p, numero(novo, agora)), linhasUc(p.ucs()))
                    .pdf();
            gravar(chave, pdf);
            jdbc.sql("update contrato set documento_tamanho = :tamanho where id = :id")
                    .param("tamanho", pdf.length)
                    .param("id", novo)
                    .update();
            for (ResumoUc u : p.ucs()) {
                jdbc.sql("insert into contrato_uc (contrato_id, uc_id) values (:c, :u)")
                        .param("c", novo)
                        .param("u", u.id())
                        .update();
            }
            signatario(
                    novo,
                    1,
                    "ASSOCIADO",
                    p.contratante().nome(),
                    p.contratante().email());
            signatario(novo, 2, "EM_CONTA", p.emConta().nome(), p.emConta().email());
            evento(novo, "GERADO", p.modelo().nome() + " · versão " + p.modelo().versao(), ator, agora);
            return novo;
        });
        enviarProximo(id, ator);
        return id;
    }

    private void gravar(String chave, byte[] pdf) {
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-contrato-", ".pdf");
            Files.write(temporario, pdf);
            armazenamento.gravar(chave, temporario, "application/pdf");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (ArmazenamentoObjetos.FalhaArmazenamento e) {
            throw FalhaContrato.conflito(
                    "ARMAZENAMENTO_INDISPONIVEL", "Não foi possível guardar o documento. Nada foi criado.");
        } finally {
            if (temporario != null) {
                try {
                    Files.deleteIfExists(temporario);
                } catch (IOException ignorada) {
                    // temporário do sistema
                }
            }
        }
    }

    private void signatario(long contrato, int ordem, String papel, String nome, String email) {
        jdbc.sql("insert into contrato_signatario (contrato_id, ordem, papel, nome, email, situacao)"
                        + " values (:c, :ordem, :papel, :nome, :email, 'PENDENTE')")
                .param("c", contrato)
                .param("ordem", ordem)
                .param("papel", papel)
                .param("nome", nome)
                .param("email", email)
                .update();
    }

    /** Reenvio do RASCUNHO (o sistema de assinatura tinha falhado). */
    public void reenviar(long ator, long id) {
        Map<String, Object> c = contrato(id);
        if (!"RASCUNHO".equals(c.get("situacao"))) {
            throw FalhaContrato.conflito("CONTRATO_JA_ENVIADO", "O contrato já foi enviado para assinatura.");
        }
        enviarProximo(id, ator);
    }

    /** Envia ao primeiro signatário PENDENTE, na ordem. Falha mantém a situação e registra o evento. */
    private void enviarProximo(long id, Long ator) {
        Optional<Map<String, Object>> proximo = jdbc
                .sql("select id, nome, email from contrato_signatario"
                        + " where contrato_id = :c and situacao = 'PENDENTE' order by ordem limit 1")
                .param("c", id)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        if (proximo.isEmpty()) {
            return;
        }
        Map<String, Object> c = contrato(id);
        long signatario = ((Number) proximo.get().get("id")).longValue();
        byte[] pdf = documento(id);
        String envelope;
        try {
            envelope = assinatura.enviar(
                    (String) c.get("envelope"),
                    new AssinaturaEletronica.Pedido(
                            id,
                            (String) c.get("modelo_nome"),
                            pdf,
                            signatario,
                            (String) proximo.get().get("nome"),
                            (String) proximo.get().get("email")));
        } catch (AssinaturaEletronica.Falha e) {
            transacao.executeWithoutResult(s -> evento(id, "FALHA_ENVIO", e.getMessage(), ator, clock.instant()));
            log.warn(
                    "Contratos: falha ao enviar para assinatura ({})",
                    e.getClass().getSimpleName());
            return;
        }
        Instant agora = clock.instant();
        transacao.executeWithoutResult(s -> {
            jdbc.sql("update contrato_signatario set situacao = 'ENVIADO', enviado_em = :agora where id = :id")
                    .param("agora", Timestamp.from(agora))
                    .param("id", signatario)
                    .update();
            jdbc.sql("update contrato set envelope = :envelope, situacao = case when situacao = 'RASCUNHO'"
                            + " then 'AGUARDANDO' else situacao end, enviado_em = coalesce(enviado_em, :agora),"
                            + " versao = versao + 1 where id = :id")
                    .param("envelope", envelope)
                    .param("agora", Timestamp.from(agora))
                    .param("id", id)
                    .update();
            evento(id, "ENVIADO", "Para " + proximo.get().get("nome"), ator, agora);
        });
    }

    public byte[] documento(long id) {
        Map<String, Object> c = contrato(id);
        try (ArmazenamentoObjetos.Objeto objeto = armazenamento
                .abrir((String) c.get("documento_chave"), null)
                .orElseThrow(
                        () -> FalhaContrato.naoEncontrado("DOCUMENTO_NAO_ENCONTRADO", "Documento não encontrado."))) {
            return objeto.conteudo().readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ retorno da assinatura

    /**
     * Retorno do sistema de assinatura para o signatário da vez: assinou (envia ao próximo ou conclui) ou recusou
     * (o contrato fica RECUSADO).
     */
    public void registrarRetorno(long id, long signatarioId, boolean assinou, String motivo) {
        boolean[] seguir = {false};
        transacao.executeWithoutResult(s -> {
            Map<String, Object> c = travar(id);
            Situacao situacao = Situacao.valueOf((String) c.get("situacao"));
            if (situacao != Situacao.AGUARDANDO && situacao != Situacao.PARCIAL) {
                throw FalhaContrato.conflito("CONTRATO_ENCERRADO", "O contrato não aguarda assinatura.");
            }
            Map<String, Object> sig = jdbc
                    .sql("select id, nome, situacao from contrato_signatario" + " where id = :s and contrato_id = :c")
                    .param("s", signatarioId)
                    .param("c", id)
                    .query()
                    .listOfRows()
                    .stream()
                    .findFirst()
                    .orElseThrow(() ->
                            FalhaContrato.naoEncontrado("SIGNATARIO_NAO_ENCONTRADO", "Signatário não encontrado."));
            if (!"ENVIADO".equals(sig.get("situacao"))) {
                throw FalhaContrato.conflito(
                        "NAO_E_A_VEZ", "A assinatura segue a ordem: este signatário ainda não recebeu o pedido.");
            }
            Instant agora = clock.instant();
            long associado = ((Number) c.get("associado_id")).longValue();
            long criadoPor = ((Number) c.get("criado_por")).longValue();
            String documento = (String) c.get("modelo_nome");
            if (!assinou) {
                jdbc.sql("update contrato_signatario set situacao = 'RECUSADO', recusado_em = :agora,"
                                + " motivo_recusa = :motivo where id = :s")
                        .param("agora", Timestamp.from(agora))
                        .param("motivo", motivo)
                        .param("s", signatarioId)
                        .update();
                jdbc.sql("update contrato set situacao = 'RECUSADO', versao = versao + 1 where id = :id")
                        .param("id", id)
                        .update();
                evento(id, "RECUSADO", sig.get("nome") + (motivo == null ? "" : " · " + motivo), null, agora);
                eventos.publishEvent(new ContratoRecusado(id, associado, documento, criadoPor));
                return;
            }
            jdbc.sql("update contrato_signatario set situacao = 'ASSINADO', assinado_em = :agora where id = :s")
                    .param("agora", Timestamp.from(agora))
                    .param("s", signatarioId)
                    .update();
            evento(id, "ASSINADO", String.valueOf(sig.get("nome")), null, agora);
            long faltam = jdbc.sql("select count(*) from contrato_signatario where contrato_id = :c"
                            + " and situacao <> 'ASSINADO'")
                    .param("c", id)
                    .query(Long.class)
                    .single();
            if (faltam == 0) {
                jdbc.sql("update contrato set situacao = 'ASSINADO', concluido_em = :agora, versao = versao + 1"
                                + " where id = :id")
                        .param("agora", Timestamp.from(agora))
                        .param("id", id)
                        .update();
                evento(id, "CONCLUIDO", null, null, agora);
                eventos.publishEvent(new ContratoAssinado(id, associado, (String) c.get("tipo"), documento, criadoPor));
            } else {
                jdbc.sql("update contrato set situacao = 'PARCIAL', versao = versao + 1 where id = :id")
                        .param("id", id)
                        .update();
                seguir[0] = true;
            }
        });
        if (seguir[0]) {
            enviarProximo(id, null);
        }
    }

    /** Simulação do retorno (só com o adaptador falso), para a homologação. */
    public void simularRetorno(long id, long signatarioId, boolean assinou, String motivo) {
        if (!assinatura.simulacao()) {
            throw FalhaContrato.naoEncontrado(
                    "SIMULACAO_INDISPONIVEL", "A simulação só existe com o sistema de assinatura falso.");
        }
        registrarRetorno(id, signatarioId, assinou, motivo);
    }

    // ------------------------------------------------------------------ cancelamento

    public void cancelar(long ator, long id, long versao, String motivo, String observacao) {
        if (motivo == null || !MOTIVOS_CANCELAMENTO.contains(motivo)) {
            throw FalhaContrato.campoInvalido("motivo", "Escolha um dos motivos de cancelamento.");
        }
        String obs = observacao == null || observacao.isBlank() ? null : observacao.strip();
        if ("Outro".equals(motivo) && (obs == null || obs.length() < 5)) {
            throw FalhaContrato.campoInvalido("observacao", "Descreva o motivo (ao menos 5 caracteres).");
        }
        if (obs != null && obs.length() > 500) {
            throw FalhaContrato.campoInvalido("observacao", "Use no máximo 500 caracteres.");
        }
        String envelope = transacao.execute(s -> {
            Map<String, Object> c = travar(id);
            if (((Number) c.get("versao")).longValue() != versao) {
                throw FalhaContrato.conflitoConcorrente();
            }
            Situacao situacao = Situacao.valueOf((String) c.get("situacao"));
            if (situacao != Situacao.RASCUNHO && situacao != Situacao.AGUARDANDO && situacao != Situacao.PARCIAL) {
                throw FalhaContrato.conflito(
                        "CONTRATO_ENCERRADO", "Só a solicitação ainda não concluída pode ser cancelada.");
            }
            Instant agora = clock.instant();
            jdbc.sql("update contrato set situacao = 'CANCELADO', cancelado_em = :agora, cancelado_por = :ator,"
                            + " motivo_cancelamento = :motivo, observacao_cancelamento = :obs, versao = versao + 1"
                            + " where id = :id")
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .param("motivo", motivo)
                    .param("obs", obs)
                    .param("id", id)
                    .update();
            evento(id, "CANCELADO", motivo + (obs == null ? "" : " · " + obs), ator, agora);
            return (String) c.get("envelope");
        });
        if (envelope != null) {
            try {
                assinatura.cancelar(envelope);
            } catch (RuntimeException e) {
                log.warn(
                        "Contratos: cancelamento não confirmado pelo sistema de assinatura ({})",
                        e.getClass().getSimpleName());
            }
        }
    }

    // ------------------------------------------------------------------ lembretes

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "${emconta.contratos.lembretes:PT15M}")
    void lembretesAgendados() {
        enviarLembretes();
    }

    /** Lembra os signatários da vez sem assinar há o prazo do parâmetro. Devolve quantos lembretes saíram. */
    public int enviarLembretes() {
        Optional<Integer> horas = parametros.valor(ParametroSistema.LEMBRETE_ASSINATURA_HORAS);
        if (horas.isEmpty()) {
            return 0;
        }
        Instant agora = clock.instant();
        Instant limite = agora.minus(Duration.ofHours(horas.get()));
        List<Map<String, Object>> vencidos = jdbc.sql("select s.id, s.contrato_id, c.envelope, s.nome"
                        + " from contrato_signatario s join contrato c on c.id = s.contrato_id"
                        + " where s.situacao = 'ENVIADO' and c.situacao in ('AGUARDANDO', 'PARCIAL')"
                        + " and coalesce(s.ultimo_lembrete_em, s.enviado_em) <= :limite")
                .param("limite", Timestamp.from(limite))
                .query()
                .listOfRows();
        int enviados = 0;
        for (Map<String, Object> v : vencidos) {
            long sig = ((Number) v.get("id")).longValue();
            long contrato = ((Number) v.get("contrato_id")).longValue();
            try {
                assinatura.lembrar((String) v.get("envelope"), sig);
            } catch (RuntimeException e) {
                log.warn("Contratos: lembrete não enviado ({})", e.getClass().getSimpleName());
                continue;
            }
            transacao.executeWithoutResult(s -> {
                jdbc.sql("update contrato_signatario set lembretes = lembretes + 1, ultimo_lembrete_em = :agora"
                                + " where id = :id")
                        .param("agora", Timestamp.from(agora))
                        .param("id", sig)
                        .update();
                evento(contrato, "LEMBRETE", "Para " + v.get("nome"), null, agora);
            });
            enviados++;
        }
        return enviados;
    }

    // ------------------------------------------------------------------ apoio

    private Map<String, Object> contrato(long id) {
        return jdbc.sql("select * from contrato where id = :id").param("id", id).query().listOfRows().stream()
                .findFirst()
                .orElseThrow(Contratos::naoEncontrado);
    }

    private Map<String, Object> travar(long id) {
        return jdbc
                .sql("select * from contrato where id = :id for update")
                .param("id", id)
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElseThrow(Contratos::naoEncontrado);
    }

    static FalhaContrato naoEncontrado() {
        return FalhaContrato.naoEncontrado("CONTRATO_NAO_ENCONTRADO", "Contrato não encontrado.");
    }

    private void evento(long contrato, String tipo, String detalhe, Long autor, Instant agora) {
        jdbc.sql("insert into contrato_evento (contrato_id, tipo, detalhe, autor_usuario_id, ocorrido_em)"
                        + " values (:c, :tipo, :detalhe, :autor, :agora)")
                .param("c", contrato)
                .param("tipo", tipo)
                .param(
                        "detalhe",
                        detalhe == null || detalhe.length() <= 300 ? detalhe : detalhe.substring(0, 299) + "…")
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .update();
    }
}
