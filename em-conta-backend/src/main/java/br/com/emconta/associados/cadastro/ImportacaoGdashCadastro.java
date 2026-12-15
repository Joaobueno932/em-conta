package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.ImportacaoAssociados;
import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.associados.ModeloComercial;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.associados.cadastro.CadastroAssociados.Atribuicoes;
import br.com.emconta.associados.cadastro.EquipeAssociado.Equipe;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Categoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Regra;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importação de clientes do GDASH pelo cadastro do sistema: {@link CadastroAssociados} cria e altera (validações,
 * histórico e pendências), {@link DadosComerciaisAssociado} grava desconto, investidor e negativação com histórico, e
 * aqui ficam só os campos que só a importação preenche (id do GDASH, datas, representante...). O vendedor importado é
 * um usuário convidado: entra direto no papel VENDEDOR (a tela aceita manter quem já está no papel).
 */
@Service
class ImportacaoGdashCadastro implements ImportacaoAssociados {

    private final JdbcClient jdbc;
    private final CadastroAssociados cadastro;
    private final AssociadoRepository associados;
    private final DadosComerciaisAssociado comerciais;
    private final ModeloComercialAssociado modelos;
    private final EquipeAssociado equipes;
    private final TagsAssociado tags;
    private final CamposPersonalizados campos;
    private final PendenciasCadastro pendencias;
    private final HistoricoCadastro historico;
    private final ContatoRepository contatos;
    private final Clock clock;

    ImportacaoGdashCadastro(
            JdbcClient jdbc,
            CadastroAssociados cadastro,
            AssociadoRepository associados,
            DadosComerciaisAssociado comerciais,
            ModeloComercialAssociado modelos,
            EquipeAssociado equipes,
            TagsAssociado tags,
            CamposPersonalizados campos,
            PendenciasCadastro pendencias,
            HistoricoCadastro historico,
            ContatoRepository contatos,
            Clock clock) {
        this.jdbc = jdbc;
        this.cadastro = cadastro;
        this.associados = associados;
        this.comerciais = comerciais;
        this.modelos = modelos;
        this.equipes = equipes;
        this.tags = tags;
        this.campos = campos;
        this.pendencias = pendencias;
        this.historico = historico;
        this.contatos = contatos;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Resultado importar(long autor, Cliente c) {
        List<String> avisos = new ArrayList<>();
        TipoPessoa tipo = TipoPessoa.valueOf(c.tipo());
        Complemento complemento = complemento(tipo, c, avisos);
        List<DadosContato> contatosValidos = contatosValidos(c.contatos(), avisos);
        List<Long> tagIds = tagIds(autor, c.tags());
        Optional<Long> existente = associadoPorGdash(c.gdashId());
        long id;
        Acao acao;
        if (existente.isEmpty()) {
            associados.idPorDocumento(c.documento()).ifPresent(outro -> {
                throw new Recusa("CPF/CNPJ já cadastrado no sistema em outro associado (não importado do GDASH)");
            });
            CadastroAssociados.Ficha ficha;
            try {
                ficha = cadastro.cadastrar(
                        autor,
                        new CadastroAssociados.NovoAssociado(
                                tipo,
                                c.documento(),
                                c.nome(),
                                null,
                                complemento,
                                new Atribuicoes(Equipe.VAZIA, tagIds, Map.of()),
                                contatosValidos));
            } catch (FalhaCadastro f) {
                throw new Recusa(rotuloCampo(f) + f.getMessage());
            }
            id = ficha.associado().getId();
            acao = Acao.CRIADO;
        } else {
            id = existente.get();
            acao = atualizarCadastro(autor, id, c, complemento, tagIds, contatosValidos)
                    ? Acao.ATUALIZADO
                    : Acao.SEM_MUDANCA;
        }
        if (gravarVendedor(id, c.vendedorId())) {
            acao = acao == Acao.SEM_MUDANCA ? Acao.ATUALIZADO : acao;
        }
        if (gravarCamposGdash(autor, id, c, acao == Acao.CRIADO)) {
            acao = acao == Acao.SEM_MUDANCA ? Acao.ATUALIZADO : acao;
        }
        DadosComerciaisAssociado.Dados atual = comerciais.obter(id);
        BigDecimal desconto = DadosComerciaisAssociado.validarDesconto(c.descontoPercentual());
        Set<MarcaNegativacao> marcas =
                c.negativacao() == null || c.negativacao().isEmpty()
                        ? EnumSet.noneOf(MarcaNegativacao.class)
                        : EnumSet.copyOf(c.negativacao());
        boolean descadastrar = c.descadastrar() && c.situacao() != SituacaoAssociado.INATIVO;
        if (!Objects.equals(comparavel(atual.descontoPercentual()), comparavel(desconto))
                || !Objects.equals(atual.instituicaoId(), c.instituicaoId())
                || !Set.copyOf(atual.negativacao()).equals(marcas)
                || !Objects.equals(atual.negativadoEm(), c.negativadoEm())
                || atual.descadastrar() != descadastrar) {
            comerciais.gravar(
                    autor, id, null, atual, desconto, c.instituicaoId(), marcas, c.negativadoEm(), descadastrar);
            acao = acao == Acao.SEM_MUDANCA ? Acao.ATUALIZADO : acao;
        }
        if (c.situacao() != null && atual.situacao() != c.situacao()) {
            comerciais.aplicarSituacao(autor, id, null, comerciais.obter(id), c.situacao(), "Importação do GDASH");
            acao = acao == Acao.SEM_MUDANCA ? Acao.ATUALIZADO : acao;
        }
        if (c.modeloComercial() != null) {
            try {
                if (modelos.definirSemVersao(autor, id, c.modeloComercial())) {
                    acao = acao == Acao.SEM_MUDANCA ? Acao.ATUALIZADO : acao;
                }
            } catch (FalhaCadastro f) {
                // Falha dentro do cadastro deixa a transação só para desfazer: recusa a linha inteira.
                throw new Recusa("Modelo comercial não definido: " + f.getMessage());
            }
        }
        Long ucId = c.uc() == null ? null : gravarUc(autor, id, c.uc(), avisos);
        // Pendências: endereço incompleto (DP-12) e sem vendedor; as do cadastro são conferidas pelo próprio cadastro.
        if (c.endereco() == null || !c.endereco().completo()) {
            pendencias.abrirAutomatica(
                    id,
                    Categoria.CADASTRO,
                    Regra.DADOS_PAGADOR,
                    null,
                    "Endereço incompleto na importação do GDASH (CEP, logradouro, número, bairro, cidade e UF) (DP-12)");
        }
        if (c.vendedorId() == null) {
            pendencias.abrirAutomatica(
                    id,
                    Categoria.CADASTRO,
                    Regra.SEM_VENDEDOR,
                    null,
                    "Sem vendedor no GDASH (responsável vazio ou Em Conta)");
        } else {
            pendencias.fecharAutomatica(id, Regra.SEM_VENDEDOR, "Vendedor informado pela importação do GDASH.");
        }
        pendencias.verificar(id);
        return new Resultado(acao, id, ucId, avisos);
    }

    // ------------------------------------------------------------------ cadastro

    private boolean atualizarCadastro(
            long autor,
            long id,
            Cliente c,
            Complemento complemento,
            List<Long> tagIdsImportadas,
            List<DadosContato> contatosImportados) {
        Associado associado = associados.findById(id).orElseThrow(CadastroAssociados::associadoNaoEncontrado);
        long versao = associado.getVersao();
        Equipe equipe = equipes.doAssociado(id);
        Set<Long> tagIds = new LinkedHashSet<>(
                tags.doAssociado(id).stream().map(TagsAssociado.Tag::id).toList());
        tagIds.addAll(tagIdsImportadas);
        // Mudou de fato se o cadastro registrou histórico (a versão pode subir sem diferença real).
        long ultimoHistorico = ultimoHistorico(id);
        try {
            cadastro.alterar(
                    autor,
                    id,
                    versao,
                    c.nome(),
                    associado.getNomeFantasia(),
                    preservarComunicacao(complemento, associado),
                    new Atribuicoes(equipe, List.copyOf(tagIds), campos.valoresAtivos(id)));
        } catch (FalhaCadastro f) {
            throw new Recusa(rotuloCampo(f) + f.getMessage());
        }
        boolean mudou = ultimoHistorico(id) != ultimoHistorico;
        // Contatos: só acrescenta os que faltam (pelo e-mail ou telefone); nada é removido.
        Set<String> conhecidos = new LinkedHashSet<>();
        contatos.ativos(id).forEach(contato -> {
            if (contato.getEmail() != null) {
                conhecidos.add(contato.getEmail().toLowerCase());
            }
            if (contato.getTelefone() != null) {
                conhecidos.add(contato.getTelefone());
            }
        });
        for (DadosContato dados : contatosImportados) {
            br.com.emconta.associados.cadastro.Contato novo =
                    br.com.emconta.associados.cadastro.Contato.novo(id, "", dados, clock.instant());
            boolean conhecido = (novo.getEmail() != null
                            && conhecidos.contains(novo.getEmail().toLowerCase()))
                    || (novo.getTelefone() != null && conhecidos.contains(novo.getTelefone()));
            if (!conhecido && contatos.ativos(id).size() < CadastroAssociados.MAXIMO_CONTATOS) {
                cadastro.adicionarContato(autor, id, dados);
                mudou = true;
            }
        }
        return mudou;
    }

    private long ultimoHistorico(long associadoId) {
        return jdbc.sql("select coalesce(max(id), 0) from historico_cadastro where associado_id = :id")
                .param("id", associadoId)
                .query(Long.class)
                .single();
    }

    /** A importação não traz as preferências de comunicação: mantém as do cadastro. */
    private static Complemento preservarComunicacao(Complemento c, Associado associado) {
        return new Complemento(
                c.numeroCliente(),
                c.origem(),
                c.concessionaria(),
                c.endereco(),
                c.dadosPessoais(),
                associado.getComunicacao());
    }

    private Complemento complemento(TipoPessoa tipo, Cliente c, List<String> avisos) {
        Complemento.Endereco endereco = c.endereco() == null
                ? null
                : new Complemento.Endereco(
                        c.endereco().cep(),
                        c.endereco().logradouro(),
                        c.endereco().numero(),
                        c.endereco().complemento(),
                        c.endereco().bairro(),
                        c.endereco().cidade(),
                        c.endereco().uf());
        Complemento.DadosPessoais pessoais = null;
        if (tipo == TipoPessoa.PF && c.dadosPessoais() != null) {
            var p = c.dadosPessoais();
            LocalDate nascimento = p.nascimento();
            LocalDate hoje = LocalDate.ofInstant(clock.instant(), java.time.ZoneOffset.UTC);
            if (nascimento != null && (nascimento.isAfter(hoje) || nascimento.isBefore(LocalDate.of(1900, 1, 1)))) {
                avisos.add("Data de nascimento fora do intervalo aceito: não importada");
                nascimento = null;
            }
            String naturalidade = p.naturalidade();
            if (naturalidade != null && naturalidade.length() > 100) {
                naturalidade = naturalidade.substring(0, 100);
            }
            pessoais = new Complemento.DadosPessoais(
                    nascimento,
                    p.genero() == null ? null : Genero.valueOf(p.genero()),
                    p.estadoCivil() == null ? null : EstadoCivil.valueOf(p.estadoCivil()),
                    p.nacionalidade() == null ? null : Nacionalidade.valueOf(p.nacionalidade()),
                    naturalidade);
        }
        OrigemContato origem = c.origem() == null ? null : OrigemContato.valueOf(c.origem());
        String numeroCliente = c.uc() == null ? null : c.uc().numero();
        return new Complemento(
                numeroCliente,
                origem,
                Concessionaria.ENERGISA_MS,
                endereco,
                pessoais,
                new Complemento.Comunicacao(false, false, false));
    }

    /** Contato com e-mail ou telefone inválido sai da lista, com aviso (sem o valor). */
    private List<DadosContato> contatosValidos(List<ImportacaoAssociados.Contato> informados, List<String> avisos) {
        List<DadosContato> validos = new ArrayList<>();
        if (informados == null) {
            return validos;
        }
        Instant agora = clock.instant();
        for (int i = 0; i < informados.size() && validos.size() < CadastroAssociados.MAXIMO_CONTATOS; i++) {
            ImportacaoAssociados.Contato informado = informados.get(i);
            DadosContato dados = new DadosContato(informado.nome(), informado.email(), informado.telefone());
            try {
                br.com.emconta.associados.cadastro.Contato.novo(0, "", dados, agora);
                validos.add(dados);
            } catch (FalhaCadastro f) {
                // Tenta sem o campo inválido (ex.: telefone ruim, e-mail bom).
                DadosContato reduzido = "telefone".equals(campoFinal(f))
                        ? new DadosContato(informado.nome(), informado.email(), null)
                        : "email".equals(campoFinal(f))
                                ? new DadosContato(informado.nome(), null, informado.telefone())
                                : null;
                try {
                    if (reduzido != null) {
                        br.com.emconta.associados.cadastro.Contato.novo(0, "", reduzido, agora);
                        validos.add(reduzido);
                        avisos.add("Contato " + (i + 1) + ": " + campoFinal(f) + " inválido descartado");
                        continue;
                    }
                } catch (FalhaCadastro outra) {
                    // cai no aviso abaixo
                }
                avisos.add("Contato " + (i + 1) + " inválido descartado (" + campoFinal(f) + ")");
            }
        }
        return validos;
    }

    private static String campoFinal(FalhaCadastro f) {
        if (f.campo() == null) {
            return "dado";
        }
        int ponto = f.campo().lastIndexOf('.');
        return ponto < 0 ? f.campo() : f.campo().substring(ponto + 1);
    }

    private static String rotuloCampo(FalhaCadastro f) {
        return f.campo() == null ? "" : f.campo() + ": ";
    }

    private List<Long> tagIds(long autor, List<String> nomes) {
        List<Long> ids = new ArrayList<>();
        if (nomes == null) {
            return ids;
        }
        for (String nome : nomes) {
            String limpo = nome == null ? "" : nome.strip();
            if (limpo.length() < 2 || limpo.length() > TagsAssociado.TAMANHO_MAXIMO_NOME) {
                continue;
            }
            Optional<Long> existente = jdbc.sql("select id from tag_associado where nome = :n")
                    .param("n", limpo)
                    .query(Long.class)
                    .optional();
            ids.add(existente.orElseGet(() -> tags.criar(autor, limpo).id()));
        }
        return ids.stream().distinct().limit(20).toList();
    }

    /** Põe o vendedor importado no papel VENDEDOR, mantendo responsáveis e compartilhados. @return true se mudou */
    private boolean gravarVendedor(long id, Long vendedorId) {
        Equipe atual = equipes.doAssociado(id);
        if (Objects.equals(atual.vendedorId(), vendedorId)) {
            return false;
        }
        equipes.gravar(id, new Equipe(vendedorId, atual.responsaveisIds(), atual.compartilhadoComIds()));
        return true;
    }

    /** Campos que só a importação preenche; o histórico registra a importação. @return true se mudou */
    private boolean gravarCamposGdash(long autor, long id, Cliente c, boolean criado) {
        Map<String, Object> antes = jdbc.sql("select gdash_id, situacao_gdash, motivo_saida, saida_assinada_em,"
                        + " representante_nome, representante_cpf, captado_em, assinado_em, ativado_em, origem_detalhe,"
                        + " email_concessionaria, valor_fatura_locacao from associado where id = :id")
                .param("id", id)
                .query()
                .singleRow();
        Map<String, Object> novos = new java.util.LinkedHashMap<>();
        novos.put("gdash_id", c.gdashId());
        novos.put("situacao_gdash", limitar(c.situacaoGdash(), 40));
        novos.put("motivo_saida", limitar(c.motivoSaida(), 500));
        novos.put("saida_assinada_em", c.saidaAssinadaEm());
        novos.put("representante_nome", limitar(c.representanteNome(), 200));
        novos.put("representante_cpf", c.representanteCpf());
        novos.put("captado_em", c.captadoEm());
        novos.put("assinado_em", c.assinadoEm());
        novos.put("ativado_em", c.ativadoEm());
        novos.put("origem_detalhe", limitar(c.origemDetalhe(), 120));
        novos.put("email_concessionaria", limitar(c.emailConcessionaria(), 254));
        novos.put("valor_fatura_locacao", c.valorFaturaLocacao());
        HistoricoCadastro.Diferencas diferencas = new HistoricoCadastro.Diferencas();
        if (criado) {
            diferencas.comparar("origem", null, "GDASH").comparar("situacaoGdash", null, c.situacaoGdash());
        }
        boolean mudou = false;
        for (var e : novos.entrySet()) {
            if (!igual(antes.get(e.getKey()), e.getValue())) {
                mudou = true;
                if (!criado && !e.getKey().equals("representante_cpf")) {
                    diferencas.comparar(e.getKey(), texto(antes.get(e.getKey())), texto(e.getValue()));
                } else if (!criado) {
                    diferencas.compararSemValores(e.getKey(), "antes", "depois");
                }
            }
        }
        if (c.aditivo() != null && !c.aditivo().isBlank() && criado) {
            diferencas.comparar("aditivo", null, limitar(c.aditivo().strip(), 200));
        }
        if (!mudou && !criado) {
            return false;
        }
        Instant agora = clock.instant();
        jdbc.sql(
                        "update associado set gdash_id = :gdash_id, importado_gdash_em = :agora, situacao_gdash = :situacao_gdash,"
                                + " motivo_saida = :motivo_saida, saida_assinada_em = :saida_assinada_em,"
                                + " representante_nome = :representante_nome, representante_cpf = :representante_cpf,"
                                + " captado_em = :captado_em, assinado_em = :assinado_em, ativado_em = :ativado_em,"
                                + " origem_detalhe = :origem_detalhe, email_concessionaria = :email_concessionaria,"
                                + " valor_fatura_locacao = :valor_fatura_locacao, atualizado_em = :agora, atualizado_por = :autor,"
                                + " versao = versao + 1 where id = :id")
                .params(novos)
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", id)
                .update();
        historico.registrar(id, null, null, "GDASH " + c.gdashId(), AcaoHistorico.IMPORTADO_GDASH, autor, diferencas);
        return true;
    }

    private Long gravarUc(long autor, long associadoId, Uc uc, List<String> avisos) {
        String numero = UnidadeConsumidora.normalizarNumero(uc.numero());
        Optional<Map<String, Object>> existente = jdbc
                .sql("select id, associado_id, numero_instalacao, consumo_medio_kwh, tipo_ligacao,"
                        + " classificacao_tarifaria from unidade_consumidora"
                        + " where concessionaria = 'ENERGISA_MS' and numero = :n")
                .param("n", numero)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        long ucId;
        if (existente.isPresent()) {
            long dono = ((Number) existente.get().get("associado_id")).longValue();
            if (dono != associadoId) {
                avisos.add("UC já cadastrada em outro associado: não vinculada");
                return null;
            }
            ucId = ((Number) existente.get().get("id")).longValue();
        } else {
            try {
                ucId = cadastro.cadastrarUc(autor, associadoId, Concessionaria.ENERGISA_MS, numero, null, null, null)
                        .getId();
            } catch (FalhaCadastro f) {
                throw new Recusa("UC não cadastrada: " + f.getMessage());
            }
        }
        String instalacao = uc.numeroInstalacao() == null
                ? null
                : limitar(uc.numeroInstalacao().strip(), 30);
        String ligacao = limitar(uc.tipoLigacao(), 20);
        Map<String, Object> atual = existente.orElse(Map.of());
        if (!igual(atual.get("numero_instalacao"), instalacao)
                || !igual(atual.get("consumo_medio_kwh"), uc.consumoMedioKwh())
                || !igual(atual.get("tipo_ligacao"), ligacao)) {
            jdbc.sql("update unidade_consumidora set numero_instalacao = :i, consumo_medio_kwh = :c, tipo_ligacao = :l,"
                            + " atualizado_em = :agora, atualizado_por = :autor, versao = versao + 1 where id = :id")
                    .param("i", instalacao)
                    .param("c", uc.consumoMedioKwh())
                    .param("l", ligacao)
                    .param("agora", Timestamp.from(clock.instant()))
                    .param("autor", autor)
                    .param("id", ucId)
                    .update();
        }
        if (uc.classificacao() != null) {
            Object atualClassificacao = atual.get("classificacao_tarifaria");
            if (atualClassificacao == null) {
                // Só preenche a vazia; a já informada nunca é substituída pela planilha.
                int preenchidas = jdbc.sql("update unidade_consumidora set classificacao_tarifaria = :c,"
                                + " atualizado_em = :agora, atualizado_por = :autor, versao = versao + 1"
                                + " where id = :id and classificacao_tarifaria is null")
                        .param("c", uc.classificacao().name())
                        .param("agora", Timestamp.from(clock.instant()))
                        .param("autor", autor)
                        .param("id", ucId)
                        .update();
                if (preenchidas > 0) {
                    historico.registrar(
                            associadoId,
                            ucId,
                            null,
                            "UC " + numero,
                            AcaoHistorico.UC_ALTERADA,
                            autor,
                            new HistoricoCadastro.Diferencas()
                                    .comparar(
                                            "classificacaoTarifaria",
                                            null,
                                            uc.classificacao().rotulo()));
                }
            } else if (!uc.classificacao().name().equals(atualClassificacao.toString())) {
                avisos.add("Classificação tarifária da planilha diferente da UC: mantida a da UC");
            }
        }
        return ucId;
    }

    // ------------------------------------------------------------------ consultas

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> associadoPorGdash(String gdashId) {
        return jdbc.sql("select id from associado where gdash_id = :g")
                .param("g", gdashId)
                .query(Long.class)
                .optional();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UcResumo> ucs(long associadoId) {
        return jdbc.sql("select id, numero, numero_instalacao from unidade_consumidora where associado_id = :a")
                .param("a", associadoId)
                .query((rs, n) -> new UcResumo(rs.getLong(1), rs.getString(2), rs.getString(3)))
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> associadoPorDocumento(String documento) {
        return associados.idPorDocumento(Documentos.normalizar(documento));
    }

    @Override
    @Transactional
    public boolean definirModeloComercial(long autor, long associadoId, ModeloComercial modelo) {
        try {
            return modelos.definirSemVersao(autor, associadoId, modelo);
        } catch (FalhaCadastro f) {
            throw new Recusa(f.getMessage());
        }
    }

    // ------------------------------------------------------------------ apoio

    private static String limitar(String texto, int maximo) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.strip();
        if (limpo.isEmpty()) {
            return null;
        }
        return limpo.length() <= maximo ? limpo : limpo.substring(0, maximo);
    }

    private static BigDecimal comparavel(BigDecimal valor) {
        return valor == null ? null : valor.stripTrailingZeros();
    }

    private static String texto(Object valor) {
        if (valor == null) {
            return null;
        }
        if (valor instanceof BigDecimal b) {
            return b.stripTrailingZeros().toPlainString();
        }
        if (valor instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        return valor.toString();
    }

    private static boolean igual(Object gravado, Object novo) {
        if (gravado == null || novo == null) {
            return gravado == null && novo == null;
        }
        if (gravado instanceof BigDecimal a && novo instanceof BigDecimal b) {
            return a.compareTo(b) == 0;
        }
        if (gravado instanceof java.sql.Date d && novo instanceof LocalDate l) {
            return d.toLocalDate().equals(l);
        }
        return gravado.toString().equals(novo.toString());
    }
}
