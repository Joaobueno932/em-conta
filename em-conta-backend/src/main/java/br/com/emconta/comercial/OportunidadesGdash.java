package br.com.emconta.comercial;

import br.com.emconta.comercial.nucleo.Funil;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * API pública para a importação do GDASH levar ao funil quem ainda não assinou (EM NEGOCIAÇÃO, LP NOVO, PENDENTE
 * ASSINATURA) ou foi perdido (PERDIDO). Idempotente pelo id do GDASH.
 */
@Component
public class OportunidadesGdash {

    public enum Etapa {
        OPORTUNIDADE,
        NEGOCIACAO,
        PENDENTE,
        PERDIDO
    }

    public enum Acao {
        CRIADA,
        ATUALIZADA,
        SEM_MUDANCA
    }

    public record Pessoa(
            String gdashId,
            String nome,
            String telefone,
            String cpf,
            String email,
            Long responsavelId,
            Etapa etapa,
            String resultadoTexto,
            Instant resultadoEm) {}

    /** Recusa da importação (duplicidade, sem telefone...): a mensagem vai para o relatório. */
    public static class Recusa extends RuntimeException {
        public Recusa(String mensagem) {
            super(mensagem);
        }
    }

    private final Funil funil;

    OportunidadesGdash(Funil funil) {
        this.funil = funil;
    }

    public Acao importar(long autor, Pessoa p) {
        try {
            return switch (funil.importarGdash(
                    autor,
                    new Funil.Importada(
                            p.gdashId(),
                            p.nome(),
                            p.telefone(),
                            p.cpf(),
                            p.email(),
                            p.responsavelId(),
                            Funil.EtapaImportada.valueOf(p.etapa().name()),
                            p.resultadoTexto(),
                            p.resultadoEm()))) {
                case CRIADA -> Acao.CRIADA;
                case ATUALIZADA -> Acao.ATUALIZADA;
                case SEM_MUDANCA -> Acao.SEM_MUDANCA;
            };
        } catch (Funil.Falha f) {
            throw new Recusa(f.getMessage());
        }
    }
}
