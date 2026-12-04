package br.com.emconta.usinas.cadastro;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.usinas.cadastro.ComplementoUsinas.Estimativa;
import br.com.emconta.usinas.cadastro.HistoricoUsinas.Acao;
import br.com.emconta.usinas.cadastro.HistoricoUsinas.Diferencas;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de fazendas e usinas. Edições conferem a versão lida pelo cliente. Nome repetido (sem
 * acentos e caixa) gera 409 {@code NOME_POSSIVEL_DUPLICIDADE} com os cadastros parecidos; o usuário
 * pode confirmar e salvar mesmo assim (RN-CLI-04, decisão do responsável). O responsável interno da usina
 * precisa ser usuário ativo; quem já era responsável continua aceito depois de desativado.
 */
@Service
public class CadastroUsinas {

    private final FazendaRepository fazendas;
    private final UsinaRepository usinas;
    private final VinculoUcRepository vinculos;
    private final ComplementoUsinas complementos;
    private final CadastroInstituicoes instituicoes;
    private final HistoricoUsinas historico;
    private final Autoria autoria;
    private final Clock clock;

    CadastroUsinas(
            FazendaRepository fazendas,
            UsinaRepository usinas,
            VinculoUcRepository vinculos,
            ComplementoUsinas complementos,
            CadastroInstituicoes instituicoes,
            HistoricoUsinas historico,
            Autoria autoria,
            Clock clock) {
        this.fazendas = fazendas;
        this.usinas = usinas;
        this.vinculos = vinculos;
        this.complementos = complementos;
        this.instituicoes = instituicoes;
        this.historico = historico;
        this.autoria = autoria;
        this.clock = clock;
    }

    /** Cadastro de nome parecido, com a localização para o usuário reconhecer (OV-U08). */
    public record Semelhante(long id, String codigo, String nome, String cidade, String uf) {}

    // ------------------------------------------------------------------ fazendas

    @Transactional
    public Fazenda cadastrarFazenda(long autor, DadosFazenda dados, boolean confirmarNomeRepetido) {
        Instant agora = clock.instant();
        Fazenda fazenda = Fazenda.nova(dados, autor, agora);
        if (fazenda.getInstituicaoId() != null) {
            instituicoes.conferirAtribuivel(fazenda.getInstituicaoId(), "instituicaoId");
        }
        if (!confirmarNomeRepetido) {
            avisarDuplicidade(fazendas.comMesmoNome(fazenda.getChaveNome(), null).stream()
                    .map(CadastroUsinas::semelhante)
                    .toList());
        }
        fazendas.saveAndFlush(fazenda);
        historico.registrar(
                fazenda.getId(),
                null,
                null,
                Acao.FAZENDA_CADASTRADA,
                fazenda.codigo() + " · " + fazenda.getNome(),
                null,
                autor,
                diferencas(null, fazenda));
        return fazenda;
    }

    @Transactional(readOnly = true)
    public Fazenda fazenda(long id) {
        return fazendas.findById(id).orElseThrow(CadastroUsinas::fazendaNaoEncontrada);
    }

    /**
     * Definir a instituição de uma fazenda que não tinha é livre. Trocar (ou retirar) só quando nenhuma usina
     * da fazenda tem UC vinculada, vigente ou encerrada (409 {@code TROCA_DE_INSTITUICAO_BLOQUEADA}); faturas,
     * cobranças e contratos chegam à usina por esses vínculos. A troca entra no histórico da fazenda e no de
     * cada usina dela.
     */
    @Transactional
    public Fazenda alterarFazenda(long autor, long id, long versao, DadosFazenda dados, boolean confirmarNomeRepetido) {
        Fazenda fazenda = fazendas.findById(id).orElseThrow(CadastroUsinas::fazendaNaoEncontrada);
        conferirVersao(fazenda.getVersao(), versao);
        Fazenda antes = Fazenda.nova(
                new DadosFazenda(
                        fazenda.getNome(),
                        fazenda.getCidade(),
                        fazenda.getUf(),
                        fazenda.getObservacoes(),
                        fazenda.getInstituicaoId()),
                autor,
                Instant.EPOCH);
        String chaveAntes = fazenda.getChaveNome();
        fazenda.alterar(dados, autor, clock.instant());
        Long instituicaoAntes = antes.getInstituicaoId();
        Long instituicaoDepois = fazenda.getInstituicaoId();
        boolean mudouInstituicao = !Objects.equals(instituicaoAntes, instituicaoDepois);
        List<Usina> daFazenda = List.of();
        if (mudouInstituicao) {
            if (instituicaoDepois != null) {
                instituicoes.conferirAtribuivel(instituicaoDepois, "instituicaoId");
            }
            daFazenda = usinas.daFazendaComTrava(id);
            if (instituicaoAntes != null) {
                conferirTrocaPermitida(daFazenda.stream().map(Usina::getId).toList(), "a usinas desta fazenda");
            }
        }
        if (!confirmarNomeRepetido && !fazenda.getChaveNome().equals(chaveAntes)) {
            avisarDuplicidade(fazendas.comMesmoNome(fazenda.getChaveNome(), id).stream()
                    .map(CadastroUsinas::semelhante)
                    .toList());
        }
        Diferencas diferencas = diferencas(antes, fazenda);
        fazendas.flush();
        if (!diferencas.vazia()) {
            historico.registrar(
                    id,
                    null,
                    null,
                    Acao.FAZENDA_ALTERADA,
                    fazenda.codigo() + " · " + fazenda.getNome(),
                    null,
                    autor,
                    diferencas);
        }
        if (mudouInstituicao) {
            Map<Long, String> nomes = instituicoes.nomes(naoNulos(instituicaoAntes, instituicaoDepois));
            for (Usina usina : daFazenda) {
                historico.registrar(
                        id,
                        usina.getId(),
                        null,
                        Acao.USINA_ALTERADA,
                        usina.codigo() + " · " + usina.getNome(),
                        "Instituição herdada da fazenda " + fazenda.codigo() + ".",
                        autor,
                        new Diferencas()
                                .compararPorChave(
                                        "instituicao",
                                        instituicaoAntes,
                                        instituicaoDepois,
                                        nomes.get(instituicaoAntes),
                                        nomes.get(instituicaoDepois)));
            }
        }
        return fazenda;
    }

    private Diferencas diferencas(Fazenda antes, Fazenda depois) {
        Long instituicaoAntes = antes == null ? null : antes.getInstituicaoId();
        Map<Long, String> nomes = instituicoes.nomes(naoNulos(instituicaoAntes, depois.getInstituicaoId()));
        return new Diferencas()
                .comparar("nome", antes == null ? null : antes.getNome(), depois.getNome())
                .comparar("cidade", antes == null ? null : antes.getCidade(), depois.getCidade())
                .comparar("uf", antes == null ? null : antes.getUf(), depois.getUf())
                .comparar("observacoes", antes == null ? null : antes.getObservacoes(), depois.getObservacoes())
                .compararPorChave(
                        "instituicao",
                        instituicaoAntes,
                        depois.getInstituicaoId(),
                        nomes.get(instituicaoAntes),
                        nomes.get(depois.getInstituicaoId()));
    }

    /** Troca de instituição só sem nenhum vínculo (vigente ou encerrado) nas usinas afetadas. */
    private void conferirTrocaPermitida(List<Long> usinaIds, String onde) {
        if (!usinaIds.isEmpty() && vinculos.contarComTrava(usinaIds) > 0) {
            throw FalhaUsinas.conflito(
                    "TROCA_DE_INSTITUICAO_BLOQUEADA",
                    "instituicaoId",
                    "A instituição não pode ser trocada: há UCs vinculadas (vínculos vigentes ou encerrados) "
                            + onde
                            + ". Faturas, cobranças e contratos seguem esses vínculos. Nada foi alterado.",
                    null);
        }
    }

    private static Set<Long> naoNulos(Long... ids) {
        Set<Long> conjunto = new HashSet<>();
        for (Long id : ids) {
            if (id != null) {
                conjunto.add(id);
            }
        }
        return conjunto;
    }

    // ------------------------------------------------------------------ usinas

    @Transactional
    public Usina cadastrarUsina(
            long autor, DadosUsina dados, ComplementoUsina complemento, boolean confirmarNomeRepetido) {
        conferirFazenda(dados.fazendaId());
        Instant agora = clock.instant();
        Usina usina = Usina.nova(dados, complemento, autor, agora);
        if (usina.getInstituicaoId() != null) {
            instituicoes.conferirAtribuivel(usina.getInstituicaoId(), "instituicaoId");
        }
        conferirResponsavel(usina.getResponsavelId(), null);
        Map<String, String> tags = ComplementoUsinas.validarTags(complemento.tags());
        SortedMap<Integer, BigDecimal> estimativa = ComplementoUsinas.validarEstimativa(complemento.estimativaMensal());
        if (!confirmarNomeRepetido) {
            avisarDuplicidade(semelhantes(usina.getChaveNome(), null));
        }
        usinas.saveAndFlush(usina);
        complementos.gravarTags(usina.getId(), tags);
        complementos.gravarEstimativa(usina.getId(), estimativa, autor, agora);
        historico.registrar(
                usina.getFazendaId(),
                usina.getId(),
                null,
                Acao.USINA_CADASTRADA,
                usina.codigo() + " · " + usina.getNome(),
                null,
                autor,
                diferencas(
                        new Estado(null, null, Map.of(), new TreeMap<>()),
                        new Estado(usina, instituicaoEfetiva(usina), tags, estimativa)));
        return usina;
    }

    @Transactional(readOnly = true)
    public Usina usina(long id) {
        return usinas.findById(id).orElseThrow(CadastroUsinas::usinaNaoEncontrada);
    }

    /**
     * Mover a usina para fazenda de outra instituição, trocar a instituição direta ou retirá-la segue a regra da
     * fazenda: só sem UC vinculada (vigente ou encerrada) à usina. Definir a primeira instituição é livre. A linha
     * da usina fica travada, como na criação de vínculo, para as duas operações não se cruzarem.
     */
    @Transactional
    public Usina alterarUsina(
            long autor,
            long id,
            long versao,
            DadosUsina dados,
            ComplementoUsina complemento,
            boolean confirmarNomeRepetido) {
        Usina usina = usinas.comTrava(id).orElseThrow(CadastroUsinas::usinaNaoEncontrada);
        conferirVersao(usina.getVersao(), versao);
        conferirFazenda(dados.fazendaId());
        Estado antes = new Estado(
                usina.copia(),
                instituicaoEfetiva(usina),
                ComplementoUsinas.validarTags(complementos.tags(id)),
                complementos.estimativa(id).map(Estimativa::meses).orElse(new TreeMap<>()));
        Instant agora = clock.instant();
        usina.alterar(dados, complemento, autor, agora);
        // Referências conferidas antes de qualquer consulta que descarregue a usina alterada.
        conferirResponsavel(usina.getResponsavelId(), antes.usina().getResponsavelId());
        if (usina.getInstituicaoId() != null
                && !usina.getInstituicaoId().equals(antes.usina().getInstituicaoId())) {
            instituicoes.conferirAtribuivel(usina.getInstituicaoId(), "instituicaoId");
        }
        Long instituicao = instituicaoEfetiva(usina);
        if (antes.instituicao() != null && !antes.instituicao().equals(instituicao)) {
            conferirTrocaPermitida(List.of(id), "a esta usina");
        }
        Map<String, String> tags = ComplementoUsinas.validarTags(complemento.tags());
        SortedMap<Integer, BigDecimal> estimativa = ComplementoUsinas.validarEstimativa(complemento.estimativaMensal());
        if (!confirmarNomeRepetido && !usina.getChaveNome().equals(antes.usina().getChaveNome())) {
            avisarDuplicidade(semelhantes(usina.getChaveNome(), id));
        }
        Diferencas diferencas = diferencas(antes, new Estado(usina, instituicao, tags, estimativa));
        usinas.flush();
        complementos.gravarTags(id, tags);
        complementos.gravarEstimativa(id, estimativa, autor, agora);
        if (!diferencas.vazia()) {
            historico.registrar(
                    usina.getFazendaId(),
                    id,
                    null,
                    Acao.USINA_ALTERADA,
                    usina.codigo() + " · " + usina.getNome(),
                    null,
                    autor,
                    diferencas);
        }
        return usina;
    }

    private List<Semelhante> semelhantes(String chave, Long ignorar) {
        return usinas.comMesmoNome(chave, ignorar).stream()
                .map(u -> new Semelhante(u.getId(), u.codigo(), u.getNome(), u.getCidade(), u.getUf()))
                .toList();
    }

    private static Semelhante semelhante(Fazenda f) {
        return new Semelhante(f.getId(), f.codigo(), f.getNome(), f.getCidade(), f.getUf());
    }

    private void conferirFazenda(Long fazendaId) {
        if (fazendaId != null && !fazendas.existsById(fazendaId)) {
            throw FalhaUsinas.campoInvalido("fazendaId", "Fazenda não encontrada.");
        }
    }

    /** Novo responsável precisa estar ativo; o atual continua aceito mesmo desativado. */
    private void conferirResponsavel(Long responsavelId, Long atual) {
        if (responsavelId != null
                && !responsavelId.equals(atual)
                && !autoria.ativos(List.of(responsavelId)).contains(responsavelId)) {
            throw FalhaUsinas.campoInvalido("responsavelId", "Selecione um usuário ativo da equipe.");
        }
    }

    /**
     * Instituição efetiva para as regras de gravação: a da fazenda ou, sem fazenda, a própria. As leituras usam
     * a visão {@code usina_instituicao_efetiva}, com a mesma regra.
     */
    private Long instituicaoEfetiva(Usina usina) {
        if (usina.getFazendaId() == null) {
            return usina.getInstituicaoId();
        }
        return fazendas.findById(usina.getFazendaId())
                .map(Fazenda::getInstituicaoId)
                .orElse(null);
    }

    /**
     * A usina com a instituição efetiva, as tags e a estimativa, para comparar antes e depois. Na criação,
     * {@code usina} é nula.
     */
    private record Estado(
            Usina usina, Long instituicao, Map<String, String> tags, SortedMap<Integer, BigDecimal> estimativa) {}

    private Diferencas diferencas(Estado estadoAntes, Estado estadoDepois) {
        Usina antes = estadoAntes.usina();
        Usina depois = estadoDepois.usina();
        Long responsavelAntes = antes == null ? null : antes.getResponsavelId();
        Map<Long, String> nomes = autoria.nomes(naoNulos(responsavelAntes, depois.getResponsavelId()));
        Map<Long, String> instituicoesPorId =
                instituicoes.nomes(naoNulos(estadoAntes.instituicao(), estadoDepois.instituicao()));
        return new Diferencas()
                .compararPorChave(
                        "instituicao",
                        estadoAntes.instituicao(),
                        estadoDepois.instituicao(),
                        instituicoesPorId.get(estadoAntes.instituicao()),
                        instituicoesPorId.get(estadoDepois.instituicao()))
                .comparar("nome", antes == null ? null : antes.getNome(), depois.getNome())
                .comparar(
                        "fazenda",
                        antes == null || antes.getFazendaId() == null ? null : Fazenda.codigo(antes.getFazendaId()),
                        depois.getFazendaId() == null ? null : Fazenda.codigo(depois.getFazendaId()))
                .compararSemValores("cep", antes == null ? null : antes.getCep(), depois.getCep())
                .compararSemValores("endereco", antes == null ? null : antes.getEndereco(), depois.getEndereco())
                .comparar("cidade", antes == null ? null : antes.getCidade(), depois.getCidade())
                .comparar("uf", antes == null ? null : antes.getUf(), depois.getUf())
                .comparar("observacoes", antes == null ? null : antes.getObservacoes(), depois.getObservacoes())
                .compararPorChave(
                        "responsavel",
                        responsavelAntes,
                        depois.getResponsavelId(),
                        responsavelAntes == null ? null : nomes.get(responsavelAntes),
                        depois.getResponsavelId() == null ? null : nomes.get(depois.getResponsavelId()))
                .comparar("coordenadas", antes == null ? null : coordenadas(antes), coordenadas(depois))
                .comparar(
                        "potenciaKwp",
                        antes == null ? null : numero(antes.getPotenciaKwp()),
                        numero(depois.getPotenciaKwp()))
                .comparar(
                        "marcaInversores",
                        antes == null ? null : antes.getMarcaInversores(),
                        depois.getMarcaInversores())
                .comparar(
                        "quantidadeInversores",
                        antes == null ? null : antes.getQuantidadeInversores(),
                        depois.getQuantidadeInversores())
                .comparar(
                        "recebeNovosClientes",
                        antes == null ? null : simNao(antes.isRecebeNovosClientes()),
                        simNao(depois.isRecebeNovosClientes()))
                .comparar(
                        "tags",
                        ComplementoUsinas.paraHistorico(estadoAntes.tags()),
                        ComplementoUsinas.paraHistorico(estadoDepois.tags()))
                .comparar(
                        "estimativaMensal",
                        ComplementoUsinas.paraHistorico(estadoAntes.estimativa()),
                        ComplementoUsinas.paraHistorico(estadoDepois.estimativa()));
    }

    private static String coordenadas(Usina usina) {
        return usina.getLatitude() == null
                ? null
                : usina.getLatitude().toPlainString() + ", "
                        + usina.getLongitude().toPlainString();
    }

    private static String numero(BigDecimal valor) {
        return valor == null ? null : valor.stripTrailingZeros().toPlainString();
    }

    private static String simNao(boolean valor) {
        return valor ? "Sim" : "Não";
    }

    // ------------------------------------------------------------------ apoio

    private static void avisarDuplicidade(List<Semelhante> existentes) {
        if (!existentes.isEmpty()) {
            throw FalhaUsinas.conflito(
                    "NOME_POSSIVEL_DUPLICIDADE",
                    "nome",
                    "Já existe cadastro com nome igual ou muito parecido. Confira antes de salvar.",
                    Map.of("existentes", existentes));
        }
    }

    static void conferirVersao(long atual, long informada) {
        if (atual != informada) {
            throw FalhaUsinas.conflitoConcorrente();
        }
    }

    static FalhaUsinas fazendaNaoEncontrada() {
        return FalhaUsinas.naoEncontrado("FAZENDA_NAO_ENCONTRADA", "Fazenda não encontrada.");
    }

    static FalhaUsinas usinaNaoEncontrada() {
        return FalhaUsinas.naoEncontrado("USINA_NAO_ENCONTRADA", "Usina não encontrada.");
    }
}
