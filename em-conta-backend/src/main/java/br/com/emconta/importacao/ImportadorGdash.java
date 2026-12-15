package br.com.emconta.importacao;

import br.com.emconta.acesso.UsuariosImportados;
import br.com.emconta.associados.ImportacaoAssociados;
import br.com.emconta.associados.ImportacaoAssociados.Cliente;
import br.com.emconta.associados.ImportacaoAssociados.Contato;
import br.com.emconta.associados.ImportacaoAssociados.DadosPessoais;
import br.com.emconta.associados.ImportacaoAssociados.Endereco;
import br.com.emconta.associados.ImportacaoAssociados.Uc;
import br.com.emconta.associados.ImportacaoAssociados.UcResumo;
import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.associados.ModeloComercial;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.comercial.OportunidadesGdash;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import br.com.emconta.faturamento.CobrancasHistoricasGdash;
import br.com.emconta.faturamento.CobrancasHistoricasGdash.Historica;
import br.com.emconta.importacao.Planilha.Conteudo;
import br.com.emconta.importacao.Planilha.Linha;
import br.com.emconta.importacao.Relatorio.Resultado;
import br.com.emconta.usinas.VinculosImportados;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Importação do GDASH: clientes (associados ou oportunidades do funil) e cobranças históricas. Cada linha roda na
 * própria transação; na simulação toda transação é desfeita, então nada fica gravado e o relatório mostra o que
 * entraria. Rodar de novo atualiza pelo id do GDASH, nunca duplica.
 */
@Service
class ImportadorGdash {

    private static final Logger log = LoggerFactory.getLogger(ImportadorGdash.class);

    static final String CLIENTES = "Clientes";
    static final String COBRANCAS = "Cobranças";

    record Opcoes(Path clientes, Path cobrancas, Path saida, long autor, boolean gravar) {}

    record Execucao(Map<String, Long> contagens, Path csv, Path resumo, Relatorio relatorio) {}

    private final ImportacaoAssociados associados;
    private final OportunidadesGdash oportunidades;
    private final CobrancasHistoricasGdash cobrancas;
    private final VinculosImportados usinas;
    private final UsuariosImportados usuarios;
    private final JdbcClient jdbc;
    private final TransactionTemplate transacao;
    private final Clock clock;

    ImportadorGdash(
            ImportacaoAssociados associados,
            OportunidadesGdash oportunidades,
            CobrancasHistoricasGdash cobrancas,
            VinculosImportados usinas,
            UsuariosImportados usuarios,
            JdbcClient jdbc,
            PlatformTransactionManager transacoes,
            Clock clock) {
        this.associados = associados;
        this.oportunidades = oportunidades;
        this.cobrancas = cobrancas;
        this.usinas = usinas;
        this.usuarios = usuarios;
        this.jdbc = jdbc;
        this.transacao = new TransactionTemplate(transacoes);
        this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    private Execucao executarNoModo(Opcoes opcoes) throws IOException {
        Instant inicio = clock.instant();
        Relatorio relatorio = new Relatorio();
        Long execucaoId = opcoes.gravar() ? registrarInicio(opcoes.autor(), inicio) : null;
        Set<String> clientesAceitos = new HashSet<>();
        if (opcoes.clientes() != null) {
            Conteudo clientes = Planilha.ler(opcoes.clientes(), CLIENTES);
            new Clientes(opcoes, relatorio, clientesAceitos).importar(clientes);
        }
        if (opcoes.cobrancas() != null) {
            Conteudo planilha = Planilha.ler(opcoes.cobrancas(), COBRANCAS);
            new Cobrancas(opcoes, relatorio, clientesAceitos).importar(planilha);
        }
        if (execucaoId != null) {
            registrarFim(execucaoId, relatorio.contagens());
        }
        Files.createDirectories(opcoes.saida());
        String prefixo =
                "gdash-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(inicio.atZone(Normalizacao.FUSO))
                        + (opcoes.gravar() ? "-gravacao" : "-simulacao");
        Path csv = opcoes.saida().resolve(prefixo + "-relatorio.csv");
        Path resumo = opcoes.saida().resolve(prefixo + "-resumo.txt");
        relatorio.escreverCsv(csv);
        relatorio.escreverResumo(
                resumo,
                "Importação do GDASH — " + (opcoes.gravar() ? "GRAVAÇÃO" : "SIMULAÇÃO (nada foi gravado)") + " — "
                        + inicio + System.lineSeparator()
                        + "Coluna \"Senha para desbloqueio de faturas\": ignorada (não importada).");
        return new Execucao(relatorio.contagens(), csv, resumo, relatorio);
    }

    // ================================================================== clientes

    private final class Clientes {

        private final Opcoes opcoes;
        private final Relatorio relatorio;
        private final Set<String> aceitos;
        private final Map<String, Optional<Long>> vendedores = new HashMap<>();
        private final Map<String, Optional<Long>> instituicoes = new HashMap<>();

        Clientes(Opcoes opcoes, Relatorio relatorio, Set<String> aceitos) {
            this.opcoes = opcoes;
            this.relatorio = relatorio;
            this.aceitos = aceitos;
        }

        void importar(Conteudo planilha) {
            Map<String, Integer> documentos = new HashMap<>();
            Map<String, Integer> ucs = new HashMap<>();
            Map<String, Integer> ids = new HashMap<>();
            // Usina locada: um cliente só. Usinas da planilha com locação e mais de um cliente vão para o relatório.
            Map<String, Set<String>> clientesPorUsina = new HashMap<>();
            Set<String> usinasComLocacao = new HashSet<>();
            for (Linha l : planilha.linhas()) {
                ids.merge(valor(l.get("GDASH_ID")), 1, Integer::sum);
                String doc = Normalizacao.digitos(l.get("CNPJ/CPF"));
                if (!doc.isEmpty()) {
                    documentos.merge(doc, 1, Integer::sum);
                }
                String uc = Normalizacao.chaveUc(l.get("Número do Cliente"));
                if (!uc.isEmpty()
                        && Normalizacao.formatoUc(l.get("Número do Cliente")) == Normalizacao.FormatoUc.VALIDO) {
                    ucs.merge(uc, 1, Integer::sum);
                }
                Optional<StatusGdash> status = StatusGdash.de(l.get("STATUS DO CLIENTE"));
                if (status.isPresent() && status.get().destino() == StatusGdash.Destino.ASSOCIADO) {
                    for (String nome : Normalizacao.usinas(l.get("Usina"))) {
                        String usina = Normalizacao.chave(nome);
                        clientesPorUsina
                                .computeIfAbsent(usina, k -> new HashSet<>())
                                .add(valor(l.get("GDASH_ID")));
                        if (status.get().modelo() == ModeloComercial.LOCACAO) {
                            usinasComLocacao.add(usina);
                        }
                    }
                }
            }
            Set<String> usinasEmConflito = new HashSet<>();
            usinasComLocacao.forEach(u -> {
                if (clientesPorUsina.getOrDefault(u, Set.of()).size() > 1) {
                    usinasEmConflito.add(u);
                }
            });
            Set<String> idsVistos = new HashSet<>();
            for (Linha l : planilha.linhas()) {
                String gdashId = l.get("GDASH_ID");
                try {
                    if (gdashId == null) {
                        throw new Recusa("GDASH_ID vazio");
                    }
                    if (!idsVistos.add(gdashId)) {
                        throw new Recusa("GDASH_ID repetido na planilha (fica a primeira linha)");
                    }
                    importarLinha(l, gdashId, documentos, ucs, usinasEmConflito);
                } catch (Recusa
                        | ImportacaoAssociados.Recusa
                        | OportunidadesGdash.Recusa
                        | VinculosImportados.Recusa e) {
                    relatorio.registrar(CLIENTES, l.numero(), gdashId, Resultado.RECUSADO, e.getMessage());
                    relatorio.contar("clientes.recusados");
                } catch (RuntimeException e) {
                    // Mensagem de erro inesperado pode trazer dados da linha: no relatório só o tipo do erro.
                    relatorio.registrar(
                            CLIENTES,
                            l.numero(),
                            gdashId,
                            Resultado.RECUSADO,
                            "Erro inesperado: " + e.getClass().getSimpleName());
                    relatorio.contar("clientes.erros");
                    log.warn(
                            "Linha {} de clientes falhou: {}",
                            l.numero(),
                            e.getClass().getName());
                }
            }
        }

        private void importarLinha(
                Linha l,
                String gdashId,
                Map<String, Integer> documentos,
                Map<String, Integer> ucs,
                Set<String> usinasEmConflito) {
            String statusTexto = l.get("STATUS DO CLIENTE");
            StatusGdash status = StatusGdash.de(statusTexto)
                    .orElseThrow(() -> new Recusa(
                            statusTexto == null
                                    ? "STATUS DO CLIENTE vazio"
                                    : "STATUS DO CLIENTE desconhecido: " + statusTexto));
            if (status.destino() == StatusGdash.Destino.IGNORADO) {
                relatorio.registrar(
                        CLIENTES, l.numero(), gdashId, Resultado.IGNORADO, "Status GERADORA: não importado");
                relatorio.contar("clientes.ignorados.geradora");
                return;
            }
            List<String> avisos = new ArrayList<>();
            String documento = Normalizacao.digitos(l.get("CNPJ/CPF"));
            Long vendedorId = vendedor(l, avisos);
            if (status.destino() == StatusGdash.Destino.OPORTUNIDADE) {
                importarOportunidade(l, gdashId, status, documento, vendedorId, avisos);
                return;
            }
            String tipo = Normalizacao.tipoPessoa(documento)
                    .orElseThrow(() -> new Recusa(documento.isEmpty() ? "CPF/CNPJ vazio" : "CPF/CNPJ inválido"));
            if (documentos.getOrDefault(documento, 0) > 1) {
                throw new Recusa("CPF/CNPJ repetido na planilha");
            }
            Cliente cliente = cliente(l, gdashId, tipo, documento, status, vendedorId, ucs, avisos);
            String usinaNome = l.get("Usina");
            ImportacaoAssociados.Resultado r = naTransacao(() -> {
                ImportacaoAssociados.Resultado importado = associados.importar(opcoes.autor(), cliente);
                vincularUsina(l, cliente, importado, usinaNome, usinasEmConflito, avisos);
                return importado;
            });
            aceitos.add(gdashId);
            avisos.addAll(r.avisos());
            Resultado resultado = switch (r.acao()) {
                case CRIADO -> Resultado.CRIADO;
                case ATUALIZADO -> Resultado.ATUALIZADO;
                case SEM_MUDANCA -> Resultado.SEM_MUDANCA;
            };
            relatorio.registrar(
                    CLIENTES,
                    l.numero(),
                    gdashId,
                    resultado,
                    "Associado " + status.situacao().rotulo());
            relatorio.contar("associados." + r.acao().name().toLowerCase());
            relatorio.contar("associados.situacao." + status.situacao().name().toLowerCase());
            avisos.forEach(a -> {
                relatorio.registrar(CLIENTES, l.numero(), gdashId, Resultado.AVISO, a);
                relatorio.contar("clientes.avisos");
            });
        }

        private void vincularUsina(
                Linha l,
                Cliente cliente,
                ImportacaoAssociados.Resultado importado,
                String usinaNome,
                Set<String> usinasEmConflito,
                List<String> avisos) {
            if (usinaNome == null || importado.ucId() == null) {
                return;
            }
            if (cliente.situacao() == SituacaoAssociado.INATIVO) {
                return;
            }
            if (cliente.situacao() == SituacaoAssociado.BENEMERITO) {
                avisos.add("Benemérito: UC não vinculada à usina (benemérito não entra no rateio)");
                return;
            }
            List<String> nomes = Normalizacao.usinas(usinaNome);
            // Regra de 11/12/2026: só a locação põe a mesma UC em várias usinas; nos demais modelos, uma UC por usina.
            if (nomes.size() > 1 && cliente.modeloComercial() != ModeloComercial.LOCACAO) {
                avisos.add("Várias usinas: informar a UC de cada usina (vínculo não criado): " + usinaNome);
                relatorio.contar("vinculos.varias_usinas_sem_locacao");
                return;
            }
            LocalDate hoje = LocalDate.ofInstant(clock.instant(), Normalizacao.FUSO);
            LocalDate inicio = primeira(cliente.ativadoEm(), cliente.assinadoEm(), cliente.captadoEm());
            if (inicio == null || inicio.isAfter(hoje)) {
                inicio = hoje;
            }
            // Na locação, cada usina é tratada sozinha: a que falhar vai para o relatório e as outras seguem.
            for (String nome : nomes) {
                vincularUmaUsina(importado.ucId(), nome, inicio, usinasEmConflito, avisos);
            }
        }

        private void vincularUmaUsina(
                long ucId, String usinaNome, LocalDate inicio, Set<String> usinasEmConflito, List<String> avisos) {
            if (usinasEmConflito.contains(Normalizacao.chave(usinaNome))) {
                avisos.add("Usina de locação com mais de um cliente na planilha: vínculo não criado: " + usinaNome);
                return;
            }
            List<Long> encontradas = usinas.usinasPorNome(usinaNome);
            if (encontradas.isEmpty()) {
                avisos.add("Usina não cadastrada no sistema (não é criada): " + usinaNome);
                return;
            }
            if (encontradas.size() > 1) {
                avisos.add("Mais de uma usina com o nome no sistema: vínculo não criado: " + usinaNome);
                return;
            }
            try {
                VinculosImportados.Acao acao = usinas.vincular(opcoes.autor(), encontradas.get(0), ucId, inicio);
                relatorio.contar("vinculos." + acao.name().toLowerCase());
                if (acao == VinculosImportados.Acao.VINCULADA_A_OUTRA) {
                    avisos.add("UC já vinculada a outra usina no sistema: vínculo mantido");
                }
            } catch (VinculosImportados.Recusa e) {
                avisos.add("Vínculo com a usina " + usinaNome + " não criado: " + e.getMessage());
            }
        }

        private void importarOportunidade(
                Linha l, String gdashId, StatusGdash status, String documento, Long vendedorId, List<String> avisos) {
            List<String> emails = Normalizacao.emails(l.get("Email"));
            LocalDate saida =
                    Normalizacao.data(l.get("Assinatura do Cancelamento")).orElse(null);
            OportunidadesGdash.Pessoa pessoa = new OportunidadesGdash.Pessoa(
                    gdashId,
                    l.get("Nome/Razão Social"),
                    Normalizacao.telefone(l.get("Telefone")),
                    documento.isEmpty() ? null : documento,
                    emails.isEmpty() ? null : emails.get(0),
                    vendedorId,
                    status.etapa(),
                    status.etapa() == OportunidadesGdash.Etapa.PERDIDO
                            ? Optional.ofNullable(l.get("Motivo do Cancelamento/Perda"))
                                    .orElse("Perdido no GDASH")
                            : null,
                    saida == null ? null : saida.atStartOfDay(Normalizacao.FUSO).toInstant());
            OportunidadesGdash.Acao acao = naTransacao(() -> oportunidades.importar(opcoes.autor(), pessoa));
            Resultado resultado = switch (acao) {
                case CRIADA -> Resultado.CRIADO;
                case ATUALIZADA -> Resultado.ATUALIZADO;
                case SEM_MUDANCA -> Resultado.SEM_MUDANCA;
            };
            relatorio.registrar(
                    CLIENTES,
                    l.numero(),
                    gdashId,
                    resultado,
                    "Oportunidade " + status.etapa().name()
                            + (status.etapa() == OportunidadesGdash.Etapa.PENDENTE
                                    ? " (importado do GDASH, sem contrato no sistema)"
                                    : ""));
            relatorio.contar("oportunidades." + acao.name().toLowerCase());
            relatorio.contar("oportunidades.etapa." + status.etapa().name().toLowerCase());
            avisos.forEach(a -> relatorio.registrar(CLIENTES, l.numero(), gdashId, Resultado.AVISO, a));
        }

        private Cliente cliente(
                Linha l,
                String gdashId,
                String tipo,
                String documento,
                StatusGdash status,
                Long vendedorId,
                Map<String, Integer> ucs,
                List<String> avisos) {
            String nome = l.get("Nome/Razão Social");
            // Contatos: o principal (e-mail e telefone) e os e-mails secundários.
            List<Contato> contatos = new ArrayList<>();
            List<String> emails = Normalizacao.emails(l.get("Email"));
            String telefone = Normalizacao.telefone(l.get("Telefone"));
            contatos.add(new Contato(nome, emails.isEmpty() ? null : emails.get(0), telefone));
            List<String> extras = new ArrayList<>(emails.subList(Math.min(1, emails.size()), emails.size()));
            Normalizacao.emails(l.get("E-mails secundários")).stream()
                    .filter(e -> !emails.contains(e))
                    .forEach(extras::add);
            extras.forEach(e -> contatos.add(new Contato(nome, e, null)));
            contatos.removeIf(c -> c.email() == null && c.telefone() == null);

            Normalizacao.Cidade cidade = Normalizacao.cidade(l.get("Cidade"));
            String cepTexto = l.get("CEP");
            String cep = Normalizacao.cep(cepTexto).orElse(null);
            if (cepTexto != null && cep == null) {
                avisos.add("CEP sem 8 dígitos (não corrigido; endereço fica incompleto, DP-12)");
            }
            Endereco endereco = new Endereco(
                    cep,
                    l.get("Rua"),
                    l.get("Nº da residência"),
                    l.get("Complemento (Ap/fundos...)"),
                    l.get("Bairro"),
                    cidade.nome(),
                    cidade.uf());

            DadosPessoais pessoais = null;
            if ("PF".equals(tipo)) {
                String generoTexto = l.get("Gênero");
                String genero = Normalizacao.genero(generoTexto);
                String estadoCivil = Normalizacao.estadoCivil(l.get("Estado Civil"));
                String nacionalidade = Normalizacao.nacionalidade(l.get("Nacionalidade"));
                pessoais = new DadosPessoais(
                        Normalizacao.data(l.get("Data de Nascimento")).orElse(null),
                        genero,
                        estadoCivil,
                        nacionalidade,
                        l.get("Naturalidade"));
            }

            BigDecimal desconto = numero(l, "Desconto Percentual (%)", avisos);
            if (desconto != null && (desconto.signum() < 0 || desconto.compareTo(new BigDecimal("100")) >= 0)) {
                avisos.add("Desconto percentual fora de 0 a 99,99: não importado");
                desconto = null;
            }
            Long instituicaoId = instituicao(l.get("Investidor"), avisos);
            List<String> desconhecidas = new ArrayList<>();
            Set<MarcaNegativacao> negativacao = Normalizacao.negativacao(l.get("FINANCEIRO"), desconhecidas);
            desconhecidas.forEach(d -> avisos.add("FINANCEIRO com marca desconhecida: " + d));

            String representanteCpf = null;
            String repTexto = l.get("(Cliente CNPJ) CPF Representante legal");
            if (repTexto != null) {
                String rep = Normalizacao.digitos(repTexto);
                if (Normalizacao.cpfValido(rep)) {
                    representanteCpf = rep;
                } else {
                    avisos.add("CPF do representante legal inválido: não importado");
                }
            }

            List<String> tags = new ArrayList<>();
            String tagsTexto = l.get("Tags");
            if (tagsTexto != null) {
                for (String t : tagsTexto.split("[,;]")) {
                    if (!t.isBlank()) {
                        tags.add(t.strip());
                    }
                }
            }
            if (status.tag() != null) {
                tags.add(status.tag());
            }

            Uc uc = null;
            String numeroUc = l.get("Número do Cliente");
            Normalizacao.FormatoUc formatoUc = Normalizacao.formatoUc(numeroUc);
            if (numeroUc != null && formatoUc == Normalizacao.FormatoUc.VARIAS) {
                avisos.add("Várias UCs no Número do Cliente: UC não cadastrada (informar uma UC por cliente)");
            } else if (numeroUc != null && formatoUc == Normalizacao.FormatoUc.INVALIDO) {
                avisos.add("Número do Cliente inválido (não é número de UC): UC não cadastrada");
            } else if (numeroUc != null) {
                if (ucs.getOrDefault(Normalizacao.chaveUc(numeroUc), 0) > 1) {
                    avisos.add("UC repetida na planilha: não cadastrada neste cliente");
                } else {
                    String classificacao = l.get(
                            "Classificação", "Classificação tarifária", "Classificação da UC", "Classe tarifária");
                    Optional<ClassificacaoTarifaria> lida = ClassificacaoTarifaria.ler(classificacao);
                    if (classificacao != null && !classificacao.isBlank() && lida.isEmpty()) {
                        avisos.add("Classificação tarifária desconhecida (use B1, B2, B3, B4 ou MT): UC sem"
                                + " classificação");
                    }
                    uc = new Uc(
                            numeroUc,
                            l.get("Nº da Instalação"),
                            numero(l, "Consumo médio (kWh)", avisos),
                            l.get("Ligação"),
                            lida.orElse(null));
                }
            } else {
                avisos.add("Sem Número do Cliente (UC): associado sem UC");
            }

            String origemTexto = l.get("Origem do Contato");
            return new Cliente(
                    gdashId,
                    tipo,
                    documento,
                    nome,
                    contatos,
                    endereco,
                    pessoais,
                    Normalizacao.origem(origemTexto),
                    origemTexto,
                    status.situacao(),
                    statusOriginal(l),
                    status.descadastrar(),
                    desconto,
                    instituicaoId,
                    negativacao,
                    Normalizacao.data(l.get("DATA DE NEGATIVAÇÃO")).orElse(null),
                    l.get("Motivo do Cancelamento/Perda"),
                    Normalizacao.data(l.get("Assinatura do Cancelamento")).orElse(null),
                    l.get("(Cliente CNPJ) Nome Representante legal"),
                    representanteCpf,
                    Normalizacao.data(l.get("Data de Captação")).orElse(null),
                    Normalizacao.data(l.get("Data de assinatura")).orElse(null),
                    Normalizacao.data(l.get("Data de Ativação")).orElse(null),
                    l.get("Email para cadastro na concessionária"),
                    numero(l, "Valor Fatura Locação", avisos),
                    status.modelo(),
                    vendedorId,
                    tags,
                    l.get("Aditivo"),
                    uc);
        }

        private String statusOriginal(Linha l) {
            return l.get("STATUS DO CLIENTE");
        }

        /** Vendedor pela coluna Responsável ("Nome - email"); RM Responsável confere o nome. */
        private Long vendedor(Linha l, List<String> avisos) {
            Optional<Normalizacao.Responsavel> responsavel = Normalizacao.responsavel(l.get("Responsável"));
            if (responsavel.isEmpty()) {
                String texto = l.get("Responsável");
                if (texto != null && !Normalizacao.rotulo(texto).equals("EM CONTA")) {
                    avisos.add("Responsável sem e-mail reconhecível: sem vendedor");
                }
                relatorio.contar("clientes.sem_vendedor");
                return null;
            }
            Normalizacao.Responsavel r = responsavel.get();
            String rm = l.get("RM Responsável");
            if (rm != null && !Normalizacao.mesmoNome(r.nome(), rm)) {
                avisos.add("RM Responsável não confere com o nome do Responsável: vendedor mantido pelo e-mail");
            }
            return vendedores
                    .computeIfAbsent(r.email(), email -> garantirVendedor(r, avisos))
                    .orElse(null);
        }

        private Optional<Long> garantirVendedor(Normalizacao.Responsavel r, List<String> avisos) {
            Optional<Long> existente = usuarios.porEmail(r.email());
            if (existente.isPresent()) {
                relatorio.contar("vendedores.reaproveitados");
                return existente;
            }
            if (!opcoes.gravar()) {
                // Simulação: o usuário não existe e não é criado; a linha segue sem vendedor e o resumo conta.
                relatorio.contar("vendedores.criados");
                return Optional.empty();
            }
            try {
                UsuariosImportados.Resultado criado =
                        transacao.execute(s -> usuarios.garantir(opcoes.autor(), r.nome(), r.email()));
                relatorio.contar("vendedores.criados");
                return Optional.of(criado.id());
            } catch (RuntimeException e) {
                avisos.add("Vendedor não criado (nome ou e-mail inválido): sem vendedor");
                return Optional.empty();
            }
        }

        private Long instituicao(String nome, List<String> avisos) {
            if (nome == null) {
                return null;
            }
            Optional<Long> id =
                    instituicoes.computeIfAbsent(Normalizacao.chave(nome), k -> usinas.instituicaoPorNome(nome));
            if (id.isEmpty()) {
                avisos.add("Investidor não cadastrado como instituição (fica vazio): " + nome);
            }
            return id.orElse(null);
        }
    }

    // ================================================================== cobranças

    private final class Cobrancas {

        private final Opcoes opcoes;
        private final Relatorio relatorio;
        private final Set<String> clientesAceitos;
        private final Map<String, Optional<Long>> associadoPorCliente = new HashMap<>();
        private final Map<Long, List<UcResumo>> ucsPorAssociado = new HashMap<>();
        private final Map<String, Optional<Long>> usinaPorNome = new HashMap<>();

        Cobrancas(Opcoes opcoes, Relatorio relatorio, Set<String> clientesAceitos) {
            this.opcoes = opcoes;
            this.relatorio = relatorio;
            this.clientesAceitos = clientesAceitos;
        }

        void importar(Conteudo planilha) {
            Map<String, Integer> porClienteMes = new LinkedHashMap<>();
            for (Linha l : planilha.linhas()) {
                String chave = l.get("Id do cliente") + "|" + l.get("Mes de referência", "Mês de referência");
                porClienteMes.merge(chave, 1, Integer::sum);
            }
            Set<String> ids = new HashSet<>();
            for (Linha l : planilha.linhas()) {
                String gdashId = l.get("Id da cobrança");
                try {
                    if (gdashId == null) {
                        throw new Recusa("Id da cobrança vazio");
                    }
                    if (!ids.add(gdashId)) {
                        throw new Recusa("Id da cobrança repetido na planilha (fica a primeira linha)");
                    }
                    importarLinha(l, gdashId, porClienteMes);
                } catch (Recusa e) {
                    relatorio.registrar(COBRANCAS, l.numero(), gdashId, Resultado.RECUSADO, e.getMessage());
                    relatorio.contar("cobrancas.recusadas");
                } catch (RuntimeException e) {
                    relatorio.registrar(
                            COBRANCAS,
                            l.numero(),
                            gdashId,
                            Resultado.RECUSADO,
                            "Erro inesperado: " + e.getClass().getSimpleName());
                    relatorio.contar("cobrancas.erros");
                    log.warn(
                            "Linha {} de cobranças falhou: {}",
                            l.numero(),
                            e.getClass().getName());
                }
            }
        }

        private void importarLinha(Linha l, String gdashId, Map<String, Integer> porClienteMes) {
            String clienteId = l.get("Id do cliente");
            if (clienteId == null) {
                throw new Recusa("Id do cliente vazio");
            }
            String mesTexto = l.get("Mes de referência", "Mês de referência");
            YearMonth competencia =
                    Normalizacao.competencia(mesTexto).orElseThrow(() -> new Recusa("Mês de referência inválido"));
            if (porClienteMes.getOrDefault(clienteId + "|" + mesTexto, 0) > 1) {
                relatorio.registrar(
                        COBRANCAS,
                        l.numero(),
                        gdashId,
                        Resultado.INFO,
                        "Mais de uma cobrança do cliente no mesmo mês (aceita: histórica, a chave é o id)");
                relatorio.contar("cobrancas.mesmo_mes");
            }
            CobrancasHistoricasGdash.Situacao situacao = situacao(l.get("Status"));
            Optional<Long> associado = associadoPorCliente.computeIfAbsent(clienteId, associados::associadoPorGdash);
            if (associado.isEmpty()) {
                if (!opcoes.gravar() && clientesAceitos.contains(clienteId)) {
                    // Simulação: o cliente entraria nesta execução, mas não existe no banco (foi desfeito).
                    relatorio.contar("cobrancas.criada");
                    relatorio.contar("cobrancas.situacao." + situacao.name().toLowerCase());
                    relatorio.registrar(
                            COBRANCAS, l.numero(), gdashId, Resultado.CRIADO, "Cobrança histórica " + situacao);
                    return;
                }
                throw new Recusa("Cliente do GDASH não importado como associado (Id do cliente sem associado)");
            }
            long associadoId = associado.get();
            List<String> avisos = new ArrayList<>();
            Long ucId = uc(associadoId, l);
            if (ucId == null) {
                avisos.add(
                        "UC da cobrança não encontrada no associado (Instalações / novo número / Número do cliente)");
            }
            String usinaNome = l.get("Nome da usina");
            Long usinaId = usinaNome == null
                    ? null
                    : usinaPorNome
                            .computeIfAbsent(Normalizacao.chave(usinaNome), k -> {
                                List<Long> encontradas = usinas.usinasPorNome(usinaNome);
                                return encontradas.size() == 1 ? Optional.of(encontradas.get(0)) : Optional.empty();
                            })
                            .orElse(null);
            Historica historica = new Historica(
                    gdashId,
                    clienteId,
                    associadoId,
                    ucId,
                    competencia,
                    Normalizacao.data(l.get("Data de vencimento")).orElse(null),
                    Normalizacao.data(l.get("Data de pagamento")).orElse(null),
                    situacao,
                    l.get("Status"),
                    l.get("Código de barras"),
                    valor(l, "Valor total (R$)", "Valor total"),
                    valor(l, "Valor pago (R$)", "Valor pago"),
                    valor(l, "Multas/Juros (R$)", "Multas/Juros"),
                    valor(l, "Desconto (R$)", "Desconto"),
                    valor(l, "Valor da fatura da concessionária (R$)", "Valor da fatura da concessionária"),
                    valor(l, "Outros valores SPE (R$)", "Outros valores SPE"),
                    valor(l, "Consumo Compensado (kWh)"),
                    usinaNome,
                    usinaId,
                    l.get("Empresa"),
                    l.get("Id da transação"),
                    l.get("URL da cobrança no GDASH", "URL"),
                    Normalizacao.instante(l.get("Data de criação")).orElse(null),
                    Normalizacao.instante(l.get("Última atualização")).orElse(null));
            if (historica.valorTotal() == null) {
                throw new Recusa("Valor total vazio ou inválido");
            }
            CobrancasHistoricasGdash.Gravacao g = naTransacao(() -> cobrancas.gravar(opcoes.autor(), historica));
            Resultado resultado = switch (g.acao()) {
                case CRIADA -> Resultado.CRIADO;
                case ATUALIZADA -> Resultado.ATUALIZADO;
                case SEM_MUDANCA -> Resultado.SEM_MUDANCA;
            };
            relatorio.registrar(COBRANCAS, l.numero(), gdashId, resultado, "Cobrança histórica " + situacao);
            relatorio.contar("cobrancas." + g.acao().name().toLowerCase());
            relatorio.contar("cobrancas.situacao." + situacao.name().toLowerCase());
            // Mudanças de vencimento, valor, valor pago e situação: anterior → novo (também no evento da cobrança).
            g.mudancas().forEach(m -> {
                relatorio.registrar(COBRANCAS, l.numero(), gdashId, Resultado.MUDANCA, m.descricao());
                relatorio.contar("cobrancas.mudancas." + m.campo().name().toLowerCase());
            });
            if (g.conflitoBaixaManual()) {
                avisos.add("Baixa manual no sistema e a planilha diz que não está paga: a baixa manual prevalece");
            }
            avisos.forEach(a -> {
                relatorio.registrar(COBRANCAS, l.numero(), gdashId, Resultado.AVISO, a);
                relatorio.contar("cobrancas.avisos");
            });
        }

        private Long uc(long associadoId, Linha l) {
            List<UcResumo> ucs = ucsPorAssociado.computeIfAbsent(associadoId, associados::ucs);
            for (String coluna : List.of("Instalações", "Instalações (novo número)", "Número do cliente")) {
                String chave = Normalizacao.chaveUc(l.get(coluna));
                if (chave.isEmpty()) {
                    continue;
                }
                for (UcResumo uc : ucs) {
                    if (chave.equals(Normalizacao.chaveUc(uc.numero()))
                            || chave.equals(Normalizacao.chaveUc(uc.numeroInstalacao()))) {
                        return uc.id();
                    }
                }
            }
            return null;
        }

        private CobrancasHistoricasGdash.Situacao situacao(String texto) {
            String r = Normalizacao.rotulo(texto);
            if (r.startsWith("PAGO") || r.startsWith("PAGA")) {
                return CobrancasHistoricasGdash.Situacao.PAGA;
            }
            if (r.startsWith("VENCID")) {
                return CobrancasHistoricasGdash.Situacao.VENCIDA;
            }
            if (r.startsWith("AGUARDANDO")) {
                return CobrancasHistoricasGdash.Situacao.AGUARDANDO_PAGAMENTO;
            }
            throw new Recusa(texto == null ? "Status da cobrança vazio" : "Status da cobrança desconhecido: " + texto);
        }

        private BigDecimal valor(Linha l, String... colunas) {
            String texto = l.get(colunas);
            if (texto == null) {
                return null;
            }
            return Normalizacao.numero(texto).orElseThrow(() -> new Recusa("Valor inválido na coluna " + colunas[0]));
        }
    }

    // ================================================================== apoio

    /** Recusa da linha pela própria importação (antes de chamar o sistema). */
    static final class Recusa extends RuntimeException {
        Recusa(String mensagem) {
            super(mensagem);
        }
    }

    /** Roda na transação da linha; na simulação ela é sempre desfeita. */
    private <T> T naTransacao(Supplier<T> trabalho) {
        return transacao.execute(status -> {
            T resultado = trabalho.get();
            if (!gravando.get()) {
                status.setRollbackOnly();
            }
            return resultado;
        });
    }

    private final ThreadLocal<Boolean> gravando = ThreadLocal.withInitial(() -> false);

    Execucao executar(Opcoes opcoes) throws IOException {
        gravando.set(opcoes.gravar());
        try {
            return executarNoModo(opcoes);
        } finally {
            gravando.remove();
        }
    }

    private static BigDecimal numero(Linha l, String coluna, List<String> avisos) {
        String texto = l.get(coluna);
        if (texto == null) {
            return null;
        }
        Optional<BigDecimal> n = Normalizacao.numero(texto);
        if (n.isEmpty()) {
            avisos.add("Valor não numérico na coluna " + coluna + ": não importado");
        }
        return n.orElse(null);
    }

    private static String valor(String texto) {
        return texto == null ? "" : texto;
    }

    @SafeVarargs
    private static <T> T primeira(T... valores) {
        for (T v : valores) {
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private Long registrarInicio(long autor, Instant inicio) {
        return transacao.execute(s -> {
            jdbc.sql("insert into importacao_gdash (tipo, modo, autor_usuario_id, iniciada_em)"
                            + " values ('GDASH', 'GRAVACAO', :autor, :inicio)")
                    .param("autor", autor)
                    .param("inicio", Timestamp.from(inicio))
                    .update();
            return jdbc.sql("select last_insert_id()").query(Long.class).single();
        });
    }

    private void registrarFim(long id, Map<String, Long> contagens) {
        transacao.executeWithoutResult(
                s -> jdbc.sql("update importacao_gdash set concluida_em = :fim, contagens = :contagens where id = :id")
                        .param("fim", Timestamp.from(clock.instant()))
                        .param("contagens", json(contagens))
                        .param("id", id)
                        .update());
    }

    static String json(Map<String, Long> contagens) {
        StringBuilder s = new StringBuilder("{");
        contagens.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            if (s.length() > 1) {
                s.append(',');
            }
            s.append('"').append(e.getKey().replace("\"", "")).append("\":").append(e.getValue());
        });
        return s.append('}').toString();
    }
}
