package br.com.emconta.portal.nucleo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Termos de uso e política de privacidade da API do cliente (LGPD). O texto ainda não existe: um administrador o
 * publica, e cada publicação é uma versão nova. A vigente é a maior. Enquanto não houver versão publicada, nenhuma
 * conta pode ser criada e as rotas de dados respondem {@code TERMOS_PENDENTES}; quando a versão muda, o aceite é
 * pedido de novo a todos.
 */
@Service
public class TermosCliente {

    public static final int TAMANHO_MAXIMO = 200_000;

    private final JdbcClient jdbc;
    private final Clock clock;

    TermosCliente(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record Termos(int versao, String texto, Instant publicadaEm) {}

    public Optional<Termos> vigente() {
        return jdbc.sql("select versao, texto, publicada_em from cliente_termos order by versao desc limit 1")
                .query((rs, n) -> new Termos(
                        rs.getInt(1), rs.getString(2), rs.getTimestamp(3).toInstant()))
                .optional();
    }

    /** Aceite pendente: nunca aceitou, aceitou uma versão anterior ou ainda não há versão publicada. */
    public boolean pendente(Integer versaoAceita) {
        Optional<Integer> vigente = versaoVigente();
        return vigente.isEmpty() || versaoAceita == null || versaoAceita < vigente.get();
    }

    /** A versão informada no aceite precisa ser a vigente (a pessoa leu o texto atual). */
    public void exigirVigente(int versao) {
        Optional<Integer> vigente = versaoVigente();
        if (vigente.isEmpty()) {
            throw FalhaCliente.indisponivel(
                    "TERMOS_NAO_PUBLICADOS", "Os termos de uso ainda não foram publicados. Tente mais tarde.");
        }
        if (vigente.get() != versao) {
            throw FalhaCliente.conflito(
                    "TERMOS_DESATUALIZADOS", "Os termos de uso mudaram. Leia a versão atual e aceite de novo.");
        }
    }

    /** Publica uma versão nova. @return o número da versão */
    @Transactional
    public int publicar(long autor, String texto) {
        String conteudo = texto == null ? "" : texto.strip();
        if (conteudo.isEmpty() || conteudo.length() > TAMANHO_MAXIMO) {
            throw FalhaCliente.campoInvalido(
                    "texto", "Informe o texto dos termos (até " + TAMANHO_MAXIMO + " caracteres).");
        }
        int versao = versaoVigente().orElse(0) + 1;
        jdbc.sql(
                        "insert into cliente_termos (versao, texto, publicada_em, publicada_por) values (:v, :t, :agora, :autor)")
                .param("v", versao)
                .param("t", conteudo)
                .param("agora", Timestamp.from(clock.instant()))
                .param("autor", autor)
                .update();
        return versao;
    }

    private Optional<Integer> versaoVigente() {
        return jdbc.sql("select max(versao) from cliente_termos")
                .query(Integer.class)
                .optional();
    }
}
