package br.com.emconta.usinas;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * API pública para a importação do GDASH: encontra usinas e instituições pelo nome (sem acentos, sem diferenciar
 * maiúsculas) e vincula a UC à usina pelo cadastro de vínculos, com as mesmas regras e histórico. Nada é criado aqui:
 * usina ou instituição que não existe vai para o relatório.
 */
public interface VinculosImportados {

    /** Ids das usinas com esse nome (o nome de usina não é único: mais de uma é ambiguidade). */
    List<Long> usinasPorNome(String nome);

    Optional<Long> instituicaoPorNome(String nome);

    enum Acao {
        CRIADO,
        JA_VINCULADA,
        VINCULADA_A_OUTRA
    }

    class Recusa extends RuntimeException {
        public Recusa(String mensagem) {
            super(mensagem);
        }
    }

    /**
     * Vincula a UC à usina a partir de {@code inicio}. Idempotente: já vinculada à mesma usina não muda nada; vinculada
     * a outra não é trocada (vai para o relatório).
     *
     * @throws Recusa quando o cadastro de vínculos recusa (benemérito, usina locada a outro, data inválida...)
     */
    Acao vincular(long autor, long usinaId, long ucId, LocalDate inicio);
}
