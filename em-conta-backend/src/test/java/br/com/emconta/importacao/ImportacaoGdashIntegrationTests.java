package br.com.emconta.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.associados.cadastro.Documentos;
import br.com.emconta.importacao.Relatorio.Resultado;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Importador do GDASH com planilhas 100% sintéticas (nomes, documentos e e-mails gerados no teste): simulação não grava
 * nada, gravação é idempotente, mapeamento de status, vendedor convidado, usina locada com mais de um cliente,
 * documento repetido, CEP sem 8 dígitos, cobranças históricas sem comissão e modelo comercial em lote.
 */
class ImportacaoGdashIntegrationTests extends ApiIntegracao {

    private static final List<String> COLUNAS_CLIENTES = List.of(
            "GDASH_ID",
            "Responsável",
            "Status",
            "Nome/Razão Social",
            "CNPJ/CPF",
            "Número do Cliente",
            "Usina",
            "Email",
            "E-mails secundários",
            "Telefone",
            "Tags",
            "Email para cadastro na concessionária",
            "Senha para desbloqueio de faturas",
            "STATUS DO CLIENTE",
            "RM Responsável",
            "Data de Ativação",
            "Data de Captação",
            "Nº da Instalação",
            "Ligação",
            "Consumo  médio (kWh)",
            "Desconto Percentual (%)",
            "Rua",
            "Nº da residência",
            "Bairro",
            "CEP",
            "Investidor",
            "Complemento (Ap/fundos...)",
            "Cidade",
            "Origem do Contato",
            "Valor Fatura Locação",
            "Data de Nascimento",
            "Gênero",
            "Naturalidade",
            "Estado Civil",
            "Nacionalidade",
            "Data de assinatura",
            "Motivo do Cancelamento/Perda",
            "Assinatura do Cancelamento",
            "FINANCEIRO",
            "DATA DE NEGATIVAÇÃO");

    private static final List<String> COLUNAS_COBRANCAS = List.of(
            "Empresa",
            "Id da cobrança",
            "Id da transação",
            "Id do cliente",
            "Mes de referência",
            "Nome do cliente",
            "Número do cliente",
            "Instalações",
            "Instalações (novo número)",
            "Nome da usina",
            "Status",
            "Data de vencimento",
            "Data de pagamento",
            "Código de barras",
            "Valor total (R$)",
            "Valor pago (R$)",
            "Multas/Juros (R$)",
            "Comissão",
            "Valor da fatura da concessionária (R$)",
            "Desconto (R$)",
            "Outros valores SPE (R$)",
            "Consumo Compensado (kWh)",
            "URL da cobrança no GDASH",
            "Data de criação",
            "Última atualização");

    @Autowired
    ImportadorGdash importador;

    @Autowired
    ModeloComercialLote modelos;

    @TempDir
    Path pasta;

    private final Map<String, String> ucs = new java.util.HashMap<>();
    private long autor;
    private String marca;
    private String instituicao;
    private String usina;

    @BeforeEach
    void preparar() {
        autor = criarAtivo(emailUnico("autor-gdash"), Perfil.ADMINISTRADOR).getId();
        marca = UUID.randomUUID().toString().substring(0, 8);
        Navegador admin = administrador();
        instituicao = "Investidor Sint " + marca;
        MockHttpServletResponse inst = admin.post("/api/v1/instituicoes", Map.of("nome", instituicao));
        assertThat(inst.getStatus()).isEqualTo(201);
        usina = "Usina Sint " + marca;
        MockHttpServletResponse u = admin.post(
                "/api/v1/usinas",
                Map.of("nome", usina, "instituicaoId", corpo(inst).get("id").asLong()));
        assertThat(u.getStatus()).isEqualTo(201);
    }

    @Test
    void simulacaoNaoGravaNada() throws Exception {
        String id = "G-" + marca;
        Path clientes = clientes(List.of(cliente(id, "ATIVO")));
        Path cobrancas = cobrancas(List.of(cobranca("C-" + marca, id, "Pago")));
        Map<String, Long> antes = contagens();

        ImportadorGdash.Execucao e = importador.executar(opcoes(clientes, cobrancas, false));

        assertThat(contagens()).isEqualTo(antes);
        assertThat(e.contagens()).containsEntry("associados.criado", 1L).containsEntry("cobrancas.criada", 1L);
        assertThat(e.contagens()).containsEntry("vendedores.criados", 1L);
        assertThat(Files.readString(e.csv(), StandardCharsets.UTF_8)).contains(id);
        assertThat(Files.readString(e.resumo(), StandardCharsets.UTF_8))
                .contains("SIMULAÇÃO")
                .contains("Senha para desbloqueio de faturas");
    }

    @Test
    void gravacaoEIdempotenteEMarcaOrigemGdash() throws Exception {
        String id = "G-" + marca;
        Map<String, String> linha = cliente(id, "COMPENSAÇÃO DE CRÉDITOS");
        linha.put("FINANCEIRO", "SCPC - PROTESTO");
        linha.put("DATA DE NEGATIVAÇÃO", "05/03/2026");
        Path clientes = clientes(List.of(linha));
        Path cobrancas =
                cobrancas(List.of(cobranca("C1-" + marca, id, "Pago"), cobranca("C2-" + marca, id, "Vencido")));

        ImportadorGdash.Execucao primeira = importador.executar(opcoes(clientes, cobrancas, true));
        assertThat(primeira.contagens())
                .containsEntry("associados.criado", 1L)
                .containsEntry("cobrancas.criada", 2L)
                .containsEntry("vinculos.criado", 1L);

        Map<String, Object> a = jdbc.sql("select id, situacao, situacao_gdash, desconto_percentual, instituicao_id,"
                        + " negativacao, importado_gdash_em from associado where gdash_id = :g")
                .param("g", id)
                .query()
                .singleRow();
        long associadoId = ((Number) a.get("id")).longValue();
        assertThat(a.get("situacao")).isEqualTo("ATIVO");
        assertThat(a.get("situacao_gdash")).isEqualTo("COMPENSAÇÃO DE CRÉDITOS");
        assertThat(a.get("desconto_percentual").toString()).isEqualTo("17.50");
        assertThat(a.get("instituicao_id")).isNotNull();
        assertThat((String) a.get("negativacao")).contains("SCPC").contains("PROTESTO");
        assertThat(a.get("importado_gdash_em")).isNotNull();
        assertThat(jdbc.sql("select count(*) from associado_tag at join tag_associado t on t.id = at.tag_id"
                                + " where at.associado_id = :a and t.nome = 'Compensação de créditos'")
                        .param("a", associadoId)
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        assertThat(jdbc.sql(
                                "select count(*) from historico_cadastro where associado_id = :a and acao = 'IMPORTADO_GDASH'")
                        .param("a", associadoId)
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        // Vendedor: convidado, sem senha e sem perfil, no papel VENDEDOR.
        Map<String, Object> vendedor = jdbc.sql("select u.situacao, u.senha_hash from associado_equipe e"
                        + " join usuario u on u.id = e.usuario_id where e.associado_id = :a and e.papel = 'VENDEDOR'")
                .param("a", associadoId)
                .query()
                .singleRow();
        assertThat(vendedor.get("situacao")).isEqualTo("CONVIDADO");
        assertThat(vendedor.get("senha_hash")).isNull();
        // Cobranças históricas: sem comissão.
        assertThat(jdbc.sql("select count(*) from cobranca_gdash where associado_id = :a")
                        .param("a", associadoId)
                        .query(Long.class)
                        .single())
                .isEqualTo(2L);
        assertThat(jdbc.sql("select count(*) from comissao where associado_id = :a")
                        .param("a", associadoId)
                        .query(Long.class)
                        .single())
                .isZero();

        Map<String, Long> antes = contagens();
        ImportadorGdash.Execucao segunda = importador.executar(opcoes(clientes, cobrancas, true));
        assertThat(segunda.contagens())
                .containsEntry("associados.sem_mudanca", 1L)
                .containsEntry("cobrancas.sem_mudanca", 2L)
                .doesNotContainKey("associados.criado")
                .doesNotContainKey("vendedores.criados");
        Map<String, Long> depois = contagens();
        depois.remove("importacao_gdash");
        antes.remove("importacao_gdash");
        assertThat(depois).isEqualTo(antes);
    }

    @Test
    void reimportacaoGuardaAnteriorENovoEListaNoRelatorio() throws Exception {
        String id = "G-" + marca;
        Path clientes = clientes(List.of(cliente(id, "ATIVO")));
        String cobrancaId = "CM-" + marca;
        importador.executar(opcoes(clientes, cobrancas(List.of(cobranca(cobrancaId, id, "Vencido"))), true));

        // A planilha seguinte traz outro vencimento e valor, e a cobrança paga.
        Map<String, String> mudada = cobranca(cobrancaId, id, "Pago");
        mudada.put("Data de vencimento", "15/03/2026");
        mudada.put("Valor total (R$)", "130.00");
        mudada.put("Valor pago (R$)", "130.00");
        ImportadorGdash.Execucao segunda = importador.executar(opcoes(clientes, cobrancas(List.of(mudada)), true));

        assertThat(segunda.contagens())
                .containsEntry("cobrancas.atualizada", 1L)
                .containsEntry("cobrancas.mudancas.vencimento", 1L)
                .containsEntry("cobrancas.mudancas.valor_total", 1L)
                .containsEntry("cobrancas.mudancas.valor_pago", 1L)
                .containsEntry("cobrancas.mudancas.situacao", 1L);
        List<String> mudancas = segunda.relatorio().ocorrencias().stream()
                .filter(o -> o.resultado() == Resultado.MUDANCA && cobrancaId.equals(o.gdashId()))
                .map(Relatorio.Ocorrencia::motivo)
                .toList();
        assertThat(mudancas).hasSize(4);
        assertThat(mudancas)
                .contains("Vencimento: 2026-03-10 → 2026-03-15", "Situação: VENCIDA → PAGA")
                .anyMatch(m -> m.startsWith("Valor total: 123.45 → 130"))
                .anyMatch(m -> m.startsWith("Valor pago: (vazio) → 130"));
        assertThat(Files.readString(segunda.csv(), StandardCharsets.UTF_8))
                .contains("MUDANCA;Vencimento: 2026-03-10 → 2026-03-15");
        assertThat(Files.readString(segunda.resumo(), StandardCharsets.UTF_8)).contains("MUDANCA");

        // Evento da própria cobrança, com o campo, o anterior, o novo e a data da importação.
        List<Map<String, Object>> eventos = jdbc.sql("select e.campo, e.valor_anterior, e.valor_novo, e.ocorrido_em"
                        + " from cobranca_gdash_evento e join cobranca_gdash g on g.id = e.cobranca_gdash_id"
                        + " where g.gdash_id = :g and e.tipo = 'ALTERACAO_IMPORTADA' order by e.campo")
                .param("g", cobrancaId)
                .query()
                .listOfRows();
        assertThat(eventos).hasSize(4);
        Map<String, Object> vencimento = eventos.stream()
                .filter(e -> "VENCIMENTO".equals(e.get("campo")))
                .findFirst()
                .orElseThrow();
        assertThat(vencimento.get("valor_anterior")).isEqualTo("2026-03-10");
        assertThat(vencimento.get("valor_novo")).isEqualTo("2026-03-15");
        assertThat(vencimento.get("ocorrido_em")).isNotNull();

        // Sem mudança na terceira: nenhum evento novo.
        importador.executar(opcoes(clientes, cobrancas(List.of(mudada)), true));
        assertThat(jdbc.sql(
                                "select count(*) from cobranca_gdash_evento e join cobranca_gdash g"
                                        + " on g.id = e.cobranca_gdash_id where g.gdash_id = :g and e.tipo = 'ALTERACAO_IMPORTADA'")
                        .param("g", cobrancaId)
                        .query(Long.class)
                        .single())
                .isEqualTo(4L);
    }

    @Test
    void simulacaoDaReimportacaoListaAsMudancasSemGravar() throws Exception {
        String id = "G-" + marca;
        Path clientes = clientes(List.of(cliente(id, "ATIVO")));
        String cobrancaId = "CS-" + marca;
        importador.executar(opcoes(clientes, cobrancas(List.of(cobranca(cobrancaId, id, "Vencido"))), true));
        Map<String, Object> antes = jdbc.sql("select vencimento, valor_total, valor_pago, situacao, versao"
                        + " from cobranca_gdash where gdash_id = :g")
                .param("g", cobrancaId)
                .query()
                .singleRow();
        long eventosAntes = jdbc.sql("select count(*) from cobranca_gdash_evento e join cobranca_gdash g"
                        + " on g.id = e.cobranca_gdash_id where g.gdash_id = :g")
                .param("g", cobrancaId)
                .query(Long.class)
                .single();

        Map<String, String> mudada = cobranca(cobrancaId, id, "Pago");
        mudada.put("Data de vencimento", "15/03/2026");
        mudada.put("Valor total (R$)", "130.00");
        mudada.put("Valor pago (R$)", "130.00");
        ImportadorGdash.Execucao simulacao = importador.executar(opcoes(clientes, cobrancas(List.of(mudada)), false));

        // O relatório lista as quatro mudanças.
        List<String> mudancas = simulacao.relatorio().ocorrencias().stream()
                .filter(o -> o.resultado() == Resultado.MUDANCA && cobrancaId.equals(o.gdashId()))
                .map(Relatorio.Ocorrencia::motivo)
                .toList();
        assertThat(mudancas).hasSize(4).contains("Vencimento: 2026-03-10 → 2026-03-15", "Situação: VENCIDA → PAGA");
        assertThat(simulacao.contagens()).containsEntry("cobrancas.mudancas.situacao", 1L);
        assertThat(Files.readString(simulacao.resumo(), StandardCharsets.UTF_8))
                .contains("SIMULAÇÃO")
                .contains("MUDANCA");

        // Nada gravado: a cobrança e a trilha ficam como estavam.
        assertThat(jdbc.sql("select vencimento, valor_total, valor_pago, situacao, versao"
                                + " from cobranca_gdash where gdash_id = :g")
                        .param("g", cobrancaId)
                        .query()
                        .singleRow())
                .isEqualTo(antes);
        assertThat(jdbc.sql("select count(*) from cobranca_gdash_evento e join cobranca_gdash g"
                                + " on g.id = e.cobranca_gdash_id where g.gdash_id = :g")
                        .param("g", cobrancaId)
                        .query(Long.class)
                        .single())
                .isEqualTo(eventosAntes);
    }

    @Test
    void mapeiaOsStatusDoGdash() throws Exception {
        List<Map<String, String>> linhas = new ArrayList<>();
        linhas.add(cliente("PA-" + marca, "PENDENTE ASSINATURA"));
        Map<String, String> perdido = cliente("PE-" + marca, "PERDIDO");
        perdido.put("Motivo do Cancelamento/Perda", "Desistiu (sintético)");
        linhas.add(perdido);
        linhas.add(cliente("GE-" + marca, "GERADORA"));
        linhas.add(cliente("VZ-" + marca, ""));
        linhas.add(cliente("BE-" + marca, "BENEMÉRITO"));
        linhas.add(cliente("DE-" + marca, "DESCADASTRAR"));
        linhas.add(cliente("IN-" + marca, "UC INATIVA"));
        linhas.add(cliente("CA-" + marca, "CADASTRAR NO RATEIO"));
        ImportadorGdash.Execucao e = importador.executar(opcoes(clientes(linhas), null, true));

        assertThat(jdbc.sql("select etapa, sem_contrato_gdash, origem from oportunidade where gdash_id = :g")
                        .param("g", "PA-" + marca)
                        .query()
                        .singleRow())
                .containsEntry("etapa", "PENDENTE")
                .containsEntry("origem", "GDASH");
        assertThat(jdbc.sql("select etapa from oportunidade where gdash_id = :g")
                        .param("g", "PE-" + marca)
                        .query(String.class)
                        .single())
                .isEqualTo("PERDIDO");
        assertThat(ocorrencias(e, "GE-" + marca)).contains(Resultado.IGNORADO);
        assertThat(ocorrencias(e, "VZ-" + marca)).contains(Resultado.RECUSADO);
        assertThat(situacao("BE-" + marca)).isEqualTo("BENEMERITO");
        assertThat(situacao("IN-" + marca)).isEqualTo("INATIVO");
        assertThat(situacao("CA-" + marca)).isEqualTo("CADASTRADO");
        assertThat(situacao("DE-" + marca)).isEqualTo("ATIVO");
        assertThat(jdbc.sql("select count(*) from pendencia p join associado a on a.id = p.associado_id"
                                + " where a.gdash_id = :g and p.regra = 'DESCADASTRAR' and p.situacao = 'ABERTA'")
                        .param("g", "DE-" + marca)
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        // Benemérito não entra no rateio: a UC não é vinculada à usina.
        assertThat(jdbc.sql("select count(*) from vinculo_uc_usina v join associado a on a.id = v.associado_id"
                                + " where a.gdash_id = :g")
                        .param("g", "BE-" + marca)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void recusaDocumentoRepetidoUsinaLocadaCompartilhadaEAvisaCep() throws Exception {
        String documento = cpf();
        Map<String, String> a = cliente("D1-" + marca, "ATIVO");
        a.put("CNPJ/CPF", documento);
        Map<String, String> b = cliente("D2-" + marca, "ATIVO");
        b.put("CNPJ/CPF", documento);
        Map<String, String> locacao = cliente("L1-" + marca, "LOCAÇÃO");
        Map<String, String> outro = cliente("L2-" + marca, "ATIVO");
        Map<String, String> cep = cliente("CP-" + marca, "ATIVO");
        cep.put("CEP", "7900000");
        cep.put("Usina", "");
        ImportadorGdash.Execucao e =
                importador.executar(opcoes(clientes(List.of(a, b, locacao, outro, cep)), null, true));

        assertThat(ocorrencias(e, "D1-" + marca)).containsOnly(Resultado.RECUSADO);
        assertThat(ocorrencias(e, "D2-" + marca)).containsOnly(Resultado.RECUSADO);
        assertThat(jdbc.sql("select modelo_comercial from associado where gdash_id = :g")
                        .param("g", "L1-" + marca)
                        .query(String.class)
                        .single())
                .isEqualTo("LOCACAO");
        assertThat(e.relatorio().ocorrencias().stream()
                        .filter(o -> ("L1-" + marca).equals(o.gdashId()) && o.resultado() == Resultado.AVISO)
                        .map(Relatorio.Ocorrencia::motivo))
                .anyMatch(m -> m.contains("locação com mais de um cliente"));
        assertThat(jdbc.sql("select count(*) from vinculo_uc_usina v join associado a on a.id = v.associado_id"
                                + " where a.gdash_id in (:g)")
                        .param("g", List.of("L1-" + marca, "L2-" + marca))
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("select endereco_cep from associado where gdash_id = :g")
                        .param("g", "CP-" + marca)
                        .query((rs, n) -> Optional.ofNullable(rs.getString(1)))
                        .single())
                .isEmpty();
        assertThat(jdbc.sql("select count(*) from pendencia p join associado a on a.id = p.associado_id"
                                + " where a.gdash_id = :g and p.regra = 'DADOS_PAGADOR' and p.situacao = 'ABERTA'")
                        .param("g", "CP-" + marca)
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
    }

    @Test
    void modeloComercialEmLote() throws Exception {
        String id = "M-" + marca;
        Map<String, String> c = cliente(id, "ATIVO");
        c.put("Usina", "");
        importador.executar(opcoes(clientes(List.of(c)), null, true));
        Path arquivo = pasta.resolve("modelos.csv");
        Files.writeString(
                arquivo,
                "CPF/CNPJ;Modelo\n" + c.get("CNPJ/CPF") + ";Autoconsumo\n" + cpf()
                        + ";Associação\n00000000000;Nenhum\n",
                StandardCharsets.UTF_8);

        ImportadorGdash.Execucao simulada =
                modelos.executar(new ModeloComercialLote.Opcoes(arquivo, pasta, autor, false));
        assertThat(simulada.contagens()).containsEntry("modelos.atualizado", 1L).containsEntry("modelos.recusados", 2L);
        assertThat(modelo(id)).isNull();

        modelos.executar(new ModeloComercialLote.Opcoes(arquivo, pasta, autor, true));
        assertThat(modelo(id)).isEqualTo("AUTOCONSUMO");
        ImportadorGdash.Execucao denovo = modelos.executar(new ModeloComercialLote.Opcoes(arquivo, pasta, autor, true));
        assertThat(denovo.contagens()).containsEntry("modelos.sem_mudanca", 1L);
    }

    /** Regra de 11/12/2026: várias usinas na célula só para LOCAÇÃO; Número do Cliente inválido ou múltiplo. */
    @Test
    void variasUsinasSoNaLocacaoEUcInvalidaVaiParaORelatorio() throws Exception {
        String segunda = novaUsina("Usina Sint2 " + marca);
        String ocupada = novaUsina("Usina Sint3 " + marca);
        // Uma usina já com UC de outro associado no sistema.
        Map<String, String> dono = cliente("OC-" + marca, "ATIVO");
        dono.put("Usina", ocupada);
        importador.executar(opcoes(clientes(List.of(dono)), null, true));

        Map<String, String> locacao = cliente("LV-" + marca, "LOCAÇÃO");
        locacao.put("Usina", usina + " / " + segunda + " e " + ocupada);
        Map<String, String> invalida = cliente("RX-" + marca, "ATIVO");
        invalida.put("Número do Cliente", "RRX");
        invalida.put("Usina", "");
        Map<String, String> varias = cliente("MU-" + marca, "ATIVO");
        varias.put("Número do Cliente", "1234567 * 7654321");
        varias.put("Usina", "");
        ImportadorGdash.Execucao e =
                importador.executar(opcoes(clientes(List.of(locacao, invalida, varias)), null, true));

        assertThat(usinasVigentes("LV-" + marca))
                .as("relatório da importação: %s", e.relatorio().ocorrencias())
                .containsExactlyInAnyOrder(usina, segunda);
        assertThat(avisos(e, "LV-" + marca)).anyMatch(m -> m.contains(ocupada) && m.contains("não criado"));
        assertThat(usinasVigentes("OC-" + marca)).containsExactly(ocupada);
        assertThat(avisos(e, "RX-" + marca)).anyMatch(m -> m.contains("Número do Cliente inválido"));
        assertThat(avisos(e, "MU-" + marca)).anyMatch(m -> m.contains("Várias UCs"));
        assertThat(jdbc.sql("select count(*) from unidade_consumidora u join associado a on a.id = u.associado_id"
                                + " where a.gdash_id in (:g)")
                        .param("g", List.of("RX-" + marca, "MU-" + marca))
                        .query(Long.class)
                        .single())
                .isZero();

        // Fora da locação, várias usinas na célula: nenhum vínculo.
        Map<String, String> comum = cliente("NL-" + marca, "ATIVO");
        comum.put("Usina", novaUsina("Usina Sint4 " + marca) + ", " + novaUsina("Usina Sint5 " + marca));
        ImportadorGdash.Execucao f = importador.executar(opcoes(clientes(List.of(comum)), null, true));
        assertThat(usinasVigentes("NL-" + marca)).isEmpty();
        assertThat(avisos(f, "NL-" + marca)).anyMatch(m -> m.contains("Várias usinas: informar a UC de cada usina"));
    }

    private String novaUsina(String nome) {
        long inst = jdbc.sql("select id from instituicao where nome = :n")
                .param("n", instituicao)
                .query(Long.class)
                .single();
        MockHttpServletResponse u = administrador().post("/api/v1/usinas", Map.of("nome", nome, "instituicaoId", inst));
        assertThat(u.getStatus()).isEqualTo(201);
        return nome;
    }

    private List<String> usinasVigentes(String gdashId) {
        return jdbc.sql("select u.nome from vinculo_uc_usina v join associado a on a.id = v.associado_id"
                        + " join usina u on u.id = v.usina_id where a.gdash_id = :g and v.fim is null")
                .param("g", gdashId)
                .query(String.class)
                .list();
    }

    private List<String> avisos(ImportadorGdash.Execucao e, String gdashId) {
        return e.relatorio().ocorrencias().stream()
                .filter(o -> gdashId.equals(o.gdashId()) && o.resultado() == Resultado.AVISO)
                .map(Relatorio.Ocorrencia::motivo)
                .toList();
    }

    // ---------------------------------------------------------------- apoio

    private ImportadorGdash.Opcoes opcoes(Path clientes, Path cobrancas, boolean gravar) {
        return new ImportadorGdash.Opcoes(clientes, cobrancas, pasta.resolve("saida"), autor, gravar);
    }

    private Map<String, String> cliente(String id, String status) {
        String nome = "Pessoa Sintética " + UUID.randomUUID().toString().substring(0, 6);
        String vendedor = "vend-" + marca + "@teste.emconta.local";
        Map<String, String> l = new LinkedHashMap<>();
        l.put("GDASH_ID", id);
        l.put("Responsável", "Vendedora Sintética " + marca + " - " + vendedor);
        l.put("RM Responsável", "Vendedora Sintética " + marca);
        l.put("Nome/Razão Social", nome);
        l.put("CNPJ/CPF", cpf());
        l.put("Número do Cliente", numeroUc());
        ucs.put(id, l.get("Número do Cliente"));
        l.put("Usina", usina);
        l.put("Email", "cli-" + UUID.randomUUID().toString().substring(0, 8) + "@teste.emconta.local");
        l.put(
                "Telefone",
                "(67) 99999-"
                        + String.format("%04d", ThreadLocalRandom.current().nextInt(10000)));
        l.put("Email para cadastro na concessionária", "faturas-sint@teste.emconta.local");
        l.put("STATUS DO CLIENTE", status);
        l.put("Data de Ativação", "10/01/2026");
        l.put("Data de Captação", "02/12/2025");
        l.put("Data de assinatura", "05/01/2026");
        l.put("Nº da Instalação", String.valueOf(ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999)));
        l.put("Ligação", "Monofásico");
        l.put("Consumo  médio (kWh)", "350");
        l.put("Desconto Percentual (%)", "17.5");
        l.put("Rua", "Rua Sintética");
        l.put("Nº da residência", "100");
        l.put("Bairro", "Centro");
        l.put("CEP", "79000000");
        l.put("Investidor", instituicao);
        l.put("Cidade", "Campo Grande, MS, Brasil");
        l.put("Origem do Contato", "PROSPECÇÃO ATIVA");
        l.put("Valor Fatura Locação", "250.4");
        l.put("Data de Nascimento", "1980-05-20");
        l.put("Gênero", "Feminino");
        l.put("Estado Civil", "Casado(a)");
        l.put("Nacionalidade", "BRASILEIRA");
        l.put("Naturalidade", "Campo Grande");
        return l;
    }

    private Map<String, String> cobranca(String id, String cliente, String status) {
        Map<String, String> l = new LinkedHashMap<>();
        l.put("Número do cliente", ucs.get(cliente));
        l.put("Empresa", "Empresa Sintética");
        l.put("Id da cobrança", id);
        l.put("Id do cliente", cliente);
        l.put("Mes de referência", "2026-02");
        l.put("Status", status);
        l.put("Data de vencimento", "10/03/2026");
        l.put("Data de pagamento", "Pago".equals(status) ? "08/03/2026" : "");
        l.put("Valor total (R$)", "123.45");
        l.put("Valor pago (R$)", "Pago".equals(status) ? "123.45" : "");
        l.put("Comissão", "0");
        l.put("Desconto (R$)", "20.1");
        l.put("Consumo Compensado (kWh)", "300");
        l.put("Data de criação", "01/03/2026 10:00:00");
        l.put("Última atualização", "08/03/2026 12:00:00");
        return l;
    }

    private Path clientes(List<Map<String, String>> linhas) throws IOException {
        return planilha("clientes-" + UUID.randomUUID() + ".xlsx", ImportadorGdash.CLIENTES, COLUNAS_CLIENTES, linhas);
    }

    private Path cobrancas(List<Map<String, String>> linhas) throws IOException {
        return planilha(
                "cobrancas-" + UUID.randomUUID() + ".xlsx", ImportadorGdash.COBRANCAS, COLUNAS_COBRANCAS, linhas);
    }

    private Path planilha(String nome, String aba, List<String> colunas, List<Map<String, String>> linhas)
            throws IOException {
        Path arquivo = pasta.resolve(nome);
        try (XSSFWorkbook livro = new XSSFWorkbook();
                OutputStream saida = Files.newOutputStream(arquivo)) {
            Sheet folha = livro.createSheet(aba);
            Row cabecalho = folha.createRow(0);
            for (int c = 0; c < colunas.size(); c++) {
                cabecalho.createCell(c).setCellValue(colunas.get(c));
            }
            for (int r = 0; r < linhas.size(); r++) {
                Row linha = folha.createRow(r + 1);
                for (int c = 0; c < colunas.size(); c++) {
                    String valor = linhas.get(r).get(colunas.get(c));
                    if (valor != null && !valor.isEmpty()) {
                        linha.createCell(c).setCellValue(valor);
                    }
                }
            }
            livro.write(saida);
        }
        return arquivo;
    }

    private Map<String, Long> contagens() {
        Map<String, Long> c = new LinkedHashMap<>();
        for (String tabela : List.of(
                "associado",
                "unidade_consumidora",
                "oportunidade",
                "cobranca_gdash",
                "usuario",
                "vinculo_uc_usina",
                "pendencia",
                "historico_cadastro",
                "importacao_gdash")) {
            c.put(
                    tabela,
                    jdbc.sql("select count(*) from " + tabela).query(Long.class).single());
        }
        return c;
    }

    private List<Resultado> ocorrencias(ImportadorGdash.Execucao e, String gdashId) {
        return e.relatorio().ocorrencias().stream()
                .filter(o -> gdashId.equals(o.gdashId()))
                .map(Relatorio.Ocorrencia::resultado)
                .toList();
    }

    private String situacao(String gdashId) {
        return jdbc.sql("select situacao from associado where gdash_id = :g")
                .param("g", gdashId)
                .query(String.class)
                .single();
    }

    private String modelo(String gdashId) {
        return jdbc.sql("select modelo_comercial from associado where gdash_id = :g")
                .param("g", gdashId)
                .query((rs, n) -> Optional.ofNullable(rs.getString(1)))
                .single()
                .orElse(null);
    }

    private static String cpf() {
        while (true) {
            StringBuilder base = new StringBuilder();
            for (int i = 0; i < 9; i++) {
                base.append(ThreadLocalRandom.current().nextInt(10));
            }
            for (int dv = 0; dv < 100; dv++) {
                String candidato = base + String.format("%02d", dv);
                if (Documentos.cpfValido(candidato)) {
                    return candidato;
                }
            }
        }
    }
}
