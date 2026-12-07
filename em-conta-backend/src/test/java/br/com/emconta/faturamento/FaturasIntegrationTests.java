package br.com.emconta.faturamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ArmazenamentoIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/**
 * Importação, conferência e registro de faturas da concessionária no fluxo da UC, com MySQL e MinIO
 * reais. As faturas são réplicas anonimizadas do layout DANF3E da Energisa MS ({@link PdfTeste}): os
 * campos são extraídos e a UC é conferida pelo campo "Número da UC"; o operador confirma os dados.
 */
class FaturasIntegrationTests extends ArmazenamentoIntegracao {

    static final int LIMITE_KB = LIMITE_FATURA_KB;
    static final int MAXIMO_PAGINAS = MAXIMO_PAGINAS_FATURA;

    /** {@code numero}: como cadastrado; {@code impresso}: como no campo "Número da UC" da fatura. */
    record Uc(long associadoId, long id, String numero, String impresso) {
        String base() {
            return "/api/v1/associados/" + associadoId + "/ucs/" + id + "/faturas";
        }

        String importacao(long importacao) {
            return base() + "/importacoes/" + importacao;
        }
    }

    // ------------------------------------------------------------------ caminho principal

    @Test
    void importaExtraiConfereERegistraAFaturaPreservandoOOriginal() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        byte[] pdf = fatura(uc);

        MockHttpServletResponse enviada = importar(admin, uc, "fatura-outubro.pdf", pdf);
        assertThat(enviada.getStatus()).isEqualTo(201);
        JsonNode corpo = corpo(enviada);
        assertThat(corpo.get("repetida").asBoolean()).isFalse();
        JsonNode importacao = corpo.get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        assertThat(importacao.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO_CONFERENCIA");
        // Cadastrada só com dígitos; impressa com pontos e hífen no campo da fatura.
        assertThat(importacao.at("/resumo/ucNoDocumento").asString()).isEqualTo("ENCONTRADA");
        assertThat(importacao.get("ucDocumento").asString()).isEqualTo(uc.impresso());
        assertThat(importacao.at("/resumo/paginas").asInt()).isEqualTo(2);
        assertThat(importacao.at("/resumo/tamanho").asLong()).isEqualTo(pdf.length);
        assertThat(importacao.at("/resumo/nomeArquivo").asString()).isEqualTo("fatura-outubro.pdf");
        assertThat(importacao.get("leitura").asString()).isEqualTo("ENERGISA_MS_DANF3E");
        JsonNode extraidos = importacao.get("dadosExtraidos");
        assertThat(extraidos.get("competencia").asString()).isEqualTo("2026-10");
        assertThat(extraidos.get("valorConta").decimalValue()).isEqualByComparingTo("191.93");
        assertThat(extraidos.get("vencimento").asString()).isEqualTo("2026-11-03");
        assertThat(extraidos.get("leituraInicio").asString()).isEqualTo("2026-09-21");
        assertThat(extraidos.get("leituraFim").asString()).isEqualTo("2026-10-22");
        assertThat(extraidos.get("consumoKwh").decimalValue()).isEqualByComparingTo("279");
        assertThat(extraidos.get("energiaCompensadaKwh").decimalValue()).isEqualByComparingTo("229");
        assertThat(importacao.get("pendencias").isEmpty()).isTrue();
        assertThat(tipos(importacao)).containsExactly("IMPORTADA");
        // A extração não registra nada: a fatura só existe depois da confirmação.
        assertThat(contarFaturas(uc)).isZero();

        MockHttpServletResponse original = admin.get(uc.importacao(id) + "/arquivo");
        assertThat(original.getStatus()).isEqualTo(200);
        assertThat(original.getContentType()).isEqualTo("application/pdf");
        assertThat(original.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(original.getHeader("Content-Disposition")).startsWith("inline");
        assertThat(original.getContentAsByteArray()).isEqualTo(pdf);

        // O operador confirma o extraído e corrige o vencimento.
        Map<String, Object> dados = new HashMap<>(dados(importacao.get("versao").asLong(), "2026-10", "191.93"));
        dados.put("vencimento", "2026-11-04");
        dados.put("leituraInicio", "2026-09-21");
        dados.put("leituraFim", "2026-10-22");
        dados.put("consumoKwh", 279);
        dados.put("energiaCompensadaKwh", 229);
        MockHttpServletResponse confirmada = admin.post(uc.importacao(id) + "/confirmacao", dados);
        assertThat(confirmada.getStatus()).as(confirmada.getContentAsString()).isEqualTo(201);
        JsonNode registrada = corpo(confirmada);
        assertThat(registrada.at("/resumo/situacao").asString()).isEqualTo("CONFIRMADA");
        JsonNode fatura = registrada.get("fatura");
        assertThat(fatura.get("identificador").asString()).matches("FAT-2610-\\d{4,}");
        assertThat(fatura.at("/dados/valorConta").decimalValue()).isEqualByComparingTo("191.93");
        assertThat(fatura.at("/dados/energiaCompensadaKwh").decimalValue()).isEqualByComparingTo("229");
        assertThat(fatura.at("/origem/competencia").asString()).isEqualTo("EXTRAIDO");
        assertThat(fatura.at("/origem/valorConta").asString()).isEqualTo("EXTRAIDO");
        assertThat(fatura.at("/origem/energiaCompensadaKwh").asString()).isEqualTo("EXTRAIDO");
        assertThat(fatura.at("/origem/vencimento").asString()).isEqualTo("CORRIGIDO");
        // O valor extraído continua na importação, ao lado do corrigido.
        assertThat(registrada.at("/dadosExtraidos/vencimento").asString()).isEqualTo("2026-11-03");
        assertThat(tipos(registrada)).containsExactly("IMPORTADA", "FATURA_REGISTRADA");

        JsonNode lista = corpo(admin.get(uc.base()));
        assertThat(lista.at("/uc/numero").asString()).isEqualTo(uc.numero());
        assertThat(lista.get("faturas")).hasSize(1);
        assertThat(lista.at("/faturas/0/dados/competencia").asString()).isEqualTo("2026-10");
        assertThat(lista.at("/importacoes/0/situacao").asString()).isEqualTo("CONFIRMADA");

        Map<String, Object> linha = jdbc.sql("select valor_conta, competencia, vencimento, concessionaria"
                        + " from fatura_concessionaria where uc_id = :uc")
                .param("uc", uc.id())
                .query()
                .singleRow();
        assertThat(linha.get("valor_conta").toString()).isEqualTo("191.93");
        assertThat(linha.get("competencia")).isEqualTo("2026-10");
        assertThat(linha.get("vencimento").toString()).isEqualTo("2026-11-04");
        assertThat(linha.get("concessionaria")).isEqualTo("ENERGISA_MS");

        // O original continua disponível depois do registro.
        assertThat(admin.get(uc.importacao(id) + "/arquivo").getContentAsByteArray())
                .isEqualTo(pdf);
    }

    @Test
    void ucCadastradaComAPontuacaoDaFaturaCorrespondeMasZerosAMaisNao() throws Exception {
        Navegador admin = administrador();
        Uc pontuada = novaUc(admin, impresso(numeroDe12Digitos()), true);
        JsonNode igual =
                corpo(importar(admin, pontuada, "f.pdf", fatura(pontuada))).get("importacao");
        assertThat(igual.at("/resumo/ucNoDocumento").asString()).isEqualTo("ENCONTRADA");

        String digitos = numeroDe12Digitos();
        Uc comZero = novaUc(admin, "0" + digitos, false);
        // Impresso sem o zero à esquerda do cadastro: não é a mesma UC.
        Uc impressaSemZero = new Uc(comZero.associadoId(), comZero.id(), comZero.numero(), impresso(digitos));
        JsonNode diferente = corpo(importar(admin, impressaSemZero, "f.pdf", fatura(impressaSemZero)))
                .get("importacao");
        assertThat(diferente.at("/resumo/ucNoDocumento").asString()).isEqualTo("NAO_ENCONTRADA");
    }

    // ------------------------------------------------------------------ UC divergente

    @Test
    void faturaDeOutraUcNaoERegistradaEPodeSerDescartada() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        Uc outra = novaUcComNumero(admin);
        // O campo traz a outra UC; o número da UC selecionada aparece em outros trechos (código de débito
        // automático e aviso da página 2), o que não valida o vínculo.
        byte[] pdf = PdfTeste.faturaEnergisa(
                Map.of("{UC}", outra.impresso(), "{CODIGO}", uc.numero()), "2\t54.4\t130.0\t4.0\tUC " + uc.impresso());

        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", pdf)).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        assertThat(importacao.at("/resumo/ucNoDocumento").asString()).isEqualTo("NAO_ENCONTRADA");
        assertThat(importacao.get("ucDocumento").asString()).isEqualTo(outra.impresso());

        MockHttpServletResponse recusada = admin.post(
                uc.importacao(id) + "/confirmacao",
                dados(importacao.get("versao").asLong(), "2026-09", "100"));
        assertThat(recusada.getStatus()).isEqualTo(409);
        assertThat(codigo(recusada)).isEqualTo("UC_DIVERGENTE");
        assertThat(corpo(recusada).get("detail").asString()).contains(outra.impresso());
        assertThat(contarFaturas(uc)).isZero();
        assertThat(situacao(admin, uc, id)).isEqualTo("AGUARDANDO_CONFERENCIA");

        MockHttpServletResponse descartada = admin.post(
                uc.importacao(id) + "/descarte",
                Map.of("versao", importacao.get("versao").asLong(), "motivo", "Fatura de outra UC"));
        assertThat(descartada.getStatus()).isEqualTo(200);
        JsonNode encerrada = corpo(descartada);
        assertThat(encerrada.at("/resumo/situacao").asString()).isEqualTo("DESCARTADA");
        assertThat(encerrada.get("motivoDescarte").asString()).isEqualTo("Fatura de outra UC");
        assertThat(tipos(encerrada)).containsExactly("IMPORTADA", "DESCARTADA");
        // Descartar preserva o documento e a rastreabilidade.
        assertThat(admin.get(uc.importacao(id) + "/arquivo").getContentAsByteArray())
                .isEqualTo(pdf);
        MockHttpServletResponse depois = admin.post(
                uc.importacao(id) + "/confirmacao",
                dados(encerrada.get("versao").asLong(), "2026-09", "1"));
        assertThat(codigo(depois)).isEqualTo("IMPORTACAO_DESCARTADA");
    }

    @Test
    void documentoForaDoLayoutNaoValidaAUcMesmoComONumeroNoTexto() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao = corpo(importar(
                        admin, uc, "f.pdf", PdfTeste.comTexto("Unidade consumidora " + uc.impresso(), uc.numero())))
                .get("importacao");
        assertThat(importacao.get("leitura").asString()).isEqualTo("LAYOUT_NAO_HOMOLOGADO");
        assertThat(importacao.at("/resumo/ucNoDocumento").asString()).isEqualTo("NAO_IDENTIFICADA");
        assertThat(importacao.get("ucDocumento").isNull()
                        || importacao.get("ucDocumento").isMissingNode())
                .isTrue();

        MockHttpServletResponse recusada = admin.post(
                uc.importacao(importacao.at("/resumo/id").asLong()) + "/confirmacao",
                dados(importacao.get("versao").asLong(), "2026-10", "191.93"));
        assertThat(recusada.getStatus()).isEqualTo(409);
        assertThat(codigo(recusada)).isEqualTo("UC_NAO_IDENTIFICADA");
        assertThat(contarFaturas(uc)).isZero();
    }

    // ------------------------------------------------------------------ identificação manual da UC

    @Test
    void layoutDesconhecidoComUcManualCorrespondenteRegistraComAutorEData() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao =
                corpo(importar(admin, uc, "f.pdf", foraDoLayout())).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();
        assertThat(importacao.at("/resumo/ucNoDocumento").asString()).isEqualTo("NAO_IDENTIFICADA");
        assertThat(importacao.at("/resumo/ucInformadaManualmente").asBoolean()).isFalse();

        // Cadastrada só com dígitos; informada como impressa, com pontos e hífen.
        MockHttpServletResponse identificada = admin.post(
                uc.importacao(id) + "/identificacao-uc", Map.of("versao", versao, "ucImpressa", uc.impresso()));
        assertThat(identificada.getStatus())
                .as(identificada.getContentAsString())
                .isEqualTo(200);
        JsonNode depois = corpo(identificada);
        assertThat(depois.at("/resumo/ucNoDocumento").asString()).isEqualTo("NAO_IDENTIFICADA");
        assertThat(depois.at("/resumo/ucInformadaManualmente").asBoolean()).isTrue();
        assertThat(depois.at("/identificacaoUc/ucInformada").asString()).isEqualTo(uc.impresso());
        assertThat(depois.at("/identificacaoUc/informadaPor/nome").asString()).isNotBlank();
        assertThat(depois.at("/identificacaoUc/informadaEm").asString()).isNotBlank();
        assertThat(tipos(depois)).containsExactly("IMPORTADA", "UC_IDENTIFICADA_MANUALMENTE");
        assertThat(depois.get("versao").asLong()).isEqualTo(versao + 1);

        MockHttpServletResponse repetida = admin.post(
                uc.importacao(id) + "/identificacao-uc",
                Map.of("versao", depois.get("versao").asLong(), "ucImpressa", uc.impresso()));
        assertThat(codigo(repetida)).isEqualTo("UC_JA_CONFERIDA");

        MockHttpServletResponse confirmada = admin.post(
                uc.importacao(id) + "/confirmacao", dados(depois.get("versao").asLong(), "2026-10", "191.93"));
        assertThat(confirmada.getStatus()).as(confirmada.getContentAsString()).isEqualTo(201);
        JsonNode fatura = corpo(confirmada).get("fatura");
        assertThat(fatura.at("/origem/numeroUc").asString()).isEqualTo("INFORMADO");
        assertThat(fatura.at("/origem/valorConta").asString()).isEqualTo("INFORMADO");
        assertThat(fatura.at("/registradaPor/nome").asString())
                .isEqualTo(depois.at("/identificacaoUc/informadaPor/nome").asString());
        Map<String, Object> linha = jdbc.sql(
                        "select uc_informada, uc_informada_por, uc_informada_em from fatura_importacao where id = :id")
                .param("id", id)
                .query()
                .singleRow();
        assertThat(linha.get("uc_informada")).isEqualTo(uc.impresso());
        assertThat(linha.get("uc_informada_por")).isNotNull();
        assertThat(linha.get("uc_informada_em")).isNotNull();
    }

    @Test
    void ucManualDivergenteSemOsZerosOuEmBrancoNaoIdentifica() throws Exception {
        Navegador admin = administrador();
        String digitos = numeroDe12Digitos();
        Uc uc = novaUc(admin, "0" + digitos, false);
        JsonNode importacao =
                corpo(importar(admin, uc, "f.pdf", foraDoLayout())).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();

        MockHttpServletResponse outra = admin.post(
                uc.importacao(id) + "/identificacao-uc", Map.of("versao", versao, "ucImpressa", "9.876.543.210-98"));
        assertThat(outra.getStatus()).isEqualTo(409);
        assertThat(codigo(outra)).isEqualTo("UC_DIVERGENTE");
        // Sem o zero à esquerda do cadastro: outra UC.
        MockHttpServletResponse semZero = admin.post(
                uc.importacao(id) + "/identificacao-uc", Map.of("versao", versao, "ucImpressa", impresso(digitos)));
        assertThat(codigo(semZero)).isEqualTo("UC_DIVERGENTE");
        MockHttpServletResponse vazia =
                admin.post(uc.importacao(id) + "/identificacao-uc", Map.of("versao", versao, "ucImpressa", " "));
        assertThat(vazia.getStatus()).isEqualTo(400);
        assertThat(corpo(vazia).at("/campos/ucImpressa").asString()).isNotBlank();

        // Nada foi gravado: a versão é a mesma e a confirmação continua bloqueada.
        assertThat(jdbc.sql("select uc_informada from fatura_importacao where id = :id")
                        .param("id", id)
                        .query(String.class)
                        .optional())
                .isEmpty();
        MockHttpServletResponse confirmada =
                admin.post(uc.importacao(id) + "/confirmacao", dados(versao, "2026-10", "191.93"));
        assertThat(codigo(confirmada)).isEqualTo("UC_NAO_IDENTIFICADA");
        assertThat(contarFaturas(uc)).isZero();

        // Com os zeros, como cadastrada, corresponde.
        MockHttpServletResponse certa = admin.post(
                uc.importacao(id) + "/identificacao-uc", Map.of("versao", versao, "ucImpressa", "0" + digitos));
        assertThat(certa.getStatus()).isEqualTo(200);
    }

    @Test
    void ucExtraidaDivergenteNaoAceitaIdentificacaoManual() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao = corpo(
                        importar(admin, uc, "f.pdf", PdfTeste.faturaEnergisa(Map.of("{UC}", "9.876.543.210-98"))))
                .get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();
        assertThat(importacao.at("/resumo/ucNoDocumento").asString()).isEqualTo("NAO_ENCONTRADA");

        MockHttpServletResponse manual = admin.post(
                uc.importacao(id) + "/identificacao-uc", Map.of("versao", versao, "ucImpressa", uc.impresso()));
        assertThat(manual.getStatus()).isEqualTo(409);
        assertThat(codigo(manual)).isEqualTo("UC_DIVERGENTE");
        assertThat(corpo(manual).get("detail").asString()).contains("9.876.543.210-98");
        assertThat(codigo(admin.post(uc.importacao(id) + "/confirmacao", dados(versao, "2026-10", "191.93"))))
                .isEqualTo("UC_DIVERGENTE");
        assertThat(contarFaturas(uc)).isZero();
    }

    @Test
    void campoAmbiguoFicaPendenteSemImpedirAConferencia() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao = corpo(importar(
                        admin,
                        uc,
                        "f.pdf",
                        PdfTeste.faturaEnergisa(Map.of("{UC}", uc.impresso(), "{TOTAL}", "191,39"))))
                .get("importacao");
        assertThat(importacao.at("/resumo/ucNoDocumento").asString()).isEqualTo("ENCONTRADA");
        assertThat(importacao.at("/dadosExtraidos/valorConta").isNull()
                        || importacao.at("/dadosExtraidos/valorConta").isMissingNode())
                .isTrue();
        assertThat(importacao.at("/pendencias/valorConta").asString()).contains("divergentes");
        // A UC continua identificada pelo campo: só o valor ambíguo fica para a conferência.
        assertThat(importacao.get("ucDocumento").asString()).isEqualTo(uc.impresso());
        assertThat(importacao.at("/pendencias/numeroUc").isMissingNode()).isTrue();
        assertThat(codigo(admin.post(
                        uc.importacao(importacao.at("/resumo/id").asLong()) + "/identificacao-uc",
                        Map.of("versao", importacao.get("versao").asLong(), "ucImpressa", uc.impresso()))))
                .isEqualTo("UC_JA_CONFERIDA");
        importacao = corpo(admin.get(uc.importacao(importacao.at("/resumo/id").asLong())));

        MockHttpServletResponse confirmada = admin.post(
                uc.importacao(importacao.at("/resumo/id").asLong()) + "/confirmacao",
                dados(importacao.get("versao").asLong(), "2026-10", "191.93"));
        assertThat(confirmada.getStatus()).isEqualTo(201);
        assertThat(corpo(confirmada).at("/fatura/origem/valorConta").asString()).isEqualTo("INFORMADO");
    }

    // ------------------------------------------------------------------ arquivo inválido

    @Test
    void arquivosInvalidosSaoRecusadosSemRegistrarNada() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        String linha = "Unidade consumidora " + uc.numero();
        record Caso(String descricao, MockMultipartFile arquivo, int status, String codigo) {}
        byte[] corrompido = "%PDF-1.7\nnao e um pdf de verdade\n".getBytes(StandardCharsets.US_ASCII);
        byte[] grande = new byte[(LIMITE_KB + 1) * 1024];
        System.arraycopy("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII), 0, grande, 0, 9);
        List<Caso> casos = List.of(
                new Caso(
                        "imagem",
                        arquivo("conta.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, 1}),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso(
                        "extensão de PDF com conteúdo de texto",
                        arquivo("conta.pdf", "application/pdf", "apenas texto".getBytes(StandardCharsets.UTF_8)),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso(
                        "PDF com tipo declarado errado",
                        arquivo("conta.pdf", "text/plain", PdfTeste.comTexto(linha)),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso("vazio", arquivo("conta.pdf", "application/pdf", new byte[0]), 400, "ARQUIVO_INVALIDO"),
                new Caso(
                        "estrutura corrompida",
                        arquivo("conta.pdf", "application/pdf", corrompido),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso(
                        "sem texto (digitalizado)",
                        arquivo("conta.pdf", "application/pdf", PdfTeste.semTexto()),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso(
                        "protegido por senha",
                        arquivo("conta.pdf", "application/pdf", PdfTeste.protegido(linha)),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso(
                        "páginas demais",
                        arquivo("conta.pdf", "application/pdf", PdfTeste.comPaginas(MAXIMO_PAGINAS + 1, linha)),
                        400,
                        "ARQUIVO_INVALIDO"),
                new Caso(
                        "acima do limite",
                        arquivo("conta.pdf", "application/pdf", grande),
                        413,
                        "ARQUIVO_MUITO_GRANDE"));
        for (Caso caso : casos) {
            MockHttpServletResponse resposta = admin.multipart(uc.base() + "/importacoes", caso.arquivo(), Map.of());
            assertThat(resposta.getStatus()).as(caso.descricao()).isEqualTo(caso.status());
            assertThat(codigo(resposta)).as(caso.descricao()).isEqualTo(caso.codigo());
            assertThat(corpo(resposta).at("/campos/arquivo").asString())
                    .as(caso.descricao())
                    .isNotBlank();
        }
        assertThat(contarImportacoes(uc)).isZero();
    }

    // ------------------------------------------------------------------ dados essenciais

    @Test
    void confirmacaoExigeOsDadosEssenciaisEValoresValidos() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", fatura(uc))).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();

        MockHttpServletResponse semDados = admin.post(uc.importacao(id) + "/confirmacao", Map.of("versao", versao));
        assertThat(semDados.getStatus()).isEqualTo(400);
        assertThat(codigo(semDados)).isEqualTo("DADOS_INVALIDOS");
        assertThat(campos(semDados)).contains("competencia", "valorConta");

        Map<String, Object> invalidos = new HashMap<>(dados(versao, "2026-13", "-1"));
        invalidos.put("consumoKwh", new BigDecimal("1.2345"));
        invalidos.put("leituraInicio", "2026-09-30");
        invalidos.put("leituraFim", "2026-09-01");
        MockHttpServletResponse recusada = admin.post(uc.importacao(id) + "/confirmacao", invalidos);
        assertThat(recusada.getStatus()).isEqualTo(400);
        assertThat(campos(recusada)).contains("competencia", "valorConta", "consumoKwh", "leituraFim");

        MockHttpServletResponse versaoVelha =
                admin.post(uc.importacao(id) + "/confirmacao", dados(versao + 1, "2026-09", "10"));
        assertThat(codigo(versaoVelha)).isEqualTo("CONFLITO_CONCORRENTE");
        assertThat(contarFaturas(uc)).isZero();
    }

    // ------------------------------------------------------------------ reimportação e conflito

    @Test
    void mesmoArquivoReenviadoDevolveAMesmaImportacaoEDepoisDoRegistroERecusado() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        byte[] pdf = fatura(uc, "lote " + UUID.randomUUID());

        long id = corpo(importar(admin, uc, "f.pdf", pdf))
                .at("/importacao/resumo/id")
                .asLong();
        MockHttpServletResponse reenvio = importar(admin, uc, "outro-nome.pdf", pdf);
        assertThat(reenvio.getStatus()).isEqualTo(200);
        JsonNode repetida = corpo(reenvio);
        assertThat(repetida.get("repetida").asBoolean()).isTrue();
        assertThat(repetida.at("/importacao/resumo/id").asLong()).isEqualTo(id);
        assertThat(tipos(repetida.get("importacao"))).containsExactly("IMPORTADA", "ARQUIVO_REENVIADO");
        assertThat(contarImportacoes(uc)).isEqualTo(1);

        long versao = repetida.at("/importacao/versao").asLong();
        assertThat(admin.post(uc.importacao(id) + "/confirmacao", dados(versao, "2026-08", "99.90"))
                        .getStatus())
                .isEqualTo(201);

        MockHttpServletResponse depois = importar(admin, uc, "f.pdf", pdf);
        assertThat(depois.getStatus()).isEqualTo(409);
        assertThat(codigo(depois)).isEqualTo("FATURA_JA_IMPORTADA");
        assertThat(corpo(depois).get("importacaoId").asLong()).isEqualTo(id);
        assertThat(contarImportacoes(uc)).isEqualTo(1);

        // O mesmo documento também não vira fatura de outra UC.
        Uc outra = novaUcComNumero(admin);
        MockHttpServletResponse emOutra = importar(admin, outra, "f.pdf", pdf);
        assertThat(codigo(emOutra)).isEqualTo("FATURA_JA_IMPORTADA");
        assertThat(contarImportacoes(outra)).isZero();
    }

    @Test
    void outraFaturaDaMesmaCompetenciaFicaEmConflitoEPreservaARegistrada() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        long primeira = importarEConfirmar(admin, uc, "2026-09", "412.30");
        Map<String, Object> antes = linhaFatura(uc, "2026-09");

        JsonNode segunda = corpo(importar(admin, uc, "segunda-via.pdf", fatura(uc, "segunda via " + UUID.randomUUID())))
                .get("importacao");
        long id = segunda.at("/resumo/id").asLong();
        MockHttpServletResponse conflito = admin.post(
                uc.importacao(id) + "/confirmacao", dados(segunda.get("versao").asLong(), "2026-09", "415.10"));
        assertThat(conflito.getStatus()).isEqualTo(409);
        JsonNode problema = corpo(conflito);
        assertThat(problema.get("codigo").asString()).isEqualTo("CONFLITO_COMPETENCIA");
        assertThat(problema.get("faturaExistenteId").asLong()).isEqualTo(primeira);
        assertThat(problema.at("/divergencias/0/campo").asString()).isEqualTo("valorConta");
        assertThat(problema.at("/divergencias/0/existente").asString()).isEqualTo("412.30");
        assertThat(problema.at("/divergencias/0/importado").asString()).isEqualTo("415.10");
        assertThat(problema.get("divergencias")).hasSize(1);

        JsonNode emConflito = corpo(admin.get(uc.importacao(id)));
        assertThat(emConflito.at("/resumo/situacao").asString()).isEqualTo("EM_CONFLITO");
        assertThat(emConflito.at("/faturaEmConflito/id").asLong()).isEqualTo(primeira);
        assertThat(emConflito.at("/dadosConferidos/valorConta").decimalValue()).isEqualByComparingTo("415.10");
        assertThat(tipos(emConflito)).containsExactly("IMPORTADA", "CONFLITO_DETECTADO");
        assertThat(linhaFatura(uc, "2026-09")).isEqualTo(antes);
        assertThat(contarFaturas(uc)).isEqualTo(1);

        // A versão mudou com o conflito; com a versão nova, um erro de digitação na competência pode ser
        // corrigido e a fatura registrada na competência certa.
        MockHttpServletResponse velha = admin.post(
                uc.importacao(id) + "/confirmacao", dados(segunda.get("versao").asLong(), "2026-10", "415.10"));
        assertThat(codigo(velha)).isEqualTo("CONFLITO_CONCORRENTE");
        MockHttpServletResponse corrigida = admin.post(
                uc.importacao(id) + "/confirmacao",
                dados(emConflito.get("versao").asLong(), "2026-10", "415.10"));
        assertThat(corrigida.getStatus()).isEqualTo(201);
        assertThat(corpo(corrigida).get("faturaEmConflito").isNull()).isTrue();
        assertThat(contarFaturas(uc)).isEqualTo(2);
    }

    @Test
    void outroArquivoComOsMesmosDadosTambemNaoDuplica() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        importarEConfirmar(admin, uc, "2026-07", "389.60");
        JsonNode outra = corpo(importar(admin, uc, "f2.pdf", fatura(uc, "baixado de novo")))
                .get("importacao");
        MockHttpServletResponse conflito = admin.post(
                uc.importacao(outra.at("/resumo/id").asLong()) + "/confirmacao",
                dados(outra.get("versao").asLong(), "2026-07", "389.6"));
        assertThat(codigo(conflito)).isEqualTo("CONFLITO_COMPETENCIA");
        assertThat(corpo(conflito).get("divergencias")).isEmpty();
        assertThat(contarFaturas(uc)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ concorrência

    @Test
    void confirmacoesSimultaneasDaMesmaCompetenciaRegistramUmaSoFatura() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        List<long[]> abertas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            JsonNode importacao = corpo(importar(admin, uc, "f" + i + ".pdf", fatura(uc, "arquivo " + i)))
                    .get("importacao");
            abertas.add(new long[] {
                importacao.at("/resumo/id").asLong(), importacao.get("versao").asLong()
            });
        }
        List<Callable<MockHttpServletResponse>> tarefas = abertas.stream()
                .<Callable<MockHttpServletResponse>>map(
                        a -> () -> admin.post(uc.importacao(a[0]) + "/confirmacao", dados(a[1], "2026-05", "100.00")))
                .toList();
        List<Integer> status = new ArrayList<>();
        List<String> codigos = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : emParalelo(tarefas)) {
            status.add(f.get().getStatus());
            if (f.get().getStatus() != 201) {
                codigos.add(codigo(f.get()));
            }
        }
        assertThat(status).filteredOn(s -> s == 201).hasSize(1);
        assertThat(codigos).hasSize(3).allMatch("CONFLITO_COMPETENCIA"::equals);
        assertThat(contarFaturas(uc)).isEqualTo(1);
        assertThat(jdbc.sql("select count(*) from fatura_importacao where uc_id = :uc and situacao = 'EM_CONFLITO'")
                        .param("uc", uc.id())
                        .query(Long.class)
                        .single())
                .isEqualTo(3);
    }

    @Test
    void enviosSimultaneosDoMesmoArquivoCriamUmaSoImportacao() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        byte[] pdf = fatura(uc, "simultaneo " + UUID.randomUUID());
        List<Callable<MockHttpServletResponse>> tarefas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tarefas.add(() -> importar(admin, uc, "f.pdf", pdf));
        }
        List<Long> ids = new ArrayList<>();
        int criadas = 0;
        for (Future<MockHttpServletResponse> f : emParalelo(tarefas)) {
            MockHttpServletResponse r = f.get();
            assertThat(r.getStatus()).isIn(200, 201);
            criadas += r.getStatus() == 201 ? 1 : 0;
            ids.add(corpo(r).at("/importacao/resumo/id").asLong());
        }
        assertThat(criadas).isEqualTo(1);
        assertThat(ids).containsOnly(ids.getFirst());
        assertThat(contarImportacoes(uc)).isEqualTo(1);
    }

    @Test
    void confirmacaoRepetidaDaMesmaImportacaoNaoDuplica() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", fatura(uc))).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();
        List<Callable<MockHttpServletResponse>> tarefas = List.of(
                () -> admin.post(uc.importacao(id) + "/confirmacao", dados(versao, "2026-04", "50")),
                () -> admin.post(uc.importacao(id) + "/confirmacao", dados(versao, "2026-04", "50")));
        List<Integer> status = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : emParalelo(tarefas)) {
            status.add(f.get().getStatus());
        }
        assertThat(status).containsExactlyInAnyOrder(201, 409);
        assertThat(contarFaturas(uc)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ acesso

    @Test
    void acessoExigeSessaoEAsPermissoesDeFaturas() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        byte[] pdf = fatura(uc);
        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", pdf)).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();

        Navegador anonimo = new Navegador(mvc, json);
        assertThat(anonimo.get(uc.base()).getStatus()).isEqualTo(401);
        assertThat(anonimo.get(uc.importacao(id) + "/arquivo").getStatus()).isEqualTo(401);

        Navegador soUcs = comPermissoes(Permissao.ASSOCIADOS_CONSULTAR, Permissao.UCS_CONSULTAR);
        assertThat(soUcs.get(uc.base()).getStatus()).isEqualTo(403);
        assertThat(soUcs.get(uc.importacao(id)).getStatus()).isEqualTo(403);
        assertThat(soUcs.get(uc.importacao(id) + "/arquivo").getStatus()).isEqualTo(403);
        assertThat(importar(soUcs, uc, "f.pdf", fatura(uc, "x")).getStatus()).isEqualTo(403);

        Navegador consulta = comPermissoes(Permissao.FATURAS_CONCESSIONARIA_CONSULTAR);
        assertThat(consulta.get(uc.base()).getStatus()).isEqualTo(200);
        assertThat(consulta.get(uc.importacao(id) + "/arquivo").getContentAsByteArray())
                .isEqualTo(pdf);
        assertThat(importar(consulta, uc, "f.pdf", fatura(uc, "y")).getStatus()).isEqualTo(403);
        assertThat(consulta.post(uc.importacao(id) + "/confirmacao", dados(versao, "2026-09", "1"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(consulta.post(uc.importacao(id) + "/descarte", Map.of("versao", versao))
                        .getStatus())
                .isEqualTo(403);
        assertThat(consulta.post(
                                uc.importacao(id) + "/identificacao-uc",
                                Map.of("versao", versao, "ucImpressa", uc.impresso()))
                        .getStatus())
                .isEqualTo(403);
        assertThat(situacao(admin, uc, id)).isEqualTo("AGUARDANDO_CONFERENCIA");
        assertThat(contarImportacoes(uc)).isEqualTo(1);
    }

    @Test
    void ucEImportacaoSaoConferidasPelaRota() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        Uc outra = novaUcComNumero(admin);
        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", fatura(uc))).get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();

        // UC de outro associado na rota.
        Uc trocada = new Uc(outra.associadoId(), uc.id(), uc.numero(), uc.impresso());
        assertThat(codigo(admin.get(trocada.base()))).isEqualTo("UC_NAO_ENCONTRADA");
        assertThat(codigo(admin.get(trocada.importacao(id)))).isEqualTo("UC_NAO_ENCONTRADA");
        assertThat(admin.get(trocada.importacao(id) + "/arquivo").getStatus()).isEqualTo(404);
        assertThat(codigo(importar(admin, trocada, "f.pdf", fatura(uc, "z")))).isEqualTo("UC_NAO_ENCONTRADA");

        // Importação de outra UC: conhecer o id não basta.
        assertThat(codigo(admin.get(outra.importacao(id)))).isEqualTo("IMPORTACAO_NAO_ENCONTRADA");
        assertThat(admin.get(outra.importacao(id) + "/arquivo").getStatus()).isEqualTo(404);
        assertThat(codigo(admin.post(outra.importacao(id) + "/confirmacao", dados(versao, "2026-09", "1"))))
                .isEqualTo("IMPORTACAO_NAO_ENCONTRADA");
        assertThat(codigo(admin.post(outra.importacao(id) + "/descarte", Map.of("versao", versao))))
                .isEqualTo("IMPORTACAO_NAO_ENCONTRADA");
        assertThat(situacao(admin, uc, id)).isEqualTo("AGUARDANDO_CONFERENCIA");
    }

    // ------------------------------------------------------------------ apoio

    /** UC cadastrada só com dígitos (12, como no exemplo); a fatura a imprime com pontos e hífen. */
    // ------------------------------------------------------------------ Financeiro — Faturas (M11)

    @Test
    void segundaViaPreservaAAnteriorEFicaPendenteAteAConferenciaSeparada() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        long primeira = importarEConfirmar(admin, uc, "2026-09", "412.30");

        JsonNode segunda = corpo(importar(admin, uc, "segunda-via.pdf", fatura(uc, "v2 " + UUID.randomUUID())))
                .get("importacao");
        long importacao = segunda.at("/resumo/id").asLong();
        assertThat(admin.post(
                                uc.importacao(importacao) + "/segunda-via",
                                Map.of("versao", segunda.get("versao").asLong()))
                        .getStatus())
                .as("sem conflito não há segunda via")
                .isEqualTo(409);
        admin.post(
                uc.importacao(importacao) + "/confirmacao",
                dados(segunda.get("versao").asLong(), "2026-09", "415.10"));
        long versaoConflito =
                corpo(admin.get(uc.importacao(importacao))).get("versao").asLong();

        JsonNode registrada =
                corpo(admin.post(uc.importacao(importacao) + "/segunda-via", Map.of("versao", versaoConflito)));
        assertThat(registrada.at("/resumo/situacao").asString()).isEqualTo("CONFIRMADA");
        assertThat(tipos(registrada)).contains("SEGUNDA_VIA_REGISTRADA");
        long nova = registrada.at("/resumo/faturaId").asLong();

        JsonNode detalhe = corpo(admin.get("/api/v1/faturas/" + nova));
        assertThat(detalhe.at("/fatura/versaoDocumento").asInt()).isEqualTo(2);
        assertThat(detalhe.at("/fatura/conferencia").asString()).isEqualTo("PENDENTE");
        assertThat(detalhe.at("/fatura/dados/valorConta").decimalValue()).isEqualByComparingTo("415.10");
        assertThat(detalhe.get("versoes")).hasSize(2);
        assertThat(detalhe.at("/versoes/1/id").asLong()).isEqualTo(primeira);
        assertThat(detalhe.at("/versoes/1/vigente").asBoolean()).isFalse();
        assertThat(detalhe.at("/versoes/1/dados/valorConta").decimalValue()).isEqualByComparingTo("412.30");

        // Na lista só a vigente aparece, pendente de conferência.
        JsonNode lista = corpo(admin.get("/api/v1/faturas?busca=" + uc.numero() + "&competencia=2026-09"));
        assertThat(lista.get("totalItens").asLong()).isEqualTo(1);
        assertThat(lista.at("/itens/0/id").asLong()).isEqualTo(nova);
        assertThat(lista.at("/itens/0/conferencia").asString()).isEqualTo("PENDENTE");
        assertThat(lista.at("/itens/0/versaoDocumento").asInt()).isEqualTo(2);

        Navegador soImporta =
                comPermissoes(Permissao.FATURAS_CONCESSIONARIA_CONSULTAR, Permissao.FATURAS_CONCESSIONARIA_IMPORTAR);
        long versao = detalhe.at("/fatura/versao").asLong();
        assertThat(soImporta
                        .post("/api/v1/faturas/" + nova + "/conferencia", Map.of("versao", versao))
                        .getStatus())
                .isEqualTo(403);
        assertThat(codigo(admin.post("/api/v1/faturas/" + primeira + "/conferencia", Map.of("versao", 1))))
                .isEqualTo("FATURA_SUBSTITUIDA");
        JsonNode conferida = corpo(admin.post("/api/v1/faturas/" + nova + "/conferencia", Map.of("versao", versao)));
        assertThat(conferida.at("/fatura/conferencia").asString()).isEqualTo("CONFERIDA");
        assertThat(conferida.at("/fatura/conferidaPor/nome").asString()).startsWith("Pessoa ");
        List<String> eventos = new ArrayList<>();
        conferida.get("eventos").forEach(e -> eventos.add(e.get("tipo").asString()));
        assertThat(eventos).containsExactly("SEGUNDA_VIA_REGISTRADA", "CONFERIDA");
        assertThat(codigo(admin.post(
                        "/api/v1/faturas/" + nova + "/conferencia",
                        Map.of("versao", conferida.at("/fatura/versao").asLong()))))
                .isEqualTo("FATURA_JA_CONFERIDA");
    }

    @Test
    void insercaoManualSemEnergiaCompensadaFicaPendenteENaoDuplicaACompetencia() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        Map<String, Object> corpo =
                new HashMap<>(Map.of("ucId", uc.id(), "competencia", "2026-08", "valorConta", 201.4));
        MockHttpServletResponse criada = admin.post("/api/v1/faturas", corpo);
        assertThat(criada.getStatus()).isEqualTo(201);
        JsonNode fatura = corpo(criada).get("fatura");
        assertThat(fatura.get("origemRegistro").asString()).isEqualTo("MANUAL");
        assertThat(fatura.get("conferencia").asString()).isEqualTo("PENDENTE");
        assertThat(fatura.get("importacaoId").isNull()).isTrue();
        assertThat(fatura.at("/dados/energiaCompensadaKwh").isNull()).isTrue();
        assertThat(fatura.at("/origem/valorConta").asString()).isEqualTo("INFORMADO");
        assertThat(fatura.at("/origem/energiaCompensadaKwh").asString()).isEqualTo("NAO_IDENTIFICADO");

        assertThat(codigo(admin.post("/api/v1/faturas", corpo))).isEqualTo("FATURA_JA_REGISTRADA");
        corpo.put("competencia", "2026-07");
        corpo.put("energiaCompensadaKwh", 262);
        assertThat(corpo(admin.post("/api/v1/faturas", corpo))
                        .at("/fatura/conferencia")
                        .asString())
                .isEqualTo("CONFERIDA");
        assertThat(campos(admin.post("/api/v1/faturas", Map.of("ucId", uc.id(), "competencia", "x"))))
                .contains("competencia", "valorConta");

        JsonNode opcoes = corpo(admin.get("/api/v1/faturas/ucs?busca=" + uc.numero()));
        assertThat(opcoes.at("/0/id").asLong()).isEqualTo(uc.id());
        JsonNode lista = corpo(admin.get("/api/v1/faturas?busca=" + uc.numero() + "&processamento=MANUAL"));
        assertThat(lista.get("totalItens").asLong()).isEqualTo(2);
        assertThat(lista.at("/itens/0/processamento").asString()).isEqualTo("MANUAL");
        assertThat(lista.at("/itens/0/ucNumero").asString()).isEqualTo(uc.numero());
        assertThat(corpo(admin.get("/api/v1/faturas?busca=" + uc.numero() + "&conferencia=PENDENTE"))
                        .get("totalItens")
                        .asLong())
                .isEqualTo(1);
    }

    @Test
    void loteTemEstadoPorArquivoELigaDepoisOArquivoSemUc() throws Exception {
        String email = emailUnico("lote");
        criarAtivo(email, br.com.emconta.acesso.usuarios.Perfil.ADMINISTRADOR);
        Navegador admin = logado(email);
        Uc uc = novaUcComNumero(admin);
        String semCadastro = numeroDe12Digitos();
        Uc fantasma = new Uc(0, 0, semCadastro, impresso(semCadastro));

        MockHttpServletResponse resposta = admin.multipartVarios(
                "/api/v1/faturas/lotes",
                List.of(
                        lote("da-uc.pdf", "application/pdf", fatura(uc, "lote " + UUID.randomUUID())),
                        lote("sem-uc.pdf", "application/pdf", fatura(fantasma, "lote " + UUID.randomUUID())),
                        lote("planilha.pdf", "application/pdf", "nao e pdf".getBytes(StandardCharsets.UTF_8)),
                        lote("outro-layout.pdf", "application/pdf", foraDoLayout())));
        assertThat(resposta.getStatus()).isEqualTo(201);
        JsonNode lote = corpo(resposta);
        List<String> situacoes = new ArrayList<>();
        lote.get("arquivos").forEach(a -> situacoes.add(a.get("situacao").asString()));
        assertThat(situacoes).containsExactly("IMPORTADO", "UC_NAO_LOCALIZADA", "FALHA", "UC_NAO_LOCALIZADA");
        assertThat(lote.at("/arquivos/0/ucId").asLong()).isEqualTo(uc.id());
        assertThat(lote.at("/arquivos/1/ucDocumento").asString()).isEqualTo(fantasma.impresso());
        assertThat(lote.at("/arquivos/3/ucDocumento").isNull()).isTrue();

        // A importação do lote segue para a conferência como a da UC.
        long importacao = lote.at("/arquivos/0/importacaoId").asLong();
        assertThat(situacao(admin, uc, importacao)).isEqualTo("AGUARDANDO_CONFERENCIA");

        // Os arquivos sem UC aparecem na lista geral; quem enviou é avisado.
        JsonNode lista = corpo(admin.get("/api/v1/faturas?busca=" + semCadastro.substring(0, 6)));
        assertThat(lista.at("/itens/0/conferencia").asString()).isEqualTo("UC_NAO_LOCALIZADA");
        JsonNode aviso = aguardarNotificacao(admin);
        assertThat(aviso.at("/itens/0/tipo").asString()).isEqualTo("IMPORTACAO_FATURA_COM_ERRO");
        assertThat(aviso.at("/itens/0/detalhe").asString()).isEqualTo("3 de 4 arquivos precisam de atenção");

        // Sem UC cadastrada, localizar de novo não resolve; depois do cadastro, sim.
        long arquivo = lote.at("/arquivos/1/id").asLong();
        String ligar = "/api/v1/faturas/lotes/" + lote.get("id").asLong() + "/arquivos/" + arquivo + "/uc";
        assertThat(codigo(admin.post(ligar, Map.of("versao", 0)))).isEqualTo("UC_NAO_LOCALIZADA");
        Uc cadastrada = novaUc(admin, semCadastro, false);
        JsonNode depois = corpo(admin.post(ligar, Map.of("versao", 0)));
        assertThat(depois.at("/arquivos/1/situacao").asString()).isEqualTo("IMPORTADO");
        assertThat(depois.at("/arquivos/1/ucId").asLong()).isEqualTo(cadastrada.id());
        assertThat(codigo(admin.post(ligar, Map.of("versao", 1)))).isEqualTo("ARQUIVO_JA_TRATADO");
    }

    @Test
    void reprocessarLeDeNovoOOriginalDaImportacaoEmAberto() throws Exception {
        Navegador admin = administrador();
        Uc uc = novaUcComNumero(admin);
        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", fatura(uc, "r " + UUID.randomUUID())))
                .get("importacao");
        long id = importacao.at("/resumo/id").asLong();
        long versao = importacao.get("versao").asLong();
        JsonNode reprocessada = corpo(admin.post(uc.importacao(id) + "/reprocessamento", Map.of("versao", versao)));
        assertThat(reprocessada.get("versao").asLong()).isEqualTo(versao + 1);
        assertThat(tipos(reprocessada)).containsExactly("IMPORTADA", "REPROCESSADA");
        assertThat(reprocessada.at("/resumo/ucNoDocumento").asString()).isEqualTo("ENCONTRADA");
        assertThat(codigo(admin.post(uc.importacao(id) + "/reprocessamento", Map.of("versao", versao))))
                .isEqualTo("CONFLITO_CONCORRENTE");
    }

    private static MockMultipartFile lote(String nome, String mime, byte[] conteudo) {
        return new MockMultipartFile("arquivos", nome, mime, conteudo);
    }

    private JsonNode aguardarNotificacao(Navegador navegador) throws InterruptedException {
        java.time.Instant limite = java.time.Instant.now().plusSeconds(10);
        while (java.time.Instant.now().isBefore(limite)) {
            JsonNode pagina = corpo(navegador.get("/api/v1/notificacoes"));
            if (pagina.get("totalItens").asLong() > 0) {
                return pagina;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("A notificação não chegou em 10 s.");
    }

    private Uc novaUcComNumero(Navegador admin) {
        return novaUc(admin, numeroDe12Digitos(), false);
    }

    private Uc novaUc(Navegador admin, String numero, boolean jaPontuado) {
        long associado = corpo(admin.post(
                        "/api/v1/associados",
                        Map.of("tipo", "PJ", "documento", cnpjValido(), "nome", "Titular " + UUID.randomUUID())))
                .get("id")
                .asLong();
        MockHttpServletResponse criada = admin.post(
                "/api/v1/associados/" + associado + "/ucs", Map.of("concessionaria", "ENERGISA_MS", "numero", numero));
        assertThat(criada.getStatus()).isEqualTo(201);
        return new Uc(associado, corpo(criada).get("id").asLong(), numero, jaPontuado ? numero : impresso(numero));
    }

    private static String numeroDe12Digitos() {
        return String.valueOf(ThreadLocalRandom.current().nextLong(100_000_000_000L, 999_999_999_999L));
    }

    /** {@code 123456789012} → {@code 1.234.567.890-12}, como o campo "Número da UC" do exemplo. */
    private static String impresso(String digitos) {
        String corpo = digitos.substring(0, digitos.length() - 2);
        StringBuilder agrupado = new StringBuilder();
        for (int i = 0; i < corpo.length(); i++) {
            if (i > 0 && (corpo.length() - i) % 3 == 0) {
                agrupado.append('.');
            }
            agrupado.append(corpo.charAt(i));
        }
        return agrupado + "-" + digitos.substring(digitos.length() - 2);
    }

    /** PDF válido, com texto, fora de qualquer layout reconhecido (cada chamada gera outro arquivo). */
    private static byte[] foraDoLayout() {
        return PdfTeste.comTexto("Conta de energia de teste", "lote " + UUID.randomUUID());
    }

    /** Réplica da fatura com o campo da UC preenchido e, se pedido, linhas que só mudam o arquivo. */
    private static byte[] fatura(Uc uc, String... lotes) {
        String[] extras = new String[lotes.length];
        for (int i = 0; i < lotes.length; i++) {
            extras[i] = "2\t54.4\t" + (140 + 7 * i) + ".0\t4.0\t" + lotes[i];
        }
        return PdfTeste.faturaEnergisa(Map.of("{UC}", uc.impresso()), extras);
    }

    private MockHttpServletResponse importar(Navegador navegador, Uc uc, String nome, byte[] pdf) {
        return navegador.multipart(uc.base() + "/importacoes", arquivo(nome, "application/pdf", pdf), Map.of());
    }

    private long importarEConfirmar(Navegador admin, Uc uc, String competencia, String valor) {
        JsonNode importacao = corpo(importar(admin, uc, "f.pdf", fatura(uc, "arquivo " + UUID.randomUUID())))
                .get("importacao");
        MockHttpServletResponse r = admin.post(
                uc.importacao(importacao.at("/resumo/id").asLong()) + "/confirmacao",
                dados(importacao.get("versao").asLong(), competencia, valor));
        assertThat(r.getStatus()).isEqualTo(201);
        return corpo(r).at("/fatura/id").asLong();
    }

    private static MockMultipartFile arquivo(String nome, String mime, byte[] conteudo) {
        return new MockMultipartFile("arquivo", nome, mime, conteudo);
    }

    private static Map<String, Object> dados(long versao, String competencia, String valor) {
        return Map.of("versao", versao, "competencia", competencia, "valorConta", new BigDecimal(valor));
    }

    private String situacao(Navegador admin, Uc uc, long importacao) {
        return corpo(admin.get(uc.importacao(importacao)))
                .at("/resumo/situacao")
                .asString();
    }

    private List<String> campos(MockHttpServletResponse resposta) {
        List<String> nomes = new ArrayList<>();
        for (String campo : List.of(
                "competencia",
                "valorConta",
                "vencimento",
                "leituraInicio",
                "leituraFim",
                "consumoKwh",
                "energiaCompensadaKwh")) {
            if (corpo(resposta).path("campos").has(campo)) {
                nomes.add(campo);
            }
        }
        return nomes;
    }

    private static List<String> tipos(JsonNode importacao) {
        List<String> tipos = new ArrayList<>();
        importacao.get("eventos").forEach(e -> tipos.add(e.get("tipo").asString()));
        return tipos;
    }

    private long contarFaturas(Uc uc) {
        return jdbc.sql("select count(*) from fatura_concessionaria where uc_id = :uc")
                .param("uc", uc.id())
                .query(Long.class)
                .single();
    }

    private long contarImportacoes(Uc uc) {
        return jdbc.sql("select count(*) from fatura_importacao where uc_id = :uc")
                .param("uc", uc.id())
                .query(Long.class)
                .single();
    }

    private Map<String, Object> linhaFatura(Uc uc, String competencia) {
        return jdbc.sql("select * from fatura_concessionaria where uc_id = :uc and competencia = :c")
                .param("uc", uc.id())
                .param("c", competencia)
                .query()
                .singleRow();
    }
}
