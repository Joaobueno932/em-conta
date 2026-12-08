package br.com.emconta.atendimento;

import br.com.emconta.atendimento.nucleo.ChamadosApp;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * API pública dos chamados do cliente (canal APP do atendimento) para a API do cliente. Todas as operações
 * recebem o associado do acesso autenticado; ids de outro associado não existem para quem chama. As falhas
 * esperadas saem como Problem Details do atendimento ({@code CHAMADO_NAO_ENCONTRADO}, {@code CHAMADO_ENCERRADO},
 * {@code CHAMADO_EM_ANDAMENTO}, {@code DADOS_INVALIDOS}).
 */
@Component
public class ChamadosCliente {

    public static final int TAMANHO_MAXIMO_TEXTO = ChamadosApp.TAMANHO_MAXIMO_TEXTO;

    private final ChamadosApp chamados;

    ChamadosCliente(ChamadosApp chamados) {
        this.chamados = chamados;
    }

    /** Situação: AGUARDANDO (na fila), EM_ATENDIMENTO ou ENCERRADO. */
    public record Chamado(
            long id,
            String situacao,
            Instant abertoEm,
            Instant encerradoEm,
            Instant ultimaMensagemEm,
            String resumo,
            Long abertoPorConta) {}

    /** Direção ENTRADA (do cliente) ou SAIDA (da equipe); autor é a conta ou o usuário interno. */
    public record Mensagem(
            long id,
            String direcao,
            String tipo,
            String texto,
            Instant criadaEm,
            Long autorContaId,
            Long autorUsuarioId,
            Anexo anexo) {}

    public record Anexo(long id, String categoria, String mime, String nome, Long tamanho) {}

    public record Arquivo(String nomeOriginal, String mimeDeclarado, InputStream conteudo) {}

    public record AnexoLeitura(String nome, String mime, long tamanho, String chave) {}

    public long abrir(long conta, long associado, String nomeAssociado, String texto) {
        return chamados.abrir(conta, associado, nomeAssociado, texto);
    }

    public long responder(long conta, long associado, long chamado, String texto) {
        return chamados.responder(conta, associado, chamado, texto);
    }

    public long anexar(long conta, long associado, long chamado, Arquivo arquivo, String legenda) {
        return chamados.anexar(
                conta,
                associado,
                chamado,
                new ChamadosApp.Arquivo(arquivo.nomeOriginal(), arquivo.mimeDeclarado(), arquivo.conteudo()),
                legenda);
    }

    public List<Chamado> listar(long associado) {
        return chamados.listar(associado).stream().map(ChamadosCliente::chamado).toList();
    }

    public Optional<Chamado> obter(long associado, long chamado) {
        return chamados.obter(associado, chamado).map(ChamadosCliente::chamado);
    }

    public List<Mensagem> mensagens(long associado, long chamado) {
        return chamados.mensagens(associado, chamado).stream()
                .map(m -> new Mensagem(
                        m.id(),
                        m.direcao(),
                        m.tipo(),
                        m.texto(),
                        m.criadaEm(),
                        m.autorContaId(),
                        m.autorUsuarioId(),
                        m.anexo() == null
                                ? null
                                : new Anexo(
                                        m.anexo().id(),
                                        m.anexo().categoria(),
                                        m.anexo().mime(),
                                        m.anexo().nome(),
                                        m.anexo().tamanho())))
                .toList();
    }

    public Optional<AnexoLeitura> anexo(long associado, long chamado, long anexo) {
        return chamados.anexo(associado, chamado, anexo)
                .map(a -> new AnexoLeitura(a.nome(), a.mime(), a.tamanho(), a.chave()));
    }

    public Optional<ArmazenamentoObjetos.Objeto> abrir(AnexoLeitura anexo) {
        return chamados.abrir(new ChamadosApp.AnexoLeitura(anexo.nome(), anexo.mime(), anexo.tamanho(), anexo.chave()));
    }

    private static Chamado chamado(ChamadosApp.Chamado c) {
        return new Chamado(
                c.id(),
                c.situacao(),
                c.abertoEm(),
                c.encerradoEm(),
                c.ultimaMensagemEm(),
                c.resumo(),
                c.abertoPorConta());
    }
}
