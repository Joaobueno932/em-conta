package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.configuracoes.ConfiguracaoSimulador;
import br.com.emconta.configuracoes.ConfiguracoesSimulador;
import br.com.emconta.configuracoes.ConfiguracoesSimulador.Versao;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Acao;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Area;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Edição da configuração do simulador (simulador:configurar). Cada gravação cria uma versão nova e inteira, com
 * data de início da vigência e justificativa obrigatórias, e registra na auditoria um item por campo alterado (antes e
 * depois; a data entra como o campo {@code vigenteDesde}). Quem grava informa a versão mais recente que leu: se outra
 * pessoa gravou antes, a edição é recusada (409).
 */
@Service
public class SimuladorConfiguracoes {

    static final int MAXIMO_JUSTIFICATIVA = 500;
    private static final int MAXIMO_VALOR_AUDITORIA = 500;

    private final org.springframework.jdbc.core.simple.JdbcClient jdbc;
    private final ConfiguracoesSimulador leitura;
    private final AuditoriaConfiguracao auditoria;
    private final Clock clock;

    SimuladorConfiguracoes(
            org.springframework.jdbc.core.simple.JdbcClient jdbc,
            ConfiguracoesSimulador leitura,
            AuditoriaConfiguracao auditoria,
            Clock clock) {
        this.jdbc = jdbc;
        this.leitura = leitura;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    @Transactional
    public Versao alterar(
            long autor, int versaoLida, LocalDate vigenteDesde, ConfiguracaoSimulador nova, String justificativa) {
        if (vigenteDesde == null) {
            throw FalhaConfiguracao.campoInvalido("vigenteDesde", "Informe a data de início da vigência.");
        }
        if (nova == null) {
            throw FalhaConfiguracao.campoInvalido("configuracao", "Informe a configuração.");
        }
        Map<String, String> erros = nova.validar();
        if (!erros.isEmpty()) {
            Map.Entry<String, String> primeiro = erros.entrySet().iterator().next();
            throw FalhaConfiguracao.campoInvalido(primeiro.getKey(), primeiro.getValue());
        }
        String motivo = Textos.obrigatorio(
                "justificativa", justificativa, MAXIMO_JUSTIFICATIVA, "Informe a justificativa da alteração.");
        // Trava a mais recente: duas gravações simultâneas sobre a mesma versão não passam as duas.
        int atual = jdbc.sql("select max(versao) from configuracao_simulador for update")
                .query(Integer.class)
                .single();
        if (atual != versaoLida) {
            throw FalhaConfiguracao.conflitoConcorrente();
        }
        Versao ultima = leitura.versao(atual).orElseThrow();
        Map<String, String> antes =
                new java.util.LinkedHashMap<>(ultima.configuracao().campos());
        antes.put("vigenteDesde", ultima.vigenteDesde().toString());
        Map<String, String> depois = new java.util.LinkedHashMap<>(nova.campos());
        depois.put("vigenteDesde", vigenteDesde.toString());
        if (antes.equals(depois)) {
            return ultima;
        }
        Instant agora = clock.instant();
        int numero = atual + 1;
        try {
            jdbc.sql("insert into configuracao_simulador"
                            + " (versao, vigente_desde, conteudo, criada_em, criada_por, justificativa)"
                            + " values (:v, :desde, :c, :agora, :autor, :j)")
                    .param("v", numero)
                    .param("desde", vigenteDesde)
                    .param("c", leitura.escrever(nova))
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .param("j", motivo)
                    .update();
        } catch (DuplicateKeyException e) {
            throw FalhaConfiguracao.conflitoConcorrente();
        }
        Set<String> chaves = new LinkedHashSet<>(antes.keySet());
        chaves.addAll(depois.keySet());
        for (String campo : chaves) {
            String a = antes.get(campo);
            String d = depois.get(campo);
            if (!Objects.equals(a, d)) {
                Acao acao = a == null ? Acao.INCLUSAO : d == null ? Acao.EXCLUSAO : Acao.ALTERACAO;
                auditoria.registrar(
                        agora, autor, Area.SIMULADOR, acao, "VERSAO_" + numero, campo, limitar(a), limitar(d), motivo);
            }
        }
        return leitura.versao(numero).orElseThrow();
    }

    /** Uma versão gravada; inexistente = 404. */
    public Versao versao(int numero) {
        return leitura.versao(numero)
                .orElseThrow(() -> FalhaConfiguracao.naoEncontrado(
                        "VERSAO_NAO_ENCONTRADA", "Versão da configuração do simulador não encontrada."));
    }

    private static String limitar(String valor) {
        return valor == null || valor.length() <= MAXIMO_VALOR_AUDITORIA
                ? valor
                : valor.substring(0, MAXIMO_VALOR_AUDITORIA - 1) + "…";
    }
}
