package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.documentos.GeracaoDocumentos;
import br.com.emconta.faturamento.inadimplencia.AvisosInadimplencia;
import br.com.emconta.faturamento.inadimplencia.Coluna;
import br.com.emconta.faturamento.inadimplencia.EmailInadimplencia;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Canal;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Origem;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Resultado;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Situacao;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.TipoAcao;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.TipoContato;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.TipoEvento;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.TipoLembrete;
import br.com.emconta.faturamento.inadimplencia.IndicadoresInadimplencia;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Acompanhamento de inadimplência (quadro do Financeiro): consulta com {@code inadimplencia:consultar}; mover,
 * registrar contato, ação e pagamento de parcela, atribuir e sincronizar com {@code inadimplencia:tratar}.
 */
@RestController
@RequestMapping(path = "/api/v1/inadimplencia", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Inadimplência", description = "Quadro de acompanhamento de inadimplência e a régua de cobrança")
class InadimplenciaController {

    private final Inadimplencia inadimplencia;
    private final EmailInadimplencia email;
    private final AvisosInadimplencia avisos;
    private final IndicadoresInadimplencia indicadoresService;
    private final Autoria autoria;

    InadimplenciaController(
            Inadimplencia inadimplencia,
            EmailInadimplencia email,
            AvisosInadimplencia avisos,
            IndicadoresInadimplencia indicadoresService,
            Autoria autoria) {
        this.inadimplencia = inadimplencia;
        this.email = email;
        this.avisos = avisos;
        this.indicadoresService = indicadoresService;
        this.autoria = autoria;
    }

    // ------------------------------------------------------------------ e-mail (etapa 5)

    @Schema(name = "ModeloAvisoInadimplencia")
    record ModeloAvisoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,

            @Schema(requiredMode = REQUIRED, description = "Versão disponível usada no envio")
            int versao,

            @Schema(description = "Aviso da régua do modelo (vira o tipo do contato); ausente = não informado")
            TipoContato tipoAviso) {}

    @Schema(name = "ConfiguracaoEmailInadimplencia")
    record ConfiguracaoEmailResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    description = "SMTP real configurado e envio habilitado no ambiente; falso: sem botão")
            boolean disponivel,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "Modelos \"Aviso de inadimplência\" de Documentos com versão disponível")
            List<ModeloAvisoResponse> modelos) {}

    @Schema(name = "PreviaEmailInadimplencia")
    record PreviaEmailResponse(
            @Schema(requiredMode = REQUIRED) ModeloAvisoResponse modelo,
            @Schema(requiredMode = REQUIRED) String assunto,
            @Schema(requiredMode = REQUIRED) String corpo,

            @Schema(requiredMode = REQUIRED, description = "E-mails dos contatos ativos do associado")
            List<String> destinatarios) {}

    @Schema(name = "EnvioEmailInadimplenciaRequest")
    record EnvioEmailRequest(
            @Schema(requiredMode = REQUIRED, description = "O tipo do contato vem do modelo") @NotNull
            Long modeloId,

            @Schema(requiredMode = REQUIRED, description = "Um dos e-mails da prévia") @NotNull @Size(max = 254)
            String destinatario) {}

    private static ModeloAvisoResponse modelo(GeracaoDocumentos.Modelo m) {
        return new ModeloAvisoResponse(
                m.id(), m.nome(), m.versao(), m.tipoAviso() == null ? null : TipoContato.valueOf(m.tipoAviso()));
    }

    @GetMapping("/email")
    @Operation(
            operationId = "obterConfiguracaoEmailInadimplencia",
            summary = "Se o envio de e-mail está disponível e os modelos de aviso (inadimplencia:consultar)")
    ConfiguracaoEmailResponse configuracaoEmail() {
        EmailInadimplencia.Configuracao c = email.configuracao();
        return new ConfiguracaoEmailResponse(
                c.disponivel(),
                c.modelos().stream().map(InadimplenciaController::modelo).toList());
    }

    @GetMapping("/casos/{id}/email")
    @Operation(
            operationId = "obterPreviaEmailInadimplencia",
            summary = "Assunto e corpo do modelo preenchidos com o caso e os destinatários (inadimplencia:consultar)")
    PreviaEmailResponse previaEmail(@PathVariable long id, @RequestParam long modeloId) {
        EmailInadimplencia.Previa p = email.previa(id, modeloId);
        return new PreviaEmailResponse(modelo(p.modelo()), p.assunto(), p.corpo(), p.destinatarios());
    }

    @PostMapping("/casos/{id}/email")
    @Operation(
            operationId = "enviarEmailInadimplencia",
            summary = "Envia o e-mail do modelo e registra o contato no caso (inadimplencia:tratar)")
    DetalheResponse enviarEmail(@PathVariable long id, @Valid @RequestBody EnvioEmailRequest corpo) {
        email.enviar(autoria.usuarioAtual(), id, corpo.modeloId(), corpo.destinatario());
        return detalheResponse(id);
    }

    // ------------------------------------------------------------------ respostas

    @Schema(name = "ReferenciaUsuarioInadimplencia")
    record UsuarioResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "UsinaCasoInadimplencia")
    record UsinaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "CartaoInadimplencia", description = "Um associado com cobrança vencida (caso) no quadro")
    record CartaoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) List<String> ucs,
            Long instituicaoId,
            String instituicaoNome,
            @Schema(requiredMode = REQUIRED) List<UsinaResponse> usinas,
            @Schema(requiredMode = REQUIRED) Situacao situacao,
            @Schema(requiredMode = REQUIRED) Coluna coluna,
            @Schema(requiredMode = REQUIRED) Instant colunaDesde,

            @Schema(requiredMode = REQUIRED, description = "Abertura do caso (o contato não pode ser anterior)")
            Instant abertoEm,

            @Schema(requiredMode = REQUIRED, description = "Coluna da régua pelos dias desde o vencimento mais antigo")
            Coluna colunaSugerida,

            @Schema(requiredMode = REQUIRED, description = "Numa coluna da régua anterior à sugerida")
            boolean atrasadoNaRegua,

            @Schema(requiredMode = REQUIRED, description = "Vencimento mais antigo em aberto (o D da régua)")
            LocalDate vencimentoReferencia,

            @Schema(requiredMode = REQUIRED, description = "Dias corridos desde o vencimento mais antigo (D+n)")
            long dias,

            @Schema(requiredMode = REQUIRED) BigDecimal totalVencido,
            @Schema(requiredMode = REQUIRED) BigDecimal totalEmConta,
            @Schema(requiredMode = REQUIRED) BigDecimal totalGdash,
            @Schema(requiredMode = REQUIRED) int quantidadeCobrancas,
            UsuarioResponse responsavel,
            Instant ultimoContatoEm,
            Canal ultimoContatoCanal,
            LocalDate proximoLembrete,
            TipoLembrete proximoLembreteTipo,

            @Schema(requiredMode = REQUIRED, description = "Dia útil, colunas 1 a 6 e sem contato registrado hoje")
            boolean contatarHoje,

            @Schema(requiredMode = REQUIRED) boolean promessaPendente,
            @Schema(requiredMode = REQUIRED) boolean promessaVencida,

            @Schema(requiredMode = REQUIRED, description = "Em acordo, com parcela vencida sem o registro \"pagou\"")
            boolean acordoEmAtraso,

            @Schema(requiredMode = REQUIRED) List<MarcaNegativacao> marcas,
            @Schema(requiredMode = REQUIRED) long versao) {

        static CartaoResponse de(Inadimplencia.Cartao c, Map<Long, String> nomes) {
            return new CartaoResponse(
                    c.id(),
                    c.associadoId(),
                    c.associadoNome(),
                    c.ucs(),
                    c.instituicaoId(),
                    c.instituicaoNome(),
                    c.usinas().stream()
                            .map(u -> new UsinaResponse(u.id(), u.nome()))
                            .toList(),
                    c.situacao(),
                    c.coluna(),
                    c.colunaDesde(),
                    c.abertoEm(),
                    c.colunaSugerida(),
                    c.atrasadoNaRegua(),
                    c.vencimentoReferencia(),
                    c.dias(),
                    c.totalVencido(),
                    c.totalEmConta(),
                    c.totalGdash(),
                    c.quantidadeCobrancas(),
                    usuario(c.responsavelId(), nomes),
                    c.ultimoContatoEm(),
                    c.ultimoContatoCanal(),
                    c.proximoLembrete(),
                    c.proximoLembreteTipo(),
                    c.contatarHoje(),
                    c.promessaPendente(),
                    c.promessaVencida(),
                    c.acordoEmAtraso(),
                    c.marcas(),
                    c.versao());
        }
    }

    @Schema(name = "TotalColunaInadimplencia")
    record TotalResponse(
            @Schema(requiredMode = REQUIRED) Coluna coluna,
            @Schema(requiredMode = REQUIRED) String rotulo,
            @Schema(requiredMode = REQUIRED) long quantidade,
            @Schema(requiredMode = REQUIRED) BigDecimal valor) {}

    @Schema(name = "QuadroInadimplencia")
    record QuadroResponse(
            @Schema(requiredMode = REQUIRED) LocalDate hoje,

            @Schema(requiredMode = REQUIRED, description = "Hoje é dia útil (a cobrança diária só corre em dia útil)")
            boolean diaUtil,

            @Schema(requiredMode = REQUIRED) List<CartaoResponse> cartoes,
            @Schema(requiredMode = REQUIRED) List<TotalResponse> totais) {}

    @Schema(name = "CobrancaVencidaInadimplencia")
    record CobrancaResponse(
            @Schema(requiredMode = REQUIRED) Origem origem,
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(description = "Código da cobrança do Em Conta ou id da cobrança no GDASH")
            String referencia,

            String competencia,
            @Schema(requiredMode = REQUIRED) LocalDate vencimento,
            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            @Schema(requiredMode = REQUIRED) long dias) {}

    @Schema(name = "EventoCasoInadimplencia")
    record EventoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) TipoEvento tipo,
            Coluna colunaDe,
            Coluna colunaPara,
            @Schema(requiredMode = REQUIRED) boolean retrocesso,
            Canal canal,
            TipoContato tipoContato,
            Resultado resultado,
            TipoAcao acao,

            @Schema(description = "Data da ação, data prometida ou data do pagamento da parcela")
            LocalDate dataReferencia,

            String protocolo,

            @Schema(description = "Custo da ação, valor prometido, total do acordo ou valor da parcela paga")
            BigDecimal valor,

            String detalhe,

            @Schema(description = "Ausente: registrado pelo sistema")
            UsuarioResponse autor,

            @Schema(requiredMode = REQUIRED, description = "Momento do fato (no contato, o informado)")
            Instant ocorridoEm,

            @Schema(requiredMode = REQUIRED, description = "Quando o registro foi feito no sistema")
            Instant registradoEm) {}

    @Schema(name = "ParcelaAcordoInadimplencia")
    record ParcelaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) int numero,
            @Schema(requiredMode = REQUIRED) LocalDate vencimento,
            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            LocalDate pagaEm) {}

    @Schema(name = "LembreteInadimplencia")
    record LembreteResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) TipoLembrete tipo,
            @Schema(requiredMode = REQUIRED) LocalDate data,
            BigDecimal valor,
            Long parcelaId) {}

    @Schema(name = "DetalheCasoInadimplencia")
    record DetalheResponse(
            @Schema(requiredMode = REQUIRED) CartaoResponse cartao,
            @Schema(requiredMode = REQUIRED) List<CobrancaResponse> cobrancas,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos,
            @Schema(requiredMode = REQUIRED) List<ParcelaResponse> parcelas,

            @Schema(requiredMode = REQUIRED, description = "Lembretes pendentes (promessas e parcelas)")
            List<LembreteResponse> lembretes) {}

    @Schema(name = "SincronizacaoInadimplencia")
    record SincronizacaoResponse(
            @Schema(requiredMode = REQUIRED) int abertos,
            @Schema(requiredMode = REQUIRED) int atualizados,
            @Schema(requiredMode = REQUIRED) int regularizados) {}

    // ------------------------------------------------------------------ pedidos

    @Schema(name = "AcaoInadimplenciaRequest", description = "Ação registrada (data obrigatória)")
    record AcaoRequest(
            @Schema(requiredMode = REQUIRED) LocalDate data,
            @Size(max = 60) String protocolo,

            @Schema(description = "Custo (cartório, custas)")
            BigDecimal custo,

            @Size(max = 500) String observacao) {

        Inadimplencia.AcaoInformada informada() {
            return new Inadimplencia.AcaoInformada(data, protocolo, custo, observacao);
        }
    }

    @Schema(name = "ParcelaAcordoRequest")
    record ParcelaRequest(
            @Schema(requiredMode = REQUIRED) LocalDate vencimento,
            @Schema(requiredMode = REQUIRED) BigDecimal valor) {}

    @Schema(name = "MovimentoInadimplenciaRequest")
    record MovimentoRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão do caso lida") @NotNull
            Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull Coluna destino,

            @Schema(description = "Obrigatória ao voltar uma coluna (10 a 500 caracteres)") @Size(max = 500)
            String justificativa,

            @Schema(description = "Obrigatória ao avançar para Protestado, Negativado, Cobrança judicial ou Em acordo")
            @Valid
            AcaoRequest acao,

            @Schema(description = "Parcelas do acordo (obrigatórias ao entrar em \"Em acordo\")") @Size(max = 60)
            List<ParcelaRequest> parcelas,

            @Schema(description = "Confirmação obrigatória para mover para Prescrito")
            Boolean confirmarPrescricao) {}

    @Schema(name = "ContatoInadimplenciaRequest")
    record ContatoRequest(
            @Schema(description = "Data e hora do contato; ausente: agora")
            Instant ocorridoEm,

            @Schema(requiredMode = REQUIRED) Canal canal,
            @Schema(requiredMode = REQUIRED) TipoContato tipo,
            @Schema(requiredMode = REQUIRED) Resultado resultado,

            @Schema(description = "Data prometida (obrigatória na promessa de pagamento)")
            LocalDate promessaData,

            BigDecimal promessaValor,
            @Size(max = 500) String observacao) {}

    @Schema(name = "AcaoAvulsaInadimplenciaRequest")
    record AcaoAvulsaRequest(
            @Schema(requiredMode = REQUIRED) TipoAcao tipo,
            @Schema(requiredMode = REQUIRED) LocalDate data,
            @Size(max = 60) String protocolo,
            BigDecimal custo,
            @Size(max = 500) String observacao) {}

    @Schema(name = "PagamentoParcelaRequest")
    record PagamentoParcelaRequest(
            @Schema(description = "Data do pagamento; ausente: hoje")
            LocalDate data) {}

    @Schema(name = "ResponsavelInadimplenciaRequest")
    record ResponsavelRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão do caso lida") @NotNull
            Long versao,

            @Schema(description = "Ausente: tira o responsável")
            Long responsavelId) {}

    // ------------------------------------------------------------------ operações

    @GetMapping("/quadro")
    @Operation(
            operationId = "obterQuadroInadimplencia",
            summary = "Casos abertos por coluna, com totais e recortes (inadimplencia:consultar)")
    QuadroResponse quadro(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Long instituicaoId,
            @RequestParam(required = false) Long usinaId,
            @RequestParam(required = false) Long responsavelId,
            @RequestParam(defaultValue = "false") boolean semResponsavel,
            @RequestParam(required = false) Long diasMinimo,
            @RequestParam(required = false) Long diasMaximo,
            @RequestParam(required = false) BigDecimal valorMinimo,
            @RequestParam(required = false) BigDecimal valorMaximo,
            @RequestParam(defaultValue = "false") boolean contatarHoje,
            @RequestParam(defaultValue = "false") boolean promessaVencida,
            @RequestParam(defaultValue = "false") boolean atrasadosNaRegua,
            @RequestParam(defaultValue = "false") boolean acordoEmAtraso,
            @RequestParam(required = false) Origem origem) {
        Inadimplencia.Quadro q = inadimplencia.quadro(new Inadimplencia.Filtro(
                busca,
                instituicaoId,
                usinaId,
                responsavelId,
                semResponsavel,
                diasMinimo,
                diasMaximo,
                valorMinimo,
                valorMaximo,
                contatarHoje,
                promessaVencida,
                atrasadosNaRegua,
                acordoEmAtraso,
                origem));
        Map<Long, String> nomes = nomesResponsaveis(q);
        return new QuadroResponse(
                q.hoje(),
                q.diaUtil(),
                q.cartoes().stream().map(c -> CartaoResponse.de(c, nomes)).toList(),
                q.totais().stream()
                        .map(t -> new TotalResponse(t.coluna(), t.coluna().rotulo(), t.quantidade(), t.valor()))
                        .toList());
    }

    @GetMapping(path = "/exportacao", produces = "text/csv")
    @Operation(
            operationId = "exportarInadimplencia",
            summary = "CSV dos casos abertos do filtro do quadro (inadimplencia:consultar)")
    ResponseEntity<byte[]> exportar(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Long instituicaoId,
            @RequestParam(required = false) Long usinaId,
            @RequestParam(required = false) Long responsavelId,
            @RequestParam(defaultValue = "false") boolean semResponsavel,
            @RequestParam(required = false) Long diasMinimo,
            @RequestParam(required = false) Long diasMaximo,
            @RequestParam(required = false) BigDecimal valorMinimo,
            @RequestParam(required = false) BigDecimal valorMaximo,
            @RequestParam(defaultValue = "false") boolean contatarHoje,
            @RequestParam(defaultValue = "false") boolean promessaVencida,
            @RequestParam(defaultValue = "false") boolean atrasadosNaRegua,
            @RequestParam(defaultValue = "false") boolean acordoEmAtraso,
            @RequestParam(required = false) Origem origem) {
        Inadimplencia.Quadro q = inadimplencia.quadro(new Inadimplencia.Filtro(
                busca,
                instituicaoId,
                usinaId,
                responsavelId,
                semResponsavel,
                diasMinimo,
                diasMaximo,
                valorMinimo,
                valorMaximo,
                contatarHoje,
                promessaVencida,
                atrasadosNaRegua,
                acordoEmAtraso,
                origem));
        Map<Long, String> nomes = nomesResponsaveis(q);
        StringBuilder csv = new StringBuilder("associado;ucs;investidor;usinas;coluna;coluna_sugerida;"
                + "atrasado_na_regua;vencimento_mais_antigo;dias;total_vencido;total_em_conta;total_gdash;"
                + "cobrancas;responsavel;ultimo_contato_em;proximo_lembrete;contatar_hoje;promessa_vencida;"
                + "acordo_em_atraso;marcas\n");
        for (Inadimplencia.Cartao c : q.cartoes()) {
            List<String> linha = List.of(
                    celula(c.associadoNome()),
                    celula(String.join(", ", c.ucs())),
                    celula(c.instituicaoNome()),
                    celula(String.join(
                            ", ",
                            c.usinas().stream().map(Inadimplencia.Usina::nome).toList())),
                    c.coluna().rotulo(),
                    c.colunaSugerida().rotulo(),
                    simNao(c.atrasadoNaRegua()),
                    c.vencimentoReferencia().toString(),
                    String.valueOf(c.dias()),
                    c.totalVencido().toPlainString(),
                    c.totalEmConta().toPlainString(),
                    c.totalGdash().toPlainString(),
                    String.valueOf(c.quantidadeCobrancas()),
                    celula(c.responsavelId() == null ? null : nomes.get(c.responsavelId())),
                    c.ultimoContatoEm() == null ? "" : c.ultimoContatoEm().toString(),
                    c.proximoLembrete() == null ? "" : c.proximoLembrete().toString(),
                    simNao(c.contatarHoje()),
                    simNao(c.promessaVencida()),
                    simNao(c.acordoEmAtraso()),
                    String.join(", ", c.marcas().stream().map(Enum::name).toList()));
            csv.append(String.join(";", linha)).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"inadimplencia.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ indicadores (etapa 6)

    @Schema(name = "NomeResponsavelIndicadorInadimplencia")
    record NomeResponsavel(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "IndicadoresInadimplenciaResposta")
    record IndicadoresResponse(
            @Schema(requiredMode = REQUIRED) IndicadoresInadimplencia.Indicadores indicadores,

            @Schema(requiredMode = REQUIRED, description = "Nomes dos responsáveis citados")
            List<NomeResponsavel> responsaveis) {}

    @GetMapping("/indicadores")
    @Operation(
            operationId = "obterIndicadoresInadimplencia",
            summary = "Indicadores do período com fórmula, fonte e atualização (inadimplencia:consultar)")
    IndicadoresResponse indicadores(
            @RequestParam LocalDate de,
            @RequestParam LocalDate ate,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Long instituicaoId,
            @RequestParam(required = false) Long usinaId,
            @RequestParam(required = false) Long responsavelId,
            @RequestParam(defaultValue = "false") boolean semResponsavel,
            @RequestParam(required = false) Long diasMinimo,
            @RequestParam(required = false) Long diasMaximo,
            @RequestParam(required = false) BigDecimal valorMinimo,
            @RequestParam(required = false) BigDecimal valorMaximo,
            @RequestParam(defaultValue = "false") boolean contatarHoje,
            @RequestParam(defaultValue = "false") boolean promessaVencida,
            @RequestParam(defaultValue = "false") boolean atrasadosNaRegua,
            @RequestParam(defaultValue = "false") boolean acordoEmAtraso,
            @RequestParam(required = false) Origem origem) {
        IndicadoresInadimplencia.Indicadores i = indicadoresService.calcular(
                de,
                ate,
                new Inadimplencia.Filtro(
                        busca,
                        instituicaoId,
                        usinaId,
                        responsavelId,
                        semResponsavel,
                        diasMinimo,
                        diasMaximo,
                        valorMinimo,
                        valorMaximo,
                        contatarHoje,
                        promessaVencida,
                        atrasadosNaRegua,
                        acordoEmAtraso,
                        origem));
        Set<Long> ids = new HashSet<>();
        i.responsaveis().linhas().forEach(l -> {
            if (l.responsavelId() != null) {
                ids.add(l.responsavelId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new IndicadoresResponse(
                i,
                ids.stream()
                        .map(id -> new NomeResponsavel(id, nomes.getOrDefault(id, "Usuário removido")))
                        .toList());
    }

    @GetMapping(path = "/indicadores/exportacao", produces = "text/csv")
    @Operation(
            operationId = "exportarIndicadoresInadimplencia",
            summary = "CSV dos indicadores do período, uma linha por valor (inadimplencia:consultar)")
    ResponseEntity<byte[]> exportarIndicadores(
            @RequestParam LocalDate de,
            @RequestParam LocalDate ate,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Long instituicaoId,
            @RequestParam(required = false) Long usinaId,
            @RequestParam(required = false) Long responsavelId,
            @RequestParam(defaultValue = "false") boolean semResponsavel,
            @RequestParam(required = false) Long diasMinimo,
            @RequestParam(required = false) Long diasMaximo,
            @RequestParam(required = false) BigDecimal valorMinimo,
            @RequestParam(required = false) BigDecimal valorMaximo,
            @RequestParam(defaultValue = "false") boolean contatarHoje,
            @RequestParam(defaultValue = "false") boolean promessaVencida,
            @RequestParam(defaultValue = "false") boolean atrasadosNaRegua,
            @RequestParam(defaultValue = "false") boolean acordoEmAtraso,
            @RequestParam(required = false) Origem origem) {
        IndicadoresResponse r = indicadores(
                de,
                ate,
                busca,
                instituicaoId,
                usinaId,
                responsavelId,
                semResponsavel,
                diasMinimo,
                diasMaximo,
                valorMinimo,
                valorMaximo,
                contatarHoje,
                promessaVencida,
                atrasadosNaRegua,
                acordoEmAtraso,
                origem);
        Map<Long, String> nomes = new HashMap<>();
        r.responsaveis().forEach(n -> nomes.put(n.id(), n.nome()));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"indicadores-inadimplencia.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(CsvIndicadores.csv(r.indicadores(), nomes).getBytes(StandardCharsets.UTF_8));
    }

    private Map<Long, String> nomesResponsaveis(Inadimplencia.Quadro q) {
        Set<Long> ids = new HashSet<>();
        q.cartoes().forEach(c -> {
            if (c.responsavelId() != null) {
                ids.add(c.responsavelId());
            }
        });
        return autoria.nomes(ids);
    }

    private static String simNao(boolean v) {
        return v ? "sim" : "não";
    }

    /** Texto no CSV: neutraliza fórmula (=, +, -, @) e põe entre aspas quando precisa. */
    private static String celula(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.matches("^[=+\\-@].*") ? "'" + texto : texto;
        return t.contains(";") || t.contains("\"") || t.contains("\n") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }

    @GetMapping("/casos/{id}")
    @Operation(
            operationId = "obterCasoInadimplencia",
            summary =
                    "Caso com as cobranças vencidas, o histórico, as parcelas e os lembretes (inadimplencia:consultar)")
    DetalheResponse detalhe(@PathVariable long id) {
        return detalheResponse(id);
    }

    @PostMapping("/sincronizacao")
    @Operation(
            operationId = "sincronizarInadimplencia",
            summary = "Confere agora as entradas e as regularizações (roda também a cada 30 min; inadimplencia:tratar)")
    SincronizacaoResponse sincronizar() {
        Inadimplencia.Sincronizacao s = inadimplencia.sincronizar();
        avisos.verificar();
        return new SincronizacaoResponse(s.abertos(), s.atualizados(), s.regularizados());
    }

    @PostMapping("/casos/{id}/movimento")
    @Operation(
            operationId = "moverCasoInadimplencia",
            summary = "Move o caso de coluna: voltar pede justificativa; coluna de ação pede a ação; Prescrito pede"
                    + " confirmação (inadimplencia:tratar)")
    DetalheResponse mover(@PathVariable long id, @Valid @RequestBody MovimentoRequest corpo) {
        inadimplencia.mover(
                autoria.usuarioAtual(),
                id,
                corpo.versao(),
                new Inadimplencia.Movimento(
                        corpo.destino(),
                        corpo.justificativa(),
                        corpo.acao() == null ? null : corpo.acao().informada(),
                        corpo.parcelas() == null
                                ? null
                                : corpo.parcelas().stream()
                                        .map(p -> p == null
                                                ? null
                                                : new Inadimplencia.ParcelaInformada(p.vencimento(), p.valor()))
                                        .toList(),
                        Boolean.TRUE.equals(corpo.confirmarPrescricao())));
        return detalheResponse(id);
    }

    @PostMapping("/casos/{id}/contatos")
    @Operation(
            operationId = "registrarContatoInadimplencia",
            summary = "Registra um contato; promessa de pagamento cria o lembrete (inadimplencia:tratar)")
    DetalheResponse registrarContato(@PathVariable long id, @Valid @RequestBody ContatoRequest corpo) {
        inadimplencia.registrarContato(
                autoria.usuarioAtual(),
                id,
                new Inadimplencia.Contato(
                        corpo.ocorridoEm(),
                        corpo.canal(),
                        corpo.tipo(),
                        corpo.resultado(),
                        corpo.promessaData(),
                        corpo.promessaValor(),
                        corpo.observacao()));
        return detalheResponse(id);
    }

    @PostMapping("/casos/{id}/acoes")
    @Operation(
            operationId = "registrarAcaoInadimplencia",
            summary = "Registra uma ação sem mover o caso; atualiza as marcas de negativação (inadimplencia:tratar)")
    DetalheResponse registrarAcao(@PathVariable long id, @Valid @RequestBody AcaoAvulsaRequest corpo) {
        inadimplencia.registrarAcao(
                autoria.usuarioAtual(),
                id,
                corpo.tipo(),
                new Inadimplencia.AcaoInformada(corpo.data(), corpo.protocolo(), corpo.custo(), corpo.observacao()));
        return detalheResponse(id);
    }

    @PostMapping("/casos/{id}/parcelas/{parcelaId}/pagamento")
    @Operation(
            operationId = "registrarPagamentoParcelaInadimplencia",
            summary = "Registra que a parcela do acordo foi paga (inadimplencia:tratar)")
    DetalheResponse registrarPagamentoParcela(
            @PathVariable long id,
            @PathVariable long parcelaId,
            @RequestBody(required = false) PagamentoParcelaRequest corpo) {
        inadimplencia.registrarPagamentoParcela(
                autoria.usuarioAtual(), id, parcelaId, corpo == null ? null : corpo.data());
        return detalheResponse(id);
    }

    @PostMapping("/casos/{id}/responsavel")
    @Operation(
            operationId = "atribuirCasoInadimplencia",
            summary = "Atribui ou tira o responsável pelo caso (inadimplencia:tratar)")
    DetalheResponse atribuir(@PathVariable long id, @Valid @RequestBody ResponsavelRequest corpo) {
        inadimplencia.atribuir(autoria.usuarioAtual(), id, corpo.versao(), corpo.responsavelId());
        return detalheResponse(id);
    }

    // ------------------------------------------------------------------ apoio

    private DetalheResponse detalheResponse(long id) {
        Inadimplencia.Detalhe d = inadimplencia.detalhe(id);
        Set<Long> ids = new HashSet<>();
        if (d.cartao().responsavelId() != null) {
            ids.add(d.cartao().responsavelId());
        }
        d.eventos().forEach(e -> {
            if (e.autorId() != null) {
                ids.add(e.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new DetalheResponse(
                CartaoResponse.de(d.cartao(), nomes),
                d.cobrancas().stream()
                        .map(c -> new CobrancaResponse(
                                c.origem(),
                                c.id(),
                                c.referencia(),
                                c.competencia(),
                                c.vencimento(),
                                c.valor(),
                                c.dias()))
                        .toList(),
                d.eventos().stream()
                        .map(e -> new EventoResponse(
                                e.id(),
                                e.tipo(),
                                e.colunaDe(),
                                e.colunaPara(),
                                e.retrocesso(),
                                e.canal(),
                                e.tipoContato(),
                                e.resultado(),
                                e.acao(),
                                e.dataReferencia(),
                                e.protocolo(),
                                e.valor(),
                                e.detalhe(),
                                usuario(e.autorId(), nomes),
                                e.ocorridoEm(),
                                e.registradoEm()))
                        .toList(),
                d.parcelas().stream()
                        .map(p -> new ParcelaResponse(p.id(), p.numero(), p.vencimento(), p.valor(), p.pagaEm()))
                        .toList(),
                d.lembretes().stream()
                        .map(l -> new LembreteResponse(l.id(), l.tipo(), l.data(), l.valor(), l.parcelaId()))
                        .toList());
    }

    private static UsuarioResponse usuario(Long id, Map<Long, String> nomes) {
        return id == null ? null : new UsuarioResponse(id, nomes.getOrDefault(id, "Usuário #" + id));
    }
}
