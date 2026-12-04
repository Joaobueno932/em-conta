package br.com.emconta.usinas.cadastro;

import br.com.emconta.usinas.cadastro.HistoricoUsinas.Acao;
import br.com.emconta.usinas.cadastro.HistoricoUsinas.Diferencas;
import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de instituições (o investidor dono das fazendas). Nome único sem acentos e caixa (409
 * {@code INSTITUICAO_JA_CADASTRADA}). Inativar exige que nenhuma fazenda nem usina sem fazenda esteja ligada
 * a ela (409 {@code INSTITUICAO_EM_USO}); instituição inativa não pode ser escolhida para fazenda ou usina.
 * Cadastro, edição e situação vão para o histórico.
 */
@Service
public class CadastroInstituicoes {

    private final InstituicaoRepository instituicoes;
    private final FazendaRepository fazendas;
    private final UsinaRepository usinas;
    private final HistoricoUsinas historico;
    private final Clock clock;

    CadastroInstituicoes(
            InstituicaoRepository instituicoes,
            FazendaRepository fazendas,
            UsinaRepository usinas,
            HistoricoUsinas historico,
            Clock clock) {
        this.instituicoes = instituicoes;
        this.fazendas = fazendas;
        this.usinas = usinas;
        this.historico = historico;
        this.clock = clock;
    }

    @Transactional
    public Instituicao cadastrar(long autor, String nome) {
        Instituicao instituicao = Instituicao.nova(nome, autor, clock.instant());
        conferirNomeLivre(instituicao.getChaveNome(), null);
        gravar(instituicao);
        historico.registrarInstituicao(
                instituicao.getId(),
                Acao.INSTITUICAO_CADASTRADA,
                referencia(instituicao),
                autor,
                new Diferencas().comparar("nome", null, instituicao.getNome()));
        return instituicao;
    }

    @Transactional(readOnly = true)
    public Instituicao instituicao(long id) {
        return instituicoes.findById(id).orElseThrow(CadastroInstituicoes::naoEncontrada);
    }

    @Transactional
    public Instituicao alterar(long autor, long id, long versao, String nome) {
        Instituicao instituicao = instituicoes.findById(id).orElseThrow(CadastroInstituicoes::naoEncontrada);
        CadastroUsinas.conferirVersao(instituicao.getVersao(), versao);
        String antes = instituicao.getNome();
        // Confere o nome antes de mudar a entidade: a consulta não pode descarregar uma alteração repetida.
        String limpo = Campos.obrigatorio("nome", nome, Instituicao.TAMANHO_MAXIMO_NOME, "o nome da instituição");
        conferirNomeLivre(Campos.chaveNome(limpo), id);
        instituicao.renomear(limpo, autor, clock.instant());
        gravar(instituicao);
        Diferencas diferencas = new Diferencas().comparar("nome", antes, instituicao.getNome());
        if (!diferencas.vazia()) {
            historico.registrarInstituicao(id, Acao.INSTITUICAO_ALTERADA, referencia(instituicao), autor, diferencas);
        }
        return instituicao;
    }

    /** Só sem fazenda nem usina (sem fazenda) ligada; já inativa, nada muda. */
    @Transactional
    public Instituicao inativar(long autor, long id, long versao) {
        Instituicao instituicao = instituicoes.comTrava(id).orElseThrow(CadastroInstituicoes::naoEncontrada);
        CadastroUsinas.conferirVersao(instituicao.getVersao(), versao);
        if (!instituicao.isAtiva()) {
            return instituicao;
        }
        long comFazenda = fazendas.countByInstituicaoId(id);
        long semFazenda = usinas.countByInstituicaoId(id);
        if (comFazenda + semFazenda > 0) {
            Map<String, Object> extras = new LinkedHashMap<>();
            extras.put("fazendas", comFazenda);
            extras.put("usinasSemFazenda", semFazenda);
            throw FalhaUsinas.conflito(
                    "INSTITUICAO_EM_USO",
                    null,
                    "A instituição não pode ser inativada: tem " + quantidade(comFazenda, "fazenda", "fazendas")
                            + " e " + quantidade(semFazenda, "usina sem fazenda", "usinas sem fazenda")
                            + " ligadas a ela. Mude a instituição delas antes.",
                    extras);
        }
        instituicao.alterarSituacao(false, autor, clock.instant());
        instituicoes.flush();
        historico.registrarInstituicao(
                id,
                Acao.INSTITUICAO_INATIVADA,
                referencia(instituicao),
                autor,
                new Diferencas().comparar("situacao", "Ativa", "Inativa"));
        return instituicao;
    }

    @Transactional
    public Instituicao reativar(long autor, long id, long versao) {
        Instituicao instituicao = instituicoes.comTrava(id).orElseThrow(CadastroInstituicoes::naoEncontrada);
        CadastroUsinas.conferirVersao(instituicao.getVersao(), versao);
        if (instituicao.isAtiva()) {
            return instituicao;
        }
        instituicao.alterarSituacao(true, autor, clock.instant());
        instituicoes.flush();
        historico.registrarInstituicao(
                id,
                Acao.INSTITUICAO_REATIVADA,
                referencia(instituicao),
                autor,
                new Diferencas().comparar("situacao", "Inativa", "Ativa"));
        return instituicao;
    }

    /**
     * Instituição que vai ser ligada a uma fazenda ou usina: existe e está ativa. A trava compartilhada segura a
     * inativação até o fim da transação de quem liga.
     */
    void conferirAtribuivel(long id, String campo) {
        Instituicao instituicao = instituicoes
                .comTravaCompartilhada(id)
                .orElseThrow(() -> FalhaUsinas.campoInvalido(campo, "Instituição não encontrada."));
        if (!instituicao.isAtiva()) {
            throw FalhaUsinas.campoInvalido(campo, "Instituição inativa. Escolha uma instituição ativa.");
        }
    }

    /** Nomes por id, inclusive de inativas (registros antigos continuam mostrando o nome). */
    @Transactional(readOnly = true)
    public Map<Long, String> nomes(Collection<Long> ids) {
        Map<Long, String> nomes = new HashMap<>();
        if (!ids.isEmpty()) {
            instituicoes.findAllById(ids).forEach(i -> nomes.put(i.getId(), i.getNome()));
        }
        return nomes;
    }

    private void conferirNomeLivre(String chave, Long ignorar) {
        if (instituicoes.existeComNome(chave, ignorar)) {
            throw jaCadastrada();
        }
    }

    private void gravar(Instituicao instituicao) {
        try {
            instituicoes.saveAndFlush(instituicao);
        } catch (DataIntegrityViolationException e) {
            // Outro cadastro com o mesmo nome venceu entre a checagem e a gravação.
            throw jaCadastrada();
        }
    }

    private static FalhaUsinas jaCadastrada() {
        return FalhaUsinas.conflito("INSTITUICAO_JA_CADASTRADA", "nome", "Já existe instituição com este nome.", null);
    }

    static FalhaUsinas naoEncontrada() {
        return FalhaUsinas.naoEncontrado("INSTITUICAO_NAO_ENCONTRADA", "Instituição não encontrada.");
    }

    private static String referencia(Instituicao instituicao) {
        return instituicao.codigo() + " · " + instituicao.getNome();
    }

    private static String quantidade(long n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }
}
